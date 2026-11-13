package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class KartenDetailBerechtigungenTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")
    private data class Eingabe(val marker: Int, val belegung: KartenBelegung, val spieler: SpielerId? = SpielerId("Anna"),
        val plan: Boolean = false, val epi: Boolean = true, val auswahl: Boolean = false)
    private data class Ausgabe(val marker: Int, val daten: KartenDetailBerechtigungen)
    private fun referenz(input: Eingabe): KartenDetailBerechtigungen = KartenDetailBerechtigungen(
        if (input.plan || input.epi) input.belegung.ecken.filter { it.besitzer == input.spieler && it.zustand == BauwerkZustand.INTAKT &&
            it.typ in setOf(EckGebaeudeTyp.BAHNHOF, EckGebaeudeTyp.HAFEN) }.map { it.position }.toSet() else emptySet(),
        if (!input.plan && input.epi) input.belegung.seewege.filter { it.besitzer == input.spieler }.map { it.id }.toSet() else emptySet(),
        if (!input.plan && input.epi && !input.auswahl) input.belegung.kriegseinheiten.filter { it.besitzer == input.spieler }.map { it.id }.toSet() else emptySet())

    @Test fun grosseBelegungWirdBeiUnveraenderterPhaseUndAuswahlNichtErneutGelesen() = runBlocking {
        val ecken = List(10000) { i ->
            val status = when { i % 11 == 0 -> BauwerkZustand.ZERSTOERT; i % 13 == 0 -> BauwerkZustand.BELAGERT; else -> BauwerkZustand.INTAKT }
            EckBelegung(KartenEcke(i, i % 3), EckGebaeudeTyp.entries[i % 5],
                if (status == BauwerkZustand.ZERSTOERT) null else if (i % 2 == 0) anna else bernd, status)
        }
        val seewege = List(10000) { SeewegBelegung("s$it", KartenEcke(0, 0), KartenEcke(1, 1),
            if (it % 2 == 0) anna else bernd, FrachtRichtung.A_NACH_B) }
        val kante = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(1, 1))
        val truppen = List(20000) { KriegsEinheitBelegung("t$it", KriegsEinheitTyp.PANZER,
            if (it % 2 == 0) anna else bernd, ort = KartenOrt.Kante(kante)) }
        val lesen = IntArray(3)
        var hashes = 0
        fun <T> zaehlen(werte: List<T>, typ: Int) = object : AbstractList<T>() {
            override val size get() = werte.size
            override fun get(index: Int): T { lesen[typ]++; return werte[index] }
            override fun hashCode(): Int { hashes++; return super.hashCode() }
        }
        val roh = KartenBelegung(ecken = ecken, seewege = seewege, kriegseinheiten = truppen)
        val gezaehlt = roh.copy(ecken = zaehlen(ecken, 0), seewege = zaehlen(seewege, 1), kriegseinheiten = zaehlen(truppen, 2))
        val input = mutableStateOf(Eingabe(0, gezaehlt))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(marker: Int): KartenDetailBerechtigungen = withTimeout(10000) {
            while (true) { val wert = ausgaben.receive(); if (wert.marker == marker) return@withTimeout wert.daten }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberKartenDetailBerechtigungen(eingabe.belegung, eingabe.spieler, eingabe.plan, eingabe.epi, eingabe.auswahl)
                SideEffect { ausgaben.trySend(Ausgabe(eingabe.marker, daten)) }
            }
            val erste = ausgabe(0)
            assertEquals(referenz(Eingabe(0, roh)), erste)
            assertArrayEquals(intArrayOf(10000, 10000, 20000), lesen)
            repeat(60) { i -> input.value = input.value.copy(marker = i + 1); assertSame(erste, ausgabe(i + 1)) }
            assertArrayEquals(intArrayOf(10000, 10000, 20000), lesen)
            input.value = input.value.copy(marker = 61, auswahl = true)
            val gewaehlt = ausgabe(61)
            assertSame(erste.aufwertbareEcken, gewaehlt.aufwertbareEcken)
            assertSame(erste.aenderbareSeewege, gewaehlt.aenderbareSeewege)
            assertTrue(gewaehlt.beweglicheTruppen.isEmpty())
            assertArrayEquals(intArrayOf(10000, 10000, 20000), lesen)
            var marker = 62
            for (plan in listOf(false, true)) for (epi in listOf(false, true)) for (auswahl in listOf(false, true)) {
                for (spieler in listOf(anna, bernd, null)) {
                    val neu = Eingabe(marker++, gezaehlt, spieler, plan, epi, auswahl)
                    input.value = neu
                    assertEquals(referenz(neu.copy(belegung = roh)), ausgabe(neu.marker))
                }
            }
            val vorNull = lesen.copyOf()
            input.value = Eingabe(marker++, gezaehlt, null)
            assertEquals(referenz(Eingabe(0, roh, null)), ausgabe(input.value.marker))
            assertArrayEquals(vorNull, lesen)
            val neu = roh.copy(kriegseinheiten = truppen + truppen.first().copy(id = "neu"))
            input.value = Eingabe(marker++, neu)
            val geaendert = ausgabe(input.value.marker)
            assertEquals(referenz(Eingabe(0, neu)), geaendert)
            assertTrue("neu" in geaendert.beweglicheTruppen)
            assertFalse("neu" in erste.beweglicheTruppen)
            input.value = Eingabe(marker, KartenBelegung())
            assertEquals(KartenDetailBerechtigungen(emptySet(), emptySet(), emptySet()), ausgabe(marker))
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
