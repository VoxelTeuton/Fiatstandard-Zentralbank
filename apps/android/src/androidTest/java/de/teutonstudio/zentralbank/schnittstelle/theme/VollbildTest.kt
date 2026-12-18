package de.teutonstudio.zentralbank.schnittstelle.theme

import android.view.Choreographer
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import de.teutonstudio.zentralbank.spielui.SpielVollbildDialog
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VollbildTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fensterwechselBleibenDurchgehendImVollbild() {
        var seite by mutableIntStateOf(0)
        compose.setContent {
            CZBOracleRechnerTheme {
                Text("Brett")
                if (seite in 1..4) key(if (seite == 1) 1 else 2) {
                    SpielVollbildDialog("Seite", { seite = 0 }) {
                        Text("Inhalt $seite")
                        if (seite == 3) SpielHinweis({}, { Text("Bestätigen") }, title = { Text("Hinweis") })
                        if (seite == 4) SpielAuswahlmenue(true, {}) { Text("Auswahl") }
                    }
                }
                if (seite == 5) SpielDialog({}) { Text("Bauauswahl") }
            }
        }
        compose.onNodeWithText("Brett").assertIsDisplayed()
        val pruefung = LeistenPruefung()
        compose.waitUntil(5_000) { compose.runOnUiThread {
            WindowInspector.getGlobalWindowViews().any {
                it.hasWindowFocus() && it.rootWindowInsets?.isVisible(WindowInsets.Type.statusBars()) == false &&
                    it.rootWindowInsets?.isVisible(WindowInsets.Type.navigationBars()) == false
            }
        } }
        compose.runOnIdle { Choreographer.getInstance().postFrameCallback(pruefung) }
        try {
            for (ziel in listOf(1, 2, 3, 2, 4, 2, 0, 5, 0)) {
                compose.runOnIdle { pruefung.schritt = "Seite $ziel"; seite = ziel }
                val titel = when (ziel) {
                    0 -> "Brett"
                    3 -> "Hinweis"
                    4 -> "Auswahl"
                    5 -> "Bauauswahl"
                    else -> "Inhalt $ziel"
                }
                compose.onNodeWithText(titel).assertIsDisplayed()
                compose.runOnUiThread { pruefung.bilder = 0 }
                compose.waitUntil(5_000) { compose.runOnUiThread { pruefung.bilder >= 12 } }
            }
        } finally {
            compose.runOnUiThread { Choreographer.getInstance().removeFrameCallback(pruefung) }
        }
        pruefung.auswerten()
    }
}

internal class LeistenPruefung : Choreographer.FrameCallback {
    private val sichtbar = mutableSetOf<String>()
    var schritt = "Start"
    var bilder = 0

    override fun doFrame(frameTimeNanos: Long) {
        val fenster = WindowInspector.getGlobalWindowViews().firstOrNull { it.hasWindowFocus() }
        val insets = fenster?.rootWindowInsets
        if (insets != null) {
            bilder++
            if (insets.isVisible(WindowInsets.Type.statusBars())) sichtbar += "Statusleiste bei $schritt"
            if (insets.isVisible(WindowInsets.Type.navigationBars())) sichtbar += "Navigation bei $schritt"
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun auswerten() = assertTrue(sichtbar.joinToString(), sichtbar.isEmpty())
}
