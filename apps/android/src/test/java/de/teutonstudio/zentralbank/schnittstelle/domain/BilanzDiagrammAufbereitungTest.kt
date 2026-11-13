package de.teutonstudio.zentralbank.schnittstelle.domain

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.datenbank.SpielZeitpunkt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.*

class BilanzDiagrammAufbereitungTest {
    private fun historie() = List(10000) { runde ->
        fun werte(faktor: Long) = (0..6).filter { runde % 29 != 0 || it != 3 }.associate { person ->
            SpielerId("S$person") to Geld.mark((runde + 1L) * (person + 1) * faktor)
        }
        SpielerFinanzstand(runde, werte(if (runde % 2 == 0) 1 else -1), werte(2), werte(3), werte(4),
            Geld.mark(-runde * 3L), Geld.mark(runde * 17L + 9))
    }
    private data class Eingabe(val marker: Int, val historie: List<SpielerFinanzstand>, val spieler: String? = null,
        val reihen: List<Int> = listOf(0, 1, 2, 3), val exponent: Float = 1f,
        val zeitpunkt: SpielZeitpunkt = SpielZeitpunkt(500, 2, 7))
    private data class Ausgabe(val eingabe: Eingabe, val daten: AufbereitetesBilanzDiagramm?)
    private fun punkte(modell: CartesianChartModel) = (modell.models.single() as LineCartesianLayerModel).series.map { serie ->
        serie.map { it.x to it.y }
    }
    private fun referenz(eingabe: Eingabe): Pair<List<List<Pair<Double, Double>>>, Double> {
        val verlauf = eingabe.historie
        if (eingabe.reihen.isEmpty() || verlauf.isEmpty()) {
            return listOf(listOf(0.0 to 0.0, (verlauf.size - 1).coerceAtLeast(1).toDouble() to 0.0)) to 0.0
        }
        val reihen = eingabe.reihen.map { art -> verlauf.map { stand ->
            if (eingabe.spieler == null) when (art) {
                0 -> stand.geld.values.sumOf { it.centWert.toDouble() / 100 }
                1 -> stand.geld.values.sumOf { it.centWert.toDouble() / 100 } + stand.auslandskonto.centWert.toDouble() / 100
                2 -> stand.schulden.values.sumOf { it.centWert.toDouble() / 100 }
                else -> stand.bankkonto.centWert.toDouble() / 100
            } else {
                val map = when (art) { 0 -> stand.geld; 1 -> stand.marktwert; 2 -> stand.schulden; else -> stand.bankschulden }
                (map.entries.firstOrNull { it.key.wert == eingabe.spieler }?.value?.centWert?.toDouble() ?: 0.0) / 100
            }
        } }
        val maximum = reihen.flatten().maxOf { abs(it) }
        val modell = CartesianChartModel(LineCartesianLayerModel.build {
            reihen.forEach { werte ->
                seriesMitGepunkteterAktuellerRunde(x = verlauf.map { it.runde }, y = werte.map { wert ->
                    if (eingabe.exponent <= 1f || maximum <= 0 || wert == 0.0) wert
                    else wert.sign * maximum * (abs(wert) / maximum).pow(1.0 / eingabe.exponent)
                }, zeitpunkt = eingabe.zeitpunkt)
            }
        })
        return punkte(modell) to maximum
    }

    @Test fun echteModelleMitZehntausendRundenBehaltenAllePunkteBeiSpielerFilterUndSkalenwechsel() = runBlocking {
        val roh = historie()
        val gelesen = AtomicInteger()
        val hashes = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<Thread>()
        val gezaehlt = object : AbstractList<SpielerFinanzstand>() {
            override val size get() = roh.size
            override fun get(index: Int): SpielerFinanzstand { gelesen.incrementAndGet(); threads += Thread.currentThread(); return roh[index] }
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
        suspend fun ausgabe(marker: Int, geladen: Boolean): AufbereitetesBilanzDiagramm? = withTimeout(15000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.eingabe.marker == marker && (wert.daten != null) == geladen) return@withTimeout wert.daten
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        fun pruefen(daten: AufbereitetesBilanzDiagramm, eingabe: Eingabe) {
            val erwartet = referenz(eingabe.copy(historie = if (eingabe.historie === gezaehlt) roh else eingabe.historie))
            assertEquals(erwartet.second, daten.maximalbetrag, 0.0)
            assertEquals(erwartet.first, punkte(daten.modell))
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberBilanzDiagramm(eingabe.historie, eingabe.spieler, eingabe.reihen, eingabe.zeitpunkt, eingabe.exponent).value
                SideEffect { ausgaben.trySend(Ausgabe(eingabe, daten)) }
            }
            assertNull(ausgabe(0, false))
            val erste = requireNotNull(ausgabe(0, true))
            pruefen(erste, input.value)
            assertEquals(10000, gelesen.get())
            assertFalse(threads.contains(uiThread))
            repeat(20) { index ->
                input.value = input.value.copy(marker = index + 1)
                assertSame(erste, ausgabe(index + 1, true))
            }
            assertEquals(10000, gelesen.get())
            val varianten = listOf(
                input.value.copy(marker = 21, spieler = "S3"),
                input.value.copy(marker = 22, spieler = "S3", exponent = 5f, reihen = listOf(1, 3)),
                input.value.copy(marker = 23, spieler = "unbekannt", exponent = 3f),
                input.value.copy(marker = 24, reihen = emptyList()),
                input.value.copy(marker = 25, historie = roh.takeLast(2), zeitpunkt = SpielZeitpunkt(9999, 6, 7), exponent = 2f),
                input.value.copy(marker = 26, historie = emptyList()),
            )
            for (variante in varianten) {
                val vorher = gelesen.get()
                input.value = variante
                assertNull(ausgabe(variante.marker, false))
                pruefen(requireNotNull(ausgabe(variante.marker, true)), variante)
                if (variante.reihen.isEmpty()) assertEquals(vorher, gelesen.get())
            }
            repeat(10) { index ->
                input.value = Eingabe(30 + index, gezaehlt, "S${index % 7}", listOf(0, 2), 1f + index % 5,
                    SpielZeitpunkt(700 + index, index % 7, 7))
                Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); yield()
            }
            pruefen(requireNotNull(ausgabe(39, true)), input.value)
            assertEquals(0, hashes.get())
            pruefen(erste, Eingabe(0, roh))
        } finally {
            composition.dispose(); recomposer.close(); runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }
    @Test fun abbruchBeendetDieReihenvorbereitungVorDemVicoModell() = runBlocking {
        var gelesen = 0
        lateinit var arbeit: Deferred<AufbereitetesBilanzDiagramm>
        val leer = SpielerFinanzstand(0, emptyMap(), emptyMap(), emptyMap(), emptyMap(), Geld.NULL, Geld.NULL)
        val verlauf = object : AbstractList<SpielerFinanzstand>() {
            override val size = 20000
            override fun get(index: Int): SpielerFinanzstand {
                gelesen++
                if (index == 19) arbeit.cancel()
                return leer.copy(runde = index)
            }
        }
        arbeit = async(Dispatchers.Default, start = CoroutineStart.LAZY) {
            bilanzDiagrammAufbereiten(verlauf, null, listOf(0, 1, 2, 3), SpielZeitpunkt(0, 0, 7), 1f)
        }
        arbeit.start()
        try {
            arbeit.await()
            fail("Abgebrochene Modellaufbereitung darf kein Ergebnis liefern")
        } catch (_: CancellationException) {
            assertTrue(arbeit.isCancelled)
            assertEquals(20, gelesen)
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
