package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.GebaeudeWirtschaft
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBuchung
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WirtschaftsKartenUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun abrechnungZeigtProEinheitEinSymbolInDerPassendenSpalte() {
        val standort = KartenEcke(0, 0)
        val zone = ZonenBeobachtung(
            standort = standort,
            typ = EckGebaeudeTyp.BAHNHOF,
            zustand = ZonenVerbindung.ABGETRENNT,
            versorgung = ZonenVersorgung.UNTERVERSORGT,
            grund = "Frachter holt Rohöl",
            saldo = mapOf(Rohstoff.STAHL to 3, Rohstoff.KOHLE to -1),
            lager = emptyMap(),
            fehlend = emptyMap(),
            gebaeude = listOf(GebaeudeWirtschaft(
                KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.OBEN)), "STAHLFABRIK",
                mapOf(Rohstoff.STAHL to 3), mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.GEBUCHT,
            )),
        )
        val stand = WirtschaftsStand(listOf(zone), zone.saldo)
        var offen by mutableStateOf(true)
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                if (offen) StandortAbrechnungDialog("Bahnhof", zone, false, stand, emptyList(), {}, { offen = false })
            }
        }
        compose.onNode(isDialog()).assertIsDisplayed()
        val saldo = compose.onNodeWithText("Zonensaldo").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Stahlfabrik").assertIsDisplayed()
        val verbrauch = compose.onNodeWithContentDescription("Verbrauch · 1 Kohle").fetchSemanticsNode().boundsInRoot
        val ertrag = compose.onNodeWithContentDescription("Ertrag · 3 Stahl").fetchSemanticsNode().boundsInRoot
        assertTrue(verbrauch.left < ertrag.left)
        assertTrue(verbrauch.bottom <= saldo.top)
        listOf("Verbrauch · 1 Kohle" to 1, "Ertrag · 3 Stahl" to 3,
            "Zonensaldo · Verbrauch · 1 Kohle" to 1, "Zonensaldo · Ertrag · 3 Stahl" to 3).forEach { (zelle, anzahl) ->
            compose.onAllNodes(hasTestTag("abrechnung-rohstoff") and hasAnyAncestor(hasContentDescription(zelle)),
                useUnmergedTree = true).assertCountEquals(anzahl)
        }
        compose.onNodeWithText("3 Stahl").assertDoesNotExist()
        compose.onNodeWithText("1 Kohle").assertDoesNotExist()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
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
    fun weltkartenBehaltenIhreBreiteUndBrechenRohstoffeNachFuenfSymbolenUm() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ort = KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.OBEN))
        val alleRohstoffe = Rohstoff.entries.associateWith { 1000 }
        val inhalte = listOf(
            WeltkartenInhalt(wirtschaft = WirtschaftsSchwebekarte(ort, "Stahlfabrik", emptyMap(), emptyMap())),
            WeltkartenInhalt(WirtschaftsSchwebekarte(ort, "Stahlfabrik", alleRohstoffe, alleRohstoffe), alleRohstoffe),
            WeltkartenInhalt(bank = GeschaeftsbankBestand(80, Geld.cent(123_456))),
        )
        val ertrag = inhalte[1].abschnitte.first()
        assertEquals("Ertrag", ertrag.titel)
        assertEquals(alleRohstoffe.size, ertrag.zeilen.sumOf { it.size })
        assertEquals(5, ertrag.zeilen.first().size)
        assertFalse(ertrag.zeilen.any { it.size > 5 })
        val texturen = inhalte.map { it.zeichneWeltkarte(context) }
        try {
            for ((index, textur) in texturen.withIndex()) {
                assertEquals(WELTKARTE_BITMAP_BREITE, textur.width)
                assertEquals(inhalte[index].texturHoehe, textur.height)
                assertEquals(Color.TRANSPARENT, textur.getPixel(0, 0))
            }
            assertFalse(texturen[0].height >= texturen[2].height)
            assertFalse(texturen[2].height >= texturen[1].height)
        } finally {
            texturen.forEach { it.recycle() }
        }
    }
}
