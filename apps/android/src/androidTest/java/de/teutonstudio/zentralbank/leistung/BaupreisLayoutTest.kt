package de.teutonstudio.zentralbank.leistung

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeBauteilPreis
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import java.io.File
import org.junit.Rule
import org.junit.Test

class BaupreisLayoutTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun preiseBleibenBeiSchmalenKartenGrosserSchriftUndBeidenThemesSichtbar() {
        val preise = Rohstoffe.associateWith { 99_999.toZahlungsmittel() }
        val bauwerk = Verwaltungsstandort.GROSSHAFEN
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                Row(Modifier.testTag("baupreis_qa")) {
                    listOf(false, true).forEach { dunkel ->
                        CZBOracleRechnerTheme(darkTheme = dunkel) {
                            zeigeBauteilPreis(bauwerk, 7, Modifier.width(320.dp), preise) {}
                        }
                    }
                }
            }
        }
        val wert = preise.getValue(Rohstoffe.BRETTER).zuMark()
        val zeilen = bauwerk.kosten.count { it.value > 0 } * 2
        compose.onAllNodesWithText(wert, useUnmergedTree = true).assertCountEquals(zeilen)
        repeat(zeilen) { compose.onAllNodesWithText(wert, useUnmergedTree = true)[it].assertIsDisplayed() }
        val titel = "Großhafen: " + bauwerk.kosten.zuPreis(preise).zuMark()
        compose.onAllNodesWithText(titel, useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithText(titel, useUnmergedTree = true)[0].assertIsDisplayed()
        compose.onAllNodesWithText(titel, useUnmergedTree = true)[1].assertIsDisplayed()
        val datei = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "baupreis-schmal-qa.png")
        datei.outputStream().use { compose.onNodeWithTag("baupreis_qa").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
