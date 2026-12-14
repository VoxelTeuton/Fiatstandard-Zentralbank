package de.teutonstudio.zentralbank.schnittstelle.kategorien

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Spieler
import de.teutonstudio.zentralbank.datenbank.Verwaltungsstandort
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.hasheSpielerPasswort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class SpielErstellenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun spielertabelleZeigtStartwerteUndLaesstBotsOhnePasswortWeiter() {
        val entwurf = SpielanlageEntwurf()
        compose.setContent {
            Box(Modifier.width(360.dp)) { SpielErstellen(entwurf, {}, { _, _ -> }, {}) }
        }
        compose.onNodeWithText("Spieleranzahl").assertIsDisplayed()
        compose.onNodeWithText("Passwort des Spielers").assertDoesNotExist()
        val liste = compose.onNodeWithTag("spielereinrichtung")
        val name = "spieler_name_0"
        val nahrung = "spieler_rohstoff_0_NAHRUNG"
        liste.performScrollToNode(hasTestTag(name))
        val linkeKante = compose.onNodeWithTag(name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left
        compose.onNodeWithTag(nahrung).performScrollTo().assertTextEquals("6")
        compose.onNodeWithTag("spieler_rohstoff_0_EISEN").performScrollTo().assertIsDisplayed().assertTextEquals("0")
        assertEquals(linkeKante, compose.onNodeWithTag(name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left, .5f)
        liste.performScrollToIndex(0)
        compose.onNodeWithTag("nur_bots").performClick()
        compose.onNodeWithText("Weiter").performClick()
        compose.runOnIdle {
            assertTrue(entwurf.nurBots)
            assertEquals(SpielanlageSeite.WIRTSCHAFT, entwurf.seite)
        }
    }

    @Test
    fun gemeinsameAusstattungHatZweiUnabhaengigeListenMitMengenreglern() {
        val entwurf = SpielanlageEntwurf()
        zeige(entwurf)
        compose.onNodeWithText("Gleiche Rohstoffe").performClick()
        val nahrung = "gemeinsamer_rohstoff_NAHRUNG"
        val gebaeude = "gemeinsames_bauteil_hauptbahnhof"
        val tabelle = compose.onNodeWithTag("spielereinrichtung")
        tabelle.performScrollToNode(hasTestTag(nahrung))
        compose.onNodeWithTag(nahrung).assertTextEquals("6")
        compose.onNodeWithContentDescription("Nahrung für alle Spieler erhöhen").performClick()
        compose.onNodeWithTag(nahrung).assertTextEquals("7")
        compose.onNodeWithContentDescription("Nahrung für alle Spieler verringern").performClick()
        compose.onNodeWithTag(nahrung).assertTextEquals("6").performTextReplacement("9")
        compose.onNodeWithTag(gebaeude).assertDoesNotExist()
        tabelle.performScrollToIndex(0)
        compose.onNodeWithText("Gleiche Standardgebäude").performClick()
        tabelle.performScrollToNode(hasTestTag(gebaeude))
        compose.onNodeWithTag(gebaeude).assertTextEquals("1")
        compose.onNodeWithContentDescription("Hauptbahnhof für alle Spieler erhöhen").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Hauptbahnhof für alle Spieler verringern").assertIsNotEnabled()
        // Den Abschnitt am Kopf ausrichten, damit die fixierte Überschrift keinen Regler verdeckt.
        tabelle.performScrollToKey("gebaeudekopf")
        compose.onNodeWithContentDescription("Bahnhof für alle Spieler erhöhen").assertIsDisplayed().performClick()
        compose.onNodeWithTag("gemeinsames_bauteil_bahnhof").assertTextEquals("1")
        compose.runOnIdle { assertEquals("9", entwurf.gemeinsameRohstoffe.getValue(Rohstoffe.NAHRUNG)) }
    }

    @Test
    fun zurueckAufErsterSeiteBrichtDirektAb() {
        var abbruchAufrufe = 0
        zeige(SpielanlageEntwurf(), nachAbbruch = { abbruchAufrufe += 1 })
        compose.onNodeWithText("Zurück").performClick()
        compose.runOnIdle { assertEquals(1, abbruchAufrufe) }
    }

    @Test
    fun kartenauswahlLaedtStatischeVorschau() {
        zeige(SpielanlageEntwurf(startseite = SpielanlageSeite.KARTE))
        val vorschau = "Vorschau des 3D-Spielbretts"
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasContentDescription(vorschau)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(vorschau).assertIsDisplayed()
    }

    @Test
    fun warenkorbUndZentralbankStehenGemeinsamLinksUndRechts() {
        zeige(SpielanlageEntwurf(startseite = SpielanlageSeite.WIRTSCHAFT))
        val warenkorb = compose.onNodeWithText("Inflationswarenkorb").assertIsDisplayed().fetchSemanticsNode()
        val zentralbank = compose.onNodeWithText("Zentralbank").assertIsDisplayed().fetchSemanticsNode()
        assertTrue(warenkorb.boundsInRoot.center.x < zentralbank.boundsInRoot.center.x)
    }

    @Test
    fun individuelleStartbauwerkeSindHorizontalErreichbar() {
        zeige(SpielanlageEntwurf(startseite = SpielanlageSeite.BAUTEILE))
        compose.onNodeWithText("Bauteile für Spieler 1").assertIsDisplayed()
        compose.onNodeWithTag(STARTBAUWERKE_LAZY_ROW).performScrollToIndex(2)
        compose.onNodeWithText("Bauteile für Spieler 3").assertIsDisplayed()
    }

    @Test
    fun abschlussLegtSpielEinmalAnUndNavigiertErstNachErfolg() {
        val entwurf = SpielanlageEntwurf(
            startseite = SpielanlageSeite.BAUTEILE,
            vorbelegteKarte = KartenVorlage(id = "test-vorlage", name = "Testkarte"),
        )
        var anlageAufrufe = 0
        var navigationsAufrufe = 0
        var beiErgebnis: ((Boolean) -> Unit)? = null
        compose.setContent {
            SpielErstellen(
                entwurf = entwurf,
                nachAbbruch = {},
                erstelleSpiel = { _, fertig ->
                    anlageAufrufe += 1
                    beiErgebnis = fertig
                },
                nachAbschluß = { navigationsAufrufe += 1 },
            )
        }

        compose.onNodeWithText("Weiter").performClick()
        compose.onNodeWithText("Spiel wird erstellt …").assertIsDisplayed()

        compose.runOnIdle {
            assertEquals(0, navigationsAufrufe)
            assertEquals(1, anlageAufrufe)
            beiErgebnis?.invoke(true)
        }
        compose.runOnIdle { assertEquals(1, navigationsAufrufe) }
    }

    private fun zeige(entwurf: SpielanlageEntwurf, nachAbbruch: () -> Unit = {}) {
        compose.setContent { SpielErstellen(entwurf, nachAbbruch, { _, _ -> }, {}) }
    }
}

class LokaleSpielanlageTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun drehenErhaeltSpielerUndGemeinsameAusstattungSamtAktuellerSeite() {
        drehen(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)
        compose.onNodeWithText("Partie gründen").performClick()
        compose.onNodeWithText("Auf diesem Gerät").performClick()
        compose.onNodeWithText("Gleiche Rohstoffe").performClick()
        compose.onNodeWithText("Gleiche Standardgebäude").performClick()
        val liste = compose.onNodeWithTag("spielereinrichtung")
        val name = "spieler_name_0"
        val nahrung = "gemeinsamer_rohstoff_NAHRUNG"
        val bahnhof = "gemeinsames_bauteil_bahnhof"
        liste.performScrollToNode(hasTestTag(name))
        compose.onNodeWithTag(name).performTextReplacement("Anna")
        compose.onNodeWithTag("spieler_bot_0").performClick()
        liste.performScrollToNode(hasTestTag(nahrung))
        compose.onNodeWithTag(nahrung).performTextReplacement("12")
        liste.performScrollToNode(hasTestTag(bahnhof))
        compose.onNodeWithTag(bahnhof).performTextReplacement("3")

        compose.onNodeWithText("Weiter").performClick()
        compose.onNodeWithText("2 von 4 · Wirtschaft").assertIsDisplayed()
        val zinsen = hasText("Leitzins ·", substring = true)
        if (compose.onAllNodes(zinsen).fetchSemanticsNodes().isNotEmpty()) compose.onNode(zinsen).performClick()
        compose.onNodeWithText("Leitzinssatz").performTextReplacement("17.5")
        drehen(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
        compose.onNodeWithText("Inflationswarenkorb").assertIsDisplayed()
        compose.onNodeWithText("Leitzinssatz").assertTextContains("17.5")
        compose.onNodeWithText("Zurück").performClick()
        liste.performScrollToNode(hasTestTag(name))
        compose.onNodeWithTag(name).assertTextEquals("Anna")
        compose.onNodeWithTag("spieler_bot_0").assertIsOn()
        liste.performScrollToNode(hasTestTag(nahrung))
        compose.onNodeWithTag(nahrung).assertTextEquals("12")
        liste.performScrollToNode(hasTestTag(bahnhof))
        compose.onNodeWithTag(bahnhof).assertTextEquals("3")

        drehen(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)
        liste.performScrollToNode(hasTestTag(nahrung))
        compose.onNodeWithTag(nahrung).assertTextEquals("12")
    }

    @Test
    fun geladenerGeschuetzterSpielstandPrueftWeiterhinDasPasswort() {
        val activity = compose.activity
        val modell = compose.runOnIdle {
            ViewModelProvider(activity, GameViewModel.GameViewModelFactory(activity.application))[GameViewModel::class.java]
        }
        val name = "Passworttest ${UUID.randomUUID()}"
        val passwort = "Testpasswort"
        val hauptbahnhof = mapOf(Verwaltungsstandort.HAUPTBAHNHOF to 1)
        val spiel = Spiel(
            leitzinssatz = 15f,
            spieler = listOf(
                Spieler(name, hauptbahnhof, passwortHash = hasheSpielerPasswort(passwort)),
                Spieler("Bert", hauptbahnhof),
                Spieler("Clara", hauptbahnhof),
            ).associateWith { 100.toZahlungsmittel() },
            warenkorb = mapOf(Rohstoffe.NAHRUNG to 1),
            inflationsziel = 2f,
            normaleAbweichung = .5f,
            starkeAbweichung = 2f,
            karte = KartenVorlage(id = "passworttest", name = "Passworttest").alsSpielkarte(),
        )
        val anlageErfolgreich = AtomicReference<Boolean>()
        compose.runOnIdle { modell.erstelleSpiel(spiel, anlageErfolgreich::set) }
        compose.waitUntil(10_000) { anlageErfolgreich.get() != null }
        assertEquals(true, anlageErfolgreich.get())
        val id = modell.spielstaende.value.single { name in it.spielerNamen }.id
        try {
            val geladen = AtomicBoolean(false)
            compose.runOnIdle { modell.ladeSpiel(id) { geladen.set(true) } }
            compose.waitUntil(10_000) { geladen.get() }
            compose.runOnIdle {
                assertEquals(listOf(name), modell.passwortGeschuetzteSpieler(listOf(name, "Bert")))
                assertFalse(modell.pruefeSpielerPasswoerter(mapOf(name to "falsch")))
                assertTrue(modell.pruefeSpielerPasswoerter(mapOf(name to passwort)))
            }
        } finally {
            compose.runOnIdle { modell.vernichteSpiel(id) }
            compose.waitUntil(10_000) { modell.spielstaende.value.none { it.id == id } }
        }
    }

    private fun drehen(anfrage: Int, erwartet: Int) {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = anfrage }
        compose.waitUntil(timeoutMillis = 10_000) {
            var ausrichtung: Int? = null
            compose.activityRule.scenario.onActivity { ausrichtung = it.resources.configuration.orientation }
            ausrichtung == erwartet
        }
    }
}
