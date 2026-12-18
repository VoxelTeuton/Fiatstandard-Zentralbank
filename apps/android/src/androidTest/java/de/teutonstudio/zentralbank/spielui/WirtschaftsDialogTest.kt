package de.teutonstudio.zentralbank.spielui

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.Navigation
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.start.erstelleSchnellspiel
import de.teutonstudio.zentralbank.daten.RaumSpielAblage
import de.teutonstudio.zentralbank.daten.zuordnung.alsSchnellstartSpiel
import de.teutonstudio.zentralbank.datenbank.AppDatabase
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.ZentralbankSpeicher
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class WirtschaftsDialogTest {
    @get:Rule val compose = createComposeRule()

    private fun warteAuf(matcher: SemanticsMatcher) {
        compose.waitUntil(20_000) {
            if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeBy(80)
            compose.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }
    }

    private fun tippen(text: String) {
        val ziel = hasText(text) or hasContentDescription(text)
        warteAuf(ziel)
        val knoten = compose.onNode(ziel)
        if (!knoten.isDisplayed()) knoten.performScrollTo()
        knoten.performClick()
        if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeBy(400)
    }

    @Test fun laufendePartieKannZwischenMengenUndHandelsauswahlWechseln() {
        val stand = Kuestenprobe.start()
        compose.setContent {
            CZBTheme(darkTheme = false) {
                LokaleWirtschaftsSeite(EventDatenseite.MARKTPLATZ, stand, Kuestenprobe.bruno,
                    { _, _, _, _, _ -> }, { _, _, _ -> }, {}) {}
            }
        }
        tippen("Anzahlbilanz")
        warteAuf(hasTestTag("anzahlbilanz-diagramm"))
        tippen("Preisbilanz")
        warteAuf(hasTestTag("preisbilanz-diagramm"))
        tippen("Zur Übersicht")
        compose.onNodeWithTag("waren-liste").assertIsDisplayed()
    }

    @Test fun preisbilanzZeigtAusgabenUndErloeseAuchBeiAusgeglichenemSaldo() {
        val grund = Kuestenprobe.start()
        val ware = Rohstoff.BRETTER
        val stand = grund.copy(aussenhandelsHistorie = listOf(AussenhandelsBilanz(1,
            geldNachRohstoff = mapOf(ware to Geld.NULL), importausgaben = mapOf(ware to Geld.cent(17)))))
        compose.setContent {
            CZBTheme(darkTheme = false) {
                LokaleWirtschaftsSeite(EventDatenseite.AUSSENHANDEL, stand, Kuestenprobe.bruno,
                    { _, _, _, _, _ -> }, { _, _, _ -> }, {}) {}
            }
        }
        tippen("Preisbilanz")
        warteAuf(hasText("0,00 ℳ gesamt", substring = true))
        tippen("Importausgaben")
        warteAuf(hasText("0,17 ℳ gesamt", substring = true))
        tippen("Exporterlöse")
        warteAuf(hasText("Alle Spieler · Exporterlöse", substring = true) and hasText("0,17 ℳ gesamt", substring = true))
        tippen("Anzahlbilanz")
        warteAuf(hasTestTag("anzahlbilanz-diagramm"))
    }

    @Test fun lagerModellNutztPlanbestandUndListeBleibtBeimGebuchtenBestand() {
        val hbf = Kuestenprobe.hbf
        val haupt = LagerOrtBestand(KartenOrt.Ecke(hbf), hbf, 80, mapOf(Rohstoff.BRETTER to 1), true)
        val preise = mapOf(Rohstoff.BRETTER to Geld.mark(2))
        val lager = LagerBeobachtung(listOf(haupt), emptyList(), emptyMap(), preise.keys,
            emptyList(), emptyList(), emptyList(), lagerNachPlan = listOf(haupt.copy(bestand = mapOf(Rohstoff.BRETTER to 3))))
        compose.setContent {
            CZBTheme {
                LagerDialog(lager, Kuestenprobe.bruno, ZugPhase.Zug, Geld.mark(30), Unit, preise,
                    { error("Keine Verlagerung erwartet") }, { false }, {})
            }
        }
        compose.onNodeWithText("Marktwert · 2,00 ℳ").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        tippen("3D-Lageransicht")
        warteAuf(hasContentDescription("3D-Ansicht ${haupt.ort.lagerTitel()}"))
        compose.onNodeWithText("Nach Zugplan · 77 frei").assertIsDisplayed()
        compose.onNodeWithText("Marktwert · 6,00 ℳ").assertIsDisplayed()
        compose.onNodeWithText("3 Bretter").assertIsDisplayed()
    }

    @Test fun lagerZeigtSymboleUndWechseltDieModelleBeidseitig() {
        val hbf = Kuestenprobe.hbf
        val waren = Rohstoff.entries.associateWith { 80 / Rohstoff.entries.size + if (it.ordinal < 80 % Rohstoff.entries.size) 1 else 0 }
        val haupt = LagerOrtBestand(KartenOrt.Ecke(hbf), hbf, 80, waren, true)
        val aussen = LagerOrtBestand(KartenOrt.Feld(KartenFeld(1, 2, DreieckHaelfte.OBEN)),
            Kuestenprobe.ost, 40, mapOf(Rohstoff.FISCH to 3), false)
        val preise = Rohstoff.entries.associateWith { Geld.cent(125) }
        val lager = LagerBeobachtung(listOf(haupt, aussen), emptyList(), emptyMap(), preise.keys,
            emptyList(), emptyList(), emptyList())
        compose.setContent {
            CZBTheme(darkTheme = false) {
                LagerDialog(lager, Kuestenprobe.bruno, ZugPhase.Zug, Geld.mark(30), Unit, preise,
                    { error("Keine Verlagerung erwartet") }, { false }, {})
            }
        }
        compose.onNodeWithTag("lager-icon:BRETTER", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Marktwert · 100,00 ℳ").assertIsDisplayed()
        compose.onNodeWithText("Marktwert · 3,75 ℳ").assertExists()
        // SceneView zeichnet kontinuierlich. Jeder Prüfschritt treibt seine Frames selbst an.
        compose.mainClock.autoAdvance = false
        tippen("3D-Lageransicht")
        fun modell(ort: LagerOrtBestand) {
            warteAuf(hasContentDescription("3D-Ansicht ${ort.ort.lagerTitel()}"))
            val betrag = if (ort == haupt) "100,00" else "3,75"
            compose.onNodeWithText("Marktwert · $betrag ℳ").assertIsDisplayed()
            if (InstrumentationRegistry.getArguments().getString("lagerbilder") == "true") {
                compose.mainClock.advanceTimeBy(600)
                android.os.SystemClock.sleep(2200)
            }
        }
        modell(haupt)
        compose.onNodeWithTag("lager-szene").performTouchInput { swipeRight() }
        for (pfeil in listOf("Nächstes Lager", "Vorheriges Lager")) {
            compose.onNodeWithContentDescription(pfeil).performClick()
            modell(aussen)
            compose.onNodeWithContentDescription(pfeil).performClick()
            modell(haupt)
        }
    }

    @Test fun neustartAusDerSpielstandlisteErhaeltDasOriginal() = pruefeNeustart(verwalten = false)

    @Test fun neustartAusDerVerwaltungErhaeltDasOriginal() = pruefeNeustart(verwalten = true)

    private fun pruefeNeustart(verwalten: Boolean) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName.endsWith(".mk3test") || context.packageName.endsWith(".uitest"))
        val db = AppDatabase.oeffnen(context)
        val ablage = RaumSpielAblage(db)
        val start = erstelleSchnellspiel(2L)
        val id = withContext(Dispatchers.IO) {
            ZentralbankSpeicher(db).insertSpielSatz(start.alsSchnellstartSpiel().zuSpeicherDaten())
        }
        val original = GespeichertesSpiel(id, start, seed = 2L,
            ereignisse = listOf(SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to 2))))
        ablage.spielSpeichern(original)
        val vm = compose.runOnUiThread { GameViewModel(context.applicationContext as Application) }
        try {
            compose.setContent { CZBTheme(darkTheme = false) { Navigation(vm) } }
            compose.mainClock.autoAdvance = false
            tippen("Spielstände")
            if (verwalten) tippen("Verwalten")
            tippen("Spielnummer: $id")
            tippen("Neu starten")
            val neu = withTimeout(15_000) {
                vm.spielstaende.first { liste -> liste.any { it.id > id } }.first { it.id > id }
            }
            assertEquals(0, neu.runde)
            val kopie = requireNotNull(ablage.spielLaden(neu.id))
            assertEquals(id, kopie.herkunft?.spielId)
            assertEquals(start, kopie.aktuellerZustand())
            assertEquals(start, vm.spielZustand.value)
            assertEquals(original, ablage.spielLaden(id))
        } finally {
            compose.runOnUiThread { vm.viewModelScope.cancel() }
            vm.spielstaende.value.filter { it.id > id }.forEach {
                if (ablage.spielLaden(it.id)?.herkunft?.spielId == id) ablage.spielLoeschen(it.id)
            }
            ablage.spielLoeschen(id)
        }
    }

    @Test fun abgeschlossenePartieOeffnetBilanzenPreiseFinanzenUndSolokopie() {
        mitSpielende { vm, _ ->
            compose.setContent { CZBTheme(darkTheme = false) { Navigation(vm) } }
            compose.mainClock.autoAdvance = false
            tippen("Fortsetzen")
            warteAuf(hasText("Nur noch eine Runde"))
            tippen("Zum Brett")
            tippen("Handel")
            warteAuf(hasTestTag("anzahlbilanz-inland"))
            warteAuf(hasTestTag("anzahlbilanz-diagramm"))
        tippen("Preisbilanz")
        warteAuf(hasTestTag("preisbilanz-diagramm"))
            tippen("Auslandsbilanz")
            warteAuf(hasTestTag("anzahlbilanz-ausland"))
            warteAuf(hasTestTag("anzahlbilanz-diagramm"))
        tippen("Preisbilanz")
        warteAuf(hasTestTag("preisbilanz-diagramm"))
            tippen("Preise")
            warteAuf(hasTestTag("preisliste"))
            compose.onNodeWithTag("preisliste").performScrollToKey("PANZER")
            compose.mainClock.advanceTimeBy(80)
            compose.onNodeWithTag("preis:PANZER").assertIsDisplayed()
            tippen("Urkunden")
            tippen("Bruno")
            tippen("Freigabe für Bruno schließen")
            tippen("Finanzen")
            compose.onNodeWithTag("spiel-bereich:SALDO").assertIsSelected()
            tippen("Fremdkapital")
            compose.onNodeWithTag("spiel-bereich:SCHULDEN").assertIsSelected()
            tippen("Karte")
            tippen("Spielergebnis")
            tippen("Nur noch eine Runde")
        }
    }
}

/** Prüft Laden und Speichern auch ohne sichtbare Activity auf dem Testgerät. */
class WirtschaftsSpeicherTest {
    @Test fun geschlossenePartieAkzeptiertDatenseitenUndSichertEineGetrennteKopie() {
        mitSpielende { vm, id ->
            val geladen = CompletableDeferred<Unit>()
            withContext(Dispatchers.Main) { vm.ladeSpiel(id) { geladen.complete(Unit) } }
            withTimeout(15_000) { geladen.await() }
            vm.spielstartLaeuft.first { !it }
            withContext(Dispatchers.Main) {
                for (seite in EventDatenseite.entries) {
                    val neu = SpielEventReducer.datenseiteOeffnen(vm.eventArbeitsbereich.value, seite)
                    vm.eventArbeitsbereichSpeichern(neu)
                    val bereich = vm.eventArbeitsbereich.value
                    val aktiv = bereich.events.single { it.id == bereich.aktivesEventId }
                    assertEquals(seite, (aktiv.inhalt as SpielEventInhalt.Datenseite).seite)
                }
                vm.alleinWeiterspielen()
            }
        }
    }
}

private fun mitSpielende(test: suspend (GameViewModel, Long) -> Unit) = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    assumeTrue(context.packageName.endsWith(".mk3test") || context.packageName.endsWith(".uitest"))
    val db = AppDatabase.oeffnen(context)
    val ablage = RaumSpielAblage(db)
    val basis = Kuestenprobe.start()
    val start = basis.copy(warenkorb = basis.inflationsWarenkorb,
        marktpreise = Rohstoff.entries.associateWith { Geld.mark(2) })
    val raus = start.spieler.drop(1).map { it.id }
    val sieger = Kuestenprobe.bruno
    val ende = SpielErgebnis(sieger, listOf(sieger) + raus.reversed(), raus.toSet(),
        SpielEndeGrund.LETZTER_SPIELFAEHIGER_SPIELER, 12)
    val sitzung = SpielSitzung(start, raus.map {
        SpielEreignis.SpielerAusgeschieden(it, AusscheidensGrund.INSOLVENZ)
    } + SpielEreignis.PartieBeendet(ende))
    val id = withContext(Dispatchers.IO) {
        ZentralbankSpeicher(db).insertSpielSatz(start.alsSchnellstartSpiel().zuSpeicherDaten()).also {
            ablage.spielSpeichern(sitzung.alsGespeichertesSpiel(it))
        }
    }
    val vm = withContext(Dispatchers.Main) { GameViewModel(context.applicationContext as Application) }
    try {
        withTimeout(15_000) { vm.spielstaende.first { liste -> liste.any { it.id == id } } }
        test(vm, id)
        withTimeout(20_000) { vm.spielZustand.first { it?.alleinspiel == true } }
        assertEquals(sieger, vm.spielZustand.value?.aktiverSpieler)
        val kopie = withTimeout(10_000) {
            vm.spielstaende.first { liste -> liste.any { it.id > id && it.alleinspiel } }
                .first { it.id > id && it.alleinspiel }
        }
        assertEquals(ende, ablage.spielLaden(id)?.aktuellerZustand()?.ergebnis)
        assertEquals(id, ablage.spielLaden(kopie.id)?.herkunft?.spielId)
    } finally {
        withContext(Dispatchers.Main) { vm.viewModelScope.cancel() }
        withContext(Dispatchers.IO) {
            vm.spielstaende.value.filter { it.id > id && it.alleinspiel }.forEach {
                if (ablage.spielLaden(it.id)?.herkunft?.spielId == id) ablage.spielLoeschen(it.id)
            }
            ablage.spielLoeschen(id)
        }
    }
}
