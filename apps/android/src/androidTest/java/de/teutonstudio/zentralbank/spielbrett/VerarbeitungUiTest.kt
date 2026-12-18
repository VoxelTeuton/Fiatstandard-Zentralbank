package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Laufgrenze
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Spielmenü
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VerarbeitungUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun metzgerPlantProTippGenauEinenLaufUndDeaktiviertBeideRezepte() {
        val stand = Kuestenprobe.start()
        val feld = angrenzendeFelder(Kuestenprobe.ost).first()
        val ort = KartenOrt.Feld(feld)
        val grenzen = mutableStateOf(Laufgrenze(feld, Kuestenprobe.ost, BauteilTyp.METZGER, 2, 0))
        val rezepte = listOf(Rohstoff.FISCH, Rohstoff.FLEISCH).map {
            SpielAktion.VerarbeitungAusfuehren(34, feld, zutat = it)
        }
        val geplant = mutableListOf<SpielAktion>()
        compose.setContent {
            CZBTheme {
                Spielmenü(stand, "", null, {}, {}, {}, beiKategorie = {}, laufgrenzen = listOf(grenzen.value),
                    beiAutomatik = {
                        assertEquals(feld, it.betrieb?.feld)
                        grenzen.value = grenzen.value.copy(automatik = it.art ==
                            de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag.Art.AUTOMATIK_AN)
                    }) { rand ->
                    val aktiv = LocalVerarbeitung.current
                    if (aktiv != null) BoxWithConstraints(Modifier.fillMaxSize()) {
                        val punkt = GebaeudeAnker(Offset(constraints.maxWidth * .5f, constraints.maxHeight * .5f), 12f)
                        GebaeudeAnzeigen(mutableStateOf(mapOf(ort to punkt)), rand, mapOf(ort to aktiv.single()),
                            emptyMap(), emptyMap(), rezepte, {
                                geplant += it
                                grenzen.value = grenzen.value.copy(benutzt = geplant.size)
                            }, { false }, {}, Modifier.fillMaxSize())
                    }
                }
            }
        }
        compose.onNodeWithTag("spiel-bereich:AKTIONEN").performClick()
        compose.onNodeWithTag("verarbeitung").performClick()
        compose.onNodeWithText("2×").assertIsDisplayed()
        val fisch = compose.onNodeWithTag("rezept:$feld:FISCH")
        val fleisch = compose.onNodeWithTag("rezept:$feld:FLEISCH")
        fisch.performClick()
        compose.onNodeWithText("1×").assertIsDisplayed()
        fleisch.performClick()
        compose.onNodeWithText("0×").assertIsDisplayed()
        fisch.assertIsNotEnabled()
        fleisch.assertIsNotEnabled()
        compose.onNodeWithTag("automatik:$feld").assertIsOff().performClick().assertIsOn().performClick().assertIsOff()
        compose.runOnIdle { assertEquals(rezepte, geplant) }
    }
}
