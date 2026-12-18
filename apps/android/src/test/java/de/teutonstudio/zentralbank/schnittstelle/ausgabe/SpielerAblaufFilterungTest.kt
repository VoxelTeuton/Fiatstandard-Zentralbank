package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.datenbank.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class SpielerAblaufFilterungTest {
    private fun grosseHistorie() = List(20000) { index -> SpielerAblaufEintrag(
        runde = (index * 37 % 2000) - 2,
        art = if (index % 3 == 2) SpielerAblaufArt.ZINSZAHLUNG else SpielerAblaufArt.ROHSTOFFHANDEL,
        spieler = "Anna",
        geschaeftspartner = listOf("Ausland", "Geschäftsbank", "Bernd")[index % 3],
        anzahl = if (index % 3 == 2) null else index + 1,
        rohstoffOderVorgang = listOf("bretter", "lehm", "Zinszahlung")[index % 3],
        preis = (if (index % 2 == 0) index + 1 else -index - 1).toZahlungsmittel(),
        zugPosition = index % 7,
    ) }

    private fun referenz(ablauf: List<SpielerAblaufEintrag>, partner: String?, rohstoff: String?, min: Int): SpielerAblaufFilterung {
        val sach = ablauf.filter { (partner == null || it.geschaeftspartner == partner) &&
            (rohstoff == null || it.rohstoffOderVorgang == rohstoff) }
        val sichtbar = sach.filter { if (min == 0) it.runde >= 0 else it.runde > min }
        val gruppen = sichtbar.groupBy { it.runde }.toMutableMap()
        val max = sach.maxOfOrNull { it.runde }
        if (min > 0 && max != null && min <= max) gruppen.putIfAbsent(min, emptyList())
        return SpielerAblaufFilterung(sichtbar, gruppen.toSortedMap(reverseOrder()),
            sach.filter { it.runde <= min }.fold(Zahlungsmittel()) { summe, eintrag -> summe + eintrag.preis })
    }

    @Test fun zwanzigtausendVorgaengeBehaltenFilterGruppenSaldenUndReihenfolge() {
        val ablauf = grosseHistorie()
        for (partner in listOf(null, "Ausland", "Geschäftsbank", "unbekannt")) {
            for (rohstoff in listOf(null, "bretter", "Zinszahlung", "unbekannt")) {
                val sach = spielerAblaufSachfilter(ablauf, partner, rohstoff)
                for (min in listOf(Int.MIN_VALUE, -2, 0, 1, 998, 1997, 1998, Int.MAX_VALUE)) {
                    val erhalten = spielerAblaufRundenfilter(sach, min)
                    val erwartet = referenz(ablauf, partner, rohstoff, min)
                    assertEquals("$partner / $rohstoff / $min", erwartet, erhalten)
                    assertEquals(erwartet.rundenGruppen.keys.toList(), erhalten.rundenGruppen.keys.toList())
                }
            }
        }
        val alt = spielerAblaufRundenfilter(spielerAblaufSachfilter(ablauf, null, null), 998)
        val neu = ablauf + ablauf.first().copy(runde = 4000, preis = (-123).toZahlungsmittel())
        assertEquals(referenz(ablauf, null, null, 998), alt)
        assertEquals(referenz(neu, null, null, 998), spielerAblaufRundenfilter(spielerAblaufSachfilter(neu, null, null), 998))
        assertEquals(referenz(emptyList(), null, null, 3), spielerAblaufRundenfilter(spielerAblaufSachfilter(emptyList(), null, null), 3))
    }

    private data class Eingabe(val marker: Int, val ablauf: List<SpielerAblaufEintrag>, val partner: String? = null,
        val rohstoff: String? = null, val min: Int = 0)
    private data class Ausgabe(val marker: Int, val daten: SpielerAblaufFilterung)

    @Test fun echteRekompositionenVerwendenFilterungUndLesenBeiRundeneingabenNichtErneutDieQuelle() = runBlocking {
        val roh = grosseHistorie()
        var gelesen = 0
        var hashes = 0
        val gezaehlt = object : AbstractList<SpielerAblaufEintrag>() {
            override val size get() = roh.size
            override fun get(index: Int): SpielerAblaufEintrag { gelesen++; return roh[index] }
            override fun hashCode(): Int { hashes++; return super.hashCode() }
        }
        val input = mutableStateOf(Eingabe(0, gezaehlt))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(marker: Int): SpielerAblaufFilterung = withTimeout(10000) {
            while (true) {
                val wert = ausgaben.receive()
                if (wert.marker == marker) return@withTimeout wert.daten
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val daten = rememberSpielerAblaufFilterung(eingabe.ablauf, eingabe.partner, eingabe.rohstoff, eingabe.min)
                SideEffect { ausgaben.trySend(Ausgabe(eingabe.marker, daten)) }
            }
            val erste = ausgabe(0)
            assertEquals(referenz(roh, null, null, 0), erste)
            assertEquals(20000, gelesen)
            repeat(60) { index ->
                input.value = input.value.copy(marker = index + 1)
                assertSame(erste, ausgabe(index + 1))
            }
            assertEquals(20000, gelesen)
            input.value = input.value.copy(marker = 61, min = 998)
            val runde = ausgabe(61)
            assertEquals(referenz(roh, null, null, 998), runde)
            assertNotSame(erste, runde)
            assertEquals(20000, gelesen)
            input.value = input.value.copy(marker = 62, partner = "Ausland", rohstoff = "bretter")
            assertEquals(referenz(roh, "Ausland", "bretter", 998), ausgabe(62))
            val geaendert = roh + roh.last().copy(runde = 5000, geschaeftspartner = "Ausland", rohstoffOderVorgang = "bretter")
            input.value = input.value.copy(marker = 63, ablauf = geaendert)
            assertEquals(referenz(geaendert, "Ausland", "bretter", 998), ausgabe(63))
            input.value = input.value.copy(marker = 64, ablauf = emptyList())
            assertTrue(ausgabe(64).eintraege.isEmpty())
            assertEquals(referenz(roh, null, null, 0), erste)
            assertEquals(0, hashes)
            println("SPIELER_ABLAUF_FILTERUNG eintraege=20000 wiederholungen=60 quelllesungen_vor_filterwechsel=20000 listenhashes=$hashes")
        } finally {
            composition.dispose(); recomposer.close()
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
