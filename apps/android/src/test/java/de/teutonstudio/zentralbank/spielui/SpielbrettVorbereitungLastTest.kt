package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.TopologieFeldBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.KriegsEinheitBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.zu3DModell
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.measureNanoTime

class SpielbrettVorbereitungLastTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private fun beobachtung(radius: Int = 2) = BeobachtungsAuswertung.fuerSpieler(SpielZustand(
        spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert")),
        karte = Spielkarte(id = "vorbereitung", name = "Vorbereitung", hexagon = KartenHexagon(radius = radius),
            gelaendefelder = KartenHexagon(radius = radius).felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) })), anna).karte!!

    @Test fun zwanzigtausendTruppenBewegenOhneNeueUnveraenderteGelaendeListen() = runBlocking {
        val roh = beobachtung(32)
        val truppen = List(20000) { i -> KriegsEinheitBeobachtung("e-$i", KriegsEinheitTyp.PANZER,
            if (i % 2 == 0) anna else bert, KartenOrt.Kante(roh.kanten[i % 1000].position)) }
        val karte = roh.copy(kriegseinheiten = truppen)
        val reihenfolge = listOf(anna, bert)
        val vorher = bereiteSpielbrettModellVor(karte, reihenfolge)
        val bewegt = karte.copy(kriegseinheiten = truppen.dropLast(1) + truppen.last().copy(ort = KartenOrt.Kante(roh.kanten[1001].position)))
        val erwartet = bewegt.zu3DModell(spielerReihenfolge = reihenfolge)
        val erhalten = bereiteSpielbrettModellVor(bewegt, reihenfolge, vorher)
        assertEquals(erwartet, erhalten)
        assertTrue("Unverändertes Gelände muss dieselbe Listenreferenz behalten", vorher.auflagen === erhalten.auflagen)
        assertSame(vorher.eckObjekte, erhalten.eckObjekte)
        assertSame(vorher.feldObjekte, erhalten.feldObjekte)
        assertNotSame(vorher.kantenObjekte, erhalten.kantenObjekte)
        assertEquals(20000, erhalten.kantenObjekte.sumOf { it.objektIds.size })
        assertEquals(1, erhalten.kantenObjekte.count { "e-19999" in it.objektIds && it.position == roh.kanten[1001].position })
        assertTrue("Reine Metadatenänderung darf kein neues Modell liefern",
            erhalten === bereiteSpielbrettModellVor(bewegt.copy(name = "Nur Metadaten geändert"), reihenfolge, erhalten))
        assertEquals(20000, vorher.kantenObjekte.sumOf { it.objektIds.size })
    }

    @Test fun gelaendeVergleicheBleibenAufWorkerUndUnveraenderteRendererSchluesselLesenKeineEintraege() = runBlocking {
        val roh = beobachtung(32)
        val basis = roh.zu3DModell(spielerReihenfolge = listOf(anna, bert))
        val threads = ConcurrentHashMap.newKeySet<String>()
        val lesen = java.util.concurrent.atomic.AtomicInteger()
        val verfolgt = object : AbstractList<de.teutonstudio.zentralbank.spielbrett.DreieckAuflage>() {
            override val size get() = basis.auflagen.size
            override fun get(index: Int): de.teutonstudio.zentralbank.spielbrett.DreieckAuflage {
                lesen.incrementAndGet(); threads += Thread.currentThread().name
                return basis.auflagen[index]
            }
        }
        val vorher = basis.copy(auflagen = verfolgt)
        lesen.set(0); threads.clear()
        val aufrufer = Thread.currentThread().name
        val neu = bereiteSpielbrettModellVor(roh.copy(name = "Neuer Snapshot"), listOf(anna, bert), vorher)
        assertTrue(lesen.get() >= 6144)
        assertFalse(aufrufer in threads)
        val vorSchluesseln = lesen.get()
        repeat(1000) {
            assertEquals(vorher.auflagen, neu.auflagen)
            assertEquals(vorher.eckObjekte, neu.eckObjekte)
            assertEquals(vorher.kantenObjekte, neu.kantenObjekte)
            assertEquals(vorher.feldObjekte, neu.feldObjekte)
        }
        assertEquals(vorSchluesseln, lesen.get())
        assertTrue("Unverändertes Gesamtmodell muss seine Referenz behalten", vorher === neu)
        println("MODELL_TEILEN felder=6144 worker_lesezugriffe=$vorSchluesseln renderer_schluessel=4000 ui_lesezugriffe=0")
    }

    @Test fun farbenRasterMarkerUndUngueltigeModelleBleibenVollstaendigGeprueft() {
        val roh = beobachtung(3)
        val karte = roh.copy(kriegseinheiten = listOf(KriegsEinheitBeobachtung("e-1", KriegsEinheitTyp.PANZER,
            anna, KartenOrt.Kante(roh.kanten.first().position))))
        val basis = karte.zu3DModell(spielerReihenfolge = listOf(anna, bert))
        val auswahl = listOf(null, KartenOrt.Feld(roh.felder.first().position),
            KartenOrt.Ecke(roh.knoten.first()), KartenOrt.Kante(roh.kanten.first().position))
        for (raster in listOf(false, true)) for (reihenfolge in listOf(listOf(anna, bert), listOf(bert, anna))) {
            for (ort in auswahl) {
                val route = roh.kanten.take(2).map { it.position }.toSet()
                val erwartet = karte.zu3DModell(raster, reihenfolge, ort, route)
                val erhalten = karte.zu3DModell(raster, reihenfolge, ort, route, vorherigesModell = basis)
                assertEquals(erwartet, erhalten)
                assertTrue(basis.auflagen === erhalten.auflagen)
            }
        }
        val geaendert = karte.copy(felder = karte.felder.dropLast(1) + karte.felder.last().copy(gelaende = GelaendeTyp.WALD))
        val neuerStand = geaendert.zu3DModell(spielerReihenfolge = listOf(anna, bert), vorherigesModell = basis)
        assertEquals(geaendert.zu3DModell(spielerReihenfolge = listOf(anna, bert)), neuerStand)
        assertFalse(basis.auflagen === neuerStand.auflagen)
        assertTrue(basis.kantenObjekte === neuerStand.kantenObjekte)
        val ungueltig = karte.copy(felder = karte.felder + karte.felder.first())
        assertThrows(IllegalArgumentException::class.java) {
            ungueltig.zu3DModell(spielerReihenfolge = listOf(anna, bert), vorherigesModell = basis)
        }
    }

    @Test fun grosseKarteUndDreissigtausendAktionenEntsprechenDerSynchronenZuordnungAufWorkerThreads() = runBlocking {
        val roh = beobachtung(32)
        val threads = ConcurrentHashMap.newKeySet<String>()
        val felder = object : AbstractList<TopologieFeldBeobachtung>() {
            override val size get() = roh.felder.size
            override fun get(index: Int): TopologieFeldBeobachtung { threads += Thread.currentThread().name; return roh.felder[index] }
        }
        val aktionen = List(30000) { i -> SpielAktion.KriegsEinheitBewegen(anna, "e-$i", roh.kanten[i % roh.kanten.size].position) } +
            listOf(SpielAktion.ZugBeenden, SpielAktion.RohstoffHandeln(anna, bert, Rohstoff.BRETTER, 1, Geld.mark(1)))
        val erwartet = roh.zu3DModell(spielerReihenfolge = listOf(anna, bert))
        val direkt = SpielKartenAktionsIndex(SpielInteraktionsKatalog.erstellen(aktionen).filter {
            (it.aktion as? SpielAktion.KriegsEinheitBewegen)?.id?.endsWith("0") != true
        })
        val aufrufer = Thread.currentThread().name
        val dauer = measureNanoTime {
            assertEquals(erwartet, bereiteSpielbrettModellVor(roh.copy(felder = felder), listOf(anna, bert)))
            val index = bereiteKartenAktionenVor(aktionen) {
                threads += Thread.currentThread().name
                (it.aktion as? SpielAktion.KriegsEinheitBewegen)?.id?.endsWith("0") != true
            }
            assertEquals(direkt.nachOrt, index.nachOrt)
            assertEquals(direkt.globaleAktionen, index.globaleAktionen)
            assertEquals(27000, index.nachOrt.values.sumOf { it.size })
            assertEquals(1, index.globaleAktionen.size)
        }
        assertTrue(threads.isNotEmpty())
        assertFalse("Vorbereitung auf dem Aufruferthread: $threads", aufrufer in threads)
        println("SPIELBRETT_VORBEREITUNG land=6144 aktionen=30002 worker_threads=$threads dauer_ms=${dauer / 1e6}")
    }

    @Test fun abgebrocheneModellVorbereitungVeroeffentlichtNachFrischemErgebnisKeineAltenDaten() = runBlocking {
        val roh = beobachtung()
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val erstes = AtomicBoolean(true)
        val alt = roh.copy(felder = object : AbstractList<TopologieFeldBeobachtung>() {
            override val size get() = roh.felder.size
            override fun get(index: Int): TopologieFeldBeobachtung {
                if (erstes.compareAndSet(true, false)) { begonnen.countDown(); check(weiter.await(10, TimeUnit.SECONDS)) }
                return roh.felder[index]
            }
        })
        var veroeffentlicht: String? = null
        val auftrag = launch { bereiteSpielbrettModellVor(alt, listOf(anna)); veroeffentlicht = "alt" }
        try {
            assertTrue(withContext(Dispatchers.IO) { begonnen.await(10, TimeUnit.SECONDS) })
            auftrag.cancel()
            bereiteSpielbrettModellVor(roh, listOf(anna, bert))
            veroeffentlicht = "neu"
            weiter.countDown()
            withTimeout(10000) { auftrag.join() }
            assertTrue(auftrag.isCancelled)
            assertEquals("neu", veroeffentlicht)
        } finally { weiter.countDown(); auftrag.cancelAndJoin() }
    }

    @Test fun abgebrochenerAktionsfilterErsetztKeineFrischenAktionenUndErhaeltDoppelteAlternativen() = runBlocking {
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        var veroeffentlicht: SpielKartenAktionsIndex? = null
        val alt = launch {
            veroeffentlicht = bereiteKartenAktionenVor(listOf(SpielAktion.ZugBeenden)) {
                begonnen.countDown(); check(weiter.await(10, TimeUnit.SECONDS)); true
            }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { begonnen.await(10, TimeUnit.SECONDS) })
            alt.cancel()
            val aktion = SpielAktion.AnleiheEmittieren(anna, Geld.mark(10), 100, 3)
            val frisch = bereiteKartenAktionenVor(listOf(aktion, aktion)) { true }
            veroeffentlicht = frisch
            weiter.countDown()
            withTimeout(10000) { alt.join() }
            assertSame(frisch, veroeffentlicht)
            assertEquals(listOf(aktion, aktion), frisch.globaleAktionen.map { it.aktion })
        } finally { weiter.countDown(); alt.cancelAndJoin() }
    }
}
