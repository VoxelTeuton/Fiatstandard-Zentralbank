package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import de.teutonstudio.zentralbank.schnittstelle.kategorien.RohstoffBestandsGruppen
import org.junit.Rule
import org.junit.Test

class KatalogBedienungTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun wirtschaftskatalogZeigtDasLagerMitSeinemModell() {
        compose.setContent {
            KatalogTestTheme { KatalogSchaltflaeche() }
        }

        compose.onNodeWithText("Kataloge").performClick()
        detail("Geschäftsbank").assertIsDisplayed()
        waehlen("LAGER")
        detail("Lager").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Kataloge").assertIsDisplayed()
    }

    @Test
    fun sucheZeigtNurTrefferUndLaesstSichZuruecksetzen() {
        compose.setContent {
            KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) }
        }
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Stahlfabrik")
        detail("Stahlfabrik").assertIsDisplayed()
        suche.performTextReplacement("xyzkeinTreffer")
        compose.onNodeWithText("Keine Treffer im Regelbuch", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("katalog-detail").assertDoesNotExist()
        compose.onNodeWithText("Suche löschen").performClick()
        detail("Geschäftsbank").assertIsDisplayed()
    }

    @Test
    fun rohstoffInDerKopfleisteOeffnetDenPassendenEintrag() {
        compose.setContent {
            KatalogTestTheme { RohstoffBestandsGruppen { 0 } }
        }
        compose.onNodeWithTag("rohstoff-bestand:DIESEL").performClick()
        compose.onNodeWithText("Rohstoffe").assertIsSelected()
        compose.onNodeWithTag("katalog-eintrag-DIESEL").assertIsSelected()
        detail("Diesel").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithTag("rohstoff-bestand:ZIEGEL").performClick()
        detail("Ziegel").assertIsDisplayed()
    }

    @Test
    fun ressourcenknotenOeffnenRohstoffProduzentenUndVerbraucherMitRueckweg() {
        compose.setContent {
            KatalogTestTheme { KatalogSchaltflaeche() }
        }
        compose.onNodeWithText("Kataloge").performClick()
        waehlen("RAFFINERIE")
        scrolleZu("WIRTSCHAFTSABLAUF")
        compose.onAllNodes(hasAnyAncestor(hasTestTag("katalog-graph")) and hasText("Rohöl")).assertCountEquals(1)
        graphKnoten("WIRTSCHAFTSABLAUF", "graph-verbrauch-ROHOEL").performScrollTo().performClick()
        detail("Rohöl").assertIsDisplayed()
        scrolleZu("FIXKOSTEN")
        graphKnoten("FIXKOSTEN", "graph-produzent-BOHRTURM").performScrollTo().performClick()
        detail("Bohrturm").assertIsDisplayed()
        compose.onNodeWithTag("graph-zurueck").performClick()
        scrolleZu("VARIABLE_KOSTEN")
        graphKnoten("VARIABLE_KOSTEN", "graph-nutzer-RAFFINERIE").performScrollTo().performClick()
        scrolleZu("titel")
        detail("Raffinerie").assertIsDisplayed()
        compose.onNodeWithTag("graph-zurueck").performClick()
        compose.onNodeWithTag("graph-zurueck").performClick()
        scrolleZu("WIRTSCHAFTSABLAUF")
        graphKnoten("WIRTSCHAFTSABLAUF", "graph-ertrag-DIESEL").performScrollTo().performClick()
        detail("Diesel").assertIsDisplayed()
    }

    @Test
    fun bankgraphenSindOhneUmschaltenErreichbarUndMerkenDieScrollposition() {
        val wiederherstellung = StateRestorationTester(compose)
        wiederherstellung.setContent { KatalogTestTheme { KatalogSchaltflaeche() } }

        compose.onNodeWithText("Kataloge").performClick()
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Bank")
        detail("Ausgabe").assertIsDisplayed().assertHasNoClickAction()
        detail("Tilgung").assertIsDisplayed().assertHasNoClickAction()
        detail("3 Holz").assertIsDisplayed()
        detail("2 Ziegel").assertIsDisplayed()
        graphKnoten("BAUKOSTEN", "graph-verbrauch-HOLZ").performClick()
        detail("Holz").assertIsDisplayed()
        wiederherstellung.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("graph-zurueck").performClick()
        suche.assertTextContains("Bank")
        detail("Geschäftsbank").assertIsDisplayed()
        graphKnoten("BAUKOSTEN", "graph-verbrauch-HOLZ").performScrollTo().performClick()
        detail("Holz").assertIsDisplayed()
        scrolleZu("FIXKOSTEN")
        graphKnoten("FIXKOSTEN", "graph-produzent-FOERSTER").performScrollTo().assertIsDisplayed()
        scrolleZu("BAUKOSTEN")
        graphKnoten("BAUKOSTEN", "graph-produzent-FOERSTER").assertDoesNotExist()
        graphKnoten("BAUKOSTEN", "graph-nutzer-BAHNHOF-GROSSBAHNHOF").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ziehenDrehtEinenSeitenknotenUndAntippenOeffnetIhn() {
        compose.setContent { KatalogTestTheme { KatalogSchaltflaeche() } }
        compose.onNodeWithText("Kataloge").performClick()
        waehlen("RAFFINERIE")
        scrolleZu("WIRTSCHAFTSABLAUF")
        val knoten = graphKnoten("WIRTSCHAFTSABLAUF", "graph-verbrauch-ROHOEL").performScrollTo()
        knoten.performTouchInput { swipeRight() }
        compose.onNodeWithTag("katalog-eintrag-RAFFINERIE").assertIsSelected()
        knoten.performClick()
        detail("Rohöl").assertIsDisplayed()
    }

    @Test
    fun katalogeMerkenAuswahlUndSzenarioschrittUndLassenEingabenOffen() {
        val wiederherstellung = StateRestorationTester(compose)
        wiederherstellung.setContent {
            KatalogTestTheme {
                RegelwerkRahmen(RegelwerkAbschnitt.INHALTSVERZEICHNIS) {
                    var eingabe by rememberSaveable { mutableStateOf("") }
                    OutlinedTextField(eingabe, { eingabe = it }, Modifier.testTag("entwurf"))
                }
            }
        }

        compose.onNodeWithTag("entwurf").performTextReplacement("Offener Entwurf")
        compose.onNodeWithText("Kataloge").performClick()
        detail("Geschäftsbank").assertIsDisplayed()

        waehlen("RAFFINERIE")
        detail("Raffinerie").assertIsDisplayed()
        compose.onNodeWithText("Infrastruktur").performClick()
        waehlen("FRACHTSCHIFF")
        detail("Handelsschiff (Frachtschiff)").assertIsDisplayed()

        compose.onNodeWithText("Militär").assertIsDisplayed().performClick()
        waehlen("BELAGERUNG")
        repeat(3) { detail("Weiter").performScrollTo().performClick() }
        detail("1/3 volle Runden").performScrollTo().assertIsDisplayed()
        wiederherstellung.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("katalog-eintrag-BELAGERUNG").assertIsSelected()
        detail("1/3 volle Runden").performScrollTo().assertIsDisplayed()
        detail("Schiene freigeben").performScrollTo().performClick()
        detail("Weiter").performScrollTo().performClick()
        detail("Belagerungsbestand verworfen").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Wirtschaft").assertIsDisplayed().performClick()
        compose.onNodeWithTag("katalog-eintrag-RAFFINERIE").assertDoesNotExist()
        compose.onNodeWithText("Wirtschaft").performClick()
        compose.onNodeWithTag("katalog-eintrag-RAFFINERIE").assertIsSelected()
        compose.onNodeWithText("Infrastruktur").performClick()
        compose.onNodeWithText("Infrastruktur").performClick()
        compose.onNodeWithTag("katalog-eintrag-FRACHTSCHIFF").assertIsSelected()

        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithTag("entwurf").assertTextContains("Offener Entwurf")
        compose.onNodeWithText("Kataloge").performClick()
        detail("Geschäftsbank").assertIsDisplayed()
    }

    @Test
    fun wirtschaftstrennungIstMitGrosserSchriftBisZumLageruebertragBedienbar() {
        compose.setContent {
            val dicht = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(dicht.density, fontScale = 1.5f)) {
                KatalogTestTheme {
                    Box(Modifier.fillMaxSize()) { KatalogInhalt(Modifier.fillMaxSize()) }
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Militär").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithText("Militär").assertIsDisplayed().performClick()
        waehlen("WIRTSCHAFTSTRENNUNG")
        detail("Partie mit Zonenwirtschaft").performScrollTo().assertIsDisplayed()
        repeat(5) { detail("Weiter").performScrollTo().performClick() }
        detail("Ins Reichslager übertragen · 1 Kohle").performScrollTo().assertIsDisplayed()
        detail("Zurück").performScrollTo().performClick()
        detail("Örtliches Lager · 1 Kohle").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun gruppenLassenSichUnabhaengigOeffnenUndDurchsuchen() {
        val restore = StateRestorationTester(compose)
        restore.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        val wirtschaft = compose.onNodeWithTag("katalog-gruppe-WIRTSCHAFT")
        val infrastruktur = compose.onNodeWithTag("katalog-gruppe-INFRASTRUKTUR")
        val bank = compose.onNodeWithTag("katalog-eintrag-GESCHAEFTSBANK")
        val bahnhof = compose.onNodeWithTag("katalog-eintrag-BAHNHOF")
        bank.assertIsDisplayed()
        bahnhof.assertDoesNotExist()
        infrastruktur.performClick()
        bank.assertIsDisplayed()
        bahnhof.assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        bank.assertIsDisplayed()
        bahnhof.assertIsDisplayed()
        wirtschaft.performClick()
        bank.assertDoesNotExist()
        bahnhof.assertIsDisplayed()
        infrastruktur.performClick()
        bahnhof.assertDoesNotExist()
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Bohrinsel")
        compose.onNodeWithTag("katalog-eintrag-BOHRINSEL").assertIsDisplayed().assertIsSelected()
        detail("Bohrinsel").assertIsDisplayed()
        suche.performTextReplacement("")
        bank.assertDoesNotExist()
        bahnhof.assertDoesNotExist()
        wirtschaft.performClick()
        waehlen("BOHRINSEL")
        detail("Bohrinsel").assertIsDisplayed()
    }

    private fun waehlen(id: String) {
        compose.onNodeWithTag("katalog-liste").performScrollToKey(id)
        compose.onNodeWithTag("katalog-eintrag-$id").performClick().assertIsSelected()
    }

    private fun detail(text: String) =
        compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag("katalog-detail")))

    private fun scrolleZu(abschnitt: String) {
        compose.onNodeWithTag("katalog-detail-liste").performScrollToKey(abschnitt)
    }

    private fun graphKnoten(abschnitt: String, knoten: String) =
        compose.onNode(hasTestTag(knoten) and hasAnyAncestor(hasTestTag("katalog-graph-$abschnitt")))

    @Composable
    private fun KatalogTestTheme(inhalt: @Composable () -> Unit) {
        // Filament uses the real Android frame clock in KatalogZugaengeTest.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            MaterialTheme(content = inhalt)
        }
    }
}
