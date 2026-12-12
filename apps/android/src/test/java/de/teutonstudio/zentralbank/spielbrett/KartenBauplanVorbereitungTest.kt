package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class KartenBauplanVorbereitungTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private data class Auftrag(override val kosten: Map<Rohstoff, Int>, override val ereignis: SpielEreignis) : BauplanAuftrag
    private fun basis(radius: Int = 3, vorrat: Int = 0): SpielZustand {
        val hex = KartenHexagon(radius = radius)
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = Rohstoff.entries.associateWith { vorrat }),
            Spieler(bert, "Bert")), rundenzähler = 1, aktiverSpieler = anna,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            karte = Spielkarte(id = "bauplan-worker", name = "Bauplan", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }))
    }
    private fun auftraege(s: SpielZustand, n: Int): List<BauplanAuftrag> = s.karte!!.gelaendefelder.take(n).map {
        Auftrag(BauteilTyp.GESCHAEFTSBANK.kosten, SpielEreignis.NeutraleAnlageErrichtet(anna, it.position, FeldAnlage.Geschaeftsbank))
    }
    private fun referenzProjektion(s: SpielZustand, auftraege: List<BauplanAuftrag>) = runCatching {
        auftraege.fold(s) { stand, a ->
            val aufgefuellt = stand.mitZusaetzlichenRohstoffen(fehlendeBauRohstoffe(stand, a.kosten))
            SpielRegelwerk.wendeAn(aufgefuellt, a.ereignis).getOrThrow()
        }
    }
    private fun referenzBuchung(s: SpielZustand, auftraege: List<BauplanAuftrag>) = runCatching {
        auftraege.fold(s) { stand, a -> SpielRegelwerk.wendeAn(stand, a.ereignis).getOrThrow() }
    }
    private fun gleich(erwartet: Result<SpielZustand>, erhalten: Result<SpielZustand>) {
        assertEquals(erwartet.getOrNull(), erhalten.getOrNull())
        assertEquals(erwartet.exceptionOrNull()?.javaClass, erhalten.exceptionOrNull()?.javaClass)
        assertEquals(erwartet.exceptionOrNull()?.message, erhalten.exceptionOrNull()?.message)
    }

    @Test fun hundertBautenMitZwanzigtausendTruppenEntsprechenAllenDreiSynchronenReferenzen() = runBlocking {
        val roh = basis(32)
        val kanten = roh.karte!!.gelaendefelder.flatMap { it.position.kanten() }.distinct()
        val truppen = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.PANZER, anna,
            ort = KartenOrt.Kante(kanten[it % 1000])) }
        val threads = ConcurrentHashMap.newKeySet<String>()
        val lesen = AtomicInteger()
        val verfolgt = object : AbstractList<KriegsEinheitBelegung>() {
            override val size get() = truppen.size
            override fun get(index: Int): KriegsEinheitBelegung {
                threads += Thread.currentThread().name; lesen.incrementAndGet(); return truppen[index]
            }
        }
        val s = roh.copy(karte = roh.karte!!.copy(belegung = KartenBelegung(kriegseinheiten = verfolgt)))
        val plan = auftraege(s, 100)
        lesen.set(0); threads.clear()
        val aufrufer = Thread.currentThread().name
        val q = BauplanQuelle(s, plan)
        val neu = bereiteBauplanVor(q)
        assertTrue(threads.isNotEmpty())
        assertFalse("Prüfung auf dem Aufrufer: $threads", aufrufer in threads)
        assertTrue(neu.projektion.isSuccess)
        assertTrue(neu.lager.isFailure)
        assertTrue(neu.finanziert.isSuccess)
        assertEquals(100, neu.projektion.getOrThrow().karte!!.belegung.felder.size)
        val vorSchluesseln = lesen.get()
        repeat(1000) { assertEquals(q, BauplanQuelle(s, plan)); assertEquals(q.hashCode(), BauplanQuelle(s, plan).hashCode()) }
        assertEquals(vorSchluesseln, lesen.get())
        withContext(Dispatchers.Default) {
            gleich(referenzProjektion(s, plan), neu.projektion)
            gleich(referenzBuchung(s, plan), neu.lager)
            gleich(referenzBuchung(s.mitZusaetzlichenRohstoffen(neu.fehlende), plan), neu.finanziert)
        }
        assertEquals(0, s.karte!!.belegung.felder.size)
        assertEquals(20000, s.karte!!.belegung.kriegseinheiten.size)
        println("BAUPLAN_VORBEREITUNG auftraege=100 truppen=20000 worker_lesezugriffe=$vorSchluesseln ui_schluessel_lesezugriffe=0")
    }

    @Test fun leereFehlerhafteUndGedecktePlaeneBehaltenErgebnisseUndAbbruch() = runBlocking {
        for (vorrat in listOf(0, 100)) {
            val s = basis(vorrat = vorrat)
            val gut = auftraege(s, 3)
            for (plan in listOf(emptyList(), gut, gut + gut.first())) {
                val neu = bereiteBauplanVor(BauplanQuelle(s, plan))
                val kosten = plan.flatMap { it.kosten.entries }.groupingBy { it.key }.fold(0) { n, a -> n + a.value }
                assertEquals(kosten, neu.kosten)
                assertEquals(fehlendeBauRohstoffe(s, kosten), neu.fehlende)
                gleich(referenzProjektion(s, plan), neu.projektion)
                gleich(referenzBuchung(s, plan), neu.lager)
                gleich(referenzBuchung(s.mitZusaetzlichenRohstoffen(neu.fehlende), plan), neu.finanziert)
            }
            assertThrows(CancellationException::class.java) {
                projiziereBauauftraege(s, gut) { throw CancellationException("Testabbruch") }
            }
            assertThrows(CancellationException::class.java) {
                pruefeBauereignisse(s, gut.map { it.ereignis }) { throw CancellationException("Testabbruch") }
            }
        }
    }

    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
    private data class Ausgabe(val quelle: BauplanQuelle, val tick: Int, val ergebnis: GepruefterBauplan?)

    @Test fun echteCompositionBleibtFreiUndVerwirftAltePlaeneBeiAuftragsUndSpielerwechsel() = runBlocking {
        val s = basis(vorrat = 100)
        val initial = BauplanQuelle(s, emptyList())
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val gelesen = AtomicInteger()
        val alt = BauplanQuelle(s, object : AbstractList<BauplanAuftrag>() {
            override val size = 1
            override fun get(index: Int): BauplanAuftrag {
                gelesen.incrementAndGet(); begonnen.countDown(); check(weiter.await(30, TimeUnit.SECONDS))
                return auftraege(s, 1).single()
            }
        })
        val neu = BauplanQuelle(s, auftraege(s, 2))
        val input = mutableStateOf(initial, referentialEqualityPolicy())
        var tick by mutableIntStateOf(0)
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(q: BauplanQuelle, marker: Int, bereit: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val a = ausgaben.receive()
                if (a.quelle === q && a.tick == marker && (a.ergebnis?.istAktuell(q) == true) == bereit) return@withTimeout a
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val q = input.value
                val ergebnis = rememberBauplanPruefung(q)
                val marker = tick
                SideEffect { ausgaben.trySend(Ausgabe(q, marker, ergebnis)) }
            }
            val leer = ausgabe(initial, 0, true)
            requireNotNull(recomposer.effectCoroutineContext[Job]).children.toList().forEach { it.join() }
            input.value = alt
            assertTrue(withContext(Dispatchers.IO) { begonnen.await(10, TimeUnit.SECONDS) })
            tick = 1
            assertTrue(leer.ergebnis === ausgabe(alt, 1, false).ergebnis)
            val alteJobs = requireNotNull(recomposer.effectCoroutineContext[Job]).children.toList()
            assertTrue(alteJobs.any { !it.isCompleted })
            input.value = neu
            val frisch = ausgabe(neu, 1, true)
            assertTrue(frisch.ergebnis!!.lager.isSuccess)
            assertEquals(1L, weiter.count)
            weiter.countDown()
            withTimeout(10000) { alteJobs.forEach { it.join() } }
            assertTrue(alteJobs.all { it.isCompleted && it.isCancelled })
            assertEquals(1, gelesen.get())
            tick = 2
            assertTrue(frisch.ergebnis === ausgabe(neu, 2, true).ergebnis)
            val andererSpieler = BauplanQuelle(s.copy(aktiverSpieler = bert,
                zugStatus = s.zugStatus!!.copy(spieler = bert)), neu.auftraege)
            input.value = andererSpieler
            assertFalse(ausgabe(andererSpieler, 2, false).ergebnis!!.istAktuell(andererSpieler))
            assertTrue(ausgabe(andererSpieler, 2, true).ergebnis!!.lager.isFailure)
            val ohne = BauplanQuelle(andererSpieler.zustand, emptyList())
            input.value = ohne
            val fertig = ausgabe(ohne, 2, true).ergebnis!!
            assertTrue(fertig.kosten.isEmpty())
            assertTrue(fertig.projektion.getOrThrow() === andererSpieler.zustand)
        } finally {
            weiter.countDown(); composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }
}
