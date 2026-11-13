package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class HandelslinienKontrolleTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")

    // Direktsuche ohne gemeinsamen Index oder Ergebniswiederverwendung.
    private fun referenz(karte: Spielkarte, start: KartenKante, erste: KartenEcke): SpielerId? {
        var ecke = erste
        var vorher = start
        val besucht = mutableSetOf(start)
        while (true) {
            karte.belegung.ecken.firstOrNull { it.position == ecke && it.zustand != BauwerkZustand.ZERSTOERT }
                ?.besitzer?.let { return it }
            val weiter = karte.belegung.kanten.filter {
                it.position != vorher && (it.position.anfang == ecke || it.position.ende == ecke)
            }
            if (weiter.size != 1) return null
            val naechste = weiter.single().position
            if (!besucht.add(naechste)) return null
            ecke = if (naechste.anfang == ecke) naechste.ende else naechste.anfang
            vorher = naechste
        }
    }

    private fun pruefe(karte: Spielkarte) {
        val alle = KartenAuswertung.handelslinienKontrolle(karte)
        assertEquals(karte.belegung.kanten.map { it.position }, alle.keys.toList())
        karte.belegung.kanten.forEach { linie ->
            val a = referenz(karte, linie.position, linie.position.anfang)
            val b = referenz(karte, linie.position, linie.position.ende)
            val erwartet = setOfNotNull(a, b)
            val herr = a?.takeIf { it == b }
            assertEquals(erwartet, alle.getValue(linie.position).verbundeneSpieler)
            assertEquals(herr, alle.getValue(linie.position).gewalthaber)
            assertEquals(erwartet, KartenAuswertung.verbundeneSpieler(karte, linie.position))
            assertEquals(erwartet, KartenAuswertung.abrissberechtigteSpieler(karte, linie.position))
            assertEquals(herr, KartenAuswertung.gewalthaber(karte, linie.position))
        }
    }

    private fun karte(kanten: List<KartenKante>, ecken: List<EckBelegung> = emptyList()): Spielkarte {
        val land = kanten.flatMap(::angrenzendeFelder).distinct().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        return Spielkarte(id = "kontrolle", name = "Kontrolle", hexagon = KartenHexagon(radius = 128),
            gelaendefelder = land, belegung = KartenBelegung(ecken = ecken,
                kanten = kanten.mapIndexed { i, k -> KantenBelegung(k,
                    zustand = if (i % 3 == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) }))
    }

    @Test fun offeneRoutenRingeAbzweigeUndGeaenderteBesitzerBehaltenIhreEndpunkte() {
        val ring = KartenFeld(0, 0, DreieckHaelfte.UNTEN).kanten().toList()
        val ecken = ring.flatMap { listOf(it.anfang, it.ende) }.distinct()
        val ohneBauwerk = karte(ring)
        pruefe(ohneBauwerk)
        assertTrue(KartenAuswertung.handelslinienKontrolle(ohneBauwerk).values.all { it.verbundeneSpieler.isEmpty() })
        val mitAnna = karte(ring, listOf(EckBelegung(ecken.first(), EckGebaeudeTyp.BAHNHOF, anna)))
        pruefe(mitAnna)
        assertTrue(KartenAuswertung.handelslinienKontrolle(mitAnna).values.all { it.gewalthaber == anna })
        val mitBernd = mitAnna.copy(belegung = mitAnna.belegung.copy(ecken = listOf(
            mitAnna.belegung.ecken.single().copy(besitzer = bernd))))
        pruefe(mitBernd)
        val zerstoert = mitAnna.copy(belegung = mitAnna.belegung.copy(ecken = listOf(
            mitAnna.belegung.ecken.single().copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT))))
        pruefe(zerstoert)
        pruefe(mitAnna)
        pruefe(karte(ring.take(2), listOf(EckBelegung(ecken.first(), EckGebaeudeTyp.BAHNHOF, anna))))
        val zusaetzlich = angrenzendeFelder(ecken.first()).flatMap { it.kanten() }
            .first { it !in ring && (it.anfang == ecken.first() || it.ende == ecken.first()) }
        pruefe(karte(ring + zusaetzlich))
        val fehlt = KartenKante.zwischen(KartenEcke(1000, 1000), KartenEcke(1002, 1000))
        assertTrue(KartenAuswertung.verbundeneSpieler(mitAnna, fehlt).isEmpty())
        assertNull(KartenAuswertung.gewalthaber(mitAnna, fehlt))
        assertTrue(KartenAuswertung.handelslinienKontrolle(karte(emptyList())).isEmpty())
    }

    @Test fun langeUnverzweigteRouteBehaeltBeideEndpunkteOhneRekursion() {
        val punkte = buildList {
            repeat(40) { zeile ->
                val xs = if (zeile % 2 == 0) 0..50 else 50 downTo 0
                xs.forEach { spalte -> add(KartenEcke(-50 + zeile + spalte * 2, -40 + zeile * 2)) }
            }
        }
        val kanten = punkte.zipWithNext(KartenKante::zwischen)
        assertEquals(2039, kanten.size)
        val karte = karte(kanten, listOf(
            EckBelegung(punkte.first(), EckGebaeudeTyp.BAHNHOF, anna),
            EckBelegung(punkte.last(), EckGebaeudeTyp.BAHNHOF, bernd)))
        lateinit var ergebnis: Map<KartenKante, HandelslinienKontrolle>
        val dauer = kotlin.system.measureNanoTime { ergebnis = KartenAuswertung.handelslinienKontrolle(karte) }
        assertEquals(kanten, ergebnis.keys.toList())
        ergebnis.values.forEach {
            assertEquals(setOf(anna, bernd), it.verbundeneSpieler)
            assertNull(it.gewalthaber)
        }
        println("HANDELSLINIEN_KETTE kanten=${kanten.size} dauer_ms=${dauer / 1e6}")
    }

    @Test fun gemischteNetzeEntsprechenVollstaendigDerDirektsuche() {
        val zufall = Random(7103)
        val kanten = KartenHexagon(radius = 4).felder().flatMap { it.kanten() }.distinct()
        repeat(24) { variante ->
            val ausgewaehlt = kanten.filter { zufall.nextInt(100) < 30 + variante * 2 }
            val ecken = ausgewaehlt.flatMap { listOf(it.anfang, it.ende) }.distinct()
                .filter { zufall.nextInt(100) < 15 }.mapIndexed { i, ecke ->
                    val zustand = BauwerkZustand.entries[i % 3]
                    EckBelegung(ecke, EckGebaeudeTyp.BAHNHOF,
                        if (zustand == BauwerkZustand.ZERSTOERT) null else if (i % 2 == 0) anna else bernd, zustand)
                }
            pruefe(karte(ausgewaehlt, ecken))
        }
    }
}
