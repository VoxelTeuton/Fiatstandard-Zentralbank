package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performClick
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.BotStatus
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenRohstoffBestand
import de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.BotSpielLeiste
import de.teutonstudio.zentralbank.spielui.EventDatenseite
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereich
import de.teutonstudio.zentralbank.spielui.SpielEventHost
import de.teutonstudio.zentralbank.spielui.SpielEventReducer
import de.teutonstudio.zentralbank.spielui.SpielUiZustand
import de.teutonstudio.zentralbank.spielui.WlanPartieHud
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpielrandLayoutTest {
    @get:Rule val compose = createComposeRule()

    private val spieler = Spieler(SpielerId("anna"), "Anna", rohstoffe = mapOf(Rohstoff.ZIEGEL to 21, Rohstoff.BRETTER to 23))
    private val zustand = SpielZustand(spieler = listOf(spieler))

    @Test
    fun lokalesSpielZeigtAlleRohstoffeUeberDerUnterleiste() {
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                Box(Modifier.size(420.dp, 280.dp)) {
                    Spielmenü(zustand, "", null, {}, {}, {}) {}
                }
            }
        }
        pruefeLeisten()
    }

    @Test
    fun kopfUndBestandHabenBeiTagUndNachtDieselbeFarbe() {
        val nacht = mutableStateOf(false)
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = nacht.value) {
                Spielmenü(zustand, "", null, {}, {}, {}) {}
            }
        }
        fun zeilenmitte(text: String) = compose.onNodeWithText(text).assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.center.y.toInt()

        for (dunkel in listOf(false, true)) {
            compose.runOnIdle { nacht.value = dunkel }
            val kopf = zeilenmitte("Brett")
            val bestand = zeilenmitte("Bestand")
            val navigation = compose.onNodeWithTag("spiel-navigation").fetchSemanticsNode().boundsInRoot
            assertTrue("Bestand steht in der zweiten Kopfzeile", bestand > kopf)
            assertTrue(bestand.toFloat() in navigation.top..navigation.bottom)
            // Links neben den Texten bleibt der Innenabstand frei von Symbolen und Schrift.
            val bild = compose.onRoot().captureToImage().asAndroidBitmap()
            assertEquals("Leistenfarbe bei Nachtmodus $dunkel", bild.getPixel(2, kopf), bild.getPixel(2, bestand))
        }
    }

    @Test
    fun wlanSpielZeigtAlleRohstoffeUeberDerUnterleiste() {
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler.id)
        val plan = PhasenRohstoffBestand(spieler.id, 1, ZugPhase.Prozug, spieler.rohstoffe, spieler.rohstoffe,
            mapOf(Rohstoff.ZIEGEL to 20, Rohstoff.BRETTER to 27))
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                Box(Modifier.size(420.dp, 280.dp)) {
                    WlanPartieHud(SpielUiZustand(beobachtung = beobachtung), {}, {},
                        planAntwort = SpielBeobachtungAntwortDto(spielId = "1", spieler = spieler.id.wert,
                            revision = 0, beobachtung = beobachtung, rohstoffPlan = plan))
                }
            }
        }
        pruefeLeisten()
        compose.onNodeWithTag("rohstoff-bestand:BRETTER").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                "Bretter, Phasenbeginn 23, nach Planung 27, Zuwachs"))
    }

    @Test
    fun rohstoffkarteZeigtAbsolutenPlanbestandUnterDemStartUndDasSymbolLinks() {
        val anfang = mapOf(Rohstoff.BRETTER to 20, Rohstoff.ZIEGEL to 3)
        val plan = PhasenRohstoffBestand(spieler.id, 1, ZugPhase.Prozug, anfang, anfang,
            mapOf(Rohstoff.BRETTER to 16, Rohstoff.ZIEGEL to 4))
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                Box(Modifier.size(420.dp, 280.dp)) {
                    Spielmenü(zustand, "", null, {}, {}, {}, rohstoffPlan = plan) {}
                }
            }
        }
        compose.onNodeWithTag("rohstoff-bestand:BRETTER").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                "Bretter, Phasenbeginn 20, nach Planung 16, Verbrauch"))
        val start = compose.onNodeWithTag("rohstoff-start:BRETTER", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val vorschau = compose.onNodeWithTag("rohstoff-plan:BRETTER", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val symbol = compose.onNodeWithTag("rohstoff-symbol:BRETTER", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(start.bottom <= vorschau.top)
        assertTrue(symbol.right <= vorschau.left)
        compose.onNodeWithTag("rohstoff-bestand:ZIEGEL").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                "Ziegel, Phasenbeginn 3, nach Planung 4, Zuwachs"))
    }

    @Test
    fun botDialogIstAufBreitemBildschirmErreichbar() {
        zeigeSpielMitBot(900.dp)
        pruefeBotDialog()
    }

    private fun pruefeBotDialog() {
        compose.onNodeWithTag("bot-spielleiste").assertDoesNotExist()
        compose.onNodeWithText("Bots").performScrollTo().performClick()
        compose.onNodeWithTag("bot-spielleiste").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithTag("bot-spielleiste").assertDoesNotExist()
    }

    @Test
    fun schmalesSpielZeigtBotDialogUndSpielaktionenOhneZweiteLeiste() {
        zeigeSpielMitBot(420.dp)
        pruefeBotDialog()
        val bestand = compose.onNodeWithTag("rohstoff-bestand:BRETTER").performScrollTo()
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val karte = compose.onNodeWithTag("spiel_aktion_kompakt").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val kopf = compose.onNodeWithTag("spiel-navigation").fetchSemanticsNode().boundsInRoot
        assertTrue("Kompakte Aktion unten mittig", kotlin.math.abs(karte.center.x - kopf.center.x) <= kopf.width * .04f)
        val fensterkopf = compose.onNodeWithText("Minimieren").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Geöffnetes Fenster bleibt unterhalb des Kopfs", bestand.bottom <= fensterkopf.top)
        compose.onNodeWithTag("spiel-bereich:AKTIONEN").assertIsDisplayed()
        compose.onNodeWithTag("spiel_eventleiste").assertDoesNotExist()
        compose.onNodeWithText("Mehr").performScrollTo().performClick()
        compose.onNodeWithText("Entwürfe").assertDoesNotExist()
    }

    @Test
    fun handelLaesstSichMinimierenWiederOeffnenUndSchliessen() {
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                Box(Modifier.size(620.dp, 420.dp)) {
                    var bereich by remember { mutableStateOf(SpielEventArbeitsbereich()) }
                    SpielEventHost(bereich, { bereich = it }, spielbrett = { fenster ->
                        Spielmenü(zustand, "", null, { auswahl ->
                            val seite = if (auswahl == SpielmenueBereich.MARKTPLATZ) EventDatenseite.MARKTPLATZ
                                else EventDatenseite.AUSSENHANDEL
                            bereich = SpielEventReducer.datenseiteUmschalten(bereich, seite)
                        }, {}, {}, kartenInhalt = fenster)
                    }) { _, _ -> Text("Aktiver Arbeitsbereich") }
                }
            }
        }
        val handel = compose.onNodeWithText("Handel")
        handel.performScrollTo().performClick()
        compose.onNodeWithTag("spiel-bereich:MARKTPLATZ").assertIsSelected()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertIsDisplayed()
        compose.onNodeWithText("Minimieren").performClick()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertDoesNotExist()
        compose.onNodeWithTag("spiel_eventleiste").assertDoesNotExist()
        handel.performScrollTo().performClick()
        compose.onNodeWithTag("spiel-bereich:MARKTPLATZ").assertIsSelected()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        handel.performScrollTo().performClick()
        compose.onNodeWithTag("spiel-bereich:AUSSENHANDEL").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertDoesNotExist()
    }

    @Test fun bestandBleibtBeiFinanzenUndUrkundenSichtbar() {
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                var seite by remember { mutableStateOf(SpielEventReducer.datenseiteOeffnen(
                    SpielEventArbeitsbereich(), EventDatenseite.SALDO)) }
                SpielEventHost(seite, { seite = it }, spielbrett = { fenster ->
                    Spielmenü(zustand, "", null, { auswahl ->
                        seite = SpielEventReducer.datenseiteOeffnen(seite, EventDatenseite.valueOf(auswahl.name))
                    }, {}, {}, kartenInhalt = fenster)
                }) { _, _ -> Text("Aktiver Arbeitsbereich") }
            }
        }
        for (titel in listOf("Fremdkapital", "Währungspolitik", "Handel", "Urkunden")) {
            compose.onNodeWithText(titel).performScrollTo().performClick()
            compose.onNodeWithText("Bestand").assertIsDisplayed()
            compose.onNodeWithText(spieler.geldkonto.zuMarkString()).assertIsDisplayed()
            compose.onNodeWithTag("rohstoff-bestand:BRETTER").performScrollTo().assertIsDisplayed()
        }
    }

    private fun zeigeSpielMitBot(breite: Dp) {
        val mitBot = zustand.copy(spieler = zustand.spieler + Spieler(SpielerId("bot"), "Bot", steuerung = SpielerSteuerung.BOT))
        val arbeitsbereich = SpielEventReducer.phaseAbgleichen(SpielEventArbeitsbereich(), 1, "Zug")
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                Box(Modifier.size(breite, 380.dp)) {
                    SpielEventHost(arbeitsbereich, {}, spielbrett = { fenster ->
                        Spielmenü(mitBot, "Runde 1", null, {}, {}, {}, kopfRechts = {
                            BotSpielLeiste(mitBot, BotStatus(), {}, { _, _ -> })
                        }, kartenInhalt = fenster)
                    }) { _, _ -> }
                }
            }
        }
    }

    private fun pruefeLeisten() {
        val brett = compose.onNodeWithText("Brett").performScrollTo().fetchSemanticsNode().boundsInRoot
        val mark = compose.onNodeWithText(spieler.geldkonto.zuMarkString()).assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val kopf = compose.onNodeWithTag("spiel-navigation").fetchSemanticsNode().boundsInRoot
        assertTrue("Mark steht unter der Navigation", brett.bottom <= mark.top)
        val bestand = compose.onNodeWithTag("rohstoff-bestand:BRETTER").performScrollTo()
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        Rohstoff.entries.forEach { rohstoff ->
            val karte = compose.onNodeWithTag("rohstoff-bestand:${rohstoff.name}").performScrollTo()
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("$rohstoff steht mit Mark in der zweiten Kopfzeile",
                brett.bottom <= karte.top && mark.center.y in karte.top..karte.bottom && karte.bottom <= kopf.bottom)
        }
        val aktionen = compose.onNodeWithTag("spiel-bereich:AKTIONEN").performScrollTo()
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Unterleiste liegt unter den Beständen", bestand.bottom <= aktionen.top)
    }
}
