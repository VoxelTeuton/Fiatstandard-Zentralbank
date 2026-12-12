#!/usr/bin/env python3
"""Erzeugt die 15 Erdvorlagen offline. Optional wird die Küstenquelle neu aufbereitet."""
import argparse
import heapq
import json
import math
from collections import Counter, defaultdict, deque
from functools import cache
from pathlib import Path

from PIL import Image, ImageDraw
from shapely import contains_xy, make_valid, normalize, prepare, set_precision
from shapely.geometry import LineString, Point, Polygon, box, mapping, shape
from shapely.ops import transform, unary_union
from shapely.strtree import STRtree

from generiere_vorlagen import COLORS, H, HERE, NAMES, OUT, TITLES, fields
from kuestenraster import CoastRaster, corner_rings

SOURCE = HERE / 'quellen'
COAST_FILE = SOURCE / 'erdkarten-land.json'
SOUTH = -60
POLAR_RADIUS = H * .98
POLAR_LIMIT = math.sqrt((1 - math.sin(math.radians(SOUTH))) / 2)
FAMILIES = {
    'globus': ('Globus', ('amerika', 'eurasien-afrika', 'ozeanien', 'suedozean'),
               [34, 41, 48, 55, 62], None),
    'amerika': ('Amerikanischer Doppelkontinent', ('amerika',), [25, 31, 37, 43, 49],
                (-90.7, 33, .94, 114)),
    'eurasien-afrika': ('Eurasisch-afrikanischer Doppelkontinent', ('eurasien-afrika',),
                       [28, 34, 40, 46, 52], (83.1, 34.9, .82, 118)),
}
TIERRA_DEL_FUEGO = (-68.6, -54.4)
ISLANDS = {
    'amerika': [(-42, 71), (-57, 48.8), (-79.4, 21.8), (-70.2, 19.1),
                (-73.8, -43), TIERRA_DEL_FUEGO, (-123.9, 49.5)],
    'eurasien-afrika': [(-19, 65), (-8, 53), (-2, 54), (47, -19), (138, 36.3),
                       (121, 24), (80.8, 7.3), (102, -.1), (110, -7.3), (114, 1),
                       (121, -.7), (121.3, 16.7), (139, -5)],
    'ozeanien': [(146.7, -42), (175.8, -38.8), (170.1, -44.2)],
}
LAND_BRIDGES = {
    'amerika': ((-96, 19), (-73, 6)),  # Mittelamerika
    'eurasien-afrika': ((25, 29), (40, 33)),  # Sinai
}
LAKES = [
    [(-92, 46.7), (-89.4, 48.1), (-87.9, 48.9), (-85, 47.8), (-84.4, 46.4), (-87.4, 46.9)],
    [(-88, 42), (-87.1, 45.9), (-84.8, 45.8), (-86.2, 43), (-86.6, 41.7)],
    [(-84.5, 45.7), (-81.6, 46.3), (-80, 45.6), (-81.5, 44), (-82.5, 43), (-84.4, 45)],
    [(-83.4, 41.7), (-83, 42.2), (-78.7, 42.9), (-79.7, 42.4), (-82.5, 41.5)],
    [(-79.8, 43.3), (-78.7, 43.9), (-76.2, 44.1), (-76.6, 43.4), (-78.3, 43.2)],
    [(47.4, 46.5), (51, 47), (54.5, 44), (53, 37), (50.2, 36.6), (48.5, 39.9), (50.2, 42)],
    [(31.6, -.2), (33.7, .3), (34.9, -1.2), (33.7, -2.6), (31.7, -2.4)],
    [(29.1, -3.4), (30.1, -5.2), (31.2, -8.7), (30.5, -8.7), (29.2, -6.2)],
    [(103.6, 51.6), (108, 54.5), (109.8, 55.8), (110.1, 55.3), (108.4, 53.8), (105, 51.6)],
    [(-119.8, 61), (-113.5, 62.7), (-108.6, 62.6), (-112.7, 61.6), (-115.8, 60.8)],
    [(-124, 66.6), (-119.8, 67.1), (-117.8, 65.6), (-121.2, 64.9)],
    [(-99.2, 52.3), (-97.6, 54.2), (-96.8, 53.6), (-96.3, 51.1), (-97.3, 50.3)],
]


def land_group(properties, lon, lat):
    continent = properties['CONTINENT']
    if continent == 'Antarctica' or lat <= SOUTH:
        return None
    if continent == 'North America' and (properties['REGION_UN'] == 'Oceania' or (lat < 30 and lon < -145)):
        return 'ozeanien'
    if continent in ('North America', 'South America') or (
        -75 < lon < -45 and 0 < lat < 25
    ) or properties['ADMIN'] == 'Clipperton Island':
        return 'amerika'
    if ((continent in ('Africa', 'Asia', 'Europe') or properties['SUBREGION'] in
         ('Eastern Africa', 'Western Africa', 'Southern Asia')) and lat >= -36):
        return 'eurasien-afrika'
    # Neuguinea ist eine Landmasse. Für die Regionalkarte bleibt auch ihre Osthälfte sichtbar.
    if properties['ADMIN'] == 'Papua New Guinea':
        return 'eurasien-afrika'
    if continent == 'Oceania':
        return 'ozeanien'
    return 'suedozean'


def unwrap(lon, middle):
    return (lon - middle + 180) % 360 + middle - 180


def prepare_coasts(natural_earth):
    polygons = defaultdict(list)
    for feature in json.loads(natural_earth.read_text())['features']:
        geometry = shape(feature['geometry'])
        for polygon in geometry.geoms if geometry.geom_type == 'MultiPolygon' else [geometry]:
            if polygon.area < .035:
                continue
            point = polygon.representative_point()
            group = land_group(feature['properties'], point.x, point.y)
            if group is None:
                continue
            middle = {'amerika': -105, 'eurasien-afrika': 82, 'ozeanien': 165, 'suedozean': 0}[group]
            # Das Natural-Earth-Datumsliniensegment wird zur angrenzenden Halbinsel verschoben.
            turn = unwrap(point.x, middle) - point.x
            polygons[group].append(make_valid(transform(lambda x, y, z=None: (x + turn, y), polygon)))
    lines = []
    lakes = unary_union([Polygon(ring) for ring in LAKES])
    for group, parts in sorted(polygons.items()):
        # Kleine numerische Lücken an Ländergrenzen schließen, dann politische Grenzen auflösen.
        coast = unary_union(parts).buffer(.015).buffer(-.015).difference(lakes)
        coast = set_precision(coast.simplify(.11, preserve_topology=True), .001)
        for part in sorted(coast.geoms if coast.geom_type == 'MultiPolygon' else [coast],
                           key=lambda p: (-p.area, p.bounds)):
            if part.area >= .035:
                coordinates = mapping(normalize(part))['coordinates']
                lines.append(json.dumps([group, coordinates], separators=(',', ':')))
    COAST_FILE.write_text('[\n' + ',\n'.join(lines) + '\n]\n', encoding='utf-8')


def polar_projection():
    def forward(lon, lat):
        distance = POLAR_RADIUS * math.sqrt((1 - math.sin(math.radians(lat))) / 2) / POLAR_LIMIT
        angle = math.radians(lon)
        return distance * math.sin(angle), distance * math.cos(angle)

    def inverse(x, y):
        distance = math.hypot(x, y) * POLAR_LIMIT / POLAR_RADIUS
        latitude = math.degrees(math.asin(max(-1, 1 - 2 * distance ** 2)))
        return math.degrees(math.atan2(x, y)), latitude

    return forward, inverse


def regional_projection(middle_lon, middle_lat, x_factor, extent):
    """Rechnerisch eingepasster Ausschnitt mit 10 % Randreserve um alle Küsten."""
    def forward(lon, lat):
        return (lon-middle_lon) * x_factor / extent, (middle_lat-lat) / extent

    def inverse(x, y):
        return x * extent / x_factor + middle_lon, middle_lat - y * extent

    return forward, inverse


def projected_parts(coast, groups, forward, polar):
    result = []
    for group, rings in coast:
        if group not in groups:
            continue
        part = Polygon(rings[0], rings[1:])
        if polar:
            part = part.segmentize(.45)

        def project(x, y, z=None):
            return forward(x, y)

        projected = make_valid(transform(project, part))
        for polygon in projected.geoms if hasattr(projected, 'geoms') else [projected]:
            if polygon.geom_type == 'Polygon' and not polygon.is_empty:
                result.append((group, polygon))
    return sorted(result, key=lambda entry: (-entry[1].area, entry[1].bounds))


def neighbours(grid):
    ids = {(p['zeile'], p['spalte'], p['haelfte']): i for i, (p, _, _) in enumerate(grid)}
    adjacent = []
    for p, _, _ in grid:
        r, c = p['zeile'], p['spalte']
        keys = ([(r, c, 'UNTEN'), (r, c+1, 'UNTEN'), (r+1, c, 'UNTEN')]
                if p['haelfte'] == 'OBEN' else
                [(r, c, 'OBEN'), (r, c-1, 'OBEN'), (r-1, c, 'OBEN')])
        adjacent.append(tuple(ids[key] for key in keys if key in ids))
    return adjacent


def rasterize(parts, grid, radius, groups, forward, force_lakes, polar):
    points = [Point(x/radius, y/radius) for _, _, (x, y) in grid]
    tree = STRtree([part for _, part in parts])
    positions, outlines = tree.query(points, predicate='within')
    land = {int(i): int(tag) for i, tag in zip(positions, outlines)}
    adjacent = neighbours(grid)
    protected = {}
    for group in groups:
        for location in ISLANDS.get(group, []):
            point = Point(forward(*location))
            tag = int(tree.nearest(point))
            if parts[tag][0] != group:
                continue
            candidates = sorted(range(len(grid)), key=lambda i: points[i].distance(point))
            for i in candidates:
                if points[i].distance(point) * radius > 1.65:
                    break
                if any(j in protected and land[j] != tag for j in (*adjacent[i], i)):
                    continue
                land[i] = tag
                protected[i] = point
                break

    if force_lakes:
        water = {min(range(len(grid)), key=lambda i: points[i].distance(Point(forward(*location))))
                 for location in force_lakes}
        for i in water - protected.keys():
            land.pop(i, None)
    else:
        water = set()
    if polar:
        water.update(i for i, point in enumerate(points) if math.hypot(point.x, point.y) > POLAR_RADIUS)

    # Landmassen dürfen nur dort zusammenhängen, wo auch ihre Quellkonturen verbunden sind.
    for i in sorted(land, key=lambda i: (i not in protected, land[i], i)):
        if i not in land:
            continue
        for j in adjacent[i]:
            if j in land and land[j] != land[i]:
                land.pop(j)

    mainlands = {}
    for tag, (group, part) in enumerate(parts):
        if group in ('amerika', 'eurasien-afrika', 'ozeanien') and group not in mainlands:
            mainlands[group] = tag
            join_mainland(land, tag, part, points, adjacent, water, radius)
    repair_isolated_land(land, parts, grid, points, adjacent, protected, water, radius)

    topology = corner_rings(grid)
    fixed = reserve_small_islands(land, water, points, radius, groups, forward, tree, topology)
    for group, tag in mainlands.items():
        if group in LAND_BRIDGES:
            endpoints = [Point(forward(*position)) for position in LAND_BRIDGES[group]]
            fixed.update(mainland_path(land, tag, adjacent, points, endpoints))

    used_tags = sorted(set(land.values()))
    raster_parts = STRtree([parts[tag][1] for tag in used_tags])

    @cache
    def tag_at(i):
        return land[i] if i in land else used_tags[int(raster_parts.nearest(points[i]))]

    @cache
    def change_cost(i):
        outline = parts[tag_at(i)][1]
        triangle = Polygon([(x/radius, y/radius) for x, y in grid[i][1]])
        share = outline.intersection(triangle).area / triangle.area
        already_fits = share if i in land else 1 - share
        return 1 + already_fits + (2 if i in protected else 0)

    coast = CoastRaster(topology, adjacent, land, fixed | water, tag_at, change_cost)
    return coast.smooth(), points, tree


def reserve_small_islands(land, water, points, radius, groups, forward, tree, topology):
    rings, addresses = topology
    fixed = set()
    sizes = Counter(land.values())
    for group in groups:
        for location in ISLANDS.get(group, ()):
            anchor_x, anchor_y = forward(*location)
            tag = int(tree.nearest(Point(anchor_x, anchor_y)))
            if sizes[tag] >= 6:
                continue
            distances = [math.hypot(p.x-anchor_x, p.y-anchor_y) * radius for p in points]
            choices = []
            for ring in rings:
                if -1 in ring or min(distances[i] for i in ring) > 1.65:
                    continue
                island = set(ring)
                if island & (water | fixed):
                    continue
                shore = {j for i in ring for vertex, _ in addresses[i] for j in rings[vertex]} - island - {-1}
                if shore & fixed:
                    continue
                foreign = {i for i in island | shore if i in land and land[i] != tag}
                if foreign and location != TIERRA_DEL_FUEGO:
                    continue
                choices.append((len(foreign), sum(distances[i] for i in ring), ring, shore))
            if choices:
                _, _, ring, shore = min(choices, key=lambda choice: choice[:3])
                for i in shore:
                    land.pop(i, None)
                water.update(shore)
                land.update((i, tag) for i in ring)
                fixed.update(ring)
    return fixed


def mainland_path(land, tag, adjacent, points, endpoints):
    fields = [i for i in sorted(land) if land[i] == tag]
    start, end = [min(fields, key=lambda i: endpoint.distance(points[i])) for endpoint in endpoints]
    path = {start: None}
    todo = deque([start])
    while todo and end not in path:
        i = todo.popleft()
        for j in adjacent[i]:
            if land.get(j) == tag and j not in path:
                path[j] = i
                todo.append(j)
    if end not in path:
        raise ValueError(f'Festlandkorridor konnte nicht erhalten werden: {endpoints}')
    fixed = set()
    while end is not None:
        fixed.add(end)
        end = path[end]
    return fixed


def repair_isolated_land(land, parts, grid, points, adjacent, protected, water, radius):
    """Ergänzt oder entfernt einzelne Landdreiecke anhand der Quellküste."""
    for i in sorted(land, key=lambda i: (i not in protected, land[i], i)):
        if any(j in land for j in adjacent[i]):
            continue
        tag = land[i]
        _, part = parts[tag]
        anchor = protected.get(i)

        def coast_fit(j):
            if j in water or any(k in land and land[k] != tag for k in (*adjacent[j], j)):
                return None
            triangle = Polygon([(x/radius, y/radius) for x, y in grid[j][1]])
            share = part.intersection(triangle).area / triangle.area
            distance = part.distance(points[j]) * radius
            if share >= .25 or (anchor is not None and distance <= 1.35):
                return share, -distance, -j
            return None

        candidates = {j: fit for j in adjacent[i] if (fit := coast_fit(j)) is not None}
        if candidates:
            land[max(candidates, key=candidates.__getitem__)] = tag
            continue
        del land[i]
        if anchor is not None:
            # Bei einer Meerenge kann das Ankerfeld selbst zu nah am Festland liegen.
            # Verschiebe die Insel dann als Paar, damit die Wasserkante frei bleibt.
            pairs = {}
            for j in {k for neighbour in adjacent[i] for k in adjacent[neighbour]} - {i}:
                for k in adjacent[j]:
                    displacement = max(anchor.distance(points[j]), anchor.distance(points[k])) * radius
                    if displacement > 1.65:
                        continue
                    first, second = coast_fit(j), coast_fit(k)
                    if first and second:
                        pairs[j, k] = (first[0] + second[0], -displacement, -j, -k)
            if pairs:
                j, k = max(pairs, key=pairs.__getitem__)
                land[j] = land[k] = tag


def join_mainland(land, tag, part, points, adjacent, water, radius):
    remaining = {i for i in land if land[i] == tag}
    components = []
    while remaining:
        start = min(remaining)
        remaining.remove(start)
        component = {start}
        queue = deque([start])
        while queue:
            for j in adjacent[queue.popleft()]:
                if j in remaining:
                    remaining.remove(j)
                    component.add(j)
                    queue.append(j)
        components.append(component)
    if not components:
        return
    components.sort(key=lambda c: (-len(c), min(c)))
    joined = components[0]
    forbidden = water | {j for i in land if land[i] != tag for j in (*adjacent[i], i)}
    distances = [part.distance(point) * radius for point in points]
    for component in components[1:]:
        if joined & component:
            joined.update(component)
            continue
        queue = [(0, i) for i in sorted(component)]
        costs = dict((i, 0) for i in component)
        previous = {}
        while queue:
            cost, i = heapq.heappop(queue)
            if cost != costs[i]:
                continue
            if i in joined:
                while i in previous:
                    i = previous[i]
                    land[i] = tag
                    joined.add(i)
                joined.update(component)
                break
            for j in adjacent[i]:
                if j in forbidden or distances[j] > 1.35:
                    continue
                new = cost + (1 if land.get(j) == tag else 8 + 30 * distances[j] ** 2)
                if new < costs.get(j, math.inf):
                    costs[j], previous[j] = new, i
                    heapq.heappush(queue, (new, j))


def terrain_zones(data):
    zones = defaultdict(list)
    europe = json.loads((SOURCE / 'europa.json').read_text(encoding='utf-8'))
    for zone in europe['terrain']:
        zones[zone['type']].append(shape(zone['geometry']))
    for kind, entries in data.items():
        for _, width, coordinates in entries:
            zones[kind].append(LineString(coordinates).buffer(width) if width else box(*coordinates))
    result = [(kind, unary_union(zones[kind])) for kind in ('GEBIRGE', 'WUESTE', 'SUMPF', 'WALD')]
    for _, geometry in result:
        prepare(geometry)
    return result


def terrain_at(geo, zones):
    lon, lat = geo
    for kind, geometry in zones:
        if contains_xy(geometry, lon, lat) or contains_xy(geometry, unwrap(lon, 100), lat):
            return kind
    return 'EBENE'


def haversine(a, b):
    lon1, lat1, lon2, lat2 = map(math.radians, (*a, *b))
    angle = math.sin((lat2-lat1)/2)**2 + math.cos(lat1)*math.cos(lat2)*math.sin((lon2-lon1)/2)**2
    return 12742 * math.asin(math.sqrt(min(1, angle)))


def deposits(land, points, earth, tree, groups, forward, radius, provinces):
    candidates = defaultdict(list)
    for i, tag in land.items():
        candidates[tag].append(i)
    reserved, regions = {}, []
    for group, listings in provinces.items():
        if group not in groups:
            continue
        for art, _, lon, lat, km in listings:
            location = (lon, lat)
            center = Point(forward(*location))
            tag = int(tree.nearest(center))
            distances = sorted((haversine(location, earth[i]), i) for i in candidates[tag])
            for distance, i in distances:
                if i not in reserved and (distance <= km or points[i].distance(center) * radius <= 1.2):
                    reserved[i] = art
                    regions.append((art, km, distances))
                    break

    # Jede Region behält ein Ankerfeld. Weitere Felder innerhalb überlappender
    # Becken gehören der relativ zu ihrer Ausdehnung nächstgelegenen Region.
    shares = {}
    for art, km, distances in regions:
        for distance, i in distances:
            if distance > km:
                break
            rank = distance / km
            if i not in reserved and (i not in shares or rank < shares[i][0]):
                shares[i] = (rank, art)
    return reserved | {i: value[1] for i, value in shares.items()}


def generate(family, coast, zones, provinces, previews):
    title, groups, radii, planar = FAMILIES[family]
    polar = planar is None
    forward, inverse = polar_projection() if polar else regional_projection(*planar)
    parts = projected_parts(coast, groups, forward, polar)
    lake_anchors = [(-87.5, 47.6)] if family == 'amerika' else [(51, 42), (32.8, -1.4)]
    if polar:
        lake_anchors += [(-87.5, 47.6)]
    for index, radius in enumerate(radii):
        grid = list(fields(radius))
        land, points, tree = rasterize(parts, grid, radius, groups, forward, lake_anchors, polar)
        geo = {i: inverse(points[i].x, points[i].y) for i in land}
        terrain = {i: terrain_at(geo[i], zones) for i in land}
        minerals = deposits(land, points, geo, tree, groups, forward, radius, provinces)
        assert set(minerals.values()) == {'ROHOEL', 'EISENERZ', 'KOHLE', 'LEHM'}
        stem = f'{family}-{index+1}-{NAMES[index]}'
        with (OUT / f'{stem}.json').open('w', encoding='utf-8') as file:
            file.write(f'{{\n  "formatVersion": 5,\n  "id": "vorlage-{stem}",\n')
            file.write(f'  "name": "{title} – {TITLES[index]}",\n')
            file.write(f'  "hexagon": {{"zentrum": {{"x": 0, "y": 0}}, "radius": {radius}}},\n')
            file.write('  "landfelder": [\n')
            file.write(',\n'.join('    ' + json.dumps({'position': grid[i][0], 'gelaende': terrain[i]})
                                  for i in sorted(land)))
            file.write('\n  ],\n  "spezialfelder": [],\n  "vorkommen": [\n')
            file.write(',\n'.join('    ' + json.dumps({'position': grid[i][0], 'art': minerals[i]})
                                  for i in sorted(minerals)))
            file.write('\n  ]\n}\n')
        if previews:
            preview(previews, stem, radius, grid, terrain, minerals, polar)
        print(stem, len(land), len(minerals), flush=True)


def preview(directory, stem, radius, grid, terrain, minerals, polar):
    image = Image.new('RGB', (840, 760), '#ebf1f5')
    draw = ImageDraw.Draw(image)

    def screen(x, y):
        return (420 + x/radius*405, 380 + y/radius*405)

    for i, (_, corners, (x, y)) in enumerate(grid):
        draw.polygon([screen(*p) for p in corners], fill=COLORS.get(terrain.get(i), '#a5cede'))
        if i in minerals:
            sx, sy = screen(x, y)
            color = {'ROHOEL': '#612570', 'KOHLE': '#222529', 'EISENERZ': '#96290b', 'LEHM': '#ee911a'}
            draw.ellipse((sx-2, sy-2, sx+2, sy+2), fill=color[minerals[i]])
    if polar:
        draw.ellipse((416, 376, 424, 384), outline='#1b4863', width=2)
    image.save(directory / f'{stem}.png')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--natural-earth', type=Path, help='ne_10m_admin_0_countries.geojson')
    parser.add_argument('--vorschau', type=Path, help='Zielverzeichnis für PNG-Prüfbilder')
    args = parser.parse_args()
    if args.natural_earth:
        prepare_coasts(args.natural_earth)
    if args.vorschau:
        args.vorschau.mkdir(parents=True, exist_ok=True)
    coast = json.loads(COAST_FILE.read_text(encoding='utf-8'))
    data = json.loads((SOURCE / 'erdkarten-regionen.json').read_text(encoding='utf-8'))
    zones = terrain_zones(data['terrain'])
    for family in FAMILIES:
        generate(family, coast, zones, data['vorkommen'], args.vorschau)


if __name__ == '__main__':
    main()
