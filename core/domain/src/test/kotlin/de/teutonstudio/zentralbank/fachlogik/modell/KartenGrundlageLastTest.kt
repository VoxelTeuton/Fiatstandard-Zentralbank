package de.teutonstudio.zentralbank.fachlogik.modell

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.system.measureNanoTime

class KartenGrundlageLastTest {
    @Test fun vieleBelegungskopienMitDerselbenGrossenGrundlage() {
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val anlagen = land.take(600).map { FeldBelegung(it.position, FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG)) }
        val karte = Spielkarte(id = "grundlagen-last", name = "Grundlage", hexagon = hexagon,
            gelaendefelder = land, belegung = KartenBelegung(felder = anlagen))
        val dauer = measureNanoTime {
            repeat(300) { index ->
                val neu = karte.copy(belegung = karte.belegung.copy(felder = anlagen.filterIndexed { i, _ -> i != index }))
                assertEquals(599, neu.belegung.felder.size)
                assertEquals(6144, neu.landNachPosition.size)
                assertSame(karte.landNachPosition, neu.landNachPosition)
                assertFalse(neu.belegung.felder.any { it.position == anlagen[index].position })
            }
        }
        assertEquals(600, karte.belegung.felder.size)
        var indexZugriffe = 0
        val verkettet = object : java.util.LinkedList<GelaendeFeld>(land) {
            override fun get(index: Int): GelaendeFeld { indexZugriffe++; return super.get(index) }
        }
        assertSame(karte.landNachPosition, karte.copy(gelaendefelder = verkettet).landNachPosition)
        assertEquals(0, indexZugriffe)
        println("KARTEN_GRUNDLAGE land=6144 anlagen=600 belegungskopien=300 dauer_ms=${dauer / 1e6}")
    }
    private fun feld(z: Int, s: Int, typ: GelaendeTyp = GelaendeTyp.EBENE) =
        GelaendeFeld(KartenFeld(z, s, DreieckHaelfte.UNTEN), typ)
    private fun fehler(teil: String, aktion: () -> Any?) {
        val ursache = runCatching(aktion).exceptionOrNull()
        assertTrue("Erwartet '$teil', erhalten $ursache", ursache is IllegalArgumentException && ursache.message.orEmpty().contains(teil))
    }

    @Test fun kopienVorlagenUndJsonTeilenNurDieUnveraenderlicheGrundlage() {
        val land = listOf(feld(0, 0, GelaendeTyp.GEBIRGE), feld(0, 1))
        val vorkommen = listOf(RohstoffVorkommen(land.first().position, VorkommensArt.EISENERZ))
        val karte = Spielkarte(id = "json", name = "JSON", hexagon = KartenHexagon(radius = 4),
            gelaendefelder = land, vorkommen = vorkommen)
        val kopie = karte.copy(name = "Anderer Name", gelaendefelder = land.toMutableList(), vorkommen = vorkommen.toMutableList())
        assertSame(karte.landNachPosition, kopie.landNachPosition)
        assertSame(karte.vorkommenNachPosition, kopie.vorkommenNachPosition)
        val vorlage = karte.alsVorlage()
        assertSame(karte.landNachPosition, vorlage.landNachPosition)
        assertSame(karte.vorkommenNachPosition, vorlage.vorkommenNachPosition)
        val json = Json.encodeToString(karte)
        assertFalse(json.contains("\"grundlage\""))
        assertFalse(json.contains("landNachPosition"))
        val geladen = Json.decodeFromString<Spielkarte>(json)
        assertEquals(karte, geladen)
        assertSame(karte.landNachPosition, geladen.landNachPosition)
        val plan = geladen.fuerPlanung()
        assertEquals(json, Json.encodeToString(plan))
        assertSame(plan, plan.fuerPlanung())
        assertSame(plan.gelaendefelder, karte.fuerPlanung().gelaendefelder)
        assertSame(plan.vorkommen, karte.fuerPlanung().vorkommen)
        val vorlageJson = Json.encodeToString(vorlage)
        assertEquals(vorlage, Json.decodeFromString<KartenVorlage>(vorlageJson))
        assertFalse(vorlageJson.contains("\"grundlage\""))
        assertTrue(runCatching { (karte.landNachPosition as MutableMap).clear() }.exceptionOrNull() is UnsupportedOperationException)
        assertTrue(runCatching { (karte.vorkommenNachPosition as MutableMap).clear() }.exceptionOrNull() is UnsupportedOperationException)
        assertEquals(land.associate { it.position to it.gelaende }, kopie.landNachPosition)
    }

    @Test fun geaenderteListenMetadatenUndBelegungWerdenTrotzCacheGeprueft() {
        val land = mutableListOf(feld(0, 0, GelaendeTyp.GEBIRGE), feld(0, 1))
        val vorkommen = mutableListOf(RohstoffVorkommen(land.first().position, VorkommensArt.ROHOEL))
        val karte = Spielkarte(id = "aenderung", name = "Änderung", hexagon = KartenHexagon(radius = 4),
            gelaendefelder = land, vorkommen = vorkommen)
        val urspruenglich = karte.landNachPosition.toMap()
        fehler("Karten-ID") { karte.copy(id = " ") }
        fehler("Kartenname") { karte.copy(name = " ") }
        fehler("Kartenformatversion") { karte.copy(formatVersion = 99) }
        fehler("Kartenformatversion 4") { karte.copy(formatVersion = 3) }
        fehler("nur auf Gelände") { karte.copy(belegung = KartenBelegung(felder = listOf(
            FeldBelegung(KartenFeld(2, 2, DreieckHaelfte.UNTEN), FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG))))) }
        fehler("Lehm") { karte.copy(belegung = KartenBelegung(felder = listOf(
            FeldBelegung(land.first().position, FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE))))) }
        land.add(land.first())
        fehler("höchstens ein Geländefeld") { karte.copy() }
        fehler("höchstens ein Geländefeld") { karte.fuerPlanung() }
        land.removeAt(land.lastIndex)
        land[1] = feld(100, 100)
        fehler("außerhalb") { karte.copy() }
        land[1] = feld(0, 1)
        vorkommen.add(vorkommen.first())
        fehler("höchstens ein Rohstoffvorkommen") { karte.copy() }
        vorkommen.removeAt(vorkommen.lastIndex)
        vorkommen[0] = RohstoffVorkommen(land[1].position, VorkommensArt.KOHLE)
        fehler("nur im Gebirge") { karte.copy() }
        assertEquals(urspruenglich, karte.landNachPosition)
    }

    @Test fun hashkollisionKannKeineUngueltigeOderAndereGrundlageFreigeben() {
        val gueltig = listOf(feld(0, 1), feld(-1, 0))
        val doppelt = listOf(feld(0, 0), feld(0, 0))
        assertEquals(gueltig.hashCode(), doppelt.hashCode())
        val karte = Spielkarte(id = "kollision", name = "Kollision", hexagon = KartenHexagon(radius = 8), gelaendefelder = gueltig)
        fehler("höchstens ein Geländefeld") { karte.copy(gelaendefelder = doppelt) }
        val a = listOf(feld(0, 0), feld(3, 2))
        val b = listOf(feld(0, 1), feld(2, 2))
        assertEquals(a.hashCode(), b.hashCode())
        val links = karte.copy(gelaendefelder = a)
        val rechts = karte.copy(gelaendefelder = b)
        assertNotSame(links.landNachPosition, rechts.landNachPosition)
        assertEquals(a.map { it.position }.toSet(), links.landNachPosition.keys)
        assertEquals(b.map { it.position }.toSet(), rechts.landNachPosition.keys)
    }

    @Test fun verdraengungUndParalleleKopienBehaltenKorrekteIndizes() {
        val karte = Spielkarte(id = "parallel", name = "Parallel", hexagon = KartenHexagon(radius = 4),
            gelaendefelder = listOf(feld(0, 0)))
        val vorher = karte.landNachPosition
        repeat(16) { karte.copy(hexagon = KartenHexagon(radius = it + 8)) }
        val frisch = karte.copy()
        assertNotSame(vorher, frisch.landNachPosition)
        assertEquals(vorher, frisch.landNachPosition)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val auftraege = List(32) { index -> pool.submit<Unit> {
                val neu = frisch.copy(name = "Kopie $index", gelaendefelder = frisch.gelaendefelder.toMutableList())
                assertSame(frisch.landNachPosition, neu.landNachPosition)
                assertEquals(frisch.gelaendefelder.associate { it.position to it.gelaende }, neu.landNachPosition)
            } }
            auftraege.forEach { it.get(10, TimeUnit.SECONDS) }
        } finally { pool.shutdownNow() }
    }

    @Test fun spezialfelderUndVorkommenBleibenTeilDerGrundlagenpruefung() {
        val hexagon = KartenHexagon(radius = 4)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.GEBIRGE) }
        val teich = Spezialfeld(SpezialfeldTyp.TEICH, KartenEcke(0, 0))
        val spezial = mutableListOf(teich)
        val karte = Spielkarte(id = "teich", name = "Teich", hexagon = hexagon, gelaendefelder = land, spezialfelder = spezial)
        spezial.add(teich)
        fehler("nicht überlagern") { karte.copy() }
        spezial.removeAt(1)
        fehler("genau sechs") { karte.copy(spezialfelder = listOf(teich.copy(mittelpunkt = KartenEcke(0, 1)))) }
        fehler("nur auf Gelände") { karte.copy(spezialfelder = listOf(teich.copy(mittelpunkt = KartenEcke(100, 100)))) }
        fehler("Spezialfeld darf kein Rohstoffvorkommen") { karte.copy(vorkommen = listOf(
            RohstoffVorkommen(teich.positionen.first(), VorkommensArt.KOHLE))) }
        fehler("nur auf Land") { karte.copy(vorkommen = listOf(
            RohstoffVorkommen(KartenFeld(100, 100, DreieckHaelfte.UNTEN), VorkommensArt.ROHOEL))) }
        assertSame(karte.landNachPosition, karte.copy().landNachPosition)
    }

}
