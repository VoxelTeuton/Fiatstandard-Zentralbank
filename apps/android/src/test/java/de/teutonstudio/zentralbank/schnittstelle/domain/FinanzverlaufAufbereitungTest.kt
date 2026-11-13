package de.teutonstudio.zentralbank.schnittstelle.domain

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class FinanzverlaufAufbereitungTest {
    private data class Eingabe(val marker: Int, val historie: List<SpielZustand>)
    private data class Ausgabe(val marker: Int, val daten: List<SpielerFinanzstand>?)

    @Test fun grosseFachhistorieLaeuftAusserhalbDerKompositionUndVeralteteErgebnisseWerdenVerworfen() = runBlocking {
        val spieler = List(7) { Spieler(SpielerId("S$it"), "Spieler $it", geldkonto = Geld.mark(100 + it.toLong())) }
        val kredite = List(10000) { index -> Anleihe(AnleiheId("A$index"), spieler[index % 7].id,
            Geld.mark(100 + index.toLong()), 500, 12, geleisteteZinszahlungen = index % 13) }
        val bankIds = kredite.filterIndexed { index, _ -> index % 2 == 0 }.map { it.id }.toSet()
        val zustand = SpielZustand(spieler = spieler, anleihen = kredite.associateBy { it.id }, bankAnleihen = bankIds.toList(),
            auslandskonto = Geld.mark(123), bankkonto = Geld.mark(456))
        val roh = List(100) { zustand.copy(rundenzähler = it) }
        var hashes = 0
        val gross = object : AbstractList<SpielZustand>() {
            override val size get() = roh.size
            override fun get(index: Int) = roh[index]
            override fun hashCode(): Int { hashes++; return super.hashCode() }
        }
        val klein = roh.takeLast(2)
        val alteFreigabe = CompletableDeferred<Unit>()
        val neueFreigabe = CompletableDeferred<Unit>()
        val alteFertig = CompletableDeferred<Unit>()
        val aufrufe = AtomicInteger()
        val gestartet = Channel<Pair<Int, Thread>>(Channel.UNLIMITED)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        val input = mutableStateOf(Eingabe(0, gross))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val kompositionsThread = Thread.currentThread()
        var letzte: Ausgabe? = null
        suspend fun ausgabe(marker: Int, geladen: Boolean): List<SpielerFinanzstand>? = withTimeout(15000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.marker == marker && (wert.daten != null) == geladen) return@withTimeout wert.daten
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        suspend fun start(): Pair<Int, Thread> = withTimeout(15000) { gestartet.receive() }
        fun pruefen(daten: List<SpielerFinanzstand>, erwartet: List<SpielZustand>) {
            assertEquals(erwartet.map { it.rundenzähler }, daten.map { it.runde })
            val schulden = spieler.associate { mensch -> mensch.id to kredite.filter { it.emittent == mensch.id }
                .fold(Geld.NULL) { summe, kredit -> summe + kredit.nennwert + AnleihenAuswertung.zinszahlung(kredit) *
                    (kredit.laufzeitRunden - kredit.geleisteteZinszahlungen).coerceAtLeast(0) } }
            val bank = spieler.associate { mensch -> mensch.id to kredite.filter { it.emittent == mensch.id && it.id in bankIds }
                .fold(Geld.NULL) { summe, kredit -> summe + kredit.nennwert + AnleihenAuswertung.zinszahlung(kredit) *
                    (kredit.laufzeitRunden - kredit.geleisteteZinszahlungen).coerceAtLeast(0) } }
            daten.forEach { stand ->
                assertEquals(schulden, stand.schulden)
                assertEquals(bank, stand.bankschulden)
                assertEquals(spieler.associate { it.id to it.geldkonto }, stand.geld)
                assertEquals(spieler.associate { it.id to Geld.NULL }, stand.marktwert)
                assertEquals(Geld.mark(123), stand.auslandskonto)
                assertEquals(Geld.mark(456), stand.bankkonto)
            }
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberFachFinanzverlauf(eingabe.historie) { historie ->
                    val nummer = aufrufe.incrementAndGet()
                    gestartet.trySend(historie.size to Thread.currentThread())
                    if (nummer == 1) {
                        // Eine bereits laufende, nicht kooperative Berechnung darf
                        // nach dem Historienwechsel keine Daten mehr veröffentlichen.
                        withContext(NonCancellable) {
                            alteFreigabe.await()
                            historie.zuSpielerFinanzverlauf().also { alteFertig.complete(Unit) }
                        }
                    } else {
                        if (nummer == 2) neueFreigabe.await()
                        fachFinanzverlaufBerechnen(historie)
                    }
                }.value
                SideEffect { Ausgabe(eingabe.marker, daten).also { letzte = it; ausgaben.trySend(it) } }
            }
            assertNull(ausgabe(0, false))
            assertNotSame(kompositionsThread, start().second)
            // Eine blockierte Datenberechnung blockiert keine weitere Komposition.
            input.value = input.value.copy(marker = 1)
            assertNull(ausgabe(1, false))
            assertEquals(1, aufrufe.get())
            input.value = Eingabe(2, klein)
            assertNull(ausgabe(2, false))
            assertEquals(2, start().first)
            neueFreigabe.complete(Unit)
            val neu = requireNotNull(ausgabe(2, true))
            pruefen(neu, klein)
            alteFreigabe.complete(Unit)
            withTimeout(15000) { alteFertig.await() }
            recomposer.awaitIdle()
            assertEquals(2, letzte!!.marker)
            assertSame(neu, letzte!!.daten)
            repeat(60) { index ->
                input.value = input.value.copy(marker = 3 + index)
                assertSame(neu, ausgabe(3 + index, true))
            }
            assertEquals(2, aufrufe.get())
            input.value = Eingabe(63, emptyList())
            assertNull(ausgabe(63, false))
            assertTrue(requireNotNull(ausgabe(63, true)).isEmpty())
            assertEquals(0, start().first)
            input.value = Eingabe(64, gross)
            assertNull(ausgabe(64, false))
            assertEquals(100, start().first)
            pruefen(requireNotNull(ausgabe(64, true)), roh)
            assertEquals(4, aufrufe.get())
            assertEquals(0, hashes)
            pruefen(neu, klein)
        } finally {
            alteFreigabe.complete(Unit); neueFreigabe.complete(Unit)
            composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin()
            gestartet.close(); ausgaben.close()
        }
    }

    @Test fun abgebrocheneBerechnungBrichtZwischenHistorischenRundenAb() = runBlocking {
        var gelesen = 0
        lateinit var arbeit: Deferred<List<SpielerFinanzstand>>
        val historie = object : AbstractList<SpielZustand>() {
            override val size = 20000
            override fun get(index: Int): SpielZustand {
                gelesen++
                if (index == 19) arbeit.cancel()
                return SpielZustand(spieler = emptyList(), rundenzähler = index)
            }
        }
        arbeit = async(Dispatchers.Default, start = CoroutineStart.LAZY) { fachFinanzverlaufBerechnen(historie) }
        arbeit.start()
        try {
            arbeit.await()
            fail("Abgebrochener Verlauf darf kein Ergebnis liefern")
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
