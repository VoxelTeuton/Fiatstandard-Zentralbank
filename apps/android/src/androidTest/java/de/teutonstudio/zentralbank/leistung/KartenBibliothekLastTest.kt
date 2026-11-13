package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.daten.karten.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class KartenBibliothekLastTest {
    @get:Rule val compose = createComposeRule()

    private fun bildSichern(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bild = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(instrumentation.targetContext.filesDir, "$name.png").outputStream().use {
                bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally { bild.recycle() }
    }

    @Test
    fun zehntausendEigeneKartenBleibenBisZurLetztenAuswahlErreichbar() {
        val eintraege = List(10000) { i -> KartenEintrag(
            KartenVorlage(id = "eigene-lasttest-$i", name = "Lebensraum ${i.toString().padStart(5, '0')}"), KartenQuelle.EIGENE_KARTE) }
        var auswahl by mutableStateOf<String?>(null)
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            KartenvorlagenListe(eintraege, auswahl, { auswahl = it.vorlage.id })
        } }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "kartenliste_10000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(9999)
        compose.onNodeWithText(eintraege.last().vorlage.name).performClick()
        compose.runOnIdle { assertEquals(eintraege.last().vorlage.id, auswahl) }
        compose.onNodeWithText("Gewählt: ${eintraege.last().vorlage.name}").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText(eintraege.first().vorlage.name).performClick()
        compose.runOnIdle { assertEquals(eintraege.first().vorlage.id, auswahl) }
    }

    @Test
    fun tausendDateienGrosseKarteVorschauEditorSpeichernUndLoeschabbruch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".uitest")) { "Datei-Lasttest erfordert isolierte uiLasttest-Installation" }
        val verzeichnis = File(context.filesDir, "karten/eigene").apply { mkdirs() }
        val json = Json { encodeDefaults = true }
        val grosse = KartenVorlage(id = "eigene-ui-lasttest-999", name = "ZZ Lasttest groß",
            hexagon = KartenHexagon(radius = 32),
            gelaendefelder = KartenHexagon(radius = 32).felder().map { Landfeld(it, GelaendeTyp.EBENE) })
        val dateien = List(1000) { File(verzeichnis, "eigene-ui-lasttest-$it.json") }
        var anzeigen by mutableStateOf(true)
        var gestartet = false
        try {
            dateien.forEachIndexed { i, datei -> datei.writeText(json.encodeToString(
                if (i == 999) grosse else KartenVorlage(id = "eigene-ui-lasttest-$i", name = "UI Lasttest ${i.toString().padStart(4, '0')}"))) }
            val ablage = KartenAblage(context)
            val ladeStart = SystemClock.elapsedRealtimeNanos()
            val geladen = runBlocking { ablage.alleKartenLaden() }
            Log.i("UI_LASTTEST", "kartenablage_1000_6144_felder_laden_ms=${(SystemClock.elapsedRealtimeNanos() - ladeStart) / 1e6}")
            assertEquals(grosse, geladen.single { it.vorlage.id == grosse.id }.vorlage)
            val letzterIndex = gruppiereKartenvorlagen(geladen).indexOfFirst { it.eintraege.any { k -> k.vorlage.id == grosse.id } }
            val start = SystemClock.elapsedRealtimeNanos()
            compose.setContent { CZBOracleRechnerTheme(darkTheme = false) { if (anzeigen) LebensraeumeVerwalten() } }
            gestartet = true
            compose.waitUntil(30000) { compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty() }
            Log.i("UI_LASTTEST", "kartenverwaltung_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(letzterIndex)
            compose.onNodeWithText(grosse.name).performClick()
            // Eine laufend rendernde SceneView hat keinen Animations-Leerlauf.
            // Während dieses Abschnitts wird die Testuhr in echten Bildschritten geführt.
            compose.mainClock.autoAdvance = false
            mitUiThreadProfil("karten-3d-vorschau") {
                compose.onNodeWithText("Vorschau").performClick()
                repeat(60) { compose.mainClock.advanceTimeByFrame(); Thread.sleep(16) }
                compose.onNodeWithText("3D-Vorschau – ${grosse.name}").assertIsDisplayed()
                bildSichern("kartenbibliothek-6144-vorschau")
            }
            compose.onNodeWithText("Schließen").performClick()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.autoAdvance = true
            val editorStart = SystemClock.elapsedRealtimeNanos()
            compose.onNodeWithText("Bearbeiten").performClick()
            compose.onNodeWithText("Kartenname").assertExists()
            Log.i("UI_LASTTEST", "karteneditor_6144_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - editorStart) / 1e6}")
            compose.onNodeWithText("Kartenname").performTextReplacement("ZZ Lasttest gespeichert")
            bildSichern("kartenbibliothek-6144-editor")
            compose.waitUntil(30000) { compose.onAllNodes(hasText("Als eigene Karte speichern") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            val speichernStart = SystemClock.elapsedRealtimeNanos()
            compose.onNodeWithText("Als eigene Karte speichern").performClick()
            compose.waitUntil(30000) { compose.onAllNodesWithText("Lebensräume verwalten").fetchSemanticsNodes().isNotEmpty() && compose.onAllNodesWithText("Kartenname").fetchSemanticsNodes().isEmpty() }
            compose.waitUntil(30000) { compose.onAllNodesWithText("ZZ Lasttest gespeichert").fetchSemanticsNodes().isNotEmpty() }
            Log.i("UI_LASTTEST", "karteneditor_6144_speichern_neuladen_ms=${(SystemClock.elapsedRealtimeNanos() - speichernStart) / 1e6}")
            val gespeichert = runBlocking { ablage.alleKartenLaden().single { it.vorlage.id == grosse.id }.vorlage }
            assertEquals(grosse.copy(name = "ZZ Lasttest gespeichert"), gespeichert)
            compose.onNodeWithText("Löschen").performClick()
            compose.onNodeWithText("Lebensraum löschen?").assertIsDisplayed()
            compose.onNodeWithText("Abbrechen").performClick()
            assertTrue(dateien.last().isFile)
        } finally {
            if (gestartet) {
                compose.runOnUiThread { anzeigen = false }
                compose.mainClock.advanceTimeByFrame()
                compose.mainClock.autoAdvance = true
                compose.waitForIdle()
            }
            dateien.forEach { it.delete() }
        }
    }
}
