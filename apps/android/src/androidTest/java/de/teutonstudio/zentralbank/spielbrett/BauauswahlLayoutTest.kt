package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BauauswahlLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun frachterIstAuchBeiFlachemSpielbrettSofortEinsetzbar() {
        val hafen = KartenOrt.Ecke(Kuestenprobe.ost)
        val bau = Bauzustand().apply { oeffnen(); tippen(hafen) }
        val auswahl = bauauswahl(Kuestenprobe.mitWasseroel(), hafen)
        val ebene = BauEbene(bau, BauortPruefung(auswahl, emptySet()), true, PaddingValues())
        val punkte = mutableStateOf<Baupunkte>(mapOf(hafen to listOf(Offset(120f, 60f))))
        compose.setContent {
            CZBTheme { ebene.Zeichnen(punkte, Modifier.size(600.dp, 210.dp)) }
        }
        compose.onNodeWithText("Frachter bauen").assertIsDisplayed()
        compose.onNodeWithText("Frachter einsetzen").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(hafen, bau.von)
            assertTrue(bau.auftraege.isEmpty())
        }
    }

    @Test fun kostenUndAuswahlBleibenVomBauortGetrennt() {
        val ecke = KartenEcke(0, 0)
        val ziel = KartenOrt.Ecke(ecke)
        val bau = Bauzustand().apply { oeffnen(); tippen(ziel) }
        val optionen = listOf(SpielKartenWerkzeug.HAFEN, SpielKartenWerkzeug.BAHNHOF).map { art ->
            val ereignis = SpielEreignis.EckGebaeudeGebaut(SpielerId("A"), ecke, EckGebaeudeTyp.valueOf(art.name))
            Bauoption(art, GeplanterBauauftrag(art, mapOf(Rohstoff.BRETTER to 3), ziel, ereignis))
        }
        val ebene = BauEbene(bau, BauortPruefung(Bauauswahl(optionen), emptySet()), true, PaddingValues())
        val anker = Offset(60f, 60f)
        val punkte = mutableStateOf<Baupunkte>(mapOf(ziel to listOf(anker)))
        val breit = mutableStateOf(true)
        compose.setContent {
            CZBTheme { ebene.Zeichnen(punkte, Modifier.size(if (breit.value) 800.dp else 380.dp, 420.dp)) }
        }
        val taste = compose.onNodeWithTag("bauoption:HAFEN")
        for (format in listOf(true, false)) {
            compose.runOnIdle { breit.value = format }
            val rahmen = taste.assertIsDisplayed().assertTextContains("3").fetchSemanticsNode().boundsInRoot
            assertFalse(rahmen.contains(anker))
            val gegenueber = compose.onNodeWithTag("bauoption:BAHNHOF").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(rahmen.center.y, gegenueber.center.y, 1f)
            assertTrue(rahmen.left > gegenueber.right)
        }
        taste.performClick()
        compose.runOnIdle { assertEquals(SpielKartenWerkzeug.HAFEN, bau.auftraege.single().werkzeug) }
    }
}
