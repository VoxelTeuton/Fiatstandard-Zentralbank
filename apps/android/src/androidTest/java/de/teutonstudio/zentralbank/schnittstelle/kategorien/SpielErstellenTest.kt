package de.teutonstudio.zentralbank.schnittstelle.kategorien

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Spieler
import de.teutonstudio.zentralbank.datenbank.Verwaltungsstandort
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.netzwerk.*
import de.teutonstudio.zentralbank.daten.RoomSpielPersistenz
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import de.teutonstudio.zentralbank.protokoll.LobbySpielerAendernDto
import kotlinx.coroutines.runBlocking
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private fun SemanticsNodeInteractionsProvider.bild(name: String) {
    if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
    val test = InstrumentationRegistry.getInstrumentation()
    val bitmap = onRoot().captureToImage().asAndroidBitmap()
    try {
        File(test.targetContext.filesDir, "gruendung-$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    } finally { bitmap.recycle() }
}

class SpielErstellenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun schmaleAnsichtFuehrtOhneMengenlistenDirektZurKarte() {
        val e = SpielanlageEntwurf()
        compose.setContent {
            CZBTheme { Box(Modifier.width(360.dp)) { SpielErstellen(e, {}, { _, _ -> }, {}) } }
        }
        compose.onNodeWithText("Spieleranzahl").assertIsDisplayed()
        compose.onNodeWithText("Startausstattung").assertDoesNotExist()
        compose.onNodeWithTag("vergleichstabelle").assertDoesNotExist()
        compose.onNodeWithText("Gegen Bots").performClick()
        compose.onNodeWithTag("spieler_rolle_1").performScrollTo().assertTextContains("Bot · Vorsichtig")
        compose.onNodeWithText("Nur Bots").performScrollTo().performClick()
        compose.bild("schmal")
        compose.onNodeWithText("Weiter").performClick()
        compose.runOnIdle { assertEquals(Besetzung.ZUSCHAUEN, e.besetzung) }
        warteAufKarte()
        compose.onNodeWithText("Partie starten").assertIsDisplayed().assertIsEnabled()
        compose.bild("schmal-start")
        compose.onNodeWithTag("ausstattung_aendern").performScrollTo().performClick()
        compose.onNodeWithText("Rohstoffe").performClick()
        val name = compose.onAllNodesWithText("Für alle").onLast()
        val links = name.fetchSemanticsNode().boundsInRoot.left
        compose.onNodeWithTag("menge_0_FISCH").performScrollTo().assertIsDisplayed()
        assertEquals(links, name.fetchSemanticsNode().boundsInRoot.left, .5f)
        compose.bild("schmal-tabelle")
    }

    @Test fun ausstattungHatEineOderSiebenZeilenUndNurEineKategorie() {
        val e = SpielanlageEntwurf()
        zeige(e)
        val klein = compose.onNodeWithTag("anzahl_3").fetchSemanticsNode().boundsInRoot
        val gross = compose.onNodeWithTag("anzahl_7").fetchSemanticsNode().boundsInRoot
        assertEquals(klein.top, gross.top, 1f)
        compose.bild("spieler")
        compose.onNodeWithTag("anzahl_7").performClick()
        compose.onNodeWithText("Weiter").performClick()
        warteAufKarte()
        compose.bild("start")
        compose.onNodeWithTag("ausstattung_aendern").performClick()
        compose.onNodeWithTag("menge_0_geld").assertTextEquals("100")
        compose.onNodeWithText("Rohstoffe").performClick()
        compose.onNodeWithTag("menge_0_geld").assertDoesNotExist()
        compose.onNodeWithTag("ausstattung_zeile_1").assertDoesNotExist()
        compose.onNodeWithTag("menge_0_NAHRUNG").assertTextEquals("6").performClick()
        compose.onNodeWithContentDescription("Erhöhen").performClick()
        compose.onNodeWithTag("mengenwert").assertTextContains("7").performTextReplacement("9")
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Je Spieler").performClick()
        compose.onNodeWithTag("vergleichstabelle").performScrollToNode(hasTestTag("ausstattung_zeile_6"))
        compose.onNodeWithTag("menge_6_NAHRUNG").assertTextEquals("9").performClick()
        compose.onNodeWithContentDescription("Verringern").performClick()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithTag("menge_6_NAHRUNG").assertTextEquals("8")
        compose.bild("vergleich")
        compose.onNodeWithTag("vergleichstabelle").performScrollToIndex(0)
        compose.onNodeWithText("Für alle").performClick()
        compose.onNodeWithTag("menge_0_NAHRUNG").assertTextEquals("9")
        compose.onNodeWithTag("ausstattung_zeile_1").assertDoesNotExist()
        compose.onNodeWithText("Gebäude").performClick()
        compose.onNodeWithTag("menge_0_NAHRUNG").assertDoesNotExist()
        compose.onNodeWithTag("menge_0_HAUPTBAHNHOF").assertTextEquals("1").assertIsNotEnabled()
        compose.onNodeWithTag("menge_0_EISENBAHNLINIE").assertTextEquals("9")
        compose.bild("gebaeude")
        compose.onNodeWithText("Übernehmen").performClick()
        compose.runOnIdle {
            assertEquals(9, e.ausstattung.rohstoffe.gemeinsam[Rohstoff.NAHRUNG])
            assertEquals(8, e.ausstattung.rohstoffe.einzeln[6][Rohstoff.NAHRUNG])
        }
        compose.onNodeWithTag("ausstattung_aendern").performClick()
        compose.onNodeWithText("Standardwerte").performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertEquals(9, e.ausstattung.rohstoffe.gemeinsam[Rohstoff.NAHRUNG]) }
    }

    @Test fun wlanBenoetigtProfilUndBehaeltBeiAbgelehnterBerechtigungDenEntwurf() {
        val vm = WlanGruendungViewModel()
        val e = vm.entwurf
        compose.setContent {
            CZBTheme { PartieEinrichtung(e, {}, vm.fehler) { vm.berechtigung(false) } }
        }
        compose.onNodeWithText("Weiter").assertIsNotEnabled()
        compose.bild("gastgeber")
        compose.onNodeWithText("Dein Spielername").performTextReplacement("Anna")
        compose.onNodeWithText("Dein Passwort").performTextReplacement("Test")
        compose.onNodeWithText("Weiter").performClick()
        warteAufKarte()
        compose.onNodeWithTag("ausstattung_aendern").performClick()
        compose.onNodeWithText("Je Spieler").assertDoesNotExist()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithTag("wirtschaft_aendern").performClick()
        compose.onNodeWithTag("warenkorb_NAHRUNG").assertIsDisplayed()
        compose.bild("warenkorb")
        compose.onNodeWithText("Zentralbank").performClick()
        val zeitraum = compose.onNodeWithTag("inflationsrunden")
        zeitraum.performScrollTo().assertTextContains("5").performTextReplacement("0")
        compose.onNodeWithText("Übernehmen").assertIsNotEnabled()
        zeitraum.performTextReplacement("3")
        compose.onNodeWithText("Eigene Zinsstufen (optional)").performScrollTo().performTextReplacement("abc")
        compose.onNodeWithText("Übernehmen").assertIsNotEnabled()
        compose.onNodeWithText("Eigene Zinsstufen (optional)").performTextReplacement("0,5/1 2/2")
        compose.onNodeWithText("Übernehmen").performClick()
        compose.onNodeWithText("Lobby öffnen").assertIsEnabled()
        compose.bild("lobby")
        compose.onNodeWithText("Lobby öffnen").performClick()
        compose.onNodeWithText("Für die WLAN-Lobby", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Lobby öffnen").assertIsEnabled()
        compose.runOnIdle {
            assertEquals("Anna", vm.host.name)
            assertEquals("0,5/1 2/2", e.wirtschaft.stufen)
            assertEquals("3", e.wirtschaft.inflationsRunden)
        }
    }

    @Test fun zurueckAufErsterSeiteBrichtDirektAb() {
        var abbruchAufrufe = 0
        zeige(SpielanlageEntwurf()) { abbruchAufrufe++ }
        compose.onNodeWithText("Zurück").performClick()
        compose.runOnIdle { assertEquals(1, abbruchAufrufe) }
    }

    @Test fun eigeneKartenwahlBleibtErreichbar() {
        zeige(SpielanlageEntwurf())
        compose.onNodeWithText("Weiter").performClick()
        warteAufKarte()
        compose.onNodeWithText("Karte ändern").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Kopie bearbeiten").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Neue Karte bauen").assertIsDisplayed()
        compose.onNodeWithText("Kopie bearbeiten").assertIsDisplayed()
        compose.bild("kartenwahl")
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("2 von 2 · Karte und Start").assertIsDisplayed()
    }

    @Test fun einzelneRollenUndUngueltigeNamenImDunkelmodus() {
        val e = SpielanlageEntwurf()
        compose.setContent { CZBTheme(darkTheme = true) { SpielErstellen(e, {}, { _, _ -> }, {}) } }
        compose.onNodeWithTag("spieler_name_0").performTextReplacement("Spieler 2")
        compose.onNodeWithText("Weiter").assertIsNotEnabled()
        compose.onNodeWithTag("spieler_name_0").performTextReplacement("Anna")
        compose.onNodeWithTag("spieler_rolle_1").performClick()
        compose.onNodeWithText("Bot · Aggressiv").performClick()
        compose.onNodeWithText("Weiter").assertIsEnabled()
        compose.runOnIdle {
            assertEquals(BotProfil.AGGRESSIV, e.plaetze[1].botProfil)
            assertNull(e.plaetze[2].botProfil)
        }
    }

    @Test fun zweiTippsLegenGenauEinePartieAnUndNavigierenErstNachErfolg() {
        val e = SpielanlageEntwurf()
        var aufrufe = 0
        var navigiert = 0
        var fertig: ((Boolean) -> Unit)? = null
        compose.setContent {
            CZBTheme {
                SpielErstellen(e, {}, { spiel, callback ->
                    assertEquals(3, spiel.spielerListe.size)
                    aufrufe++
                    fertig = callback
                }, { navigiert++ })
            }
        }
        compose.onNodeWithText("Weiter").performClick()
        warteAufKarte()
        compose.bild("standard")
        compose.onNodeWithText("Partie starten").performClick()
        compose.onNodeWithText("Spiel wird erstellt …").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, aufrufe)
            assertEquals(0, navigiert)
            fertig?.invoke(true)
        }
        compose.runOnIdle { assertEquals(1, navigiert) }
    }

    private fun warteAufKarte() {
        compose.waitUntil(10000) {
            compose.onAllNodes(hasContentDescription("Vorschau des 3D-Spielbretts")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun zeige(entwurf: SpielanlageEntwurf, nachAbbruch: () -> Unit = {}) {
        compose.setContent { CZBTheme { SpielErstellen(entwurf, nachAbbruch, { _, _ -> }, {}) } }
    }
}

class LokaleSpielanlageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun drehenErhaeltSpielerUndGemeinsameAusstattungSamtAktuellerSeite() {
        drehen(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)
        compose.onNodeWithText("Partie gründen").performClick()
        compose.onNodeWithText("Auf diesem Gerät").performClick()
        compose.onNodeWithText("Spieleranzahl").assertIsDisplayed()
        compose.bild("hoch-spieler")
        compose.onNodeWithTag("spieler_name_0").performScrollTo().performTextReplacement("Anna")
        compose.onNodeWithText("Gegen Bots").performScrollTo().performClick()
        compose.onNodeWithText("Weiter").performClick()
        compose.waitUntil(10000) {
            compose.onAllNodes(hasContentDescription("Vorschau des 3D-Spielbretts")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.bild("hoch-start")
        compose.onNodeWithTag("ausstattung_aendern").performScrollTo().performClick()
        compose.onNodeWithText("Rohstoffe").performClick()
        compose.onNodeWithTag("menge_0_NAHRUNG").performClick()
        compose.onNodeWithTag("mengenwert").performTextReplacement("12")
        compose.onNodeWithText("OK").performClick()
        drehen(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
        compose.onNodeWithTag("menge_0_NAHRUNG").assertTextEquals("12")
        compose.onNodeWithText("Übernehmen").performClick()
        compose.onNodeWithText("Zurück").performClick()
        compose.onNodeWithTag("spieler_name_0").assertTextContains("Anna")
        compose.onNodeWithTag("spieler_rolle_1").assertTextContains("Bot · Vorsichtig")
        compose.onNodeWithText("Weiter").performClick()
        compose.onNodeWithTag("ausstattung_aendern").performClick()
        compose.onNodeWithText("Rohstoffe").performClick()
        compose.onNodeWithTag("menge_0_NAHRUNG").assertTextEquals("12")
    }

    @Test fun lokalerEntwurfKommtInRundeNullUndImSpielstandAn() {
        val activity = compose.activity
        val modell = compose.runOnIdle {
            ViewModelProvider(activity, GameViewModel.GameViewModelFactory(activity.application))[GameViewModel::class.java]
        }
        val e = SpielanlageEntwurf()
        val name = "Test ${UUID.randomUUID()}"
        e.plaetze.first().name = name
        e.besetzen(Besetzung.GEGEN_BOTS)
        e.weiter()
        e.bearbeiten(SpielanlageSeite.AUSSTATTUNG)
        e.ausstattungEntwurf = e.ausstattung.copy(
            geld = e.ausstattung.geld.umschalten(true).ersetzen(1, 15000L),
            rohstoffe = Verteilung(mapOf(Rohstoff.KOHLE to 8, Rohstoff.NAHRUNG to 9)),
        )
        e.uebernehmen()
        e.bearbeiten(SpielanlageSeite.WIRTSCHAFT)
        e.wirtschaftEntwurf = e.wirtschaft.copy(leitzins = "2,75", ziel = "1,5")
        e.uebernehmen()
        e.vorgeschlagen(KartenRessourcen.vorlage(requireNotNull(e.vorschlagDatei)))
        compose.runOnIdle { e.starten { modell.erstelleSpiel(e.spielDaten(it), e::abgeschlossen) } }
        compose.waitUntil(15000) { e.seite == SpielanlageSeite.FERTIG && modell.spielstaende.value.any { name in it.spielerNamen } }
        val id = modell.spielstaende.value.single { name in it.spielerNamen }.id
        try {
            val geladen = AtomicBoolean(false)
            compose.runOnIdle { modell.ladeSpiel(id) { geladen.set(true) } }
            compose.waitUntil(15000) { geladen.get() }
            val stand = requireNotNull(modell.spielZustand.value)
            assertEquals(Spielabschnitt.RUNDE_NULL, stand.spielabschnitt)
            assertEquals(listOf(100L, 150L, 100L).map(Geld::mark), stand.spieler.map { it.geldkonto })
            assertEquals(SpielerSteuerung.BOT, stand.spieler[1].steuerung)
            assertTrue(stand.spieler.all { it.rohstoffe == e.ausstattung.rohstoffe.gemeinsam })
            assertEquals(listOf(5, 5, 5), stand.rundeNullFreieWirtschaftseinheiten.values.toList())
            assertEquals(Basispunkte(275), stand.leitzins)
            assertEquals(Basispunkte(150), stand.geldpolitik.inflationsziel)
        } finally {
            compose.runOnIdle { modell.vernichteSpiel(id) }
            compose.waitUntil(10000) { modell.spielstaende.value.none { it.id == id } }
        }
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


class WlanSpielanlageTest {
    @get:Rule val compose = createAndroidComposeRule<WlanSpielErstellenActivity>()

    @Test fun dreiBereiteSitzungenStartenMitAngezeigtenWerten() {
        val test = InstrumentationRegistry.getInstrumentation()
        val context = test.targetContext
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".uitest"))
        test.uiAutomation.grantRuntimePermission(context.packageName, "android.permission.NEARBY_WIFI_DEVICES")
        val ablage = RoomSpielPersistenz.oeffnen(context).spielAblage
        try {
            compose.onNodeWithText("Dein Spielername").performTextReplacement("Anna")
            compose.onNodeWithText("Dein Passwort").performTextReplacement("Test")
            compose.onNodeWithTag("anzahl_3").performClick()
            compose.onNodeWithText("Weiter").performClick()
            compose.activityRule.scenario.recreate()
            compose.onNodeWithText("2 von 2 · Karte und Start").assertIsDisplayed()
            compose.waitUntil(10000) { compose.onAllNodes(hasText("Lobby öffnen") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Lobby öffnen").performClick()
            compose.waitUntil(15000) { WlanLobbyLaufzeit.zustand.value.host != null }
            val host = requireNotNull(WlanLobbyLaufzeit.zustand.value.host)
            val client = WlanLobbyClient(WlanLobbyEndpunkt("127.0.0.1", host.port, host.lobbyId))
            compose.onNodeWithText("Spiel starten").assertIsNotEnabled()
            runBlocking {
                listOf("Bert" to "BLAU", "Clara" to "VIOLETT").forEach { (name, farbe) ->
                    val sitzung = client.registrieren(name, "Test", farbe)
                    client.spielerAendern(sitzung.sessionToken, LobbySpielerAendernDto(bereit = true))
                }
            }
            compose.onNode(hasText("Bereit") and hasClickAction()).performClick()
            compose.waitUntil(10000) { compose.onAllNodes(hasText("Spiel starten") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Spiel starten").performClick()
            compose.waitUntil(15000) { WlanLobbyLaufzeit.zustand.value.spielEndpunkt != null }
            val id = requireNotNull(WlanLobbyLaufzeit.zustand.value.spielEndpunkt).spielId
            val stand = requireNotNull(runBlocking { ablage.spielLaden(id) }).startzustand
            val standard = SpielVorlagen.FREIER_AUFBAU
            assertEquals(Spielabschnitt.RUNDE_NULL, stand.spielabschnitt)
            assertEquals(standard.leitzins, stand.leitzins)
            assertEquals(standard.warenkorb, stand.warenkorb)
            assertEquals(3, stand.spieler.size)
            assertTrue(stand.spieler.all { it.geldkonto == standard.startGuthaben && it.rohstoffe == standard.startRohstoffe })
            assertTrue(stand.spieler.all { stand.rundeNullRestbestand?.get(it.id) == standard.startBauteile })
            assertEquals(listOf(5, 5, 5), stand.rundeNullFreieWirtschaftseinheiten.values.toList())
            compose.waitUntil(10000) { WlanMehrspielerLaufzeit.zustand.value.sitzung != null }
        } finally {
            val id = WlanLobbyLaufzeit.zustand.value.spielEndpunkt?.spielId
            WlanMehrspielerLaufzeit.verbindungVerlassen()
            WlanLobbyLaufzeit.stoppeHost()
            if (id != null) runBlocking { ablage.spielLoeschen(id) }
        }
    }
}
