package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.daten.zuordnung.alsSchnellstartSpiel
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.SpielUiZustand
import de.teutonstudio.zentralbank.spielui.WlanPartieHud
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SaldoBauwerkeTest {
    @get:Rule val compose = createComposeRule()

    private val ada = Spieler(SpielerId("Ada"), "Ada", geldkonto = Geld.mark(180),
        bauteile = mapOf(HAUPTBAHNHOF to 1, EISENBAHNLINIE to 5, GROSSBAHNHOF to 1, BAHNHOF to 2,
            GROSSHAFEN to 1, HAFEN to 3,
            GESCHAEFTSBANK to 1, VIEHHOF to 2, ANGLER to 1, FOERSTER to 0))

    @Test fun lokalerSaldoZeigtAlleArtenMitJeEinemSymbolProBauwerk() {
        val bruno = Spieler(SpielerId("Bruno"), "Bruno", geldkonto = Geld.mark(160),
            bauteile = mapOf(HAUPTBAHNHOF to 1, EISENBAHNLINIE to 4, GROSSBAHNHOF to 1,
                FOERSTER to 3, ZIEGELBRENNER to 2, LEHMINE to 2, STAHLFABRIK to 1))
        val clara = Spieler(SpielerId("Clara"), "Clara", geldkonto = Geld.mark(200),
            bauteile = mapOf(HAUPTBAHNHOF to 1, EISENBAHNLINIE to 6, FRACHTSCHIFF to 2,
                GROSSHAFEN to 2, BOHRTURM to 3, RAFFINERIE to 2))
        val start = SpielZustand(spieler = listOf(ada, bruno, clara))
        val spiel = start.alsSchnellstartSpiel()
        val stand = start.copy(spieler = listOf(ada, bruno, clara.copy(bauteile = clara.bauteile + (LAGER to 2))))
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                zeigeSpieler(spiel, stand, konfliktAktionenAktiv = false, onDeclareWar = {}, onDeclarePeace = {})
            }
        }
        compose.onNodeWithTag("saldo-bauwerk:LAGER", true).performScrollTo().assertIsDisplayed()
        for ((typ, anzahl) in listOf(HAFEN to 3, ANGLER to 1, FOERSTER to 3, LAGER to 2)) {
            compose.onAllNodesWithTag("saldo-symbol:${typ.name}", true).assertCountEquals(anzahl)
        }
        compose.onAllNodesWithTag("saldo-bauwerk:HAFEN", true)[0]
            .assertContentDescriptionEquals("Großhafen, 1 Stück, Hafen, 3 Stück")
        compose.onAllNodesWithTag("saldo-bauwerk:BAHNHOF", true)[0]
            .assertContentDescriptionEquals("Hauptbahnhof, 1 Stück, Großbahnhof, 1 Stück, Bahnhof, 2 Stück")
        fun symbol(typ: BauteilTyp) = compose.onAllNodesWithTag("saldo-symbol:${typ.name}", true)[0]
            .fetchSemanticsNode().boundsInRoot
        val bahnhoefe = listOf(HAUPTBAHNHOF, GROSSBAHNHOF, BAHNHOF).map(::symbol)
        val haefen = listOf(GROSSHAFEN, HAFEN).map(::symbol)
        for (reihe in listOf(bahnhoefe, haefen)) {
            assertTrue(reihe.zipWithNext().all { (a, b) -> a.center.y == b.center.y && a.right <= b.left })
        }
        assertTrue(bahnhoefe.first().bottom < haefen.first().top)
        compose.onAllNodesWithTag("saldo-symbol:EISENBAHNLINIE", true).assertCountEquals(3)
        compose.onNodeWithText("5 km").assertExists()
        compose.onNodeWithText("3 Stk").assertDoesNotExist()
        val bilder = InstrumentationRegistry.getArguments().getString("bilder") == "true"
        if (bilder) {
            compose.waitForIdle()
            val test = InstrumentationRegistry.getInstrumentation()
            val bild = test.uiAutomation.takeScreenshot()
            File(test.targetContext.getExternalFilesDir(null), "saldo.png").outputStream().use {
                bild.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bild.recycle()
        }
        compose.onAllNodesWithTag("saldo-bauwerk:HAFEN", true)[0].performTouchInput { click() }
        compose.onNodeWithText("Spielerablauf · Ada").assertIsDisplayed()
    }

    @Test fun wlanSaldoVerwendetDieFreigegebenenBestaende() {
        val sicht = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = listOf(ada)), ada.id)
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                WlanPartieHud(SpielUiZustand(beobachtung = sicht), {}, {})
            }
        }
        compose.onNodeWithText("Finanzen").performScrollTo().performClick()
        compose.onNodeWithTag("spiel-bereich:SALDO").assertIsSelected()
        compose.onAllNodesWithTag("saldo-symbol:HAFEN", true).assertCountEquals(3)
        compose.onNodeWithTag("saldo-bauwerk:FOERSTER", true).assertDoesNotExist()
        compose.onNodeWithTag("saldo-bauwerk:ANGLER", true).performScrollTo().assertIsDisplayed()
    }

    @Test fun langeReiheBleibtEinzeiligUndLaesstSichBisZumLetztenSymbolScrollen() {
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                Box(Modifier.width(240.dp)) {
                    SaldoBauwerke(gebauteBauteile(mapOf(HAFEN to 42, BAHNHOF to 1), mapOf(HAFEN to 2, BAHNHOF to 1)))
                }
            }
        }
        compose.onNodeWithTag("saldo-bauwerk:BAHNHOF").assertDoesNotExist()
        val reihe = compose.onNodeWithTag("saldo-bauwerk:HAFEN")
        reihe.assertContentDescriptionEquals("Hafen, 40 Stück")
        val hoehe = reihe.fetchSemanticsNode().boundsInRoot.height
        reihe.performScrollToIndex(39)
        assertTrue(reihe.fetchSemanticsNode().boundsInRoot.height == hoehe)
    }

    @Test fun unplatzierteStartausstattungErzeugtKeineSymbole() {
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                SaldoBauwerke(gebauteBauteile(ada.bauteile, ada.bauteile))
            }
        }
        compose.onNodeWithText("Keine Bauteile").assertIsDisplayed()
        compose.onNodeWithTag("saldo-bauwerk:HAFEN").assertDoesNotExist()
    }
}
