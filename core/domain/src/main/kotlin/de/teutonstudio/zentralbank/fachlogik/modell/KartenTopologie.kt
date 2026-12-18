package de.teutonstudio.zentralbank.fachlogik.modell

import java.util.ArrayDeque

/** Ganzzahlige Topologie des Dreiecksgitters; unabhängig von der 3D-Darstellung. */
fun KartenFeld.ecken(): List<KartenEcke> {
    val links = Math.addExact(zeile, Math.multiplyExact(spalte, 2))
    val oben = Math.multiplyExact(zeile, 2)
    val a = KartenEcke(links, oben)
    val b = KartenEcke(Math.addExact(links, 2), oben)
    val c = KartenEcke(Math.addExact(links, 1), Math.addExact(oben, 2))
    return when (haelfte) {
        DreieckHaelfte.UNTEN -> listOf(a, b, c)
        DreieckHaelfte.OBEN -> listOf(
            b,
            KartenEcke(Math.addExact(links, 3), Math.addExact(oben, 2)),
            c,
        )
    }
}

fun KartenFeld.kanten(): List<KartenKante> {
    val ecken = ecken()
    return listOf(
        KartenKante.zwischen(ecken[0], ecken[1]),
        KartenKante.zwischen(ecken[1], ecken[2]),
        KartenKante.zwischen(ecken[2], ecken[0]),
    )
}

fun Spielkarte.enthaeltFeld(position: KartenFeld): Boolean =
    hexagon.enthaelt(position)

fun KartenVorlage.enthaeltFeld(position: KartenFeld): Boolean =
    hexagon.enthaelt(position)

fun Spielkarte.istTeichfeld(position: KartenFeld): Boolean =
    spezialfelder.any { spezialfeld ->
        spezialfeld.typ == SpezialfeldTyp.TEICH && position in spezialfeld.positionen
    }

fun KartenHexagon.enthaelt(position: KartenFeld): Boolean =
    benoetigterRadius(position) <= radius

fun KartenHexagon.benoetigterRadius(position: KartenFeld): Int {
    val (x, y) = position.skalierterMittelpunkt()
    val relativX = x - 3L * zentrum.x
    val relativY = y - 3L * zentrum.y
    return maxOf(
        Math.floorDiv(kotlin.math.abs(relativY), 6L) + 1L,
        Math.floorDiv(kotlin.math.abs(2L * relativX + relativY), 12L) + 1L,
        Math.floorDiv(kotlin.math.abs(2L * relativX - relativY), 12L) + 1L,
    ).also { radius ->
        require(radius <= Int.MAX_VALUE) { "Das Dreieck liegt außerhalb des Radius-Zahlenraums." }
    }.toInt()
}

/** Liefert die genau 6 * radius² Dreiecksfelder des Hexagons in stabiler Reihenfolge. */
fun KartenHexagon.felder(): List<KartenFeld> {
    val mittelZeile = Math.floorDiv(zentrum.y, 2)
    val ungefaehreMittelSpalte = Math.floorDiv(zentrum.x - mittelZeile, 2)
    val zeilen = (mittelZeile - radius)..(mittelZeile + radius)
    val spalten = (ungefaehreMittelSpalte - radius * 2)..
        (ungefaehreMittelSpalte + radius * 2)
    return buildList {
        zeilen.forEach { zeile ->
            spalten.forEach { spalte ->
                DreieckHaelfte.entries.forEach { haelfte ->
                    val feld = KartenFeld(zeile, spalte, haelfte)
                    if (enthaelt(feld)) add(feld)
                }
            }
        }
    }.sortedMitKartenPosition().also { felder ->
        check(felder.size.toLong() == anzahlFelder) {
            "Hexagonradius $radius ergab ${felder.size} statt $anzahlFelder Dreiecke."
        }
    }
}

/** Liefert die geometrisch möglichen Nachbarfelder; Positionen außerhalb sind Wasser. */
fun angrenzendeFelder(ecke: KartenEcke): List<KartenFeld> {
    // Für extreme Koordinaten das bisherige geprüfte Überlaufverhalten behalten.
    val sicher = Int.MAX_VALUE / 4
    if (ecke.x !in -sicher..sicher || ecke.y !in -sicher..sicher) return angrenzendeFelderDurchSuche(ecke)
    if (ecke.y % 2 != 0) return emptyList()
    val zeile = ecke.y / 2
    val differenz = ecke.x - zeile
    if (differenz % 2 != 0) return emptyList()
    val spalte = differenz / 2
    // Die sechs anliegenden Dreiecke, bereits in der bisherigen stabilen Reihenfolge.
    return listOf(
        KartenFeld(zeile - 1, spalte - 1, DreieckHaelfte.OBEN),
        KartenFeld(zeile - 1, spalte, DreieckHaelfte.OBEN),
        KartenFeld(zeile - 1, spalte, DreieckHaelfte.UNTEN),
        KartenFeld(zeile, spalte - 1, DreieckHaelfte.OBEN),
        KartenFeld(zeile, spalte - 1, DreieckHaelfte.UNTEN),
        KartenFeld(zeile, spalte, DreieckHaelfte.UNTEN),
    )
}

private fun angrenzendeFelderDurchSuche(ecke: KartenEcke): List<KartenFeld> {
    val ungefaehreZeile = Math.floorDiv(ecke.y, 2)
    return buildList {
        for (zeile in (ungefaehreZeile - 1)..(ungefaehreZeile + 1)) {
            val ungefaehreSpalte = Math.floorDiv(ecke.x - zeile, 2)
            for (spalte in (ungefaehreSpalte - 2)..(ungefaehreSpalte + 2)) {
                DreieckHaelfte.entries.forEach { haelfte ->
                    val feld = KartenFeld(zeile, spalte, haelfte)
                    if (ecke in feld.ecken()) add(feld)
                }
            }
        }
    }.distinct().sortedMitKartenPosition()
}

fun angrenzendeFelder(kante: KartenKante): List<KartenFeld> =
    angrenzendeFelder(kante.anfang)
        .asSequence()
        .filter { feld -> kante.ende in feld.ecken() }
        .distinct()
        .toList()
        .sortedMitKartenPosition()

internal fun Spielkarte.istSchienenbruecke(kante: KartenKante): Boolean =
    belegung.kantenNachPosition[kante]?.zustand == BauwerkZustand.INTAKT &&
        angrenzendeFelder(kante).none { it in landNachPosition }

/** Jede belegte Schienenkante wird beim Kartenaufbau geprüft. Über Wasser trägt nur eine intakte Brücke. */
fun Spielkarte.istBefahrbar(
    typ: KriegsEinheitTyp,
    kante: KartenKante,
): Boolean {
    if (typ == KriegsEinheitTyp.PANZER && belegung.kantenNachPosition[kante]?.zustand == BauwerkZustand.INTAKT) return true
    val nachbarnAufKarte = angrenzendeFelder(kante).filter(::enthaeltFeld)
    return when (typ) {
        KriegsEinheitTyp.PANZER -> nachbarnAufKarte.any { feld -> feld in landNachPosition }
        KriegsEinheitTyp.KRIEGSSCHIFF ->
            nachbarnAufKarte.any { feld -> feld !in landNachPosition }
    }
}

/** Zwei Kanten sind in genau einem Bewegungsschritt erreichbar, wenn sie eine Ecke teilen. */
fun sindBenachbarteKanten(a: KartenKante, b: KartenKante): Boolean =
    a != b && setOf(a.anfang, a.ende).intersect(setOf(b.anfang, b.ende)).size == 1

/** Alle benachbarten Kanten innerhalb der Karte, einschließlich offener See. */
internal fun Spielkarte.benachbarteKartenkanten(start: KartenKante): List<KartenKante> =
    sequenceOf(start.anfang, start.ende)
        .flatMap { ecke ->
            angrenzendeFelder(ecke).asSequence()
                .filter(::enthaeltFeld)
                .flatMap { it.kanten().asSequence() }
                .filter { it != start && (it.anfang == ecke || it.ende == ecke) }
        }
        .distinct().sortedWith(kartenKantenVergleich).toList()

/** Eine Brücke überspannt genau eine Wasser-Wasser-Kante. An beiden Ufern
 * müssen zwei Landdreiecke eine von der Uferstelle ausgehende Kante teilen. */
fun KartenKante.istBrueckenkante(
    aufKarte: (KartenFeld) -> Boolean,
    istLand: (KartenFeld) -> Boolean,
): Boolean {
    val nachbarn = angrenzendeFelder(this)
    if (nachbarn.size != 2 || nachbarn.any { !aufKarte(it) || istLand(it) }) return false
    fun hatLandkante(ecke: KartenEcke): Boolean {
        val ziele = mutableSetOf<KartenEcke>()
        for (feld in angrenzendeFelder(ecke)) {
            if (!istLand(feld)) continue
            for (ziel in feld.ecken()) if (ziel != ecke && !ziele.add(ziel)) return true
        }
        return false
    }
    return hatLandkante(anfang) && hatLandkante(ende)
}

internal class SchienenGeometrie(val kanten: Set<KartenKante>, val kueste: Set<KartenKante>)

/** Küstenkanten brauchen zwei Kartenfelder. Ein Kartenrand zählt nicht als Wasser. */
internal fun schienenKanten(hexagon: KartenHexagon, land: Set<KartenFeld>): SchienenGeometrie {
    val anzahl = mutableMapOf<KartenKante, Int>()
    for (feld in land) for (kante in feld.kanten()) {
        anzahl[kante] = anzahl.getOrDefault(kante, 0) + 1
    }
    val kueste = linkedSetOf<KartenEcke>()
    val ufer = hashSetOf<KartenKante>()
    val kanten = buildSet {
        for ((kante, zahl) in anzahl) {
            if (zahl == 2) add(kante) else {
                if (angrenzendeFelder(kante).all(hexagon::enthaelt)) {
                    ufer.add(kante)
                    add(kante)
                }
                kueste.add(kante.anfang)
                kueste.add(kante.ende)
            }
        }
        for (ecke in kueste) for (ziel in benachbarteEcken(ecke)) {
            if (ecke >= ziel || ziel !in kueste) continue
            val kante = KartenKante(ecke, ziel)
            if (kante !in anzahl && kante.istBrueckenkante(hexagon::enthaelt, land::contains)) add(kante)
        }
    }
    return SchienenGeometrie(kanten, ufer)
}

/** Kanten, die auf beiden Seiten an ein Wasserfeld innerhalb der Karte grenzen. */
fun Spielkarte.wasserKanten(): Set<KartenKante> = hexagon.felder()
    .asSequence()
    .flatMap { feld -> feld.kanten().asSequence() }
    .distinct()
    .filter { kante ->
        val nachbarn = angrenzendeFelder(kante).filter(::enthaeltFeld)
        nachbarn.size == 2 && nachbarn.all { feld -> feld !in landNachPosition }
    }
    .toSet()

/** Unveränderliche Geometrie mit einmal berechnetem Listenhash. */
internal class WasserwegGeometrie(private val hexagon: KartenHexagon, private val land: List<GelaendeFeld>) {
    private val hash = 31 * hexagon.hashCode() + land.hashCode()
    override fun hashCode(): Int = hash
    override fun equals(other: Any?): Boolean = this === other ||
        other is WasserwegGeometrie && hash == other.hash && hexagon == other.hexagon && land == other.land
}

// Die zuletzt verwendeten, inhaltlich gleichen Geometrien teilen eine Identität.
// Das vermeidet wiederholte Listenvergleiche auch bei neu geladenen Kartenkopien.
private val wasserwegGeometrien = object : LinkedHashMap<WasserwegGeometrie, WasserwegGeometrie>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WasserwegGeometrie, WasserwegGeometrie>?): Boolean = size > 8
}

internal fun wasserwegGeometrieFuer(hexagon: KartenHexagon, land: List<GelaendeFeld>): WasserwegGeometrie {
    val kandidat = WasserwegGeometrie(hexagon, land)
    return synchronized(wasserwegGeometrien) {
        wasserwegGeometrien[kandidat] ?: kandidat.also { wasserwegGeometrien[it] = it }
    }
}

private data class WasserwegSchluessel(
    val geometrie: WasserwegGeometrie,
    val historisch: Boolean,
    val start: KartenEcke,
    val ziel: KartenEcke,
)

// Geometrie und Endpunkte genügen; Besitzer, Einheiten und Blockaden gehören nicht
// zu dieser rein geometrischen Funktion. Enthält auch nachgewiesene fehlende Wege.
private val wasserwegCache = object : LinkedHashMap<WasserwegSchluessel, List<KartenKante>?>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WasserwegSchluessel, List<KartenKante>?>?): Boolean = size > 128
}

// Getrennt vom Wegcache begrenzt: dessen bis zu 128 Geometrieschlüssel sollen
// nicht ebenso viele vollständige Wassernetze im Speicher halten.
private val wassernetzCache = object : LinkedHashMap<WasserwegGeometrie, Map<KartenEcke, List<KartenKante>>>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WasserwegGeometrie, Map<KartenEcke, List<KartenKante>>>?): Boolean = size > 8
}

private fun Spielkarte.wassernetz(): Map<KartenEcke, List<KartenKante>> {
    val geometrie = wasserwegGeometrie
    synchronized(wassernetzCache) { wassernetzCache[geometrie]?.let { return it } }
    // Aufbau außerhalb des Monitors, damit andere Karten währenddessen ihre
    // vorhandenen Netze weiter nutzen können. Danach nur unveränderlich lesen.
    val netz = wasserKanten()
        .flatMap { kante -> listOf(kante.anfang to kante, kante.ende to kante) }
        .groupBy(keySelector = { (ecke, _) -> ecke }, valueTransform = { (_, kante) -> kante })
        .mapValues { (_, kanten) -> kanten.sortedWith(kartenKantenVergleich) }
    return synchronized(wassernetzCache) {
        wassernetzCache[geometrie] ?: netz.also { wassernetzCache[geometrie] = it }
    }
}

/** Kürzester stabiler Kantenweg zwischen zwei Häfen ausschließlich über Wasser-Wasser-Kanten. */
fun Spielkarte.kuerzesterWasserweg(
    start: KartenEcke,
    ziel: KartenEcke,
): List<KartenKante>? = wasserweg(start, ziel, historischeWasserwege)

internal fun Spielkarte.wasserweg(start: KartenEcke, ziel: KartenEcke, historisch: Boolean): List<KartenKante>? {
    if (start == ziel) return emptyList()
    val schluessel = WasserwegSchluessel(wasserwegGeometrie, historisch, start, ziel)
    synchronized(wasserwegCache) {
        if (wasserwegCache.containsKey(schluessel)) return wasserwegCache[schluessel]
    }
    val weg = berechneWasserweg(start, ziel, historisch)
    synchronized(wasserwegCache) { wasserwegCache[schluessel] = weg }
    return weg
}

private fun Spielkarte.berechneWasserweg(start: KartenEcke, ziel: KartenEcke, historisch: Boolean): List<KartenKante>? {
    val kantenNachEcke = wassernetz()
    val besucht = mutableSetOf(start)
    val offen = ArrayDeque<KartenEcke>()
    val vorgaenger = mutableMapOf<KartenEcke, Pair<KartenEcke, KartenKante>>()
    offen.add(start)
    while (offen.isNotEmpty()) {
        val aktuell = offen.removeFirst()
        val ausgaenge = kantenNachEcke[aktuell].orEmpty()
        // Zwei getrennte Wasserabschnitte mit je zwei Dreiecken an derselben Spitze
        // erzeugen genau zwei gegenüberliegende Seekanten. Dort darf kein Frachter
        // von einem Gewässer in das andere springen.
        if (!historisch && aktuell != start && ausgaenge.size == 2) {
            val (a, b) = ausgaenge
            if (a.ende == aktuell && b.anfang == aktuell &&
                aktuell.x - a.anfang.x == b.ende.x - aktuell.x &&
                aktuell.y - a.anfang.y == b.ende.y - aktuell.y) continue
        }
        ausgaenge.forEach { kante ->
            val nachbar = if (kante.anfang == aktuell) kante.ende else kante.anfang
            if (besucht.add(nachbar)) {
                vorgaenger[nachbar] = aktuell to kante
                if (nachbar == ziel) {
                    return buildList {
                        var rueckweg = ziel
                        while (rueckweg != start) {
                            val (vorher, schritt) = requireNotNull(vorgaenger[rueckweg])
                            add(schritt)
                            rueckweg = vorher
                        }
                    }.asReversed()
                }
                offen.add(nachbar)
            }
        }
    }
    return null
}

private val kartenKantenVergleich = compareBy<KartenKante>(
    { kante -> kante.anfang.y },
    { kante -> kante.anfang.x },
    { kante -> kante.ende.y },
    { kante -> kante.ende.x },
)

/** Die sechs vom Mittelpunkt zu den äußeren Ecken eines Spezialfelds laufenden Kanten. */
fun Spezialfeld.gesperrteKanten(): Set<KartenKante> = positionen
    .asSequence()
    .flatMap { feld -> feld.kanten().asSequence() }
    .filter { kante -> kante.anfang == mittelpunkt || kante.ende == mittelpunkt }
    .toSet()

fun Spielkarte.istSpezialfeldMittelpunkt(ecke: KartenEcke): Boolean =
    spezialfelder.any { spezialfeld -> spezialfeld.mittelpunkt == ecke }

fun Spielkarte.istSpezialfeldInnenkante(kante: KartenKante): Boolean =
    spezialfelder.any { spezialfeld -> kante in spezialfeld.gesperrteKanten() }

// Zwei verschiedene Ecken eines anliegenden Dreiecks bilden immer eine Kante.
fun benachbarteEcken(ecke: KartenEcke): Set<KartenEcke> =
    angrenzendeFelder(ecke)
        .flatMap(KartenFeld::ecken)
        .filterNot { kandidat -> kandidat == ecke }
        .toSet()

fun kantenAbstand(
    start: KartenEcke,
    ziel: KartenEcke,
    maximal: Int = Int.MAX_VALUE,
): Int? {
    if (start == ziel) return 0
    require(maximal >= 0) { "Der maximale Abstand darf nicht negativ sein." }
    val besucht = mutableSetOf(start)
    val offen = ArrayDeque<Pair<KartenEcke, Int>>()
    offen.add(start to 0)
    while (offen.isNotEmpty()) {
        val (aktuell, abstand) = offen.removeFirst()
        if (abstand >= maximal) continue
        benachbarteEcken(aktuell).forEach { nachbar ->
            if (nachbar == ziel) return abstand + 1
            if (besucht.add(nachbar)) offen.add(nachbar to abstand + 1)
        }
    }
    return null
}

private fun List<KartenFeld>.sortedMitKartenPosition(): List<KartenFeld> =
    sortedWith(
        compareBy<KartenFeld>(KartenFeld::zeile)
            .thenBy(KartenFeld::spalte)
            .thenBy { feld -> feld.haelfte.ordinal },
    )

private fun KartenFeld.skalierterMittelpunkt(): Pair<Long, Long> = when (haelfte) {
    DreieckHaelfte.UNTEN -> 3L * zeile + 6L * spalte + 3L to 6L * zeile + 2L
    DreieckHaelfte.OBEN -> 3L * zeile + 6L * spalte + 6L to 6L * zeile + 4L
}
