#!/usr/bin/env python3
"""Offline, deterministisch: gemeinsame Küstenquelle -> alle Dreiecksraster.

Aufruf: python tools/karten/generiere_vorlagen.py
Benötigt shapely und Pillow (nur für Prüfabbildungen). Norden ist negatives Brett-Z.
Die Quelldaten und ihre Lizenzen sind in quellen/README.md dokumentiert.
"""
import json
import math
import heapq
from functools import cache
from pathlib import Path

from PIL import Image, ImageDraw
from shapely.geometry import Point, Polygon, shape
from shapely.ops import unary_union, transform
from shapely.prepared import prep
from shapely.strtree import STRtree

from kuestenraster import CoastRaster, corner_rings, island_sites, mainland_path, neighbours, offshore_oil

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
OUT = ROOT / 'core/domain/src/main/resources/karten/vorlagen'
NAMES = ['kompakt', 'klein', 'mittel', 'gross', 'kontinental']
TITLES = ['Kompakt', 'Klein', 'Mittel', 'Groß', 'Kontinental']
COLORS = {'EBENE': '#a4be75', 'WALD': '#467b50', 'GEBIRGE': '#9a9490',
          'WUESTE': '#d8bc80', 'SUMPF': '#6f947e'}
H = math.sqrt(3) / 2


def fields(radius):
    for row in range(-radius, radius + 1):
        for col in range(-radius * 2, radius * 2 + 1):
            x, y = row / 2 + col, row * H
            a, b, c, d = (x, y), (x+1, y), (x+.5, y+H), (x+1.5, y+H)
            for half, corners in [('OBEN', [b, d, c]), ('UNTEN', [a, b, c])]:
                cx = sum(p[0] for p in corners)/3
                cy = sum(p[1] for p in corners)/3
                if max(abs(cy)/H, abs(cx)+abs(cy)/math.sqrt(3)) < radius:
                    yield {'zeile': row, 'spalte': col, 'haelfte': half}, corners, (cx, cy)


def projection(source):
    """Einheitlicher Maßstab; die Kontur erhält rundum mindestens 8 % Rand."""
    west, south, east, north = source['bounds']
    cosine = source['xFactor']
    mx, my = (west+east)/2, (south+north)/2
    ext = max((north-south)/2/H,
              (east-west)/2*cosine + (north-south)/2/math.sqrt(3)) / .90
    def forward(x, y):
        return (x-mx)*cosine/ext, (my-y)/ext
    def inverse(x, y):
        return x*ext/cosine+mx, my-y*ext
    return forward, inverse


def terrain(x, y, source):
    p = Point(x, y)
    for zone in source.get('terrain', []):
        if shape(zone['geometry']).covers(p):
            return zone['type']
    return 'EBENE'


def mediterranean(grid, adjacent, forward, radius, land, protected):
    """Durchgehende Wasserdreiecke vom Atlantik bis vor die Levante sichern."""
    route = [(-15, 36), (-5.5, 35.9), (3, 38), (11.5, 36.5), (18, 35), (25, 34), (31, 33)]
    return sea_passage(grid, adjacent, forward, radius, land, protected, route)


def sea_passage(grid, adjacent, forward, radius, land, protected, route):
    centers = [center for _, _, center in grid]
    anchors = []
    for location in route:
        point = tuple(x * radius for x in forward(*location))
        anchors.append(min((i for i in range(len(grid)) if i not in protected),
                           key=lambda i: math.dist(centers[i], point)))
    # Zwischen den Stützpunkten bevorzugt vorhandenes Wasser nutzen.
    # Ein gemeinsamer Eckpunkt allein öffnet keine Meerenge.
    water = set(anchors)
    for start, end in zip(anchors, anchors[1:]):
        queue = [(0, start)]
        costs, previous = {start: 0}, {}
        while queue:
            cost, i = heapq.heappop(queue)
            if cost != costs[i]:
                continue
            if i == end:
                while i != start:
                    water.add(i)
                    i = previous[i]
                break
            for j in adjacent[i]:
                if j in protected:
                    continue
                new = cost + (3 if j in land and j not in water else 1)
                if new < costs.get(j, math.inf):
                    costs[j], previous[j] = new, i
                    heapq.heappush(queue, (new, j))
        else:
            raise ValueError(f'Seeweg zwischen {route[0]} und {route[-1]} ist blockiert')
    return water


def preserve_topology(family, chosen, triangles, source, forward, inverse, radius, anchors):
    """Erhält Landverbindungen und trennt Inseln trotz grobem Raster.

    Erst schließen wir winzige Vereinfachungsspalten an Ländergrenzen; Grenzen
    sind keine Gewässer. Küsten bleiben geometrisch, schmale Landengen erhalten
    einen küstennahen Rasterpfad. Zwischen unterschiedlichen Inseln bleibt Wasser.
    """
    coast = unary_union([shape(f['geometry']) for f in source['features']]).buffer(.05).buffer(-.05)
    parts = sorted(list(coast.geoms), key=lambda g: -g.area)
    def project(x, y, z=None):
        a, b = forward(x, y)
        return a*radius, b*radius
    parts = [transform(project, p) for p in parts]
    tree = STRtree(parts)
    points = [Point(center) for _, _, center in triangles]
    tags = {i: int(tree.nearest(points[i])) for i in chosen}
    adj = [set(edges) for edges in neighbours(triangles)]
    protected = set()
    originals = {a['name']: a['point'] for a in source['anchors']}
    ordered = []
    for anchor in anchors:
        x, y = forward(*originals[anchor['name']])
        point = Point(x*radius, y*radius)
        ordered.append((int(tree.nearest(point)), anchor, point))
    water = set()
    if family == 'europa':
        # Kleine Inseln dürfen ausweichen, die Festlandanker bleiben an ihrem Ort.
        mainland_anchors = {min(range(len(points)), key=lambda i: points[i].distance(p))
                            for tag, anchor, p in ordered if tag == 0 and anchor['name'] != 'Sizilien'}
        water = mediterranean(triangles, adj, forward, radius, chosen, mainland_anchors)
        for i in water:
            chosen.pop(i, None)
    for tag, anchor, point in sorted(ordered, key=lambda a: a[0]):
        candidates = sorted(range(len(triangles)), key=lambda i: points[i].distance(point))
        i = next(i for i in candidates if i not in water and not any(
            j in protected and tags[j] != tag for j in adj[i] | {i}))
        if points[i].distance(point) > 1.6:
            raise ValueError(f'Inselanker {anchor["name"]} braucht eine höhere Auflösung')
        chosen[i] = terrain(*originals[anchor['name']], source)
        tags[i] = tag
        protected.add(i)
        anchor['position'] = triangles[i][0]
    # Niemals eine Insel mit einer anderen oder dem Festland verschmelzen lassen.
    for i in sorted(list(chosen), key=lambda i: (i not in protected, i)):
        if i not in chosen:
            continue
        for j in sorted(adj[i]):
            if j in chosen and tags[i] != tags[j]:
                remove = j if i in protected or j not in protected else i
                if remove in protected:
                    raise ValueError('Auflösung zu gering, um getrennte Inselanker zu erhalten')
                chosen.pop(remove, None)
    mainland = {i for i in chosen if tags[i] == 0}
    def component(start):
        seen, todo = set(), [start]
        while todo:
            i = todo.pop()
            if i not in seen:
                seen.add(i)
                todo.extend(j for j in adj[i] if j in mainland and j not in seen)
        return seen
    joined = max((component(i) for i in mainland), key=len)
    forbidden = water | {j for i in chosen if tags[i] != 0 for j in adj[i] | {i}}
    distances = [p.distance(parts[0]) for p in points]
    while mainland - joined:
        start = min(mainland - joined)
        queue, costs, previous = [(0., start)], {start: 0.}, {}
        end = None
        while queue:
            cost, i = heapq.heappop(queue)
            if cost != costs[i]:
                continue
            if i in joined:
                end = i
                break
            for j in adj[i]:
                if j in forbidden or distances[j] > 1.5:
                    continue
                new_cost = cost + (1 if j in mainland else 15 + 40*distances[j]**2)
                if new_cost < costs.get(j, float('inf')):
                    costs[j], previous[j] = new_cost, i
                    heapq.heappush(queue, (new_cost, j))
        if end is None:
            raise ValueError(f'Keine küstennahe Landverbindung für {triangles[start][0]}')
        while end != start:
            if end not in chosen:
                x, y = inverse(triangles[end][2][0]/radius, triangles[end][2][1]/radius)
                chosen[end] = terrain(x, y, source)
            mainland.add(end)
            end = previous[end]
        joined = component(start)
    if family == 'westeros':
        land = westeros_coast(triangles, adj, mainland, points, parts[0], ordered, forward, radius)
        return {i: terrain(*inverse(points[i].x/radius, points[i].y/radius), source) for i in land}
    return chosen


def westeros_coast(grid, adjacent, mainland, points, outline, anchors, forward, radius):
    """Den Landweg Norden–Dorne und die Inseln beim Glätten der Hafenküsten erhalten."""
    topology = corner_rings(grid)
    land = dict.fromkeys(mainland, 0)
    endpoints = [p for tag, _, p in anchors if tag == 0]
    fixed = mainland_path(land, 0, adjacent, points, endpoints)
    water = {i for i in range(len(grid)) if len(adjacent[i]) < 3}
    # Die Bucht nördlich von Dorne darf beim Glätten nicht zum Binnensee werden.
    water.update(sea_passage(grid, adjacent, forward, radius, land, fixed, [(20, -5.5), (29, -5.5)]))
    for i in water:
        land.pop(i, None)
    islands = {}
    for tag, anchor, point in anchors:
        if tag == 0:
            continue
        distances = [p.distance(point) for p in points]
        nearest = min(range(len(points)), key=distances.__getitem__)
        choices = []
        for ring, shore in island_sites(topology, distances, 1.6, fixed, water):
            if anchor['name'] == 'Bear Island' and nearest not in ring:
                continue
            displaced = len((set(ring) | shore) & mainland)
            choices.append((displaced, sum(distances[i] for i in ring), ring, shore))
        # Great Wyk und Pyke liegen im groben Raster oft innerhalb desselben Hexagons.
        if anchor['name'] == 'Pyke' and not any(cost == 0 for cost, *_ in choices):
            candidates = [i for i in islands.get('Great Wyk', ()) if distances[i] <= 1.6]
            if candidates:
                anchor['position'] = grid[min(candidates, key=distances.__getitem__)][0]
                continue
        if not choices:
            raise ValueError(f'Kein Platz für {anchor["name"]} mit freier Küste')
        _, _, ring, shore = min(choices)
        islands[anchor['name']] = ring
        for i in shore:
            land.pop(i, None)
        land.update((i, tag) for i in ring)
        water.update(shore)
        fixed.update(ring)
        anchor['position'] = grid[min(ring, key=distances.__getitem__)][0]

    @cache
    def change_cost(i):
        triangle = Polygon(grid[i][1])
        share = outline.intersection(triangle).area / triangle.area
        return 1 + (share if i in land else 1 - share)

    return CoastRaster(topology, adjacent, land, fixed | water, lambda i: land.get(i, 0), change_cost).smooth()


def westeros_deposits(grid, land, forward, inverse, radius):
    """Feste spielerische Abbaugebiete in den Koordinaten der Fan-Karte."""
    deposits = {}
    locations = {i: inverse(x/radius, y/radius) for i, (_, _, (x, y)) in enumerate(grid) if i in land}
    for kind, centers in {
        'EISENERZ': [(9, 47), (12, 39), (19, 30), (8, 24), (6, 12), (19, 15), (10, 7), (14, -5), (21, -8)],
        'KOHLE': [(6, 45), (14, 37), (15, 29), (18, 24), (13, 18), (21, 13), (11, 9), (18, 2), (10, -5)],
        'LEHM': [(15, 45), (10, 38), (20, 33), (13, 23), (15, 14), (18, 10), (9, 3), (16, -2), (20, -9)],
        'ROHOEL': [(13, 42), (18, 35), (22, 29), (10, 22), (15, 18), (20, 8), (13, 4), (19, -4), (13, -9)],
    }.items():
        for center in centers:
            # Auch ein Gebiet, das zwischen Rasterzentren liegt, erhält ein Feld.
            nearest = min((i for i in land if i not in deposits),
                          key=lambda i: (math.dist(locations[i], center), i))
            deposits[nearest] = kind
            for i, point in locations.items():
                if math.dist(point, center) <= 1.1:
                    deposits.setdefault(i, kind)
    deposits.update(offshore_oil(grid, land, forward, radius, [(6, 26), (24, 21), (6, 9), (24, 1), (12, -11)]))
    return deposits


def generate(family, source, radius, index):
    forward, inverse = projection(source)
    land = unary_union([shape(f['geometry']) for f in source['features']])
    prepared = prep(land)
    triangles = list(fields(radius))
    assert len(triangles) == 6*radius*radius
    chosen = {}
    for i, (pos, corners, (cx, cy)) in enumerate(triangles):
        gx, gy = inverse(cx/radius, cy/radius)
        if prepared.covers(Point(gx, gy)):
            chosen[i] = terrain(gx, gy, source)
    # Bedeutende Inseln/Regionen sollen nicht zwischen Rasterzentren verschwinden.
    # Ein Stützpunkt belegt maximal ein Dreieck; keine pauschale Küstenverdickung.
    landmarks = []
    for anchor in source['anchors']:
        ax, ay = forward(*anchor['point'])
        i = min(range(len(triangles)), key=lambda i:
                (triangles[i][2][0]/radius-ax)**2 + (triangles[i][2][1]/radius-ay)**2)
        chosen[i] = terrain(*anchor['point'], source)
        landmarks.append({'name': anchor['name'], 'position': triangles[i][0]})
    # Explizite Seeanker schützen schmale Meerengen gegen versehentliche Landbrücken.
    for anchor in source.get('waterAnchors', []):
        ax, ay = forward(*anchor)
        i = min(range(len(triangles)), key=lambda i:
                (triangles[i][2][0]/radius-ax)**2 + (triangles[i][2][1]/radius-ay)**2)
        if not any(l['position'] == triangles[i][0] for l in landmarks):
            chosen.pop(i, None)
    chosen = preserve_topology(family, chosen, triangles, source, forward, inverse, radius, landmarks)
    deposits = westeros_deposits(triangles, chosen, forward, inverse, radius) if family == 'westeros' else {}
    filename = f'{family}-{index+1}-{NAMES[index]}.json'
    title = 'Europa / Eurasien' if family == 'europa' else 'Westeros'
    result = {'formatVersion': 5 if deposits else 4, 'id': 'vorlage-'+filename[:-5],
              'name': f'{title} – {TITLES[index]}',
              'hexagon': {'zentrum': {'x': 0, 'y': 0}, 'radius': radius},
              'landfelder': [{'position': triangles[i][0], 'gelaende': chosen[i]} for i in sorted(chosen)],
              'spezialfelder': [],
              'vorkommen': [{'position': triangles[i][0], 'art': deposits[i]} for i in sorted(deposits)]}
    (OUT / filename).write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n')
    # Prüfung verwendet dieselben Koordinaten wie Android: x rechts, z/Zeilen unten.
    img = Image.new('RGB', (960, 900), '#dfecf2')
    draw = ImageDraw.Draw(img)
    def screen(p):
        return (480+p[0]/radius*420, 470+p[1]/radius*420)
    for i, (_, corners, _) in enumerate(triangles):
        draw.polygon([screen(p) for p in corners], fill=COLORS[chosen[i]] if i in chosen else '#b8d6e5',
                     outline='#78929d')
    draw.text((24, 16), f'{title} / {TITLES[index]} / Radius {radius} / {len(chosen)} Landfelder', fill='black')
    draw.text((470, 46), 'N', fill='black')
    draw.line((480, 90, 480, 66), fill='black', width=3)
    target = HERE / 'build'
    target.mkdir(exist_ok=True)
    img.save(target / filename.replace('.json', '.png'))
    return {'file': filename, 'radius': radius, 'land': len(chosen), 'anchors': landmarks}


def main():
    report = []
    for family, radii in [('europa', [22, 28, 34, 40, 46]), ('westeros', [13, 17, 21, 25, 29])]:
        source = json.loads((HERE/'quellen'/f'{family}.json').read_text())
        for i, radius in enumerate(radii):
            item = generate(family, source, radius, i)
            report.append(item)
            print(item['file'], item['radius'], item['land'])
        overview = Image.new('RGB', (1600, 330), 'white')
        for i, name in enumerate(NAMES):
            with Image.open(HERE/'build'/f'{family}-{i+1}-{name}.png') as img:
                img.thumbnail((320, 300))
                overview.paste(img, (320*i, 24))
        ImageDraw.Draw(overview).text((12, 8), family.upper()+' / alle Aufloesungen / Norden oben', fill='black')
        overview.save(HERE/'build'/f'{family}-uebersicht.png')
    (HERE/'build'/'pruefung.json').write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n')


if __name__ == '__main__':
    main()
