package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap
import kotlin.system.measureNanoTime

class VerwaltungsAnleihenIndexTest {
    private fun daten() = List(20000) { index -> VerwaltungsAnleihe("Spieler ${index % 7}",
        when (index % 10) { 0 -> 0; 1 -> -1; 2 -> 1; 3 -> 2; 4 -> 3; 5 -> 6; else -> 7 + index % 200 },
        index * 37 % 10000 - 50) }
    private fun referenz(alle: List<VerwaltungsAnleihe>, spieler: String, runde: Int): List<Int> {
        val aktiv = alle.filter { it.schuldiger == spieler && it.faelligkeit >= runde }
        return listOf(aktiv.count { it.laufzeit in 1..2 }, aktiv.count { it.laufzeit in 3..6 }, aktiv.count { it.laufzeit >= 7 })
    }

    @Test fun zwanzigtausendAnleihenUndZehntausendRundenabfragenEntsprechenDerReferenz() = runBlocking {
        val alle = daten()
        var erwartet = emptyList<List<Int>>()
        val referenzZeit = measureNanoTime { erwartet = List(10000) { referenz(alle, "Spieler ${it % 7}", it - 50) } }
        lateinit var index: VerwaltungsAnleihenIndex
        val indexZeit = measureNanoTime { index = verwaltungsAnleihenIndex(alle) }
        var erhalten = emptyList<List<Int>>()
        val abfrageZeit = measureNanoTime { erhalten = List(10000) { index.anzahl("Spieler ${it % 7}", it - 50) } }
        assertEquals(erwartet, erhalten)
        assertEquals(listOf(0, 0, 0), index.anzahl("unbekannt", 0))
        for (grenze in listOf(Int.MIN_VALUE, -50, 0, 9949, 9950, Int.MAX_VALUE)) {
            assertEquals(referenz(alle, "Spieler 0", grenze), index.anzahl("Spieler 0", grenze))
        }
        val doppelt = listOf(VerwaltungsAnleihe("A", 1, 2), VerwaltungsAnleihe("A", 2, 2), VerwaltungsAnleihe("A", 6, 2),
            VerwaltungsAnleihe("A", 7, 3), VerwaltungsAnleihe("A", Int.MAX_VALUE, Int.MIN_VALUE))
        val rand = verwaltungsAnleihenIndex(doppelt)
        for (runde in listOf(Int.MIN_VALUE, 1, 2, 3, 4, Int.MAX_VALUE)) assertEquals(referenz(doppelt, "A", runde), rand.anzahl("A", runde))
        println("VERWALTUNGS_INDEX anleihen=20000 abfragen=10000 referenz_ms=${referenzZeit / 1e6} index_ms=${indexZeit / 1e6} abfragen_ms=${abfrageZeit / 1e6}")
    }

    private data class Eingabe(val marker: Int, val anleihen: List<VerwaltungsAnleihe>, val spieler: String = "Spieler 0", val runde: Int = 0)
    private data class Ausgabe(val eingabe: Eingabe, val index: VerwaltungsAnleihenIndex?, val anzahl: List<Int>?)
    @Test fun echteKompositionenVerwendenDenIndexBeiSpielerUndRundenwechselnWeiter() = runBlocking {
        val roh = daten()
        val lesen = AtomicInteger()
        val hashes = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<Thread>()
        val gezaehlt = object : AbstractList<VerwaltungsAnleihe>() {
            override val size get() = roh.size
            override fun get(index: Int): VerwaltungsAnleihe { lesen.incrementAndGet(); threads += Thread.currentThread(); return roh[index] }
            override fun hashCode(): Int { hashes.incrementAndGet(); return super.hashCode() }
        }
        val input = mutableStateOf(Eingabe(0, gezaehlt))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        val uiThread = Thread.currentThread()
        suspend fun ausgabe(marker: Int, geladen: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.eingabe.marker == marker && (wert.index != null) == geladen) return@withTimeout wert
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val index = rememberVerwaltungsAnleihenIndex(eingabe.anleihen).value
                val anzahl = index?.anzahl(eingabe.spieler, eingabe.runde)
                SideEffect { ausgaben.trySend(Ausgabe(eingabe, index, anzahl)) }
            }
            assertNull(ausgabe(0, false).anzahl)
            val erste = ausgabe(0, true)
            assertEquals(referenz(roh, "Spieler 0", 0), erste.anzahl)
            assertFalse(threads.contains(uiThread))
            repeat(60) { index ->
                input.value = Eingabe(index + 1, gezaehlt, "Spieler ${index % 7}", index * 100)
                val wert = ausgabe(index + 1, true)
                assertSame(erste.index, wert.index)
                assertEquals(referenz(roh, wert.eingabe.spieler, wert.eingabe.runde), wert.anzahl)
            }
            assertEquals(20000, lesen.get())
            val neu = roh + VerwaltungsAnleihe("Spieler 0", 2, Int.MAX_VALUE)
            input.value = Eingabe(61, neu)
            assertNull(ausgabe(61, false).anzahl)
            assertEquals(referenz(neu, "Spieler 0", 0), ausgabe(61, true).anzahl)
            assertEquals(referenz(roh, "Spieler 0", 0), erste.index!!.anzahl("Spieler 0", 0))
            input.value = Eingabe(62, emptyList())
            assertNull(ausgabe(62, false).anzahl)
            assertEquals(listOf(0, 0, 0), ausgabe(62, true).anzahl)
            assertEquals(0, hashes.get())
        } finally {
            composition.dispose(); recomposer.close(); runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }

    @Test fun abbruchStopptDenIndexaufbau() = runBlocking {
        var gelesen = 0
        lateinit var arbeit: Deferred<VerwaltungsAnleihenIndex>
        val anleihen = object : AbstractList<VerwaltungsAnleihe>() {
            override val size = 20000
            override fun get(index: Int): VerwaltungsAnleihe {
                gelesen++
                if (index == 19) arbeit.cancel()
                return VerwaltungsAnleihe("A", 1, index)
            }
        }
        arbeit = async(Dispatchers.Default, start = CoroutineStart.LAZY) { verwaltungsAnleihenIndex(anleihen) }
        arbeit.start()
        try { arbeit.await(); fail("Abgebrochener Index darf kein Ergebnis liefern") }
        catch (_: CancellationException) { assertTrue(arbeit.isCancelled); assertEquals(20, gelesen) }
    }
    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
