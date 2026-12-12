package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class KiDebugAuswertungLastTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")

    @Test fun zwanzigtausendEinheitenLadenOhnePotenzmengeUndErhaltenBeliebigeTeilgruppen() = runBlocking {
        val grund = Spielkarte(id = "debug-last", name = "Debug", hexagon = KartenHexagon(radius = 3))
        val start = grund.wasserKanten().first()
        val land = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE))
        val roh = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.KRIEGSSCHIFF,
            if (it < 10000) anna else bert, ort = KartenOrt.Kante(start)) }
        val leseThreads = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val einheiten = object : AbstractList<KriegsEinheitBelegung>() {
            override val size get() = roh.size
            override fun get(index: Int): KriegsEinheitBelegung {
                leseThreads += Thread.currentThread().name
                return roh[index]
            }
        }
        val zustand = zustand(grund.copy(gelaendefelder = land, belegung = KartenBelegung(kriegseinheiten = einheiten)))
        leseThreads.clear()
        val aufruferThread = Thread.currentThread().name
        lateinit var daten: KiDebugDaten
        val laden = measureNanoTime { daten = kiDebugDaten(zustand) }
        assertTrue(leseThreads.isNotEmpty())
        assertFalse("Die Auswertung muss den Aufruferthread verlassen: $leseThreads", aufruferThread in leseThreads)
        assertEquals(20000, daten.beobachtung!!.karte!!.kriegseinheiten.size)
        assertEquals(1, daten.stapel.size)
        assertEquals(einheiten.take(10000).map { it.id }.sorted(), daten.stapel.single().einheitenIds)
        assertTrue(daten.aktionen.none { istBewegung(it.aktion) })
        val alle = einheiten.take(10000).map { it.id }.toSet()
        lateinit var bewegungen: List<KiDebugAktion>
        val pruefen = measureNanoTime { bewegungen = kiDebugBewegungen(zustand, alle) }
        assertTrue(bewegungen.isNotEmpty())
        assertTrue(bewegungen.all { (it.aktion as SpielAktion.KriegsEinheitenBewegen).ids == alle.sorted() })
        val teil = setOf("e-9999", "e-2", "e-517")
        val teilBewegungen = kiDebugBewegungen(zustand, teil)
        assertEquals(bewegungen.map { (it.aktion as SpielAktion.KriegsEinheitenBewegen).naechsteKante },
            teilBewegungen.map { (it.aktion as SpielAktion.KriegsEinheitenBewegen).naechsteKante })
        assertTrue(teilBewegungen.all { (it.aktion as SpielAktion.KriegsEinheitenBewegen).ids == teil.sorted() })
        assertTrue(kiDebugBewegungen(zustand, setOf("e-0", "e-10000")).isEmpty())
        assertTrue(kiDebugBewegungen(zustand, setOf("fehlt")).isEmpty())
        assertTrue(kiDebugBewegungen(zustand, emptySet()).isEmpty())
        assertEquals(20000, zustand.karte!!.belegung.kriegseinheiten.size)
        println("KI_DEBUG_LASTTEST einheiten=20000 eigener_stapel=10000 laden_ms=${laden / 1e6} konkrete_ziele=${bewegungen.size} bewegungspruefung_ms=${pruefen / 1e6}")
    }

    @Test fun alleKleinenTeilgruppenEntsprechenUnabhaengigenEnginepruefungenUndSonstigeAktionenBleibenGleich() = runBlocking {
        val hexagon = KartenHexagon(radius = 2)
        val land = hexagon.felder().take(5).map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val grund = Spielkarte(id = "debug-matrix", name = "Debug", hexagon = hexagon, gelaendefelder = land)
        val kanten = hexagon.felder().flatMap { it.kanten() }.distinct()
        val engine = StandardSpielEngine()
        for (typ in KriegsEinheitTyp.entries) for (treibstoff in listOf(0, 20)) {
            val start = kanten.first { grund.istBefahrbar(typ, it) }
            val einheiten = List(3) { KriegsEinheitBelegung("e-$it", typ, anna, ort = KartenOrt.Kante(start)) }
            val basis = zustand(grund.copy(belegung = KartenBelegung(kriegseinheiten = einheiten)), treibstoff)
            val alt = engine.erlaubteAktionen(basis, anna)
            val daten = kiDebugDaten(basis)
            assertEquals(alt.filterNot(::istBewegung), daten.aktionen.map { it.aktion })
            val erhalten = mutableSetOf<SpielAktion>()
            for (maske in 1..7) {
                val ids = (0..2).filter { maske and (1 shl it) != 0 }.map { "e-$it" }
                val erwartet = kanten.map { ziel ->
                    if (ids.size == 1) SpielAktion.KriegsEinheitBewegen(anna, ids.single(), ziel)
                    else SpielAktion.KriegsEinheitenBewegen(anna, ids, ziel)
                }.filter { engine.pruefe(basis, it).isSuccess }.sortedBy(AktionsAuswertung::aktionsSchluessel)
                val konkret = kiDebugBewegungen(basis, ids.toSet())
                assertEquals("Typ=$typ Treibstoff=$treibstoff IDs=$ids", erwartet, konkret.map { it.aktion })
                assertEquals(konkret.map { AktionsAuswertung.aktionsSchluessel(it.aktion) }, konkret.map { it.schluessel })
                erhalten += konkret.map { it.aktion }
            }
            assertTrue(erhalten.containsAll(alt.filter(::istBewegung)))
            assertTrue(kiDebugBewegungen(basis.copy(ausgeschiedeneSpieler = setOf(anna)), setOf("e-0")).isEmpty())
            assertTrue(kiDebugBewegungen(basis.copy(zugStatus = ZugStatus(1, anna, ZugPhase.Prozug)), setOf("e-0")).isEmpty())
        }
    }

    private fun zustand(karte: Spielkarte, treibstoff: Int = 20) = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to treibstoff, Rohstoff.DIESEL to treibstoff)), Spieler(bert, "Bert")),
        karte = karte, rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
            ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    private fun istBewegung(aktion: SpielAktion) = aktion is SpielAktion.KriegsEinheitBewegen || aktion is SpielAktion.KriegsEinheitenBewegen
}
