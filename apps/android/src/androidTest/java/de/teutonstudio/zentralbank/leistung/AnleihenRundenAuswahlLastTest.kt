package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.schnittstelle.kategorien.HeaderDropdownCard
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AnleihenRundenAuswahlLastTest {
    @get:Rule val compose = createComposeRule()
    @Test fun zehntausendRundenSindBisZurErstenRundeUndZurueckAuswaehlbar() {
        val runden = List(10000) { (9999 - it).toString() }
        var auswahl by mutableStateOf("9999")
        val uebergeben = mutableListOf<String>()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            HeaderDropdownCard(title = "Runde:", value = auswahl, liste = runden,
                modifierChoseLegende = Modifier, modifierChoseLabel = Modifier,
                beiAuswahl = { auswahl = it; uebergeben += it })
        } }
        compose.onNodeWithText("9999").performClick()
        val menue = compose.onNodeWithTag("anleihen-filter:Runde:")
        menue.assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).fetchSemanticsNodes().size < 100)
        menue.performScrollToIndex(9999)
        compose.onNode(hasText("0") and hasAnyAncestor(isPopup())).assertIsDisplayed().performClick()
        menue.assertDoesNotExist()
        compose.onNodeWithText("0").assertIsDisplayed().performClick()
        menue.performScrollToIndex(0)
        compose.onNode(hasText("9999") and hasAnyAncestor(isPopup())).assertIsDisplayed().performClick()
        menue.assertDoesNotExist()
        compose.onNodeWithText("9999").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("0", "9999"), uebergeben) }
    }
}
