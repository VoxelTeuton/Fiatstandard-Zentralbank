package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.karten.KartenEintrag
import de.teutonstudio.zentralbank.daten.karten.KartenQuelle
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class KartenvorlagenDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun telefonAuswahlZeigtOrdnerDannAufloesungenMitEmpfehlung() {
        val eintraege = KartenRessourcen.vorlagenDateien.map {
            KartenEintrag(KartenRessourcen.vorlage(it), KartenQuelle.VORLAGE)
        }
        var ausgewaehlt: String? = null
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    KartenvorlagenListe(eintraege, null, { ausgewaehlt = it.vorlage.id })
                }
            }
        }
        compose.onNodeWithText("Globus").assertIsDisplayed()
        compose.onNodeWithText("Kompakt").assertDoesNotExist()
        compose.onNodeWithText("Amerikanischer Doppelkontinent").performClick()
        compose.onNodeWithText("Empfohlen: 3–4 Spieler").assertIsDisplayed()
        compose.onNodeWithText("Mittel").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("vorlage-amerika-3-mittel", ausgewaehlt) }
        compose.onNodeWithText("Amerikanischer Doppelkontinent · Auflösung").assertDoesNotExist()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Westeros"))
        compose.onNodeWithText("Westeros").performClick()
        compose.onNodeWithText("Westeros · Auflösung").assertIsDisplayed()
        compose.onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
            .performScrollToNode(hasText("Kontinental"))
        compose.onNodeWithText("Kontinental").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("vorlage-westeros-5-kontinental", ausgewaehlt) }
    }
}
