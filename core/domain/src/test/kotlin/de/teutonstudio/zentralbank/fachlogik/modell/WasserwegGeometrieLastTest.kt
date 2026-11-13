package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WasserwegGeometrieLastTest {
    @Test fun vieleWasserwegabfragenVerwendenDieselbeGrosseGeometrie() {
        val grund = Spielkarte(id = "wasser-last", name = "Wasser", hexagon = KartenHexagon(radius = 32))
        val kante = grund.wasserKanten().first()
        val wasser = angrenzendeFelder(kante).toSet()
        val land = grund.hexagon.felder().filterNot { it in wasser }.map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        assertTrue(land.size > 6000)
        var hashes = 0
        val gezaehlt = object : AbstractList<GelaendeFeld>() {
            override val size get() = land.size
            override fun get(index: Int) = land[index]
            override fun hashCode(): Int { hashes++; return super.hashCode() }
        }
        val seeweg = SeewegBelegung("s0", kante.anfang, kante.ende, SpielerId("Anna"), FrachtRichtung.A_NACH_B)
        val karte = grund.copy(gelaendefelder = gezaehlt, belegung = KartenBelegung(seewege = listOf(seeweg)))
        val erwartet = listOf(kante)
        hashes = 0
        val dauer = measureNanoTime {
            repeat(2000) { assertEquals(erwartet, karte.kuerzesterWasserweg(kante.anfang, kante.ende)) }
        }
        println("WASSERWEG_GEOMETRIE felder=${land.size} abfragen=2000 listenhashes=$hashes dauer_ms=${dauer / 1e6}")
        assertEquals(0, hashes)
    }

    @Test fun vieleUnterschiedlicheVerbindungenTeilenDasselbeWassernetz() {
        val karte = Spielkarte(id = "wasser-netz-last", name = "Wassernetz", hexagon = KartenHexagon(radius = 32))
        val kanten = karte.wasserKanten().take(256)
        assertEquals(256, kanten.size)
        val dauer = measureNanoTime {
            // Mehr Endpunktpaare als der Wegcache hält: auch im zweiten Durchlauf
            // muss jeder Weg neu gesucht werden. Jeder direkte Nachbar ist eindeutig.
            repeat(2) {
                kanten.forEach { kante ->
                    assertEquals(listOf(kante), karte.kuerzesterWasserweg(kante.anfang, kante.ende))
                }
            }
        }
        println("WASSERWEG_NETZ radius=32 verschiedene_wege=256 abfragen=512 dauer_ms=${dauer / 1e6}")
    }

    @Test fun verzweigteWegeBleibenAuchNachWegcacheVerdraengungExaktStabil() {
        val karte = Spielkarte(id = "verzweigt", name = "Verzweigt", hexagon = KartenHexagon(radius = 6),
            gelaendefelder = listOf(0, 1, 2).map {
                GelaendeFeld(KartenFeld(it, 0, DreieckHaelfte.UNTEN), GelaendeTyp.EBENE)
            })
        val ecken = karte.wasserKanten().flatMap { listOf(it.anfang, it.ende) }.distinct()
        val fragen = ecken.take(16).flatMap { start -> ecken.takeLast(10).map { start to it } }
        val erwartet = fragen.map { (start, ziel) -> referenz(karte, start, ziel) }
        assertTrue(erwartet.any { (it?.size ?: 0) > 5 })
        repeat(2) {
            fragen.forEachIndexed { index, (start, ziel) ->
                assertEquals(erwartet[index], karte.kuerzesterWasserweg(start, ziel))
            }
        }
    }

    @Test fun kopienUndJsonBehaltenWerteOhneDenGeometriecacheZuSpeichern() {
        val karte = Spielkarte(id = "kopie", name = "Kopie", hexagon = KartenHexagon(radius = 4),
            gelaendefelder = listOf(GelaendeFeld(KartenFeld(0, 0, DreieckHaelfte.UNTEN), GelaendeTyp.EBENE)))
        val kante = karte.wasserKanten().first()
        val erwartet = karte.kuerzesterWasserweg(kante.anfang, kante.ende)
        val kopie = karte.copy(name = "Anderer Name", gelaendefelder = karte.gelaendefelder.toMutableList())
        assertSame(karte.wasserwegGeometrie, kopie.wasserwegGeometrie)
        assertSame(erwartet, kopie.kuerzesterWasserweg(kante.anfang, kante.ende))
        val text = Json.encodeToString(Spielkarte.serializer(), karte)
        assertFalse(text.contains("wasserwegGeometrie"))
        val geladen = Json.decodeFromString(Spielkarte.serializer(), text)
        assertEquals(karte, geladen)
        assertSame(karte.wasserwegGeometrie, geladen.wasserwegGeometrie)
        assertEquals(erwartet, geladen.kuerzesterWasserweg(kante.anfang, kante.ende))
    }

    private fun referenz(karte: Spielkarte, start: KartenEcke, ziel: KartenEcke): List<KartenKante>? {
        if (start == ziel) return emptyList()
        val kanten = karte.wasserKanten().sortedWith(compareBy<KartenKante>({ it.anfang.y }, { it.anfang.x }, { it.ende.y }, { it.ende.x }))
        val offen = ArrayDeque<Pair<KartenEcke, List<KartenKante>>>()
        val gesehen = mutableSetOf(start)
        offen.add(start to emptyList())
        while (offen.isNotEmpty()) {
            val (ort, weg) = offen.removeFirst()
            for (kante in kanten) {
                val nachbar = when (ort) { kante.anfang -> kante.ende; kante.ende -> kante.anfang; else -> continue }
                if (!gesehen.add(nachbar)) continue
                val neu = weg + kante
                if (nachbar == ziel) return neu
                offen.add(nachbar to neu)
            }
        }
        return null
    }

    @Test fun echteHashkollisionenUndVerdraengteGeometrienVermischenKeineWege() {
        val grund = Spielkarte(id = "kollision", name = "Kollision", hexagon = KartenHexagon(radius = 8))
        fun feld(x: Int, y: Int) = GelaendeFeld(KartenFeld(x, y, DreieckHaelfte.UNTEN), GelaendeTyp.EBENE)
        val landA = listOf(feld(0, 0), feld(3, 2))
        val landB = listOf(feld(0, 1), feld(2, 2))
        assertNotEquals(landA, landB)
        assertEquals(landA.hashCode(), landB.hashCode())
        val a = grund.copy(gelaendefelder = landA)
        val b = grund.copy(gelaendefelder = landB)
        assertNotSame(a.wasserwegGeometrie, b.wasserwegGeometrie)
        val kante = grund.wasserKanten().first { k ->
            val nachbarn = angrenzendeFelder(k)
            nachbarn.any { f -> landA.any { it.position == f } } && nachbarn.none { f -> landB.any { it.position == f } }
        }
        for (karte in listOf(a, b, a, b)) {
            assertEquals(referenz(karte, kante.anfang, kante.ende), karte.kuerzesterWasserweg(kante.anfang, kante.ende))
        }
        assertEquals(listOf(kante), b.kuerzesterWasserweg(kante.anfang, kante.ende))
        val vorher = a.kuerzesterWasserweg(kante.anfang, kante.ende)
        repeat(16) { index ->
            val andere = grund.copy(gelaendefelder = grund.hexagon.felder().take(index + 1).map { GelaendeFeld(it, GelaendeTyp.WALD) })
            assertEquals(referenz(andere, kante.anfang, kante.ende), andere.kuerzesterWasserweg(kante.anfang, kante.ende))
        }
        // Umgekehrte Endpunkte wurden noch nicht abgefragt. Nach den 16 anderen
        // Geometrien muss auch ein neu aufgebautes Netz die Kollision trennen.
        for (karte in listOf(a, b)) {
            assertEquals(referenz(karte, kante.ende, kante.anfang), karte.kuerzesterWasserweg(kante.ende, kante.anfang))
        }
        assertEquals(vorher, a.kuerzesterWasserweg(kante.anfang, kante.ende))
        assertEquals(referenz(b, kante.anfang, kante.ende), b.kuerzesterWasserweg(kante.anfang, kante.ende))
        assertEquals(emptyList<KartenKante>(), a.kuerzesterWasserweg(kante.anfang, kante.anfang))
    }


    @Test fun paralleleKartenkopienBehaltenDieselbenWasserwege() {
        val grund = Spielkarte(id = "parallel", name = "Parallel", hexagon = KartenHexagon(radius = 5),
            gelaendefelder = listOf(GelaendeFeld(KartenFeld(0, 0, DreieckHaelfte.UNTEN), GelaendeTyp.EBENE)))
        val fragen = grund.wasserKanten().take(24).map { it.anfang to it.ende } +
            listOf(KartenEcke(10000, 10000) to KartenEcke(10001, 10001))
        val erwartet = fragen.map { referenz(grund, it.first, it.second) }
        val pool = Executors.newFixedThreadPool(4)
        try {
            val auftraege = List(32) { index -> pool.submit<Unit> {
                val karte = grund.copy(name = "Kopie $index", gelaendefelder = grund.gelaendefelder.map {
                    it.copy(gelaende = if (index % 2 == 0) GelaendeTyp.EBENE else GelaendeTyp.WALD)
                })
                repeat(10) {
                    fragen.forEachIndexed { frage, (von, nach) ->
                        assertEquals(erwartet[frage], karte.kuerzesterWasserweg(von, nach))
                    }
                }
            } }
            auftraege.forEach { it.get(20, TimeUnit.SECONDS) }
        } finally { pool.shutdownNow() }
    }

}
