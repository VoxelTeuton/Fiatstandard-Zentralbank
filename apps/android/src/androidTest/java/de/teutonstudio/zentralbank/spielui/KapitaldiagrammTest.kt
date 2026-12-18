package de.teutonstudio.zentralbank.spielui

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.fachlogik.auswertung.Kapitalpunkt
import de.teutonstudio.zentralbank.fachlogik.auswertung.Kapitalreihe
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Rule
import org.junit.Test

class KapitaldiagrammTest {
    @get:Rule val compose = createComposeRule()

    @Test fun marktkapitalAnleihenUndGebuchteZinsenImSpielervergleich() {
        val seite = mutableStateOf(EventDatenseite.SALDO)
        fun reihe(name: String, farbe: SpielerFarbe, werte: List<Long>) =
            Kapitalreihe(SpielerId(name), name, farbe, werte.mapIndexed { i, wert ->
                Kapitalpunkt(i, Geld.mark(wert * 3), Geld.mark(wert), Geld.mark(i.toLong()), Geld.cent(wert))
            })
        val daten = listOf(reihe("Anna", SpielerFarbe.BLAU, listOf(0, 5, 6, 9, 8, 10)),
            reihe("Bert", SpielerFarbe.ORANGE, listOf(0, 2, 4, 4, 6, 5)))
        compose.setContent {
            CZBTheme(darkTheme = false) {
                Kapitalansicht(seite.value, 1, { daten }) { Text("Konten") }
            }
        }
        fun diagramm(titel: String, id: String) {
            compose.onNodeWithText(titel).performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithTag("kapital-$id").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Wertetabelle · 2 Reihen").assertExists()
        }
        diagramm("Marktwert", "MARKTWERT")
        compose.onNodeWithText("Bert · 15,00 ℳ").performClick()
        compose.onNodeWithText("Wertetabelle · 1 Reihe").assertExists()
        compose.onNodeWithText("Übersicht").performClick()
        compose.onNodeWithText("Konten").assertExists()
        compose.runOnIdle { seite.value = EventDatenseite.SCHULDEN }
        diagramm("Anleihen vergleichen", "ANLEIHEN")
        compose.onNodeWithText("Anna · 15,00 ℳ").assertExists()
        if (InstrumentationRegistry.getArguments().getString("fotos") == "1") {
            val instrument = InstrumentationRegistry.getInstrumentation()
            instrument.uiAutomation.waitForIdle(500, 5000)
            val bild = requireNotNull(instrument.uiAutomation.takeScreenshot())
            instrument.targetContext.openFileOutput("Anleihen.png", 0).use {
                bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bild.recycle()
        }
        diagramm("Geschäftsbank-Anleihen", "BANK")
        compose.onNodeWithText("Anna · 10,00 ℳ").assertExists()
        diagramm("Spieler-Anleihen", "PRIVAT")
        compose.onNodeWithText("Anna · 5,00 ℳ").assertExists()
        compose.runOnIdle { seite.value = EventDatenseite.WAEHRUNGSPOLITIK }
        diagramm("Zinsen an die Zentralbank", "ZINSEN")
        compose.onNodeWithText("Diese Runde 0,15 ℳ · Insgesamt 0,59 ℳ", substring = true).assertExists()
    }
}
