"""Polarkarte mit einem an den Küsten ausgerichteten, umkehrbaren Gradnetz."""

import math

import numpy as np
from shapely import contains_xy, prepare
from shapely.geometry import Point, Polygon
from shapely.ops import unary_union
from shapely.strtree import STRtree

SOUTH = -60
BOARD_FACTOR = 1.35
STEP = 5


def _edges(nodes):
    """Jede Zelle läuft von West nach Ost bzw. von Nord nach Süd. Die Länge ist zyklisch."""
    horizontal = np.roll(nodes, -1, axis=1) - nodes
    vertical = np.diff(nodes, axis=0)
    return horizontal[:-1], horizontal[1:], vertical, np.roll(vertical, -1, axis=1)


def _node_sum(nw, ne, sw, se):
    """Beiträge der vier anliegenden Zellen an jedem Gitterpunkt sammeln."""
    north = nw + np.roll(ne, 1, axis=1)
    south = sw + np.roll(se, 1, axis=1)
    return np.pad(north, ((0, 1), (0, 0))) + np.pad(south, ((1, 0), (0, 0)))


def _pull(top, bottom, left, right):
    """Jede Kante zieht an ihren beiden Enden in entgegengesetzte Richtungen."""
    return _node_sum(-top-left, top-right, left-bottom, bottom+right)


def _fit_land(coast, lon, lat, original, scale):
    """Zellen über Land an die lokalen Seitenverhältnisse auf der Kugel annähern."""
    land = unary_union([Polygon(rings[0], rings[1:]) for _, rings in coast])
    prepare(land)
    # Anteil jeder 5°-Zelle anhand ihrer 25 Ein-Grad-Quadrate schätzen.
    samples = np.arange(STEP) + .5
    share = np.mean([contains_xy(land, lon[:-1]+x, lat[:-1]-y)
                     for x in samples for y in samples], axis=0)
    # Eine Landzelle wiegt 100-mal so stark wie die Bindung ans Ausgangsnetz.
    # Der kleine Abschlag gleicht die restliche Querdehnung durch den Polarrand aus.
    weight = 100 * share
    width = .96 * np.cos(np.radians(lat[:-1] - STEP/2))
    height = scale * math.radians(STEP)
    horizontal, vertical = weight / width, weight * width
    stiffness = horizontal + vertical + 2
    total = _node_sum(stiffness, stiffness, stiffness, stiffness)
    reference = _pull(*_edges(original))
    # Polarkappe, äußerer Wasserrand und die engen Passagen am Mittelmeer bleiben verankert.
    fixed = (lat >= 35) & (lon >= -20) & (lon <= 35)
    fixed[[0, -1]] = True

    # Komplexe Zahlen sind Brettkoordinaten x + i*y. Eine Multiplikation mit i
    # dreht die lokale Ostrichtung um 90° in die lokale Südrichtung.
    nodes = original.copy()
    movement = np.zeros_like(nodes)
    # Gedämpfte Relaxation mit fester Schrittzahl für reproduzierbare Kartenvorlagen.
    for _ in range(450):
        top, bottom, left, right = _edges(nodes)
        east = (top + bottom - 1j * (left + right) * width) / (4 * width)
        # 60 % vorgegebener Maßstab, 40 % örtlicher Maßstab für einen weichen Übergang.
        target = weight * (.6 * height * east / abs(east) + .4 * east)
        down = 1j * target * width
        pull = reference + _pull(
            target - (1 + horizontal) * top, target - (1 + horizontal) * bottom,
            down - (1 + vertical) * left, down - (1 + vertical) * right,
        )
        movement = .72 * pull / total + .83 * movement
        movement[fixed] = 0
        nodes += movement
    return nodes


def _triangles(nodes):
    """Gleiche Diagonalen in beiden Netzen ermöglichen die exakte Rückrechnung."""
    east = np.roll(nodes, -1, axis=1)
    nw, ne, sw, se = nodes[:-1], east[:-1], nodes[1:], east[1:]
    return np.concatenate([np.stack(corners, axis=-1).reshape(-1, 3)
                           for corners in [(nw, ne, sw), (se, sw, ne)]])


def _mapping(source, target):
    """Stückweise affine Abbildung. Außerhalb des Ringes bleibt die Polarkarte unverändert."""
    edges = source[:, 1:] - source[:, :1]
    if not np.all((edges[:, 0].conj() * edges[:, 1]).imag > 0):
        raise ValueError('Überlappende Dreiecke im Gradnetz der Globuskarte')
    tree = STRtree([Polygon([(p.real, p.imag) for p in triangle]) for triangle in source])
    # Die Gewichte eines Punktes im Quelldreieck gelten auch im Zieldreieck.
    matrices = np.stack((edges.real, edges.imag), axis=2)
    coefficients = np.linalg.solve(matrices, (target[:, 1:] - target[:, :1])[..., None])[..., 0]

    def transform(point):
        indices = tree.query(Point(point.real, point.imag), predicate='intersects')
        if not len(indices):
            return point
        i = indices[0]
        offset = point - source[i, 0]
        return target[i, 0] + coefficients[i, 0] * offset.real + coefficients[i, 1] * offset.imag

    return transform


def polar_projection(coast, radius):
    """Liefert Vor- und Rückprojektion im gleichen Maßstab für alle Globusgrößen."""
    # Lambert im Norden. Ab 30° N steht bis 60° S für jeden Breitengrad gleich viel Platz bereit.
    factor = radius / math.sqrt((1 - math.sin(math.radians(SOUTH))) / 2)
    transition = factor / 2
    scale = (BOARD_FACTOR * radius - transition) / math.radians(30 - SOUTH)

    def distance(lat):
        if lat < 30:
            return transition + scale * math.radians(30 - lat)
        return factor * math.sqrt((1 - math.sin(math.radians(lat))) / 2)

    lon, lat = np.meshgrid(np.arange(-180, 180, STEP), np.arange(50, SOUTH-1, -STEP))
    radii = np.array([distance(y) for y in lat[:, 0]])
    original = radii[:, None] * (np.sin(np.radians(lon)) + 1j * np.cos(np.radians(lon)))
    adjusted = _fit_land(coast, lon, lat, original, scale)
    before, after = _triangles(original), _triangles(adjusted)
    project = _mapping(before, after)
    restore = _mapping(after, before)

    def forward(lon, lat):
        angle = math.radians(lon)
        point = project(distance(lat) * complex(math.sin(angle), math.cos(angle)))
        return float(point.real), float(point.imag)

    def inverse(x, y):
        point = restore(complex(x, y))
        d = abs(point)
        if d > transition:
            latitude = 30 - math.degrees((d - transition) / scale)
        else:
            latitude = math.degrees(math.asin(1 - 2 * (d / factor) ** 2))
        return math.degrees(math.atan2(point.real, point.imag)), latitude

    return forward, inverse
