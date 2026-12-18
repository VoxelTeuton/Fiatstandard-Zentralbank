package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class PlanAlternativenLadungTest {
    @Test fun callbackWirdNurEinmalAbgenommenUndDieListeAlsSnapshotUebergeben() = runBlocking {
        var antwort: ((List<SpielAktion>) -> Unit)? = null
        val auftrag = async(start = CoroutineStart.UNDISPATCHED) { planAlternativenLaden("p999") { id, ergebnis ->
            assertEquals("p999", id); antwort = ergebnis
        } }
        val original = MutableList<SpielAktion>(2000) { SpielAktion.WarenkorbAendern(mapOf(Rohstoff.BRETTER to it + 1)) }
        antwort!!(original)
        val ergebnis = auftrag.await()
        original.clear()
        antwort!!(emptyList())
        assertEquals(2000, ergebnis.size)
        assertEquals(SpielAktion.WarenkorbAendern(mapOf(Rohstoff.BRETTER to 2000)), ergebnis.last())
        val abgebrochen = async(start = CoroutineStart.UNDISPATCHED) { planAlternativenLaden("p0") { _, callback -> antwort = callback } }
        abgebrochen.cancelAndJoin()
        antwort!!(ergebnis)
        assertTrue(abgebrochen.isCancelled)
    }

    private data class Eingabe(val marker: Int, val plan: PhasenPlan, val id: String?)
    private data class Ausgabe(val marker: Int, val alternativen: List<SpielAktion>?)
    private data class Anfrage(val id: String, val antwort: (List<SpielAktion>) -> Unit)

    @Test fun echteComposeAbnahmeVerwirftAntwortenNachEintragsPlanUndPhasenwechsel() = runBlocking {
        val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Epizug, 0,
            List(1000) { PlanEintrag("p$it", SpielAktion.WarenkorbAendern(mapOf(Rohstoff.BRETTER to 1))) })
        val input = mutableStateOf(Eingabe(0, plan, "p0"))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val anfragen = Channel<Anfrage>(Channel.UNLIMITED)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        var letzte: Ausgabe? = null
        suspend fun ausgabe(marker: Int, geladen: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.marker == marker && (wert.alternativen != null) == geladen) return@withTimeout wert
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        suspend fun anfrage(): Anfrage = withTimeout(10000) { anfragen.receive() }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberPlanAlternativen(eingabe.plan, eingabe.id) { id, callback -> anfragen.trySend(Anfrage(id, callback)) }.value
                SideEffect { Ausgabe(eingabe.marker, daten).also { letzte = it; ausgaben.trySend(it) } }
            }
            val erste = anfrage()
            assertEquals("p0", erste.id)
            ausgabe(0, false)
            input.value = input.value.copy(marker = 1, id = "p999")
            val zweite = anfrage()
            assertEquals("p999", zweite.id)
            ausgabe(1, false)
            input.value = input.value.copy(marker = 2, plan = plan.copy(eintraege = plan.eintraege.drop(1)))
            val dritte = anfrage()
            ausgabe(2, false)
            zweite.antwort(listOf(SpielAktion.ZugBeenden))
            erste.antwort(listOf(SpielAktion.ZugBeenden))
            recomposer.awaitIdle()
            assertNull(letzte!!.alternativen)
            val passend = List(2000) { SpielAktion.WarenkorbAendern(mapOf(Rohstoff.BRETTER to it + 1)) }
            dritte.antwort(passend)
            assertEquals(passend, ausgabe(2, true).alternativen)
            input.value = input.value.copy(marker = 3, id = null)
            ausgabe(3, false)
            input.value = input.value.copy(marker = 4, id = "p999")
            val wieder = anfrage()
            ausgabe(4, false)
            input.value = input.value.copy(marker = 5, plan = plan.copy(phase = ZugPhase.Prozug), id = null)
            ausgabe(5, false)
            wieder.antwort(passend)
            recomposer.awaitIdle()
            assertEquals(5, letzte!!.marker)
            assertNull(letzte!!.alternativen)
            input.value = input.value.copy(marker = 6, id = "entfernt")
            ausgabe(6, false)
            recomposer.awaitIdle()
            assertTrue(anfragen.tryReceive().isFailure)
        } finally {
            composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin()
            anfragen.close(); ausgaben.close()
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
