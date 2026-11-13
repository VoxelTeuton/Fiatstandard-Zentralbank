package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import io.github.sceneview.math.Position
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class BeweglicheTruppenIndexTest {
    private data class Eingabe(val marker: Int, val ziele: Map<String, BauwerkHoverZiel>, val ids: Set<String>)
    private data class Ausgabe(val marker: Int, val daten: Map<String, List<String>>)
    @Test fun tausendZieleMitZwanzigtausendIdsBleibenBeiUnveraenderterAuswahlGepuffert() = runBlocking {
        var gelesen = 0
        var hashes = 0
        val roh = List(1000) { ziel -> List(20) { "t$ziel-$it" } }
        val ziele = roh.mapIndexed { index, ids ->
            val gezaehlt = object : AbstractList<String>() {
                override val size get() = ids.size
                override fun get(index: Int): String { gelesen++; return ids[index] }
                override fun hashCode(): Int { hashes++; return super.hashCode() }
            }
            "z$index" to BauwerkHoverZiel("z$index", SpielObjektTyp("Objekt $index", Color.Blue, SpielObjektForm.HAUPTBAHNHOF),
                Position(), Position(), .1f, 0, Position(), objektIds = gezaehlt)
        }.toMap()
        val beweglich = roh.flatten().filter { it.substringAfter('-').toInt() % 2 == 0 }.toSet()
        val erwartet = roh.mapIndexed { index, ids -> "z$index" to ids.filter { it in beweglich } }.toMap()
        val input = mutableStateOf(Eingabe(0, ziele, beweglich))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(marker: Int): Map<String, List<String>> = withTimeout(10000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.marker == marker) return@withTimeout wert.daten
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberBeweglicheTruppenNachZiel(eingabe.ziele, eingabe.ids)
                SideEffect { ausgaben.trySend(Ausgabe(eingabe.marker, daten)) }
            }
            val erste = ausgabe(0)
            assertEquals(erwartet, erste)
            assertEquals(20000, gelesen)
            repeat(60) { index ->
                input.value = input.value.copy(marker = index + 1)
                assertSame(erste, ausgabe(index + 1))
            }
            assertEquals(20000, gelesen)
            input.value = Eingabe(61, ziele, beweglich - "t0-0")
            val reduziert = ausgabe(61)
            assertEquals(erwartet.getValue("z0").drop(1), reduziert.getValue("z0"))
            assertEquals(erwartet, erste)
            input.value = Eingabe(62, ziele - "z0", beweglich)
            val entfernt = ausgabe(62)
            assertFalse(entfernt.containsKey("z0"))
            assertEquals(999, entfernt.size)
            val vorher = gelesen
            input.value = Eingabe(63, ziele, emptySet())
            assertTrue(ausgabe(63).values.all { it.isEmpty() })
            assertEquals(vorher, gelesen)
            val neuesZiel = ziele.getValue("z0").copy(objektIds = listOf("neu-b", "neu-a", "neu-b"))
            input.value = Eingabe(64, mapOf("z0" to neuesZiel), setOf("neu-b"))
            assertEquals(mapOf("z0" to listOf("neu-b", "neu-b")), ausgabe(64))
            assertEquals(0, hashes)
        } finally {
            composition.dispose(); recomposer.close(); runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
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
