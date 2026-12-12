package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsStand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenVerbindung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenVersorgung
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class WirtschaftsKartenUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun auswahlDerWeltkarteOeffnetUndSchliesstZonendetails() {
        val standort = KartenEcke(0, 0)
        val zone = ZonenBeobachtung(
            standort = standort,
            typ = EckGebaeudeTyp.BAHNHOF,
            zustand = ZonenVerbindung.ABGETRENNT,
            versorgung = ZonenVersorgung.UNTERVERSORGT,
            grund = "Frachter holt Rohöl",
            saldo = emptyMap(),
            lager = emptyMap(),
            fehlend = emptyMap(),
            gebaeude = emptyList(),
        )
        val inhalt = WirtschaftsBeobachtung(WirtschaftsStand(listOf(zone), emptyMap()))
        val auswahl = WirtschaftsKartenAuswahl()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                WirtschaftsKartenEbene(inhalt, auswahl, PaddingValues(8.dp), emptyList(), {}, Modifier.fillMaxSize())
            }
        }

        compose.onNodeWithTag("wirtschafts-modus").performClick()
        compose.onNodeWithText("Reichskreise").performClick()
        compose.onNodeWithTag("wirtschafts-randliste").assertDoesNotExist()

        compose.runOnIdle { auswahl.waehle(KartenOrt.Ecke(standort), inhalt) }
        compose.onNodeWithText("Frachter holt Rohöl").assertIsDisplayed()
        compose.onNodeWithText("Alle Zonen").performClick()
        compose.onNodeWithTag("wirtschafts-randliste").assertDoesNotExist()
        compose.onNodeWithText("Reichskreise").assertIsDisplayed()
    }

    @Test
    fun verarbeitungIstImAktuellenZugBedienbar() {
        val feld = KartenFeld(0, 0, DreieckHaelfte.OBEN)
        val aktion = SpielAktion.VerarbeitungAusfuehren(1L, feld)
        val stand = WirtschaftsStand(emptyList(), emptyMap())
        val inhalt = WirtschaftsBeobachtung(stand, naechsterProzug = stand)
        val auswahl = WirtschaftsKartenAuswahl().apply {
            modus = WirtschaftsModus.GEBAEUDE
            waehle(KartenOrt.Feld(feld), inhalt)
        }
        var ausgefuehrt: SpielAktion? = null
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                WirtschaftsKartenEbene(inhalt, auswahl, PaddingValues(8.dp), listOf(aktion),
                    beiAktion = { ausgefuehrt = it }, modifier = Modifier.fillMaxSize())
            }
        }

        compose.onNodeWithText("Verarbeitung ausführen").performClick()
        compose.runOnIdle { assertEquals(aktion, ausgefuehrt) }
        compose.onNodeWithTag("wirtschafts-modus").performClick()
        compose.onNodeWithText("Vorschau nächster Prozug").performClick()
        compose.onNodeWithText("Verarbeitung ausführen").assertDoesNotExist()
    }

    @Test
    fun weltkartentexturenBehaltenFesteAbmessungenBeiAnderenDaten() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ort = KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.OBEN))
        val alleRohstoffe = Rohstoff.entries.associateWith { 1000 }
        val texturen = listOf(
            WeltkartenInhalt(wirtschaft = WirtschaftsSchwebekarte(ort, "Stahlfabrik", emptyMap(), emptyMap())),
            WeltkartenInhalt(WirtschaftsSchwebekarte(ort, "Stahlfabrik", alleRohstoffe, alleRohstoffe), alleRohstoffe),
            WeltkartenInhalt(bank = GeschaeftsbankBestand(80, Geld.cent(123_456))),
        ).map { it.zeichneWeltkarte(context) }
        try {
            for (textur in texturen) {
                assertEquals(WELTKARTE_BITMAP_BREITE, textur.width)
                assertEquals(WELTKARTE_BITMAP_HOEHE, textur.height)
                assertEquals(Color.TRANSPARENT, textur.getPixel(0, 0))
            }
            assertFalse(texturen[0].sameAs(texturen[1]))
            assertFalse(texturen[1].sameAs(texturen[2]))
        } finally {
            texturen.forEach { it.recycle() }
        }
    }
}
