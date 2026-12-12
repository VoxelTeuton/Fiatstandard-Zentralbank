package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class KartenAuswahlVorbereitungTest {
    private fun basis(radius: Int): Spielbrett3DModell {
        val hex = KartenHexagon(radius = radius)
        return Spielkarte(id = "auswahl-worker", name = "Auswahl", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }).zu3DModell()
    }

    @Test fun grosseAuswahlmodelleBehaltenWerteUndPruefenGelaendeNurAufWorker() = runBlocking {
        val roh = basis(32)
        val ui = Thread.currentThread()
        val uiLesen = AtomicInteger()
        val workerLesen = AtomicInteger()
        val verfolgt = roh.copy(auflagen = object : AbstractList<DreieckAuflage>() {
            override val size get() = roh.auflagen.size
            override fun get(index: Int): DreieckAuflage {
                if (Thread.currentThread() === ui) uiLesen.incrementAndGet() else workerLesen.incrementAndGet()
                return roh.auflagen[index]
            }
        })
        val feld = roh.auflagen.first().position.zuKartenFeld()
        val orte = listOf(null, KartenOrt.Feld(feld), KartenOrt.Ecke(feld.ecken().first()), KartenOrt.Kante(feld.kanten().first()))
        uiLesen.set(0)
        verfolgt.mitKartenAuswahl(orte[1])
        val vorher = uiLesen.get()
        assertTrue(vorher >= 6144)
        uiLesen.set(0); workerLesen.set(0)
        for (ort in orte) {
            val quelle = KartenAuswahlQuelle(verfolgt, ort)
            val neu = bereiteKartenAuswahlVor(quelle)
            assertTrue(neu.quelle === quelle)
            assertTrue(neu.modell!!.auflagen === verfolgt.auflagen)
            withContext(Dispatchers.Default) { assertEquals(roh.mitKartenAuswahl(ort), neu.modell) }
            val vorSchluesseln = workerLesen.get()
            repeat(1000) {
                val gleich = KartenAuswahlQuelle(verfolgt, ort)
                assertEquals(quelle, gleich); assertEquals(quelle.hashCode(), gleich.hashCode())
            }
            assertEquals(vorSchluesseln, workerLesen.get())
        }
        assertEquals(0, uiLesen.get())
        assertTrue(workerLesen.get() >= 3 * 6144 * 2)
        assertNull(bereiteKartenAuswahlVor(KartenAuswahlQuelle(null, orte[1])).modell)
        assertTrue(verfolgt === bereiteKartenAuswahlVor(KartenAuswahlQuelle(verfolgt, null)).modell)
        println("AUSWAHL_VORBEREITUNG felder=6144 typen=3 vorher_ui_lesezugriffe=$vorher nachher_ui_lesezugriffe=${uiLesen.get()} worker_lesezugriffe=${workerLesen.get()}")
    }

    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
    private data class Ausgabe(val quelle: KartenAuswahlQuelle, val tick: Int, val modell: Spielbrett3DModell?)

    @Test fun echteCompositionVerwirftAlteAuswahlUndZeigtBeiBasiswechselSofortDieNeueBasis() = runBlocking {
        val roh = basis(3)
        val ui = Thread.currentThread()
        val uiLesen = AtomicInteger()
        val scharf = AtomicBoolean(false)
        val erstes = AtomicBoolean(true)
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val verfolgt = roh.copy(auflagen = object : AbstractList<DreieckAuflage>() {
            override val size get() = roh.auflagen.size
            override fun get(index: Int): DreieckAuflage {
                if (Thread.currentThread() === ui) uiLesen.incrementAndGet()
                if (scharf.get() && erstes.compareAndSet(true, false)) {
                    begonnen.countDown(); check(weiter.await(30, TimeUnit.SECONDS))
                }
                return roh.auflagen[index]
            }
        })
        uiLesen.set(0); scharf.set(true)
        val feld1 = roh.auflagen.first().position.zuKartenFeld()
        val feld2 = roh.auflagen.last().position.zuKartenFeld()
        val alt = KartenAuswahlQuelle(verfolgt, KartenOrt.Feld(feld1))
        val neu = KartenAuswahlQuelle(verfolgt, KartenOrt.Feld(feld2))
        val input = mutableStateOf(alt, referentialEqualityPolicy())
        var tick by mutableIntStateOf(0)
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(q: KartenAuswahlQuelle, marker: Int, fertig: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val a = ausgaben.receive()
                if (a.quelle === q && a.tick == marker && (a.modell !== q.basis) == fertig) return@withTimeout a
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val q = input.value
                val modell = rememberKartenAuswahlModell(q)
                val marker = tick
                SideEffect { ausgaben.trySend(Ausgabe(q, marker, modell)) }
            }
            assertTrue(withContext(Dispatchers.IO) { begonnen.await(10, TimeUnit.SECONDS) })
            tick = 1
            assertTrue(ausgabe(alt, 1, false).modell === verfolgt)
            val alteJobs = requireNotNull(recomposer.effectCoroutineContext[Job]).children.toList()
            assertTrue(alteJobs.any { !it.isCompleted })
            input.value = neu
            val frisch = ausgabe(neu, 1, true)
            assertEquals(feld2.zu3DPosition(), frisch.modell!!.feldObjekte.last().position)
            assertEquals(1L, weiter.count)
            weiter.countDown()
            withTimeout(10000) { alteJobs.forEach { it.join() } }
            assertTrue(alteJobs.all { it.isCompleted && it.isCancelled })
            tick = 2
            assertTrue(frisch.modell === ausgabe(neu, 2, true).modell)
            val neueBasis = withContext(Dispatchers.Default) { verfolgt.copy(zeigeWasserFlaeche = false) }
            val andereBasis = KartenAuswahlQuelle(neueBasis, neu.ort)
            input.value = andereBasis
            val erste = withTimeout(10000) {
                var a = ausgaben.receive()
                while (a.quelle !== andereBasis) a = ausgaben.receive()
                a
            }
            assertTrue("Keine Auswahlkopie der alten Karte einblenden", erste.modell === neueBasis)
            assertFalse(ausgabe(andereBasis, 2, true).modell!!.zeigeWasserFlaeche)
            val keineAuswahl = KartenAuswahlQuelle(neueBasis, null)
            input.value = keineAuswahl
            assertTrue(ausgabe(keineAuswahl, 2, false).modell === neueBasis)
            assertEquals(0, uiLesen.get())
        } finally {
            weiter.countDown(); composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }
}
