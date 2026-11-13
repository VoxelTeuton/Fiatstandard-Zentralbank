package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UiGestenLastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun listenpositionAendertSichBereitsWaehrendDerSystemgesten() {
        val zustand = LazyListState()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            LazyColumn(Modifier.fillMaxSize(), state = zustand) {
                items(10_000) { Text("Eintrag $it", Modifier.height(48.dp)) }
            }
        } }
        compose.waitForIdle()
        val positionen = mutableSetOf<Int>()
        realeScrollGesten(compose, wiederholungen = 2) {
            positionen += zustand.firstVisibleItemIndex
        }
        compose.waitForIdle()
        assertTrue("Zwischenstände während der Eingaben: $positionen", positionen.size >= 4)
        assertTrue(positionen.any { it >= 5 })
    }
}
