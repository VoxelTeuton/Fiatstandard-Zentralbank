package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class WlanPreisAufbereitungTest {
    private data class Eingabe(val id: Int, val historie: List<PreisSnapshotBeobachtung>, val rohstoff: Rohstoff, val basis: Long)
    private data class Ausgabe(val eingabe: Eingabe, val reihen: Map<Rohstoff, WlanDiagrammReihe>?, val modell: CartesianChartModel?)
    private fun historie(basis: Long) = List(10000) { index -> PreisSnapshotBeobachtung(PreisZeitpunkt(index, 0, 7, index + 1L),
        Rohstoff.entries.map { RohstoffPreisBeobachtung(it, Geld.mark(basis + index + it.ordinal)) }) }

    @Test fun echteComposeProducerVerwerfenAlteHistorienUndModellAuswahlen() = runBlocking {
        val historieHashes = AtomicInteger()
        val reihenHashes = AtomicInteger()
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch {
            while (isActive) {
                Snapshot.notifyObjectsInitialized()
                Snapshot.sendApplyNotifications()
                clock.sendFrame(System.nanoTime())
                delay(1)
            }
        }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        val input = mutableStateOf(Eingabe(0, GezaehlteListe(historie(0), historieHashes), Rohstoff.BRETTER, 0))
        try {
            composition.setContent {
                val eingabe = input.value
                val reihen = rememberWlanPreisReihen(eingabe.historie).value
                val auswahl = remember(reihen, eingabe.rohstoff) { GezaehlteListe(listOfNotNull(reihen?.get(eingabe.rohstoff)), reihenHashes) }
                // Während der Komposition lesen: Ein erst im SideEffect gelesener State
                // registriert keine Beobachtung und würde den Test nicht rekomponieren.
                val modell = rememberWlanDiagrammModell(auswahl).value
                SideEffect { ausgaben.trySend(Ausgabe(eingabe, reihen, modell)) }
            }
            suspend fun fertig(id: Int): Ausgabe = withTimeout(15000) {
                var erstes = true
                while (true) {
                    val ausgabe = ausgaben.receive()
                    ausgabe.reihen?.let {
                        assertEquals(10000, it.getValue(Rohstoff.BRETTER).x.size)
                        assertEquals(ausgabe.eingabe.basis + Rohstoff.BRETTER.ordinal.toDouble(), it.getValue(Rohstoff.BRETTER).y.first(), 0.0)
                    }
                    ausgabe.modell?.let {
                        val linien = it.models.single() as LineCartesianLayerModel
                        assertEquals(ausgabe.eingabe.basis + ausgabe.eingabe.rohstoff.ordinal.toDouble(), linien.series.first().first().y, 0.0)
                        assertEquals(2, linien.series.size)
                        assertEquals(10001, linien.series.sumOf { serie -> serie.size })
                    }
                    if (ausgabe.eingabe.id == id) {
                        if (erstes) { assertNull(ausgabe.modell); erstes = false }
                        if (ausgabe.modell != null) return@withTimeout ausgabe
                    }
                }
                @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
            }
            val erste = fertig(0)
            input.value = input.value.copy(id = 1, rohstoff = Rohstoff.KOHLE)
            val gefiltert = fertig(1)
            assertSame(erste.reihen, gefiltert.reihen)
            assertNotSame(erste.modell, gefiltert.modell)
            input.value = Eingabe(2, historie(100000), Rohstoff.KOHLE, 100000)
            val neu = fertig(2)
            assertNotSame(erste.reihen, neu.reihen)
            repeat(10) { index ->
                val basis = 200000L + index * 10000
                input.value = Eingabe(index + 3, historie(basis), Rohstoff.BRETTER, basis)
                Snapshot.sendApplyNotifications()
                clock.sendFrame(System.nanoTime())
                yield()
            }
            val zuletzt = fertig(12)
            assertEquals(290000L, zuletzt.eingabe.basis)
            println("COMPOSE_DATEN_HASHES preisHistorie=${historieHashes.get()} diagrammReihen=${reihenHashes.get()}")
            assertEquals(0, historieHashes.get())
            assertEquals(0, reihenHashes.get())
        } finally {
            composition.dispose()
            recomposer.close()
            runner.cancelAndJoin()
            frames.cancelAndJoin()
            ausgaben.close()
        }
    }

    @Test fun bilanzProducerMitZehntausendRundenUndGezaehltenHistorienHashes() = runBlocking {
        val hashes = AtomicInteger()
        val daten = GezaehlteListe(List(10000) { index -> AussenhandelsBilanzBeobachtung(index,
            Rohstoff.entries.map { RohstoffBilanzBeobachtung(it, Geld.mark(index + 1L), index) }) }, hashes)
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ergebnisse = Channel<WlanBilanzReihen>(Channel.UNLIMITED)
        try {
            composition.setContent {
                val reihen = rememberWlanBilanzReihen(daten).value
                SideEffect { reihen?.let { ergebnisse.trySend(it) } }
            }
            val fertig = withTimeout(10000) { ergebnisse.receive() }
            assertEquals(10000, fertig.geld.getValue(Rohstoff.BRETTER).x.size)
            assertEquals(10000, fertig.mengen.getValue(Rohstoff.BRETTER).y.size)
            println("COMPOSE_DATEN_HASHES bilanzHistorie=${hashes.get()}")
            assertEquals(0, hashes.get())
        } finally {
            composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin(); ergebnisse.close()
        }
    }

    private class GezaehlteListe<T>(private val daten: List<T>, private val hashes: AtomicInteger) : AbstractList<T>() {
        override val size get() = daten.size
        override fun get(index: Int): T = daten[index]
        override fun hashCode(): Int { hashes.incrementAndGet(); return super.hashCode() }
    }

    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
