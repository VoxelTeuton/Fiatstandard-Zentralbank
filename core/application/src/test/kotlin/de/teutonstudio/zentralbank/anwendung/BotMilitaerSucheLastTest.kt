package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BotMilitaerSucheLastTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private val grund = Spielkarte(id = "botwege", name = "Botwege", hexagon = KartenHexagon(radius = 3))
    private val ziel = KartenEcke(0, 0)
    private val kanten = grund.wasserKanten().toList()
    private val start = kanten.first { ziel !in listOf(it.anfang, it.ende) && kanten.any { k ->
        ziel in listOf(k.anfang, k.ende) && sindBenachbarteKanten(it, k)
    } }

    private fun zustand(ids: List<String> = listOf("z", "a", "q", "name\\mitSlash", "é", "e,5")) = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 20)), Spieler(bert, "Bert")),
        karte = grund.copy(belegung = KartenBelegung(
            ecken = listOf(EckBelegung(ziel, EckGebaeudeTyp.HAFEN, bert)),
            kriegseinheiten = ids.map { KriegsEinheitBelegung(it, KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(start)) })),
        konflikte = setOf(Konflikt(anna, bert)), rundenzähler = 1,
        zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))

    private class ZaehlEngine(private val abweisen: Boolean = false) : SpielEngine by StandardSpielEngine(false) {
        var anwendungen = 0
        private val standard = StandardSpielEngine(false)
        override fun anwenden(zustand: SpielZustand, aktion: SpielAktion): Result<SpielSchrittErgebnis> {
            anwendungen++
            return if (abweisen) Result.failure(IllegalArgumentException("Im Referenzfall nicht befahrbar."))
                else standard.anwenden(zustand, aktion)
        }
    }

    @Test fun alleTeilmengenBehaltenFrischeSuchergebnisseMitWenigerSimulationenAuchBeiNullErgebnissen() {
        val s = zustand()
        val ids = s.karte!!.belegung.kriegseinheiten.map { it.id }
        val auswahlen: List<Set<String>?> = (1 until (1 shl ids.size)).map { maske ->
            ids.filterIndexed { index, _ -> maske and (1 shl index) != 0 }.toSet()
        } + listOf(emptySet(), setOf("fehlt"), null)
        for (abweisen in listOf(false, true)) {
            val frisch = ZaehlEngine(abweisen)
            lateinit var erwartet: List<BotMilitaerPlaner.ZielWeg?>
            val vorher = measureNanoTime {
                erwartet = auswahlen.map { BotMilitaerPlaner.Suche(s, anna, setOf(bert), frisch).zielWeg(it) }
            }
            val geteilt = ZaehlEngine(abweisen)
            val suche = BotMilitaerPlaner.Suche(s, anna, setOf(bert), geteilt)
            lateinit var erhalten: List<BotMilitaerPlaner.ZielWeg?>
            val nachher = measureNanoTime { erhalten = auswahlen.map { suche.zielWeg(it) } }
            assertEquals(erwartet, erhalten)
            val zuerst = geteilt.anwendungen
            auswahlen.reversed().forEach { assertEquals(erwartet[auswahlen.indexOf(it)], suche.zielWeg(it)) }
            assertEquals(zuerst, geteilt.anwendungen)
            assertTrue(frisch.anwendungen > 0)
            assertTrue("Frisch=${frisch.anwendungen} geteilt=${geteilt.anwendungen}", geteilt.anwendungen * 10 < frisch.anwendungen)
            if (abweisen) assertTrue(erhalten.all { it == null }) else assertTrue(erhalten.any { it?.ersteKante != null })
            println("BOT_MILITAER_SUCHE einheiten=6 auswahlabfragen=${auswahlen.size} abweisen=$abweisen simulationen_frisch=${frisch.anwendungen} geteilt=${geteilt.anwendungen} frisch_ms=${vorher / 1e6} geteilt_ms=${nachher / 1e6}")
        }
    }

    @Test fun gleicheKostenBehaltenQuellenreihenfolgeUndNeueSnapshotsKeineAltenErgebnisse() {
        val nachbarn = kanten.filter { ziel !in listOf(it.anfang, it.ende) && kanten.any { k ->
            ziel in listOf(k.anfang, k.ende) && sindBenachbarteKanten(it, k)
        } }
        val einzel = nachbarn.map { position ->
            val basis = zustand(listOf("einzeln"))
            val s = basis.copy(karte = basis.karte!!.copy(belegung = basis.karte!!.belegung.copy(
                kriegseinheiten = listOf(KriegsEinheitBelegung("einzeln", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(position))))))
            position to BotMilitaerPlaner.zielWeg(s, anna, setOf(bert), setOf("einzeln"))
        }.filter { it.second?.kosten == 1 }.distinctBy { it.second?.ersteKante }.take(2)
        assertEquals(2, einzel.size)
        for (reihenfolge in listOf(einzel, einzel.reversed())) {
            val basis = zustand()
            val daten = reihenfolge.mapIndexed { i, (ort, _) -> KriegsEinheitBelegung("e$i", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(ort)) }
            val s = basis.copy(karte = basis.karte!!.copy(belegung = basis.karte!!.belegung.copy(kriegseinheiten = daten)))
            val suche = BotMilitaerPlaner.Suche(s, anna, setOf(bert))
            assertEquals(reihenfolge.first().second, suche.zielWeg(linkedSetOf("e1", "e0")))
            assertEquals(reihenfolge.last().second, suche.zielWeg(setOf("e1")))
            val leer = s.copy(spieler = s.spieler.map { it.copy(rohstoffe = emptyMap()) })
            assertNull(BotMilitaerPlaner.Suche(leer, anna, setOf(bert)).zielWeg())
            assertEquals(reihenfolge.first().second, suche.zielWeg())
            val ohneZiel = s.copy(karte = s.karte!!.copy(belegung = s.karte!!.belegung.copy(ecken = emptyList())))
            assertNull(BotMilitaerPlaner.Suche(ohneZiel, anna, setOf(bert)).zielWeg())
            assertNull(BotMilitaerPlaner.Suche(s, anna, emptySet()).zielWeg())
        }
    }

    @Test fun gleicheStartpositionMitAnderenKampfIdsTeiltKeineFalschenWege() {
        val alle = grund.hexagon.felder().flatMap { it.kanten() }.distinct()
        var korridor: Triple<KartenKante, KartenKante, KartenKante>? = null
        var zielEcke: KartenEcke? = null
        aussen@ for (anfang in alle) {
            val nachbarn = alle.filter { sindBenachbarteKanten(anfang, it) }
            val sofortErreichbareEcken = nachbarn.flatMap { listOf(it.anfang, it.ende) }.toSet()
            for (mitte in nachbarn) for (ende in alle.filter { sindBenachbarteKanten(mitte, it) }) {
                val ecke = listOf(ende.anfang, ende.ende).firstOrNull { it !in sofortErreichbareEcken }
                if (ecke != null) { korridor = Triple(anfang, mitte, ende); zielEcke = ecke; break@aussen }
            }
        }
        val (anfang, mitte, ende) = requireNotNull(korridor)
        fun schiff(id: String, spieler: SpielerId, ort: KartenKante) =
            KriegsEinheitBelegung(id, KriegsEinheitTyp.KRIEGSSCHIFF, spieler, ort = KartenOrt.Kante(ort))
        // Nur die kleinste eigene ID überlebt am Zwischenhalt. Andere erste
        // Schritte enden ohne Überlebenden, bevor das Ziel erreicht wird.
        val einheiten = listOf(schiff("a", anna, anfang), schiff("y", anna, anfang),
            schiff("m", anna, mitte), schiff("z", anna, mitte)) +
            alle.filter { it != anfang && it != ende }.flatMapIndexed { i, k ->
                listOf(schiff("b-$i-0", bert, k), schiff("b-$i-1", bert, k))
            }
        val basis = zustand()
        val s = basis.copy(spieler = basis.spieler.map { if (it.id == anna) it.copy(rohstoffe = mapOf(Rohstoff.SCHWEROEL to 2)) else it },
            karte = grund.copy(belegung = KartenBelegung(ecken = listOf(EckBelegung(requireNotNull(zielEcke), EckGebaeudeTyp.HAFEN, bert)),
                kriegseinheiten = einheiten)))
        val ueberlebt = BotMilitaerPlaner.zielWeg(s, anna, setOf(bert), setOf("a"))
        val stirbt = BotMilitaerPlaner.zielWeg(s, anna, setOf(bert), setOf("y"))
        assertEquals(2, ueberlebt?.kosten)
        assertNull(stirbt)
        val suche = BotMilitaerPlaner.Suche(s, anna, setOf(bert))
        assertNull(suche.zielWeg(setOf("y")))
        assertEquals(ueberlebt, suche.zielWeg(setOf("a")))
        assertEquals(ueberlebt, suche.zielWeg(setOf("a", "y")))
        assertNull(suche.zielWeg(setOf("y")))
        assertEquals(einheiten, s.karte!!.belegung.kriegseinheiten)
    }
}
