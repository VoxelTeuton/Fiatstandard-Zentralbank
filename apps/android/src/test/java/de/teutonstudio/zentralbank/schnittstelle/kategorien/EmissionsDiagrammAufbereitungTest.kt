package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap

class EmissionsDiagrammAufbereitungTest {
    private val namen = List(7) { "Spieler $it" }
    private data class Eingabe(val id: Int, val anleihen: List<EmissionsAnleihe>, val runden: List<Runde>,
        val spieler: List<String>, val zins: Float = 3f, val ende: Int = 10005,
        val zeitpunkt: SpielZeitpunkt = SpielZeitpunkt(500, 2, 7))
    private data class Ausgabe(val eingabe: Eingabe, val daten: AufbereitetesEmissionsDiagramm?)
    private fun linien(modell: LineCartesianLayerModel) = modell.series.map { reihe -> reihe.map { it.x to it.y } }
    private fun pruefen(eingabe: Eingabe, daten: AufbereitetesEmissionsDiagramm) {
        val personen = eingabe.spieler.distinct().associateWith { Spieler(it, emptyMap()) }
        val erwartet = eingabe.anleihen.sortedWith(compareBy<EmissionsAnleihe> { it.emittiert }
            .thenBy { eingabe.spieler.indexOf(it.schuldiger).takeIf { it >= 0 } ?: eingabe.spieler.size }
            .thenBy { it.nennwert.toIntOderNull() }).filter { it.schuldiger in eingabe.spieler }.map { kredit ->
                EmissionsBalken(eingabe.zeitpunkt.xNachZug(kredit.emittiert, eingabe.spieler.indexOf(kredit.schuldiger)),
                    Anleihe(personen.getValue(kredit.schuldiger), kredit.nennwert, kredit.kupon, 1).erhalteZinssatz(), kredit.schuldiger)
            }
        assertEquals(erwartet, daten.balken)
        assertEquals(erwartet.map { it.schuldiger }.toSet(), daten.emittenten)
        val saeulen = daten.modell.models.filterIsInstance<ColumnCartesianLayerModel>()
        if (erwartet.isEmpty()) assertTrue(saeulen.isEmpty()) else {
            assertEquals(erwartet.map { listOf(it.x to it.zins.toDouble()) },
                saeulen.single().series.map { reihe -> reihe.map { it.x to it.y } })
        }
        val historisch = eingabe.runden.groupBy { it.index }.mapValues { it.value.first().leitzinssatz }
        val werte = List(eingabe.ende + 1) { historisch[it] ?: eingabe.zins }
        val referenz = LineCartesianLayerModel.build {
            seriesMitGepunkteterAktuellerRunde(x = werte.indices.toList(), y = werte, zeitpunkt = eingabe.zeitpunkt)
        }
        assertEquals(linien(referenz), linien(daten.modell.models.filterIsInstance<LineCartesianLayerModel>().single()))
    }

    @Test fun echteModelleMitZwanzigtausendEmissionenBehaltenAlleBalkenUndZinswerte() = runBlocking {
        val roh = List(20000) { index -> EmissionsAnleihe(index * 37 % 10000,
            if (index % 97 == 0) "unbekannt" else namen[index % 7],
            (100 + index % 1000).toZahlungsmittel(), (index % 23).toZahlungsmittel()) }
        val rohRunden = List(10000) { Runde(it, (it % 9 - 2).toFloat()) }
        val lesen = AtomicInteger()
        val hashes = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<Thread>()
        val gezaehlt = object : AbstractList<EmissionsAnleihe>() {
            override val size get() = roh.size
            override fun get(index: Int): EmissionsAnleihe { lesen.incrementAndGet(); threads += Thread.currentThread(); return roh[index] }
            override fun hashCode(): Int { hashes.incrementAndGet(); return super.hashCode() }
        }
        val input = mutableStateOf(Eingabe(0, gezaehlt, rohRunden, namen))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        val uiThread = Thread.currentThread()
        suspend fun ausgabe(id: Int, geladen: Boolean): AufbereitetesEmissionsDiagramm? = withTimeout(20000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.eingabe.id == id && (wert.daten != null) == geladen) return@withTimeout wert.daten
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberEmissionsDiagramm(eingabe.anleihen, eingabe.runden, eingabe.spieler,
                    eingabe.zins, eingabe.ende, eingabe.zeitpunkt).value
                SideEffect { ausgaben.trySend(Ausgabe(eingabe, daten)) }
            }
            assertNull(ausgabe(0, false))
            val erste = requireNotNull(ausgabe(0, true))
            pruefen(input.value.copy(anleihen = roh), erste)
            assertEquals(20000, lesen.get())
            assertFalse(threads.contains(uiThread))
            repeat(20) { index ->
                input.value = input.value.copy(id = index + 1)
                assertSame(erste, ausgabe(index + 1, true))
            }
            assertEquals(20000, lesen.get())
            val varianten = listOf(
                Eingabe(21, roh.takeLast(10), listOf(Runde(1, 2f), Runde(1, 9f)), namen.reversed(), 7f, 20, SpielZeitpunkt(1, 6, 7)),
                Eingabe(22, emptyList(), emptyList(), namen, 0f, 0, SpielZeitpunkt(0, 0, 7)),
                Eingabe(23, roh.take(3), rohRunden, listOf("unbekannt"), 4f, 10001, SpielZeitpunkt(9999, 0, 1)),
            )
            for (variante in varianten) {
                input.value = variante
                assertNull(ausgabe(variante.id, false))
                pruefen(variante, requireNotNull(ausgabe(variante.id, true)))
            }
            repeat(10) { index ->
                input.value = Eingabe(30 + index, gezaehlt, rohRunden, namen, index.toFloat(), 10005,
                    SpielZeitpunkt(700 + index, index % 7, 7))
                Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); yield()
            }
            pruefen(input.value.copy(anleihen = roh), requireNotNull(ausgabe(39, true)))
            assertEquals(0, hashes.get())
            pruefen(Eingabe(0, roh, rohRunden, namen), erste)
        } finally {
            composition.dispose(); recomposer.close(); runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }

    @Test fun abbruchBeendetDieVorbereitungVorSortierungUndModellaufbau() = runBlocking {
        var gelesen = 0
        lateinit var arbeit: Deferred<AufbereitetesEmissionsDiagramm>
        val kredite = object : AbstractList<EmissionsAnleihe>() {
            override val size = 20000
            override fun get(index: Int): EmissionsAnleihe {
                gelesen++
                if (index == 19) arbeit.cancel()
                return EmissionsAnleihe(0, namen.first(), 100.toZahlungsmittel(), 2.toZahlungsmittel())
            }
        }
        arbeit = async(Dispatchers.Default, start = CoroutineStart.LAZY) {
            emissionsDiagrammAufbereiten(kredite, emptyList(), namen, 2f, 10000, SpielZeitpunkt(0, 0, 7))
        }
        arbeit.start()
        try { arbeit.await(); fail("Abgebrochener Auftrag darf kein Modell liefern") }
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
