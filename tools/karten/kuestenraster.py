"""Glättet Küsten im Dreiecksraster durch lokale Änderungen an der Landmaske."""

import math
from collections import deque
from itertools import combinations


def valid_corner(mask):
    """Land und Wasser bilden an einer Küstenecke je einen Sektor von 2–4 Feldern."""
    count = mask.bit_count()
    if count in (0, 6):
        return True
    previous = ((mask << 1) & 63) | (mask >> 5)
    return 2 <= count <= 4 and (mask ^ previous).bit_count() == 2


VALID_CORNERS = tuple(mask for mask in range(64) if valid_corner(mask))
CORNER_COST = tuple(min((mask ^ target).bit_count() for target in VALID_CORNERS) for mask in range(64))


def corner_rings(grid):
    """Indizes der sechs Dreiecke um jede Gitterecke in geometrischer Reihenfolge."""
    fields = {(p['zeile'], p['spalte'], p['haelfte']): i for i, (p, _, _) in enumerate(grid)}
    field_corners = [
        ((row, col+1), (row+1, col), (row+1, col+1) if half == 'OBEN' else (row, col))
        for row, col, half in fields
    ]
    vertices = {corner for triangle in field_corners for corner in triangle}
    corners = {corner: i for i, corner in enumerate(sorted(vertices))}
    around = [
        tuple(fields.get(key, -1) for key in (
            (r, c, 'UNTEN'), (r, c-1, 'OBEN'), (r, c-1, 'UNTEN'),
            (r-1, c-1, 'OBEN'), (r-1, c, 'UNTEN'), (r-1, c, 'OBEN'),
        ))
        for r, c in corners
    ]
    addresses = [
        tuple((corners[corner], 1 << around[corners[corner]].index(i)) for corner in vertices)
        for i, vertices in enumerate(field_corners)
    ]
    return around, addresses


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


def island_sites(topology, distances, limit, fixed, water):
    """Freie Hexagone nahe dem Inselanker samt umlaufendem Wasserrand."""
    rings, addresses = topology
    for ring in rings:
        if -1 in ring or min(distances[i] for i in ring) > limit:
            continue
        island = set(ring)
        if island & (water | fixed):
            continue
        shore = {j for i in ring for vertex, _ in addresses[i] for j in rings[vertex]} - island - {-1}
        if not shore & fixed:
            yield ring, shore


def offshore_oil(grid, land, forward, radius, locations):
    # Nur zusammenhängendes Meer, keine Binnenseen. Eine Wasserkante
    # am Vorkommen wird für die Zufahrt zur Bohrinsel benötigt.
    adjacent = neighbours(grid)
    sea = {i for i, edges in enumerate(adjacent) if len(edges) < 3 and i not in land}
    todo = deque(sea)
    while todo:
        for j in adjacent[todo.popleft()]:
            if j not in sea and j not in land:
                sea.add(j)
                todo.append(j)
    coast = {i for i in sea if any(j in land for j in adjacent[i])}
    candidates = coast | {j for i in coast for j in adjacent[i] if j in sea}
    result = {}
    for location in locations:
        x, y = forward(*location)
        distance, i = min((math.dist((x * radius, y * radius), grid[j][2]), j) for j in candidates)
        if distance <= 2.5:
            result[i] = 'WASSEROEL'
    return result


class CoastRaster:
    def __init__(self, topology, adjacent, tags, fixed, tag_at, change_cost):
        self.adjacent = adjacent
        self.original = tags
        self.land = set(tags)
        self.fixed = fixed
        self.tag_at = tag_at
        self.change_cost = change_cost
        self.rings, self.addresses = topology
        self.masks = [
            sum(1 << slot for slot, i in enumerate(ring) if i in self.land)
            for ring in self.rings
        ]

    def corner_changes(self, fields):
        changed = {}
        for i in fields:
            for vertex, bit in self.addresses[i]:
                changed[vertex] = changed.get(vertex, self.masks[vertex]) ^ bit
        return changed

    def preserves_channels(self, fields):
        toggled = set(fields)
        for i in toggled - self.land:
            tag = self.tag_at(i)
            for j in self.adjacent[i]:
                if (j in self.land) != (j in toggled) and self.tag_at(j) != tag:
                    return False
        return True

    def edit_cost(self, fields):
        return sum(
            self.change_cost(i) * (1 if (i in self.land) == (i in self.original) else -1)
            for i in fields
        )

    def apply(self, fields, changed):
        self.land.symmetric_difference_update(fields)
        for vertex, mask in changed.items():
            self.masks[vertex] = mask

    def smooth(self):
        for size in (1, 2, 3):
            while self.sweep(size):
                pass

        while True:
            # Die letzten Ecken brauchen manchmal mehrere benachbarte Änderungen zusammen.
            for vertex, mask in enumerate(self.masks):
                if not CORNER_COST[mask]:
                    continue
                band = set(self.rings[vertex]) - {-1}
                for depth in range(1, 9):
                    band.update(j for i in tuple(band) for j in self.adjacent[i])
                    if depth < 2:
                        continue
                    fix = self.local_solution(vertex, band - self.fixed, 2 * depth + 2)
                    if fix:
                        self.apply(fix, self.corner_changes(fix))
                        break

            remaining = [vertex for vertex, mask in enumerate(self.masks) if CORNER_COST[mask]]
            if not remaining:
                break
            if not self.remove_tiny_island(remaining):
                raise ValueError(f'{len(remaining)} Küstenecken konnten nicht geglättet werden')
        return {i: self.tag_at(i) for i in sorted(self.land)}

    def remove_tiny_island(self, corners):
        # Die kleinste Insel ohne spitze Ecke ist ein Hexagon aus sechs Dreiecken.
        for start in sorted({i for vertex in corners for i in self.rings[vertex]} & self.land):
            component = {start}
            todo = [start]
            while todo and len(component) < 6:
                near = (set(self.adjacent[todo.pop()]) & self.land) - component
                todo.extend(near)
                component.update(near)
            if len(component) < 6 and not component & self.fixed:
                self.apply(component, self.corner_changes(component))
                return True
        return False

    def sweep(self, max_size):
        changed = False
        for vertex, mask in enumerate(self.masks):
            if not CORNER_COST[mask]:
                continue
            candidates = [i for i in self.rings[vertex] if i != -1 and i not in self.fixed]
            best = None
            for size in range(1, max_size+1):
                for fields in combinations(candidates, size):
                    edits = self.corner_changes(fields)
                    if CORNER_COST[edits[vertex]]:
                        continue
                    gain = sum(CORNER_COST[self.masks[v]] - CORNER_COST[new] for v, new in edits.items())
                    if gain <= 0 or not self.preserves_channels(fields):
                        continue
                    score = (gain, -self.edit_cost(fields))
                    if best is None or score > best[0]:
                        best = (score, fields, edits)
            if best:
                self.apply(*best[1:])
                changed = True
        return changed

    def local_solution(self, goal, allowed_fields, max_edits):
        """Sucht einige Änderungen, ohne neue mehrdeutige Ecken zu hinterlassen."""
        available = {
            vertex: VALID_CORNERS + (self.masks[vertex],) if vertex != goal and CORNER_COST[self.masks[vertex]]
            else VALID_CORNERS
            for i in sorted(allowed_fields) for vertex, _ in self.addresses[i]
        }
        seen = set()
        flipped = set()

        def options(vertex):
            ring = self.rings[vertex]
            mutable = sum(1 << j for j, i in enumerate(ring) if i in allowed_fields and i not in flipped)
            current = self.masks[vertex]
            return [
                tuple(ring[j] for j in range(6) if delta & (1 << j))
                for target in available[vertex]
                if not (delta := target ^ current) & ~mutable and delta.bit_count() <= max_edits - len(flipped)
            ]

        def search(violations):
            if not violations:
                return flipped.copy()
            state = frozenset(flipped)
            if state in seen or len(seen) >= 12000:
                return None
            seen.add(state)
            _, candidates = min(((vertex, options(vertex)) for vertex in sorted(violations)),
                                key=lambda item: len(item[1]))
            moves = []
            for fields in candidates:
                if not self.preserves_channels(fields):
                    continue
                edits = self.corner_changes(fields)
                pending = (violations - edits.keys()) | {
                    vertex for vertex, mask in edits.items() if mask not in available[vertex]
                }
                moves.append((len(fields) + len(pending), self.edit_cost(fields), fields, edits, pending))
            for _, _, fields, edits, pending in sorted(moves, key=lambda move: move[:3]):
                previous = {vertex: self.masks[vertex] for vertex in edits}
                self.apply(fields, edits)
                flipped.update(fields)
                result = search(pending)
                flipped.difference_update(fields)
                self.apply(fields, previous)
                if result:
                    return result
            return None

        return search({goal})
