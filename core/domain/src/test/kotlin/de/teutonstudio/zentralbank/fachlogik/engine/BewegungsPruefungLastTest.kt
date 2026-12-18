package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BewegungsPruefungLastTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private class Quelle(val roh: List<KriegsEinheitBelegung>) : AbstractList<KriegsEinheitBelegung>() {
        var gelesen = 0L
        override val size get() = roh.size
        override fun get(index: Int) = roh[index].also { gelesen++ }
    }
    private fun basis(): Pair<SpielZustand, Quelle> {
        val grund = Spielkarte(id = "pruef-last", name = "Prüfen", hexagon = KartenHexagon(radius = 3))
        val start = grund.wasserKanten().first()
        val quelle = Quelle(List(20000) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(start)) })
        val karte = grund.copy(gelaendefelder = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE)),
            belegung = KartenBelegung(kriegseinheiten = quelle))
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 20)), Spieler(bert, "Bert")),
            karte = karte, rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true))) to quelle
    }

    @Test fun konkreteZieleVonZehntausendSchiffenKopierenNichtDenGesamtenTruppenbestand() {
        val (zustand, quelle) = basis()
        val ids = (0 until 10000).map { "s-$it" }.toSet()
        val engine = StandardSpielEngine()
        val referenz = zustand.karte!!.hexagon.felder().flatMap { it.kanten() }.distinct().mapNotNull { ziel ->
            SpielAktion.KriegsEinheitenBewegen(anna, ids.sorted(), ziel).takeIf { engine.anwenden(zustand, it).isSuccess }
        }.toSet()
        assertTrue(referenz.isNotEmpty())
        for (frischeIndizes in listOf(false, true)) {
            val snapshot = if (!frischeIndizes) zustand else zustand.copy(karte = zustand.karte!!.copy(
                belegung = KartenBelegung(kriegseinheiten = quelle)))
            quelle.gelesen = 0
            lateinit var bekommen: List<SpielAktion>
            val speicher = (java.lang.management.ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean)
                ?.takeIf { it.isThreadAllocatedMemorySupported && it.isThreadAllocatedMemoryEnabled }
            val thread = Thread.currentThread().id
            val vorherBytes = speicher?.getThreadAllocatedBytes(thread)
            val dauer = measureNanoTime { bekommen = AktionsMenueAuswertung.legaleBewegungen(snapshot, anna, ids) }
            val bytes = vorherBytes?.let { speicher!!.getThreadAllocatedBytes(thread) - it }
            println("BEWEGUNG_PRUEFEN truppen=20000 auswahl=10000 frische_indizes=$frischeIndizes ziele=${bekommen.size} quelllesungen=${quelle.gelesen} allokierte_bytes=$bytes dauer_ms=${dauer / 1e6}")
            assertEquals(referenz, bekommen.toSet())
            val maximum = quelle.size * if (frischeIndizes) 3L else 2L
            assertTrue("Keine Gesamtkopie je Ziel: ${quelle.gelesen}", quelle.gelesen <= maximum)
        }
        assertEquals(quelle.roh, zustand.karte!!.belegung.kriegseinheiten)
        assertEquals(20, zustand.spieler.first().rohstoffe.getValue(Rohstoff.SCHWEROEL))
    }

    @Test fun pruefungEntsprichtAnwendungFuerErlaubteUndFehlerhafteBewegungen() {
        val (gross, _) = basis()
        val karte = gross.karte!!.copy(belegung = KartenBelegung(kriegseinheiten = gross.karte!!.belegung.kriegseinheiten.take(4)))
        val zustand = gross.copy(karte = karte)
        val start = karte.belegung.kriegseinheiten.first().position
        val ziele = listOf(start.anfang, start.ende).flatMap { ecke -> benachbarteEcken(ecke).map { KartenKante.zwischen(ecke, it) } }.distinct()
        val fremd = zustand.copy(karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = karte.belegung.kriegseinheiten.mapIndexed { index, einheit ->
            if (index == 3) einheit.copy(besitzer = bert) else einheit
        })))
        val unbekannt = zustand.copy(karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = karte.belegung.kriegseinheiten.mapIndexed { index, einheit ->
            if (index == 3) einheit.copy(besitzer = SpielerId("unbekannt")) else einheit
        })))
        val gemischt = zustand.copy(karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = karte.belegung.kriegseinheiten.mapIndexed { index, einheit ->
            if (index == 3) einheit.copy(typ = KriegsEinheitTyp.PANZER) else einheit
        })))
        val anderePosition = zustand.copy(karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = karte.belegung.kriegseinheiten.mapIndexed { index, einheit ->
            if (index == 3) einheit.copy(ort = KartenOrt.Kante(karte.wasserKanten().first { it != start })) else einheit
        })))
        val staende = listOf(zustand, fremd, unbekannt, gemischt, anderePosition, zustand.copy(karte = null), zustand.copy(rundenzähler = 0),
            zustand.copy(zugStatus = zustand.zugStatus!!.copy(phase = ZugPhase.Prozug)),
            zustand.copy(spieler = zustand.spieler.map { it.copy(rohstoffe = emptyMap()) }))
        val engine = StandardSpielEngine()
        val auswahlPruefer = mutableMapOf<Pair<SpielZustand, Pair<SpielerId, List<String>>>, (KartenKante) -> Result<Unit>>()
        for (stand in staende) for (ziel in ziele) {
            val aktionen = listOf(
                SpielAktion.KriegsEinheitBewegen(anna, "s-0", ziel),
                SpielAktion.KriegsEinheitBewegen(bert, "s-0", ziel),
                SpielAktion.KriegsEinheitBewegen(anna, "fehlt", ziel),
                SpielAktion.KriegsEinheitenBewegen(anna, emptyList(), ziel),
                SpielAktion.KriegsEinheitenBewegen(anna, listOf("s-0", "s-0"), ziel),
                SpielAktion.KriegsEinheitenBewegen(anna, listOf("s-3", "s-0"), ziel),
            )
            for (aktion in aktionen) {
                val referenz = engine.anwenden(stand, aktion)
                val bekommen = engine.pruefe(stand, aktion)
                assertEquals("$aktion", referenz.isSuccess, bekommen.isSuccess)
                assertEquals(referenz.exceptionOrNull()?.javaClass, bekommen.exceptionOrNull()?.javaClass)
                assertEquals(referenz.exceptionOrNull()?.message, bekommen.exceptionOrNull()?.message)
                val (spieler, ids) = when (aktion) {
                    is SpielAktion.KriegsEinheitBewegen -> aktion.spieler to listOf(aktion.id)
                    is SpielAktion.KriegsEinheitenBewegen -> aktion.spieler to aktion.ids
                    else -> error("Keine Bewegung")
                }
                val gemeinsam = auswahlPruefer.getOrPut(stand to (spieler to ids)) {
                    engine.bewegungsPruefer(stand, spieler, ids)
                }(ziel)
                assertEquals(referenz.isSuccess, gemeinsam.isSuccess)
                assertEquals(referenz.exceptionOrNull()?.javaClass, gemeinsam.exceptionOrNull()?.javaClass)
                assertEquals(referenz.exceptionOrNull()?.message, gemeinsam.exceptionOrNull()?.message)
            }
        }
    }

    @Test fun kampfUndEckgebaeudeNutzenWeiterDieVollstaendigeAnwendung() {
        val (gross, original) = basis()
        val karte = gross.karte!!
        val start = original.roh.first().position
        val ziel = karte.gelaendefelder.single().position.kanten().first {
            sindBenachbarteKanten(start, it) && karte.istBefahrbar(KriegsEinheitTyp.KRIEGSSCHIFF, it)
        }
        val engine = StandardSpielEngine()
        for (kampf in listOf(false, true)) {
            val quelle = Quelle(original.roh + if (kampf) listOf(
                KriegsEinheitBelegung("gegner", KriegsEinheitTyp.KRIEGSSCHIFF, bert, ort = KartenOrt.Kante(ziel))) else emptyList())
            val stand = gross.copy(karte = karte.copy(belegung = KartenBelegung(kriegseinheiten = quelle,
                ecken = if (kampf) emptyList() else listOf(EckBelegung(ziel.anfang, EckGebaeudeTyp.BAHNHOF, anna)))),
                konflikte = if (kampf) setOf(Konflikt(anna, bert)) else emptySet())
            stand.karte!!.belegung.kriegseinheitenNachId.size
            stand.karte!!.belegung.kriegseinheitenNachPosition.size
            val aktion = SpielAktion.KriegsEinheitBewegen(anna, "s-0", ziel)
            quelle.gelesen = 0
            val referenz = engine.anwenden(stand, aktion).getOrThrow()
            val referenzLesungen = quelle.gelesen
            assertTrue(referenz.ereignisse.size > 1)
            quelle.gelesen = 0
            assertTrue(engine.pruefe(stand, aktion).isSuccess)
            assertEquals("Vollständige Simulation bei kampf=$kampf", referenzLesungen, quelle.gelesen)
        }
    }

    @Test fun angepassteEngineBleibtFuerJedesKonkreteZielMassgeblich() {
        val (zustand, _) = basis()
        val ids = setOf("s-0")
        val anfragen = mutableListOf<SpielAktion>()
        val engine = object : SpielEngine by StandardSpielEngine() {
            override fun pruefe(zustand: SpielZustand, aktion: SpielAktion): Result<Unit> {
                anfragen += aktion
                return Result.failure(IllegalStateException("Benutzerregel"))
            }
        }
        assertTrue(AktionsMenueAuswertung.legaleBewegungen(zustand, anna, ids, engine).isEmpty())
        assertEquals(de.teutonstudio.zentralbank.fachlogik.auswertung.TruppenWege
            .erreichbareZiele(zustand, anna, ids.toList()).toSet(),
            anfragen.map { (it as SpielAktion.KriegsEinheitBewegen).naechsteKante }.toSet())
        assertTrue(anfragen.isNotEmpty())
    }

    @Test fun auswahlIstVonAufruferAenderungenUndNeuenSnapshotsGetrennt() {
        val (zustand, _) = basis()
        val ids = mutableListOf("s-1", "s-0")
        val engine = StandardSpielEngine()
        val pruefer = engine.bewegungsPruefer(zustand, anna, ids)
        ids.clear()
        ids += "fehlt"
        val ziele = AktionsMenueAuswertung.bewegungsZiele(zustand, setOf("s-0", "s-1"))
        assertTrue(ziele.isNotEmpty())
        ziele.forEach { ziel ->
            assertTrue(pruefer(ziel).isSuccess)
            assertTrue(engine.anwenden(zustand, SpielAktion.KriegsEinheitenBewegen(anna, listOf("s-0", "s-1"), ziel)).isSuccess)
        }
        val neu = zustand.copy(spieler = zustand.spieler.map { it.copy(rohstoffe = emptyMap()) })
        val neuerPruefer = engine.bewegungsPruefer(neu, anna, listOf("s-0", "s-1"))
        ziele.forEach { ziel ->
            val referenz = engine.anwenden(neu, SpielAktion.KriegsEinheitenBewegen(anna, listOf("s-0", "s-1"), ziel))
            val bekommen = neuerPruefer(ziel)
            assertTrue(bekommen.isFailure)
            assertEquals(referenz.exceptionOrNull()?.javaClass, bekommen.exceptionOrNull()?.javaClass)
            assertEquals(referenz.exceptionOrNull()?.message, bekommen.exceptionOrNull()?.message)
            assertTrue(pruefer(ziel).isSuccess)
        }
        assertEquals(listOf("fehlt"), ids)
        assertEquals(20, zustand.spieler.first().rohstoffe.getValue(Rohstoff.SCHWEROEL))
    }
}
