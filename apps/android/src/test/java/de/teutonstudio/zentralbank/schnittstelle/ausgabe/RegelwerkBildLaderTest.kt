package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

class RegelwerkBildLaderTest {
    @Test fun hundertAuftraegeRendernSeriellUndUeberspringenAbgebrocheneWartende() = runBlocking {
        val aufrufThread = Thread.currentThread()
        val begonnen = CompletableDeferred<Unit>()
        val freigabe = CountDownLatch(1)
        val aktiv = AtomicInteger()
        val maximum = AtomicInteger()
        val aufrufe = ConcurrentLinkedQueue<Int>()
        fun rendern(id: Int): Int {
            assertNotSame(aufrufThread, Thread.currentThread())
            val anzahl = aktiv.incrementAndGet()
            maximum.accumulateAndGet(anzahl, ::maxOf)
            try {
                aufrufe.add(id)
                if (id == -1) { begonnen.complete(Unit); check(freigabe.await(10, TimeUnit.SECONDS)) }
                return id
            } finally { aktiv.decrementAndGet() }
        }
        val erster = async(start = CoroutineStart.UNDISPATCHED) { regelwerkBildRendern { rendern(-1) } }
        try {
            withTimeout(10000) { begonnen.await() }
            val auftraege = List(100) { id -> async(start = CoroutineStart.UNDISPATCHED) { regelwerkBildRendern { rendern(id) } } }
            auftraege.dropLast(1).forEach { it.cancelAndJoin() }
            freigabe.countDown()
            assertEquals(-1, erster.await())
            assertEquals(99, auftraege.last().await())
            assertEquals(listOf(-1, 99), aufrufe.toList())
            assertEquals(1, maximum.get())
            val fehler = runCatching { regelwerkBildRendern<Int> { error("Renderfehler") } }.exceptionOrNull()
            assertEquals("Renderfehler", fehler!!.message)
            assertEquals(7, regelwerkBildRendern { 7 })
        } finally { freigabe.countDown() }
    }

    private data class Eingabe(val marker: Int, val datei: File, val seite: Int, val breite: Int)
    private data class Bild(val datei: File, val seite: Int, val breite: Int)
    private data class Ausgabe(val eingabe: Eingabe, val ergebnis: Result<Bild>?)

    @Test fun echteComposeZustaendeZeigenNachDateiSeitenUndBreitenwechselKeinAltesBild() = runBlocking {
        val begonnen = CompletableDeferred<Unit>()
        val freigabe = CountDownLatch(1)
        val aufrufe = ConcurrentLinkedQueue<Bild>()
        val input = mutableStateOf(Eingabe(0, File("alt.pdf"), 0, 100))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(marker: Int, fertig: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val wert = ausgaben.receive()
                wert.ergebnis?.getOrNull()?.let { assertEquals(Bild(wert.eingabe.datei, wert.eingabe.seite, wert.eingabe.breite), it) }
                if (wert.eingabe.marker == marker && (wert.ergebnis != null) == fertig) return@withTimeout wert
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val bild = rememberRegelwerkBild(eingabe.datei, eingabe.seite, eingabe.breite) { datei, seite, breite ->
                    if (datei.name == "fehler.pdf") error("kaputt")
                    val result = Bild(datei, seite, breite)
                    aufrufe.add(result)
                    if (datei.name == "alt.pdf") { begonnen.complete(Unit); check(freigabe.await(10, TimeUnit.SECONDS)) }
                    result
                }.value
                SideEffect { ausgaben.trySend(Ausgabe(eingabe, bild)) }
            }
            withTimeout(10000) { begonnen.await() }
            ausgabe(0, false)
            input.value = Eingabe(1, File("neu.pdf"), 3, 2200)
            ausgabe(1, false)
            input.value = Eingabe(2, File("neu.pdf"), 4, 1100)
            ausgabe(2, false)
            freigabe.countDown()
            assertEquals(Bild(File("neu.pdf"), 4, 1100), ausgabe(2, true).ergebnis!!.getOrThrow())
            assertEquals(listOf(Bild(File("alt.pdf"), 0, 100), Bild(File("neu.pdf"), 4, 1100)), aufrufe.toList())
            input.value = input.value.copy(marker = 3, breite = 2200)
            ausgabe(3, false); ausgabe(3, true)
            input.value = input.value.copy(marker = 4, datei = File("fehler.pdf"))
            ausgabe(4, false)
            assertEquals("kaputt", ausgabe(4, true).ergebnis!!.exceptionOrNull()!!.message)
        } finally {
            freigabe.countDown(); composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }

    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
