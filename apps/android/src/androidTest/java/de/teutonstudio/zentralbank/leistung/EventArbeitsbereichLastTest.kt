package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.PaddingValues
import android.os.SystemClock
import android.util.Log
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Spielmenü
import de.teutonstudio.zentralbank.schnittstelle.eingabe.HandelDialog
import de.teutonstudio.zentralbank.schnittstelle.eingabe.AnleiheDialog
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EventArbeitsbereichLastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun wirtschaftsseitenOeffnenVollbildUndBehaltenBeimMinimierenDenZustand() {
        var bereich by mutableStateOf(SpielEventArbeitsbereich())
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            SpielEventHost(bereich, { bereich = it }, spielbrett = { fenster ->
                Text("Spielbrett")
                fenster(PaddingValues())
            }) { event, _ ->
                val seite = (event.inhalt as SpielEventInhalt.Datenseite).seite
                var aufrufe by rememberSaveable { mutableIntStateOf(0) }
                androidx.compose.material3.TextButton(onClick = { aufrufe++ }) { Text("${seite.name} $aufrufe") }
            }
        } }
        val titel = listOf("Saldo", "Schulden", "Marktplatz", "Außenhandel")
        EventDatenseite.entries.zip(titel).forEach { (seite, name) ->
            compose.runOnIdle { bereich = SpielEventReducer.datenseiteOeffnen(bereich, seite) }
            compose.onNode(hasText(name) and hasAnyAncestor(isDialog())).assertIsDisplayed()
            compose.onNodeWithTag("spiel_datenseite_vollbild").assertIsDisplayed()
            compose.onNodeWithText("${seite.name} 0").performClick()
            compose.onNodeWithText("Minimieren").performClick()
            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithText("Spielbrett").assertIsDisplayed()
            compose.onNodeWithTag("spiel_eventleiste").assertDoesNotExist()
            compose.runOnIdle { bereich = SpielEventReducer.datenseiteOeffnen(bereich, seite) }
            compose.onNodeWithText("${seite.name} 1").assertIsDisplayed()
            compose.onNodeWithText("Schließen").performClick()
            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithText(name).assertDoesNotExist()
        }
    }

    private fun entwurfOeffnen(id: String, titel: String) {
        compose.onNodeWithTag("spiel_eventleiste").assertDoesNotExist()
        compose.onNodeWithText("Mehr").performScrollTo().performClick()
        compose.onNodeWithText("Entwürfe").performClick()
        compose.onNodeWithTag("spiel_entwuerfe").performScrollToKey(id)
        compose.onNode(hasClickAction() and hasText(titel)).performClick()
    }

    @Test
    fun finanzierungseditorenErhaltenUnvollstaendigeZahlenGetrenntJeEvent() {
        val events = listOf(SpielEvent("phase", SpielEventInhalt.Phase(1, "Epizug"))) +
            List(63) { SpielEvent("a$it", SpielEventInhalt.Anleiheentwurf("Spieler 0", "40", 2, 4)) }
        var bereich by mutableStateOf(SpielEventArbeitsbereich("a0", events))
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            SpielEventHost(bereich, { bereich = it }, spielbrett = { fenster ->
                Spielmenü(SpielZustand(spieler = emptyList()), "", null, {
                    bereich = SpielEventReducer.umschalten(bereich, "phase")
                }, {}, {}, phasenAktionAktiv = false, kartenInhalt = fenster)
            }) { event, aendern ->
                val inhalt = event.inhalt as? SpielEventInhalt.Anleiheentwurf
                if (inhalt == null) Text("Phaseninhalt") else AnleiheDialog(
                    VieleAnleihenPartie.spiel, inhalt.emittent.orEmpty(), {}, {}, alsDialog = false,
                    initialerNennwert = inhalt.nennwertCent.toIntOrNull(), initialerZins = inhalt.zinsBasispunkte,
                    initialeLaufzeit = inhalt.laufzeitRunden, beiZustandAenderung = { formular ->
                        aendern(event.copy(veraendert = true, inhalt = inhalt.copy(
                            nennwertCent = formular.nennwert?.toString().orEmpty(),
                            zinsBasispunkte = formular.zins ?: 0, laufzeitRunden = formular.laufzeit ?: 1)))
                    })
            }
        } }
        compose.onNodeWithText("Sondervermögen / Nennwert (ℳ)").performTextReplacement("2147483648")
        compose.onNodeWithText("Unvermögen / Zahlung je Runde (ℳ)").performTextClearance()
        compose.onNodeWithText("Laufzeit (Runden)").performTextReplacement("7")
        entwurfOeffnen("a62", "Anleihe 63")
        compose.onNodeWithText("Sondervermögen / Nennwert (ℳ)").performTextReplacement("999")
        entwurfOeffnen("a0", "Anleihe 1")
        compose.onNodeWithText("Sondervermögen / Nennwert (ℳ)").assertTextContains("2147483648")
        val zins = compose.onNodeWithText("Unvermögen / Zahlung je Runde (ℳ)").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertEquals("", zins)
        compose.onNodeWithText("Laufzeit (Runden)").assertTextContains("7")
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
    }

    @Test
    fun vierundsechzigEventsErhaltenOffeneEingabenUndVerwerfenNurNachBestaetigung() {
        val events = listOf(SpielEvent("phase", SpielEventInhalt.Phase(1, "Epizug"))) +
            List(63) { index -> SpielEvent("h$index", SpielEventInhalt.Handelsentwurf(
                besitzer = "Spieler 0", erwerber = "Spieler 1", gegenstand = "HOLZ", gesamtpreisCent = "1")) }
        var bereich by mutableStateOf(SpielEventArbeitsbereich("h0", events))
        val spiel = VieleAnleihenPartie.spiel
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            SpielEventHost(bereich, { bereich = it }, spielbrett = { fenster ->
                Spielmenü(SpielZustand(spieler = emptyList()), "", null, {
                    bereich = SpielEventReducer.umschalten(bereich, "phase")
                }, {}, {}, phasenAktionAktiv = false, kartenInhalt = fenster)
            }) { event, aendern ->
                val inhalt = event.inhalt as? SpielEventInhalt.Handelsentwurf
                if (inhalt == null) Text("Phaseninhalt") else HandelDialog(
                    spiel, {}, {}, {}, alsDialog = false,
                    initialerRohstoff = inhalt.gegenstand?.let { runCatching { Rohstoffe.valueOf(it) }.getOrNull() },
                    initialerBesitzer = spiel.spielerListe.firstOrNull { it.name == inhalt.besitzer },
                    initialerErwerber = spiel.spielerListe.firstOrNull { it.name == inhalt.erwerber },
                    initialerGesamtpreis = inhalt.gesamtpreisCent.toIntOrNull()?.toZahlungsmittel(),
                    initialeMenge = inhalt.menge,
                    beiZustandAenderung = { formular -> aendern(event.copy(veraendert = true,
                        inhalt = inhalt.copy(besitzer = formular.besitzer, erwerber = formular.erwerber,
                            gegenstand = formular.gegenstand, gegenstandArt = formular.gegenstandArt,
                            menge = formular.menge ?: inhalt.menge,
                            gesamtpreisCent = formular.gesamtpreis?.toString().orEmpty()))) },
                )
            }
        } }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "entwuerfe_64_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val menge = compose.onNodeWithText("Menge (Stk)")
        menge.performTextReplacement("37")
        compose.onNodeWithText("Gesamtpreis (ℳ)").performTextReplacement("12345")
        // Noch unvollständige Eingabe muss ebenso wie gültige Daten erhalten bleiben.
        menge.performTextClearance()
        val wechselStart = SystemClock.elapsedRealtimeNanos()
        entwurfOeffnen("h62", "Handel 63")
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "entwuerfe_64_letzter_editor_ms=${(SystemClock.elapsedRealtimeNanos() - wechselStart) / 1e6}")
        compose.onNodeWithText("Menge (Stk)").performTextReplacement("43")
        entwurfOeffnen("h0", "Handel 1")
        // Das Textfeld darf die zuvor gelöschte Zahl nicht aus dem Entwurfsmodell restaurieren.
        val eingabe = compose.onNodeWithText("Menge (Stk)").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertEquals("", eingabe)
        compose.onNodeWithText("Gesamtpreis (ℳ)").assertTextContains("12345")
        val bild = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "entwuerfe-64.png")
        bild.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Entwurf verwerfen?").assertIsDisplayed()
        compose.onNodeWithText("Behalten").performClick()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Verwerfen").performClick()
        compose.runOnIdle { assertEquals(63, bereich.events.size); assertFalse(bereich.events.any { it.id == "h0" }) }
        compose.onNodeWithTag("spiel-bereich:AKTIONEN").performClick()
        compose.onNodeWithText("Phaseninhalt").assertIsDisplayed()
        compose.onAllNodesWithText("Schließen").assertCountEquals(0)
        compose.onNodeWithText("Minimieren").performClick()
        compose.onNodeWithText("Brett").assertIsDisplayed()
        compose.onNodeWithTag("spiel_eventleiste").assertDoesNotExist()
    }
}
