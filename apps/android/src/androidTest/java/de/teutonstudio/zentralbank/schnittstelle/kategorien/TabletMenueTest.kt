package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import de.teutonstudio.zentralbank.spielui.LokalerSpielabschluss
import de.teutonstudio.zentralbank.spielui.WlanPartieHud
import de.teutonstudio.zentralbank.spielui.SpielUiZustand
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.spielui.PlanTabelle
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.spielui.PhasenPlanUebersicht
import de.teutonstudio.zentralbank.spielui.VertragsUnterschriften
import de.teutonstudio.zentralbank.spielui.stiftZeichnung
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.spielui.UrkundenArchiv
import de.teutonstudio.zentralbank.spielui.VertragsPruefung
import de.teutonstudio.zentralbank.datenbank.RohstoffHandel
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.datenbank.Spieler as LokalerSpieler
import de.teutonstudio.zentralbank.datenbank.erstelleTestSpielstand
import de.teutonstudio.zentralbank.datenbank.marktangebotAnwenden
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto
import de.teutonstudio.zentralbank.spielui.EventDatenseite
import de.teutonstudio.zentralbank.spielui.LokaleWirtschaftsSeite
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereich
import de.teutonstudio.zentralbank.spielui.SpielEventHost
import de.teutonstudio.zentralbank.spielui.SpielEventInhalt
import de.teutonstudio.zentralbank.spielui.SpielEventReducer
import de.teutonstudio.zentralbank.spielui.ZugplanTaste
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TabletMenueTest {
    @get:Rule val compose = createComposeRule()

    private fun bild(name: String) {
        if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
        compose.waitForIdle()
        val test = InstrumentationRegistry.getInstrumentation()
        test.uiAutomation.waitForIdle(400, 4000)
        val bild = test.uiAutomation.takeScreenshot()
        java.io.File(test.targetContext.getExternalFilesDir(null), "$name.png").outputStream().use {
            bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bild.recycle()
    }

    @Test fun ansichtBleibtBeimRundenwechselMitAktionsfensterMarkiert() {
        val stand = erstelleTestSpielstand().second.sitzung().zustand
        val runde = mutableStateOf(1)
        val arbeitsbereich = mutableStateOf(SpielEventArbeitsbereich())
        compose.setContent {
            CZBTheme(darkTheme = false) {
                val aktuell = arbeitsbereich.value
                val phase = aktuell.events.any { it.id == aktuell.aktivesEventId && it.istPhase }
                Spielmenü(stand.copy(rundenzähler = runde.value), "", null, {}, {}, {},
                    aktiverBereich = if (phase) SpielmenueBereich.AKTIONEN else null,
                    beiBrett = { arbeitsbereich.value = SpielEventReducer.minimieren(aktuell) },
                    kartenInhalt = {})
            }
        }
        fun wechseln() = compose.runOnIdle {
            runde.value++
            arbeitsbereich.value = SpielEventReducer.phaseAbgleichen(arbeitsbereich.value, runde.value.toLong(), "Zug")
        }
        wechseln()
        compose.onNodeWithText("Brett").assertIsSelected()
        compose.onNodeWithText("Karte").assertIsNotSelected().performScrollTo().performClick()
        wechseln()
        compose.onNodeWithText("Karte").assertIsSelected()
        compose.onNodeWithText("Brett").assertIsNotSelected()
    }

    @Test fun lokaleKontenBleibenUnterDerSpielleisteErreichbar() {
        val sitzung = erstelleTestSpielstand().second.sitzung()
        val stand = sitzung.zustand
        val id = requireNotNull(stand.aktiverSpieler)
        val plan = requireNotNull(sitzung.planFuer(id))
        val arbeitsbereich = mutableStateOf(SpielEventArbeitsbereich())
        compose.setContent {
            CZBTheme(darkTheme = false) {
                val aktuell = arbeitsbereich.value
                val inhalt = aktuell.events.find { it.id == aktuell.aktivesEventId }?.inhalt as? SpielEventInhalt.Datenseite
                SpielEventHost(aktuell, { arbeitsbereich.value = it }, spielbrett = { fenster ->
                    Spielmenü(stand, "", null, { bereich ->
                        arbeitsbereich.value = SpielEventReducer.dialogOeffnen(aktuell, EventDatenseite.valueOf(bereich.name))
                    }, {}, {}, aktiverBereich = inhalt?.let { SpielmenueBereich.valueOf(it.seite.name) },
                        beiBrett = { arbeitsbereich.value = SpielEventReducer.minimieren(aktuell) },
                        planTaste = { aktiv, oeffnen -> ZugplanTaste(plan, emptyList(), aktiv, oeffnen) },
                        kartenInhalt = fenster)
                }) { event, _ ->
                    val seite = (event.inhalt as SpielEventInhalt.Datenseite).seite
                    LokaleWirtschaftsSeite(seite, stand, id, { _, _, _, _, _ -> }, { _, _, _ -> }, {}) {}
                }
            }
        }
        fun tippen(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        tippen("Finanzen")
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("konten-liste").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Finanzen").assertIsSelected()
        compose.onNodeWithTag("spiel-unterleiste").assertDoesNotExist()
        compose.onNodeWithText("Bestand").assertIsDisplayed()
        compose.onNodeWithText("Zugplan (0)").assertIsDisplayed()
        val kopf = compose.onNodeWithTag("spiel-navigation").fetchSemanticsNode().boundsInRoot
        val reiter = compose.onNodeWithTag("spiel-bereich:SALDO").assertIsSelected().fetchSemanticsNode().boundsInRoot
        val liste = compose.onNodeWithTag("konten-liste").fetchSemanticsNode().boundsInRoot
        assertTrue(kopf.bottom <= reiter.top && reiter.bottom <= liste.top)
        bild("seiten-saldo")
        tippen("Fremdkapital")
        tippen("Finanzen")
        compose.onNodeWithTag("spiel-bereich:SCHULDEN").assertIsSelected()
        tippen("Handel")
        compose.onNodeWithText("Handel").assertIsSelected()
        tippen("Auslandsbilanz")
        tippen("Mehr")
        compose.onNodeWithTag("spiel-bereich:PARTIE").assertIsSelected()
        tippen("Finanzen")
        compose.onNodeWithTag("spiel-bereich:SCHULDEN").assertIsSelected()
        tippen("Karte")
        compose.onNodeWithText("Karte").assertIsSelected()
        tippen("Handel")
        compose.onNodeWithTag("spiel-bereich:AUSSENHANDEL").assertIsSelected()
        tippen("Brett")
        compose.onNodeWithText("Brett").assertIsSelected()
    }

    @Test fun unterleisteUndEingabenFolgenDemOeffnungsweg(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val auswertung = requireNotNull(sitzung.planAuswertung(bruno))
        val quelle = LagerOrtBestand(KartenOrt.Ecke(ost), ost, 10, mapOf(Rohstoff.BRETTER to 4), true)
        val ziel = LagerOrtBestand(KartenOrt.Ecke(west), west, 9, emptyMap(), true)
        val lager = LagerBeobachtung(listOf(quelle, ziel), emptyList(), emptyMap(), setOf(Rohstoff.BRETTER),
            emptyList(), emptyList(), emptyList())
        val stand = sitzung.vorschauZustand
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand.copy(marktpreise = mapOf(Rohstoff.BRETTER to Geld.cent(230))), bruno)
            .copy(karte = null, lager = lager, handelsbelege = stand.belegeFuer(bruno))
        val antwort = SpielBeobachtungAntwortDto(spielId = "12", spieler = bruno.wert,
            revision = 2, beobachtung = sicht, plan = plan, planVerlauf = auswertung.verlauf)
        compose.setContent {
            CZBTheme(darkTheme = true) {
                WlanPartieHud(SpielUiZustand(sicht, 2, sitzung.erlaubteAktionen(bruno)), {}, {}, planAntwort = antwort)
            }
        }
        fun tippen(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        fun fuss() = compose.onNodeWithTag("spiel-unterleiste")
        tippen("Aktionen")
        val oben = compose.onNodeWithTag("aktionsleiste").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(oben.bottom <= fuss().fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithTag("verarbeitung").assertIsDisplayed()
        tippen("Aktionen")
        compose.onNodeWithTag("aktionsleiste").assertDoesNotExist()
        tippen("Vorräte")
        fuss().assertIsDisplayed()
        compose.onNodeWithText("Vorräte").assertIsSelected()
        compose.onNodeWithText("Vorräte nach Lagerort").assertIsDisplayed()
        compose.onNodeWithText("Marktwert · 9,20 ℳ").assertIsDisplayed()
        compose.onNodeWithText("Marktwert · 0,00 ℳ").assertIsDisplayed()
        bild("seiten-vorraete")
        tippen("Von hier verlagern")
        compose.onNodeWithText("9 frei", substring = true).performClick()
        compose.onNodeWithText("Bretter · 4 verfügbar").performTextReplacement("2")
        tippen("Finanzen")
        fuss().assertDoesNotExist()
        compose.onNodeWithText("Zugplan (2)").performClick()
        fuss().assertDoesNotExist()
        compose.onNodeWithText("Zugplan (2)").assertIsSelected()
        compose.onNodeWithText("Wirtschaftlich · 2").performClick()
        tippen("Urkunde öffnen")
        compose.onNodeWithText("Zum Zugplan").assertIsDisplayed()
        compose.onNodeWithTag("spiel-navigation").assertIsDisplayed()
        tippen("Finanzen")
        compose.onNodeWithText("Zugplan (2)").performClick()
        compose.onNodeWithText("Zum Zugplan").performClick()
        compose.onNodeWithText("Wirtschaftlich · 2").assertIsSelected()
        tippen("Karte")
        tippen("Vorräte")
        compose.onNodeWithText("Bretter · 4 verfügbar").assertTextContains("2")
        compose.onNodeWithText("Schließen").performClick()
        tippen("Vorräte")
        compose.onNodeWithText("Von hier verlagern").assertIsDisplayed()
        compose.onNodeWithText("Zug beenden").assertIsEnabled().performClick()
        compose.onAllNodesWithText("Weiterplanen").onLast().performClick()
        fuss().assertIsDisplayed()
        compose.onNodeWithText("Zugplan (2)").assertIsSelected()
        tippen("Urkunde öffnen")
        fuss().assertIsDisplayed()
        bild("seiten-urkunde")
        tippen("Finanzen")
        fuss().assertDoesNotExist()
        compose.onNodeWithText("Zugplan (2)").performClick()
        compose.onNodeWithText("Zum Zugplan").assertIsDisplayed()
        fuss().assertDoesNotExist()
    }

    @Test fun kombinierteBrettdialogeErhaltenIhreAuswahl(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val stand = sitzung.vorschauZustand
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, bruno).copy(karte = null, handelsbelege = stand.belegeFuer(bruno))
        val ui = SpielUiZustand(sicht, 2, sitzung.erlaubteAktionen(bruno))
        compose.setContent {
            CZBTheme(darkTheme = false) {
                WlanPartieHud(ui, {}, {}, geraeteSpieler = listOf("Bruno", "Clara"), betrachteterSpieler = "Bruno")
            }
        }
        fun oeffnen(name: String) = compose.onNodeWithText(name).performScrollTo().performClick()
        fun reiter(name: String) = compose.onNodeWithTag("spiel-bereich:$name")
        oeffnen("Handel")
        reiter("MARKTPLATZ").assertIsSelected()
        compose.onNodeWithText("Handelsgüter").assertIsDisplayed()
        bild("reiter-handel")
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("0 → 2").assertIsDisplayed()
        reiter("AUSSENHANDEL").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Hafenhandel").assertIsDisplayed()
        bild("reiter-aussenhandel")
        reiter("URKUNDEN").performScrollTo().performClick().assertIsSelected()
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        compose.onNodeWithText("H-12-03 · Runde 12").assertIsDisplayed()
        bild("reiter-urkunden")
        compose.onNodeWithText("Minimieren").performClick()
        oeffnen("Handel")
        reiter("URKUNDEN").assertIsSelected()
        reiter("MARKTPLATZ").performScrollTo().performClick()
        compose.onNodeWithText("0 → 2").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        oeffnen("Handel")
        compose.onNodeWithText("0 → 1").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        oeffnen("Finanzen")
        reiter("SALDO").assertIsSelected().assertTextEquals("Eigenkapital", "Saldo")
        compose.onNodeWithText("Spielerkonten").assertIsDisplayed()
        bild("reiter-finanzen")
        reiter("SCHULDEN").performScrollTo().performClick().assertIsSelected().assertTextEquals("Fremdkapital", "Anleihen")
        compose.onNodeWithText("Offene Anleihen").assertIsDisplayed()
        bild("reiter-schulden")
        compose.onNodeWithText("Minimieren").performClick()
        oeffnen("Finanzen")
        reiter("SCHULDEN").assertIsSelected()
        reiter("WAEHRUNGSPOLITIK").performScrollTo().performClick().assertIsSelected().assertTextEquals("Währungspolitik")
        compose.onNodeWithText("Der Host liefert nur den Verlauf des festen Warenkorbs.").assertExists()
        compose.onNodeWithText("Schließen").performClick()
        oeffnen("Finanzen")
        reiter("SALDO").assertIsSelected()
        compose.onNodeWithText("Schließen").performClick()
        oeffnen("Mehr")
        reiter("PARTIE").assertIsSelected()
        compose.onNodeWithText("Verbindung verlassen").assertIsDisplayed()
        bild("reiter-mehr")
        // Die laufende 3D-Vorschau sowie das PDF prüft KatalogZugaengeTest per UiAutomation.
        reiter("REGELBUCH").performScrollTo().assertIsDisplayed()
        reiter("PDF").performScrollTo().assertIsDisplayed()
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        compose.onNodeWithText("Schließen").performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test fun waehrungspolitikVergleichtWarenGebaeudeUndTeilkoerbe(): Unit = with(Kuestenprobe) {
        val korb = mapOf(Rohstoff.FISCH to 2, Rohstoff.BRETTER to 3, Rohstoff.EISEN to 1, Rohstoff.STAHL to 1, Rohstoff.ZIEGEL to 2)
        fun preise(runde: Int) = mapOf(
                Rohstoff.FISCH to Geld.cent(460L + runde % 4 * 19),
                Rohstoff.BRETTER to Geld.cent(950L + runde * 7 + runde % 3 * 30),
                Rohstoff.EISEN to Geld.cent(740L + runde * 15 - runde % 4 * 13),
                Rohstoff.STAHL to Geld.cent(1500L - runde * 8 + runde % 5 * 28),
                Rohstoff.ZIEGEL to Geld.cent(380L + runde * 3 + runde % 2 * 18),
            )
        fun wert(runde: Int) = korb.entries.sumOf { (ware, n) -> preise(runde).getValue(ware).centWert.toInt() * n }
        val zinsen = listOf(150, 200, 200, 200, 150, 150, 200, 250, 250, 200, 250, 250)
        val werte = (1..12).map { runde ->
            val rate = if (runde == 1) null else {
                val alt = wert(runde - 1)
                Basispunkte((wert(runde) - alt) * 10_000 / alt)
            }
            Rundenwerte(runde, preise(runde), Basispunkte(zinsen[runde - 1]), rate)
        }
        val zuege = werte.zipWithNext().flatMap { (alt, neu) ->
            val erster = neu.marktpreise.filterKeys { it == Rohstoff.FISCH || it == Rohstoff.ZIEGEL }
            val zweiter = neu.marktpreise.filterKeys { it != Rohstoff.STAHL }
            listOf(erster, zweiter, null).mapIndexed { sitz, bisher ->
                val zeit = PreisZeitpunkt(alt.runde, sitz, 3, (alt.runde - 1) * 3L + sitz + 1)
                PreisSnapshot(zeit, alt.marktpreise, bisher)
            }
        }
        val stand = start().copy(inflationsWarenkorb = korb, leitzins = werte.last().leitzins,
            rundenwerte = werte, preisHistorie = zuege)
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, bruno, mitZwischenpreisen = true).copy(karte = null)
        val antwort = de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto(
            spielId = "12", spieler = bruno.wert, revision = 2, beobachtung = sicht, rundenwerte = werte)
        compose.setContent {
            CZBTheme(darkTheme = false) {
                WlanPartieHud(SpielUiZustand(sicht, 2), {}, {}, planAntwort = antwort)
            }
        }
        fun tippen(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        fun reihe(id: String) = compose.onNodeWithTag("inflation:$id")
        fun einzel(id: String) = compose.onNodeWithTag("einzelpreis:$id")
        tippen("Finanzen")
        tippen("Währungspolitik")
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("inflationsdiagramm").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("inflationsdiagramm").assertIsDisplayed()
        reihe("leitzins").assertIsOn().assertTextContains("2,50 %")
        val teil = compose.onNodeWithText("Teilwarenkorb")
        val einzeln = compose.onNodeWithText("Einheitswarenkorb")
        for (id in listOf("erzeuger", "verbraucher", "erzeuger-teil", "verbraucher-teil")) reihe(id).assertIsOff()
        teil.assertIsOff().performScrollTo().performClick().assertIsOn()
        einzeln.assertIsOff()
        reihe("erzeuger-teil").assertIsOn().performClick()
        teil.performClick().assertIsOn()
        teil.performClick().assertIsOff()
        reihe("erzeuger-teil").assertIsOff()
        reihe("verbraucher-teil").assertIsOff()
        einzeln.performClick().assertIsOn()
        teil.performClick().assertIsOn()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("inflationsdiagramm").fetchSemanticsNodes().isNotEmpty() }
        for (gruppe in listOf("erzeuger", "verbraucher")) {
            val links = reihe("$gruppe-teil").performScrollTo().fetchSemanticsNode().boundsInRoot
            val rechts = reihe(gruppe).fetchSemanticsNode().boundsInRoot
            assertTrue(links.right <= rechts.left && links.top == rechts.top)
        }
        reihe("erzeuger").assertTextContains("Teilwert · 2/9 Waren", substring = true)
        reihe("verbraucher").assertTextContains("Teilwert · 3/7 Waren", substring = true)
        einzel("FISCH").assertTextContains("2 ×")
        einzel("BRETTER").assertTextContains("-4,87 %").assertTextContains("+0,48 %")
        einzel("LEHM").assertTextContains("0,00 %")
        bild("waehrungspolitik")
        reihe("leitzins").performClick().assertIsOff()
        compose.onNodeWithText("2,50 %").assertIsDisplayed()
        reihe("fest").assertIsOn()
        reihe("leitzins").performClick().assertIsOn()
        for (id in listOf("fest", "erzeuger", "erzeuger-teil", "verbraucher", "verbraucher-teil")) {
            reihe(id).performScrollTo().assertIsOn().performClick().assertIsOff().performClick()
        }
        einzel("FISCH").performScrollTo().performClick().assertIsOn()
        tippen("Gebäude")
        einzel("HAUPTBAHNHOF").assertDoesNotExist()
        einzel("BOHRINSEL").assertExists()
        einzel("GROSSBAHNHOF").performScrollTo().performClick().assertIsOn()
        reihe("FISCH").assertIsOn()
        reihe("GROSSBAHNHOF").assertIsOn()
        compose.onNodeWithText("Minimieren").performClick()
        tippen("Finanzen")
        compose.onNodeWithTag("spiel-bereich:WAEHRUNGSPOLITIK").assertIsSelected()
        einzel("GROSSBAHNHOF").assertIsOn()
        reihe("leitzins").performScrollTo().performTouchInput { longClick() }
        reihe("leitzins").assertIsOn()
        reihe("fest").assertIsOff()
        reihe("FISCH").assertDoesNotExist()
        einzel("GROSSBAHNHOF").assertIsOff()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Wertetabelle · 1 Reihe").fetchSemanticsNodes().isNotEmpty() }
        tippen("Wertetabelle · 1 Reihe")
        compose.onNodeWithText("Runde 11 · nach Zug 32").assertIsDisplayed()
        compose.onNodeWithText("Finanzen").assertIsSelected()
        tippen("Handel")
        tippen("Finanzen")
        compose.onNodeWithText("Zum Diagramm").performClick()
        tippen("Rohstoffe")
        einzel("FISCH").performScrollTo().performTouchInput { longClick() }
        reihe("leitzins").assertIsOff()
        reihe("fest").assertIsOff()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Wertetabelle · 1 Reihe").fetchSemanticsNodes().isNotEmpty() }
        tippen("Wertetabelle · 1 Reihe")
        compose.onNodeWithText("Runde 12").assertIsDisplayed()
        compose.onNodeWithText("Runde 11 · nach Zug 32").assertIsDisplayed()
        compose.onNodeWithText("Zum Diagramm").performClick()
    }

    @Test fun hauptmenueSchmalUndDunkel() {
        var geladen = -1L
        compose.setContent {
            CZBTheme(darkTheme = true) {
                Box(Modifier.size(360.dp, 640.dp)) {
                    Hauptmenü({}, {}, {}, {}, letzte = SpielstandUebersicht(7, listOf("Ada", "Bruno"), 12),
                        beiFortsetzen = { geladen = it })
                }
            }
        }
        bild("schmal")
        compose.onNodeWithText("Fortsetzen").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(7L, geladen) }
        listOf("Vorlagen", "Lebensräume", "Regelbuch", "Spielstände").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithText("Partie gründen").performScrollTo().performClick()
        compose.onNodeWithText("Auf diesem Gerät").assertIsDisplayed()
        compose.onNodeWithText("Netzwerkpartie").assertIsDisplayed()
    }

    @Test fun aufDemBlattZeichnenUndDurchKuerzelErsetzen() {
        val zeichen = mutableStateOf("")
        compose.setContent {
            CZBTheme(darkTheme = true) {
                Box(Modifier.size(640.dp, 280.dp)) {
                    VertragsUnterschriften("Bruno", "Clara", 1, zeichen.value) { zeichen.value = it }
                }
            }
        }
        val feld = compose.onNodeWithTag("vertrag-zeichnung")
        feld.assert(hasAnyAncestor(hasTestTag("vertrag:unterschrift:1"))).performTouchInput { swipeRight() }
        compose.onNodeWithText("Übernehmen").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, stiftZeichnung(zeichen.value)?.striche?.size) }
        compose.onNodeWithText("Zeichnung entfernen").performClick()
        compose.runOnIdle { assertEquals("", zeichen.value) }
        compose.onNodeWithText("Kürzel eingeben").performClick()
        feld.assertDoesNotExist()
        compose.onNodeWithText("Kürzel · Clara").performTextReplacement("Cl")
        compose.runOnIdle { assertEquals("Cl", zeichen.value) }
    }


    @Test fun vomZugplanZumBelegUndZurueck(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val auswertung = requireNotNull(sitzung.planAuswertung(bruno))
        compose.setContent {
            CZBTheme(darkTheme = false) {
                PhasenPlanUebersicht(plan, auswertung.konflikte, { _, _ -> }, {}, {}, { _, _ -> },
                    verlauf = auswertung.verlauf, runde = auswertung.vorschau.rundenzähler, belege = auswertung.vorschau.handelsbelege)
            }
        }
        compose.onNodeWithText("Zugplan (2)").performClick()
        compose.onNodeWithText("-20").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("+2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("71").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Stahl, plus 2").assertIsDisplayed()
        compose.onNodeWithText("91").assertIsDisplayed()
        compose.onNodeWithText("-1").assertIsDisplayed()
        compose.onNodeWithText("Verwerfen").assertDoesNotExist()
        bild("plan")
        compose.onNodeWithText("Wirtschaftlich · 2").performClick()
        compose.onNodeWithText("Urkunde öffnen").performScrollTo().performClick()
        compose.onNodeWithText("Handelsvertrag · H-12-03").assertIsDisplayed()
        compose.onNodeWithText("Kürzel · Br").assertIsDisplayed()
        compose.onNodeWithText("Kürzel · Cl").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("91 → 71").assertIsDisplayed()
        compose.onNodeWithText("0 → 2").assertIsDisplayed()
        compose.onNodeWithText("Mit Plan · 0 Stahl").assertIsDisplayed()
        compose.onNodeWithTag("vertrag-zeichnung").assertDoesNotExist()
        bild("urkunde")
        compose.onNodeWithText("Zum Zugplan").performClick()
        compose.onNodeWithText("Wirtschaftlich · 2").assertIsSelected()
        compose.onNodeWithTag("plan_schritt:${plan.eintraege.first().id}").assertIsSelected()
        compose.onNodeWithText("Urkunde öffnen").performClick()
        compose.onNodeWithText("Schritt 2 im Plan zeigen").performClick()
        compose.onNodeWithTag("plan_schritt:${plan.eintraege.last().id}").assertIsSelected()
        compose.onNodeWithText("Baukosten").assertIsDisplayed()
        compose.onNodeWithText("Militärisch · 0").performClick()
        compose.onNodeWithText("Keine Schritte in dieser Kategorie.").assertIsDisplayed()
        compose.onNodeWithText("71").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Weiterplanen").performClick()
        compose.onNodeWithText("Zugplan (2)").assertIsDisplayed()
    }

    @Test fun langerPlanMerktZeileUndScrollposition(): Unit = with(Kuestenprobe) {
        val basis = start()
        val sitzung = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            when (it.id) {
                bruno -> it.copy(geldkonto = Geld.mark(1000))
                clara -> it.copy(rohstoffe = mapOf(Rohstoff.STAHL to 80))
                else -> it
            }
        }))
        repeat(40) { sitzung.lokalerVertrag(angebot, "Cl").getOrThrow() }
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val auswertung = requireNotNull(sitzung.planAuswertung(bruno))
        assertEquals(40, plan.eintraege.size)
        assertEquals(emptyList<PlanKonflikt>(), auswertung.konflikte)
        compose.setContent {
            CZBTheme(darkTheme = true) {
                PhasenPlanUebersicht(plan, auswertung.konflikte, { _, _ -> }, {}, {}, { _, _ -> },
                    verlauf = auswertung.verlauf, runde = basis.rundenzähler, belege = auswertung.vorschau.handelsbelege)
            }
        }
        compose.onNodeWithText("Zugplan (40)").performClick()
        val liste = compose.onNodeWithTag("phasenplanung_liste")
        liste.performScrollToIndex(39)
        val zeile = compose.onNodeWithTag("plan_schritt:${plan.eintraege.last().id}")
        zeile.performClick()
        val position = zeile.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Phasenbeginn").assertIsDisplayed()
        compose.onNodeWithText("200").assertIsDisplayed()
        compose.onNodeWithText("Abschluss prüfen").assertIsDisplayed()
        bild("plan-lang")
        compose.onNodeWithText("Urkunde öffnen").performClick()
        compose.onNodeWithText("Handelsvertrag · ${plan.eintraege.last().einigungId}").assertIsDisplayed()
        compose.onNodeWithText("Zum Zugplan").performClick()
        assertEquals(position, zeile.assertIsSelected().fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("Alle Werte").performClick()
        compose.onNodeWithText("Eisen").performScrollTo().assertIsDisplayed()
        zeile.assertIsDisplayed()
        compose.onNodeWithText("Nur Änderungen").performClick()
        compose.onNodeWithText("200").assertIsDisplayed()
    }

    @Test fun leererPlanUndAbschlussBuchenNurNachZustimmung(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val verlauf = requireNotNull(sitzung.planAuswertung(bruno)?.verlauf)
        var buchungen = 0
        compose.setContent {
            CZBTheme { PhasenPlanUebersicht(plan, emptyList(), { _, _ -> }, {}, { buchungen++ }, { _, _ -> }, verlauf = verlauf) }
        }
        compose.onNodeWithText("Zugplan (0)").performClick()
        compose.onNodeWithText("Noch keine Aktionen geplant.").assertIsDisplayed()
        compose.onNodeWithText("Abschluss prüfen").performClick()
        compose.onAllNodesWithText("Weiterplanen").onLast().performClick()
        compose.runOnIdle { assertEquals(0, buchungen) }
        compose.onNodeWithText("Abschluss prüfen").performClick()
        compose.onNodeWithText("Epizug beenden").performClick()
        compose.runOnIdle { assertEquals(1, buchungen) }
    }

    @Test fun sperreZeigtDieFehlmengeUndDenNaechstenSchritt(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        val plan = requireNotNull(sitzung.planFuer(bruno)).copy(eintraege = listOf(PlanEintrag("bau", bau)))
        val probe = SpielSitzung(start(), planungen = mapOf(bruno.wert to plan))
        val auswertung = requireNotNull(probe.planAuswertung(bruno))
        compose.setContent {
            CZBTheme { PhasenPlanUebersicht(plan, auswertung.konflikte, { _, _ -> }, {}, {}, { _, _ -> }, verlauf = auswertung.verlauf) }
        }
        compose.onNodeWithText("Zugplan (1)", substring = true).performClick()
        compose.onNodeWithText("Abschluss prüfen").assertIsNotEnabled()
        compose.onNodeWithText("Es fehlen 2 Stahl.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Produktion, Import, Handel", substring = true).performScrollTo().assertIsDisplayed()
    }

    private fun SemanticsNodeInteraction.strich(vararg punkte: Pair<Int, Int>) = performTouchInput {
        val weg = punkte.map { (x, y) -> percentOffset(x / 100f, y / 100f) }
        down(weg.first())
        weg.drop(1).forEach { moveTo(it) }
        up()
    }

    @Test fun marktplatzOeffnetSofortDieUnterschriftImTestspiel() {
        val sitzung = erstelleTestSpielstand().second.sitzung()
        val stand = sitzung.zustand
        val id = requireNotNull(stand.aktiverSpieler)
        val markt = SpielEventReducer.datenseiteOeffnen(SpielEventArbeitsbereich(), EventDatenseite.MARKTPLATZ)
        val zustand = mutableStateOf(stand)
        val bereich = mutableStateOf(markt)
        compose.setContent {
            CZBTheme(darkTheme = false) {
                SpielEventHost(bereich.value, { bereich.value = it }, belege = zustand.value.belegeFuer(id),
                    spielbrett = { fenster ->
                        Spielmenü(zustand.value, "", null, {}, {}, {}, aktiverBereich = SpielmenueBereich.MARKTPLATZ,
                            planTaste = { aktiv, oeffnen ->
                                ZugplanTaste(requireNotNull(sitzung.planFuer(id)), emptyList(), aktiv, oeffnen)
                            }, kartenInhalt = fenster)
                    }) { event, _ ->
                    val seite = (event.inhalt as SpielEventInhalt.Datenseite).seite
                    LokaleWirtschaftsSeite(seite, zustand.value, id,
                        beiHandelMk2 = { _, _, _, _, _ -> error("Unerwarteter Handelsdialog") },
                        beiVertrag = { angebot, gegen, fertig ->
                            sitzung.marktangebotAnwenden(angebot, gegen).getOrThrow()
                            zustand.value = sitzung.vorschauZustand
                            fertig(true)
                        }, beiAusland = {}) {}
                }
            }
        }
        fun tippen(text: String) = compose.onNodeWithText(text).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("markt:gesamtpreis").fetchSemanticsNodes().isNotEmpty() }
        tippen("Bernd")
        repeat(2) { tippen("+") }
        val preis = compose.onNodeWithTag("markt:gesamtpreis")
        preis.assertTextContains("18,00")
        bild("Marktplatz")
        tippen("Angebot vorbereiten")
        compose.onNodeWithText("Handelsvertrag prüfen").assertIsDisplayed()
        compose.onNodeWithText("3 Nahrung für Anna").assertIsDisplayed()
        compose.onNodeWithText("Bernd → Anna").assertExists()
        compose.onNodeWithText("Speichern").assertDoesNotExist()
        compose.onNodeWithText("Zur Gegenzeichnung").assertIsNotEnabled()
        val feld = compose.onNodeWithTag("vertrag-zeichnung")
        feld.assert(hasAnyAncestor(hasTestTag("vertrag:unterschrift:0"))).performScrollTo().assertIsDisplayed()
        bild("Unterschrift")
        feld.performTouchInput { swipeRight() }
        compose.onNodeWithText("Zur Gegenzeichnung").assertIsEnabled()
        tippen("Entwurf ändern")
        preis.assertTextContains("18,00").performTextReplacement("15")
        compose.onNodeWithText("-16,7 %").assertExists()
        tippen("+")
        preis.assertTextContains("20,00")
        tippen("−")
        preis.performTextReplacement("18,00")
        compose.onNodeWithText("-16,7 %").assertDoesNotExist()
        tippen("Angebot vorbereiten")
        compose.onNodeWithText("Zur Gegenzeichnung").assertIsNotEnabled()
        feld.performScrollTo().strich(19 to 77, 29 to 75, 43 to 30, 50 to 13, 51 to 18, 48 to 83, 54 to 68)
        feld.strich(33 to 61, 43 to 54, 53 to 52, 59 to 54, 54 to 76, 63 to 46, 60 to 75, 66 to 72, 81 to 60)
        bild("Unterzeichnet")
        compose.onNodeWithText("Zur Gegenzeichnung").assertIsEnabled().performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(sitzung.zustand.handelsAngebote.isEmpty()) }
        compose.onNodeWithText("Weiter als Bernd").performClick()
        feld.assert(hasAnyAncestor(hasTestTag("vertrag:unterschrift:1"))).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Verbindlich vereinbaren").assertIsNotEnabled()
        feld.strich(43 to 19, 38 to 57, 34 to 85)
        feld.strich(25 to 51, 37 to 19, 51 to 12, 57 to 23, 50 to 46, 39 to 48, 56 to 45, 54 to 68, 42 to 84, 36 to 76)
        feld.strich(50 to 74, 62 to 57, 62 to 46, 56 to 60, 58 to 75, 77 to 60)
        bild("Gegenzeichnung")
        compose.onNodeWithText("Verbindlich vereinbaren").assertIsEnabled().performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertTrue(sitzung.planFuer(id)!!.eintraege.single().fest)
            assertEquals(markt, bereich.value)
            val beleg = zustand.value.belegeFuer(id).single()
            assertEquals(2, stiftZeichnung(beleg.leistung.kuerzel)?.striche?.size)
            assertEquals(3, stiftZeichnung(beleg.gegenzeichnung)?.striche?.size)
        }
        compose.onNodeWithTag("spiel-bereich:URKUNDEN").performScrollTo().performClick()
        feld.assertDoesNotExist()
        for (index in 0..1) {
            compose.onNode(hasContentDescription("Handschriftlich bestätigt") and
                hasAnyAncestor(hasTestTag("vertrag:unterschrift:$index"))).performScrollTo().assertIsDisplayed()
        }
        bild("Handelsurkunde")
    }

    @Test fun gegenzeichnungZeigtNurDieEigeneFreigabe() {
        val handel = RohstoffHandel(LokalerSpieler("Clara", emptyMap()), LokalerSpieler("Bruno", emptyMap()),
            20.toZahlungsmittel(), 2, Rohstoffe.STAHL)
        var ergebnis = emptyMap<String, String>()
        compose.setContent { CZBTheme { VertragsPruefung(handel, {}, "Bruno") { ergebnis = it } } }
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        compose.onNodeWithText("Kürzel · Bruno").performClick().performTextInput("Br")
        compose.onNodeWithText("Zur Gegenzeichnung").performScrollTo().performClick()
        compose.onNodeWithText("2 Stahl").assertDoesNotExist()
        compose.onNodeWithText("Weiter als Clara").performClick()
        compose.onNodeWithText("Br").assertDoesNotExist()
        compose.onNodeWithText("Verbindlich vereinbaren").assertIsNotEnabled()
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        compose.onNodeWithText("Kürzel · Clara").performClick().performTextInput("Cl")
        compose.onNodeWithText("Verbindlich vereinbaren").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(mapOf("Bruno" to "Br", "Clara" to "Cl"), ergebnis) }
    }

    @Test fun leeresArchivBleibtVerlassbar() {
        val offen = mutableStateOf(true)
        compose.setContent { CZBTheme { if (offen.value) UrkundenArchiv(emptyList()) { offen.value = false } } }
        compose.onNodeWithText("Für dich liegen noch keine Urkunden vor.").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.runOnIdle { assertEquals(false, offen.value) }
    }
    @Test fun rueckblickBehaeltRundeUndSchuetztDasArchiv(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        val runde = requireNotNull(sitzung.planAuswertung(bruno)).vorschau
        val ende = runde.copy(rundenzähler = 13, aktiverSpieler = null, zugStatus = null,
            ergebnis = SpielErgebnis(bruno, listOf(bruno, clara), emptySet(), SpielEndeGrund.REGULAERER_SIEG, 13))
        var weiter: (() -> Unit)? = null
        val staende = listOf(runde, ende)
        compose.setContent {
            CZBTheme { LokalerSpielabschluss(ende, staende) { namen, aktion ->
                assertEquals(listOf("Bruno"), namen)
                weiter = aktion
            } }
        }
        compose.onNodeWithText("Gewonnen · Bruno").assertIsDisplayed()
        compose.onNodeWithText("Runde 12").performClick()
        compose.onNodeWithText("Bruno").performClick()
        compose.onNodeWithText("Urkunden (1)").assertDoesNotExist()
        compose.runOnIdle { requireNotNull(weiter).invoke() }
        compose.onNodeWithText("Urkunden (1)").performScrollTo().performClick()
        compose.onNodeWithText("Urkunde H-12-03").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Rückblick · Runde 12").assertIsDisplayed()
        bild("rueckblick")
        compose.onNodeWithText("Zum Brett").performClick()
        compose.onNodeWithText("Spielergebnis").performClick()
        compose.onNodeWithText("Rückblick · Runde 12").assertIsDisplayed()
        compose.onNodeWithText("Urkunden (1)").assertDoesNotExist()
    }

    private data class Fenster(val b: Int, val h: Int, val schrift: Float, val nacht: Boolean)
    private val faelle = buildList {
        for ((b, h) in listOf(1280 to 800, 1024 to 768, 800 to 1280, 600 to 960, 512 to 640)) {
            for (schrift in listOf(1f, 1.5f)) for (nacht in listOf(false, true)) add(Fenster(b, h, schrift, nacht))
        }
        add(Fenster(390, 844, 2f, true))
    }

    @Test fun marktplatzBleibtBeiGrossenSchriftenBedienbar(): Unit = with(Kuestenprobe) {
        val sicht = de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(start(), bruno)
        val fenster = mutableStateOf(faelle.first())
        compose.setContent {
            val f = fenster.value
            BoxWithConstraints {
                val dichte = minOf(constraints.maxWidth.toFloat() / f.b, constraints.maxHeight.toFloat() / f.h)
                CompositionLocalProvider(LocalDensity provides Density(dichte, f.schrift)) {
                    CZBTheme(darkTheme = f.nacht) {
                        Box(Modifier.requiredSize(f.b.dp, (f.h - 84).dp)) {
                            de.teutonstudio.zentralbank.spielui.WirtschaftsSeite(
                                de.teutonstudio.zentralbank.spielui.EventDatenseite.MARKTPLATZ, sicht,
                                beiVertrag = { _, _, _ -> }, beiAusland = {}) {}
                        }
                    }
                }
            }
        }
        faelle.forEach { f ->
            compose.runOnIdle { fenster.value = f }
            compose.onNodeWithTag("waren-liste").assertIsDisplayed()
            val kurz = compose.onAllNodesWithText("Auswahl prüfen").fetchSemanticsNodes().isNotEmpty()
            if (kurz) compose.onNodeWithText("Auswahl prüfen").performClick()
            compose.onNodeWithText("Mark danach").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Angebot vorbereiten").assertIsDisplayed()
            if (kurz) compose.onNodeWithText("Zur Liste").performClick()
        }
    }

    @Test fun planPasstInTabletHochformatUndGeteiltesFenster(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val daten = requireNotNull(sitzung.planAuswertung(bruno))
        val fenster = mutableStateOf(faelle.first())
        compose.setContent {
            val f = fenster.value
            BoxWithConstraints {
                val dichte = minOf(constraints.maxWidth.toFloat() / f.b, constraints.maxHeight.toFloat() / f.h)
                CompositionLocalProvider(LocalDensity provides Density(dichte, f.schrift)) {
                    CZBTheme(darkTheme = f.nacht) {
                        Box(Modifier.requiredSize(f.b.dp, (f.h - 84).dp)) {
                            PlanTabelle(plan, requireNotNull(daten.verlauf), daten.vorschau.handelsbelege, daten.konflikte, null,
                                {}, {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        faelle.forEach { f ->
            compose.runOnIdle { fenster.value = f }
            compose.onNodeWithText("Abschluss prüfen").assertIsDisplayed()
            compose.onNodeWithText("Mit Plan").assertIsDisplayed()
            compose.onNodeWithTag("plan_schritt:${plan.eintraege.first().id}").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Alle Werte").performScrollTo().performClick()
            compose.onNodeWithText("Nur Änderungen").performScrollTo().performClick()
        }
        compose.onNodeWithText("Schrittdetails").performClick()
        compose.onNodeWithText("Urkunde öffnen").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Zur Liste").performClick()
        compose.onNodeWithText("Mit Plan").assertIsDisplayed()
    }

}
