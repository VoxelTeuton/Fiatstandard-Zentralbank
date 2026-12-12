package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SpielStateAbnahmeLastTest {
    private data class Stand(val daten: List<Int>, val marker: Int)
    private data class Ausgabe(val quelle: MutableStateFlow<Stand>, val stand: Stand)
    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    private suspend fun komposition(block: suspend CoroutineScope.(Composition) -> Unit) = coroutineScope {
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        try { block(composition) } finally {
            composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin()
        }
    }

    @Test fun echteComposeAbnahmeLiestKeineGleichenPraefixeAufDemUiThread() = runBlocking {
        val uiThread = Thread.currentThread()
        val uiLesen = AtomicInteger()
        val workerLesen = AtomicInteger()
        fun daten(marker: Int): List<Int> = object : AbstractList<Int>() {
            override val size = 20000
            override fun get(index: Int): Int {
                if (Thread.currentThread() === uiThread) uiLesen.incrementAndGet() else workerLesen.incrementAndGet()
                return if (index == size - 1) marker else index
            }
        }
        val quelle = MutableStateFlow(Stand(daten(0), 0))
        val ausgaben = Channel<Stand>(Channel.UNLIMITED)
        komposition { composition ->
            composition.setContent {
                val stand = quelle.collectAsReferenzState().value
                SideEffect { ausgaben.trySend(stand) }
            }
            assertSame(quelle.value, withTimeout(10000) { ausgaben.receive() })
            for (marker in 1..20) {
                val neu = Stand(daten(marker), marker)
                withContext(Dispatchers.Default) { quelle.value = neu }
                val gesehen = withTimeout(10000) {
                    var wert = ausgaben.receive()
                    while (wert.marker != marker) wert = ausgaben.receive()
                    wert
                }
                assertSame(neu, gesehen)
            }
            assertEquals(1, quelle.subscriptionCount.value)
        }
        withTimeout(10000) { while (quelle.subscriptionCount.value != 0) yield() }
        println("SPIELSTATE_ABNAHME updates=20 listengroesse=20000 ui_lesezugriffe=${uiLesen.get()} worker_lesezugriffe=${workerLesen.get()}")
        assertTrue(workerLesen.get() >= 400000)
        assertEquals(0, uiLesen.get())
        ausgaben.close()
        Unit
    }

    @Test fun nullwerteUndSchnelleAktualisierungenEndenBeimNeuestenSnapshot() = runBlocking {
        val quelle = MutableStateFlow<Stand?>(null)
        val ausgaben = Channel<Stand?>(Channel.UNLIMITED)
        val daten = List(20000) { it }
        komposition { composition ->
            composition.setContent {
                val stand = quelle.collectAsReferenzState().value
                SideEffect { ausgaben.trySend(stand) }
            }
            assertNull(withTimeout(10000) { ausgaben.receive() })
            withContext(Dispatchers.Default) { repeat(200) { quelle.value = Stand(daten, it) } }
            val aktuell = withTimeout(10000) {
                var wert = ausgaben.receive()
                while (wert?.marker != 199) wert = ausgaben.receive()
                wert
            }
            assertSame(quelle.value, aktuell)
            withContext(Dispatchers.Default) { quelle.value = null }
            withTimeout(10000) { while (ausgaben.receive() != null) Unit }
        }
        withTimeout(10000) { while (quelle.subscriptionCount.value != 0) yield() }
        ausgaben.close()
        Unit
    }

    @Test fun quellwechselStartetMitAktuellemWertUndMeldetAlteQuelleAb() = runBlocking {
        val alt = MutableStateFlow(Stand(listOf(1), 0))
        val neu = MutableStateFlow(Stand(listOf(2), 100))
        val input = mutableStateOf(alt, referentialEqualityPolicy())
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        komposition { composition ->
            composition.setContent {
                val quelle = input.value
                val stand = quelle.collectAsReferenzState().value
                SideEffect { ausgaben.trySend(Ausgabe(quelle, stand)) }
            }
            assertSame(alt.value, withTimeout(10000) { ausgaben.receive() }.stand)
            input.value = neu
            val ersteNeue = withTimeout(10000) {
                var wert = ausgaben.receive()
                while (wert.quelle !== neu) wert = ausgaben.receive()
                wert
            }
            assertSame(neu.value, ersteNeue.stand)
            withTimeout(10000) { while (alt.subscriptionCount.value != 0 || neu.subscriptionCount.value != 1) yield() }
            alt.value = Stand(listOf(3), 999)
            neu.value = Stand(listOf(4), 101)
            val gesehen = withTimeout(10000) {
                var wert = ausgaben.receive()
                while (wert.stand.marker != 101) {
                    assertNotEquals(999, wert.stand.marker)
                    wert = ausgaben.receive()
                }
                wert
            }
            assertSame(neu, gesehen.quelle)
            assertSame(neu.value, gesehen.stand)
        }
        withTimeout(10000) { while (alt.subscriptionCount.value != 0 || neu.subscriptionCount.value != 0) yield() }
        ausgaben.close()
        Unit
    }
}
