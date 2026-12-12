package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielui.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import android.os.Looper

class SpielUiVorbereitungLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun verzoegerteAlteAktionenBlockierenDieOberflaecheNichtUndWerdenNachWechselNichtBedienbar() {
        val anna = SpielerId("anna")
        val karte = Spielkarte(id = "vorbereitung-ui", name = "Vorbereitung", hexagon = KartenHexagon(radius = 3))
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = listOf(Spieler(anna, "Anna")), karte = karte), anna)
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val erstes = AtomicBoolean(true)
        val uiLesezugriffe = AtomicInteger()
        val alt = object : AbstractList<SpielAktion>() {
            override val size get() = 10000
            override fun get(index: Int): SpielAktion {
                if (Looper.myLooper() == Looper.getMainLooper()) uiLesezugriffe.incrementAndGet()
                if (erstes.compareAndSet(true, false)) { begonnen.countDown(); check(weiter.await(30, TimeUnit.SECONDS)) }
                return SpielAktion.AnleiheEmittieren(anna, Geld.mark(index.toLong() + 1), 100, 3)
            }
        }
        var ui by mutableStateOf(SpielUiZustand(beobachtung = beobachtung, erlaubteAktionen = alt), referentialEqualityPolicy())
        val ausgewaehlt = mutableListOf<SpielInteraktion>()
        try {
            // Die echte 3D-Szene fordert fortlaufend Frames an. Der Test treibt
            // die Compose-Uhr selbst, statt auf eine ruhende Szene zu warten.
            compose.mainClock.autoAdvance = false
            compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
                SpielUiBildschirm(ui, { ausgewaehlt += it }, globaleAktionenSichtbar = true)
            } }
            assertTrue(begonnen.await(10, TimeUnit.SECONDS))
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText("Spielbrett wird vorbereitet …").assertIsDisplayed()
            compose.onAllNodesWithText("Anleihe emittieren").assertCountEquals(0)
            UiBildzeiten().use { messung ->
                // Gleiche Länge und fast vollständig gleicher Präfix: ein
                // struktureller remember-Schlüssel würde die alte Quelle lesen.
                val frisch = List(10000) { index -> if (index == 9999) SpielAktion.ZugBeenden
                    else SpielAktion.AnleiheEmittieren(anna, Geld.mark(index.toLong() + 1), 100, 3) }
                compose.runOnIdle { ui = ui.copy(revision = 1, erlaubteAktionen = frisch) }
                compose.waitUntil(30000) {
                    compose.mainClock.advanceTimeByFrame()
                    compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(10000)
                compose.onNodeWithText("Zug beenden").assertIsDisplayed().performClick()
                weiter.countDown()
                compose.waitForIdle()
                compose.onNodeWithText("Zug beenden").assertIsDisplayed()
                compose.runOnIdle { assertEquals(listOf(SpielAktion.ZugBeenden), ausgewaehlt.map { it.aktion }) }
                assertEquals("Große Quelllisten dürfen nicht als UI-Schlüssel gelesen werden", 0, uiLesezugriffe.get())
                messung.protokolliere("spielui_10000_aktionen_worker_abbruch_snapshotwechsel")
            }
        } finally { weiter.countDown() }
    }
}
