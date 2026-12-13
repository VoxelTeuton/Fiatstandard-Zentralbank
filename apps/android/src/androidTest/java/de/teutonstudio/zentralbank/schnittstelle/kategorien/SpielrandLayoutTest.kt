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
import androidx.compose.ui.test.assertIsDisplayed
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpielrandLayoutTest {
    @get:Rule val compose = createComposeRule()

    private val spieler = Spieler(SpielerId("anna"), "Anna", rohstoffe = mapOf(Rohstoff.ZIEGEL to 21, Rohstoff.HOLZ to 23))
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
    fun wlanSpielZeigtAlleRohstoffeUeberDerUnterleiste() {
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler.id)
        val plan = PhasenRohstoffBestand(spieler.id, 1, ZugPhase.Prozug, spieler.rohstoffe, spieler.rohstoffe,
            mapOf(Rohstoff.ZIEGEL to 20, Rohstoff.HOLZ to 27))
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
        compose.onNodeWithTag("rohstoff-bestand:HOLZ").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                "Holz, Phasenbeginn 23, nach Planung 27, Zuwachs"))
    }

    @Test
    fun rohstoffkarteZeigtAbsolutenPlanbestandUnterDemStartUndDasSymbolRechts() {
        val anfang = mapOf(Rohstoff.HOLZ to 20, Rohstoff.ZIEGEL to 3)
        val plan = PhasenRohstoffBestand(spieler.id, 1, ZugPhase.Prozug, anfang, anfang,
            mapOf(Rohstoff.HOLZ to 16, Rohstoff.ZIEGEL to 4))
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                Box(Modifier.size(420.dp, 280.dp)) {
                    Spielmenü(zustand, "", null, {}, {}, {}, rohstoffPlan = plan) {}
                }
            }
        }
        compose.onNodeWithTag("rohstoff-bestand:HOLZ").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                "Holz, Phasenbeginn 20, nach Planung 16, Verbrauch"))
        val start = compose.onNodeWithTag("rohstoff-start:HOLZ", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val vorschau = compose.onNodeWithTag("rohstoff-plan:HOLZ", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val symbol = compose.onNodeWithTag("rohstoff-symbol:HOLZ", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(start.bottom <= vorschau.top)
        assertTrue(vorschau.right <= symbol.left)
        compose.onNodeWithTag("rohstoff-bestand:ZIEGEL").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                "Ziegel, Phasenbeginn 3, nach Planung 4, Zuwachs"))
    }

    @Test
    fun botKarteStehtAufBreitemBildschirmNebenDenRohstoffen() {
        zeigeSpielMitBot(900.dp)
        val bestand = compose.onNodeWithText("23").performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val bot = compose.onNodeWithTag("bot-spielleiste").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Bot-Karte hat neben den Rohstoffen Platz", bestand.right <= bot.left)
        assertTrue("Bot-Karte bleibt kompakt", bot.width <= with(compose.density) { 264.dp.roundToPx() })
    }

    @Test
    fun botKarteUndFensterleisteLassenAufSchmalemBildschirmAlleInfosErreichbar() {
        zeigeSpielMitBot(420.dp)
        val bestand = compose.onNodeWithText("23").performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val bot = compose.onNodeWithTag("bot-spielleiste").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Bot-Karte beginnt unterhalb der Rohstoffe", bestand.bottom <= bot.top)
        val fensterkopf = compose.onNodeWithText("Minimieren").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Geöffnetes Fenster bleibt unterhalb des Kopfs", bot.bottom <= fensterkopf.top)

        val info = compose.onNodeWithTag("spiel-bereich:MARKTPLATZ")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val fensterleiste = compose.onNodeWithTag("spiel_eventleiste").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Unterleiste endet oberhalb der Fensterleiste", info.bottom <= fensterleiste.top)
    }

    @Test
    fun erneuterTippUndSchliessenEntfernenDenselbenArbeitsbereich() {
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
        val marktplatz = compose.onNodeWithTag("spiel-bereich:MARKTPLATZ")
        marktplatz.performClick()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertIsDisplayed()
        marktplatz.performClick()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertDoesNotExist()
        val aussenhandel = compose.onNodeWithTag("spiel-bereich:AUSSENHANDEL")
        aussenhandel.performClick()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Aktiver Arbeitsbereich").assertDoesNotExist()
    }

    private fun zeigeSpielMitBot(breite: Dp) {
        val mitBot = zustand.copy(spieler = zustand.spieler + Spieler(SpielerId("bot"), "Bot", steuerung = SpielerSteuerung.BOT))
        val arbeitsbereich = SpielEventReducer.phaseAbgleichen(SpielEventArbeitsbereich(), 1, "Prozug")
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
        compose.onNodeWithText("Verarbeitete Rohstoffe").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("21").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Unverarbeitete Rohstoffe").performScrollTo().assertIsDisplayed()
        val bestand = compose.onNodeWithText("23").performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        Rohstoff.entries.forEach { rohstoff ->
            compose.onNodeWithTag("rohstoff-bestand:${rohstoff.name}").performScrollTo().assertIsDisplayed()
        }
        val marktplatz = compose.onNodeWithTag("spiel-bereich:MARKTPLATZ").performScrollTo()
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Unterleiste liegt unter den Beständen", bestand.bottom <= marktplatz.top)
    }
}
