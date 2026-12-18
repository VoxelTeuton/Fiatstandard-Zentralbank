package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Rohstoffleiste
import org.junit.Rule
import org.junit.Test

class KatalogBedienungTest {
    @get:Rule val compose = createComposeRule()

    @Test fun beideBankenHabenEineEigeneSeiteUndInstandhaltungStehtUnterInfrastruktur() {
        compose.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        val zentral = compose.onNodeWithTag("katalog-eintrag-ZENTRALBANK")
        val geschaeft = compose.onNodeWithTag("katalog-eintrag-GESCHAEFTSBANK")
        val links = zentral.fetchSemanticsNode().boundsInRoot
        val rechts = geschaeft.fetchSemanticsNode().boundsInRoot
        assertTrue(links.top == rechts.top && links.right < rechts.left)
        zentral.performClick().assertIsSelected()
        detail("Zentralbank").assertIsDisplayed()
        geschaeft.performClick().assertIsSelected()
        zentral.assertIsNotSelected()
        detail("Geschäftsbank").assertIsDisplayed()
        detail("Zentralbank").assertDoesNotExist()
        compose.onNodeWithTag("katalog-gruppe-WIRTSCHAFT").assertIsNotSelected()
        compose.onNodeWithText("Infrastruktur").performScrollTo().performClick()
        waehlen("INSTANDHALTUNG")
        detail("Instandhaltung").assertIsDisplayed()
    }

    @Test
    fun jedesModellDerUebersichtHatEinEigenesKlickziel() {
        var offen: KatalogZiel? = null
        compose.setContent {
            KatalogTestTheme { KatalogWirtschaftsuebersicht { offen = it } }
        }
        for (knoten in WirtschaftsGraph.alleKnoten.values) for (modell in knoten.modelle) {
            val tag = if (knoten.warenkorb) "${knoten.id}-${modell.id}" else modell.id
            compose.runOnIdle { offen = null }
            compose.onNodeWithTag("wirtschaft-knoten-$tag").assertIsDisplayed()
                .performTouchInput { click() }
            compose.runOnIdle { assertEquals(modell.id, modell.ziel, offen) }
        }
    }

    @Test
    fun anleihenUndMarkOeffnenDieGeschaeftsbankMitRueckwegZurUebersicht() {
        compose.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        for (id in listOf("ANLEIHE", "MARK")) {
            compose.onNodeWithTag("wirtschaft-knoten-$id").performClick()
            detail("Geschäftsbank").assertIsDisplayed()
            compose.onNodeWithTag("graph-zurueck").performClick()
            compose.onNodeWithTag("wirtschaft-graph").assertIsDisplayed()
        }
    }

    @Test
    fun graphBleibtBeiDrehungZoomVerschiebungUndRueckwegBedienbar() {
        val restore = StateRestorationTester(compose)
        restore.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        val fabrik = compose.onNodeWithTag("wirtschaft-knoten-STAHLFABRIK")
        val graph = compose.onNodeWithTag("wirtschaft-graph")
        val start = fabrik.fetchSemanticsNode().boundsInRoot
        fabrik.performTouchInput { swipeRight() }
        assertEquals(start, fabrik.fetchSemanticsNode().boundsInRoot)
        graph.performTouchInput {
            pinch(
                start0 = center - Offset(width * .10f, 0f), end0 = center - Offset(width * .18f, 0f),
                start1 = center + Offset(width * .10f, 0f), end1 = center + Offset(width * .18f, 0f),
            )
        }
        val gezoomt = fabrik.fetchSemanticsNode().boundsInRoot
        assertTrue(gezoomt.width > start.width)
        graph.performTouchInput { swipe(center, center + Offset(width * .08f, 0f)) }
        val verschoben = fabrik.fetchSemanticsNode().boundsInRoot
        assertTrue(verschoben.left > gezoomt.left)
        fabrik.performTouchInput { click() }
        detail("Stahlfabrik").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("graph-zurueck").performClick()
        assertEquals(verschoben, fabrik.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithTag("wirtschaft-einpassen").performClick()
        assertEquals(start, fabrik.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun vollbildUndSucheBleibenNachKlickAufEinenRohstoffErhalten() {
        compose.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Wirtschaftsübersicht")
        compose.onNodeWithText("Vergrößern").performClick()
        compose.onNodeWithTag("wirtschaft-knoten-FISCH").performClick()
        detail("Fisch").assertIsDisplayed()
        compose.onNodeWithTag("graph-zurueck").performClick()
        compose.onNodeWithText("Verkleinern").performClick()
        suche.assertTextContains("Wirtschaftsübersicht")
        compose.onNodeWithTag("wirtschaft-graph").assertIsDisplayed()
    }

    @Test
    fun wirtschaftskatalogZeigtDasLagerMitSeinemModell() {
        compose.setContent {
            KatalogTestTheme { KatalogSchaltflaeche() }
        }

        compose.onNodeWithText("Kataloge").performClick()
        detail("Wirtschaftsübersicht").assertIsDisplayed()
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
        detail("Wirtschaftsübersicht").assertIsDisplayed()
    }

    @Test
    fun rohstoffInDerKopfleisteOeffnetDenPassendenEintrag() {
        compose.setContent {
            KatalogTestTheme { Rohstoffleiste("Bestand", null) { 0 } }
        }
        compose.onNodeWithTag("rohstoff-bestand:STAMM").performScrollTo().performClick()
        detail("Baumstämme").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithTag("rohstoff-bestand:DIESEL").performScrollTo().performClick()
        compose.onNodeWithText("Rohstoffe").assertIsSelected()
        compose.onNodeWithTag("katalog-eintrag-DIESEL").assertIsSelected()
        detail("Diesel").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithTag("rohstoff-bestand:ZIEGEL").performScrollTo().performClick()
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
        // Beide Raffinerien liefern Diesel. Nur die erste verarbeitet Rohöl.
        val raffinerie = hasTestTag("katalog-graph") and hasAnyDescendant(hasTestTag("graph-verbrauch-ROHOEL"))
        compose.onNode(hasTestTag("graph-ertrag-DIESEL") and hasAnyAncestor(raffinerie))
            .performScrollTo().performClick()
        detail("Diesel").assertIsDisplayed()
    }

    @Test
    fun bankgraphenSindOhneUmschaltenErreichbarUndMerkenDieScrollposition() {
        val wiederherstellung = StateRestorationTester(compose)
        wiederherstellung.setContent { KatalogTestTheme { KatalogSchaltflaeche() } }

        compose.onNodeWithText("Kataloge").performClick()
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Bank")
        // Wie beim Rücksprung ohne Bildschirmtastatur messen. Sonst ändert sich die sichtbare Artikelhöhe.
        compose.onNodeWithTag("katalog-eintrag-GESCHAEFTSBANK").performClick()
        detail("Ausgabe").assertIsDisplayed().assertHasNoClickAction()
        detail("Zins").assertIsDisplayed().assertHasNoClickAction()
        detail("Tilgung").performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        detail("Neuverschuldung").performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Teiltilgung", substring = true).performScrollTo().assertIsDisplayed()
        // Die Baukosten können nach dem Scrollen aus der LazyColumn entfernt worden sein.
        scrolleZu("BAUKOSTEN")
        val bretter = detail("3 Bretter").assertIsDisplayed()
        // Die Bildschirmtastatur ändert den Außenrand des Dialogs. Entscheidend ist die Position im Artikel.
        fun positionImArtikel() = bretter.fetchSemanticsNode().boundsInRoot.translate(
            -compose.onNodeWithTag("katalog-detail-liste").fetchSemanticsNode().boundsInRoot.topLeft
        )
        val position = positionImArtikel()
        detail("2 Ziegel").assertIsDisplayed()
        graphKnoten("BAUKOSTEN", "graph-verbrauch-BRETTER").performClick()
        detail("Bretter").assertIsDisplayed()
        wiederherstellung.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("graph-zurueck").performClick()
        suche.assertTextContains("Bank")
        compose.onNodeWithTag("katalog-eintrag-GESCHAEFTSBANK").assertIsSelected()
        assertEquals(position, positionImArtikel())
        graphKnoten("BAUKOSTEN", "graph-verbrauch-BRETTER").performScrollTo().performClick()
        detail("Bretter").assertIsDisplayed()
        scrolleZu("VARIABLE_KOSTEN")
        graphKnoten("VARIABLE_KOSTEN", "graph-produzent-SCHREINER").performScrollTo().assertIsDisplayed()
        scrolleZu("BAUKOSTEN")
        graphKnoten("BAUKOSTEN", "graph-produzent-SCHREINER").assertDoesNotExist()
        graphKnoten("BAUKOSTEN", "graph-nutzer-BAHNHOF-GROSSBAHNHOF-GROSSBAHNHOF")
            .performScrollTo().performClick()
        compose.onNodeWithTag("katalog-titel-GROSSBAHNHOF").assertIsDisplayed()
        compose.onNodeWithTag("katalog-eintrag-GROSSBAHNHOF").assertIsSelected()
        compose.onNodeWithTag("katalog-eintrag-BAHNHOF").assertIsNotSelected()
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
        detail("Wirtschaftsübersicht").assertIsDisplayed()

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
        detail("Wirtschaftsübersicht").assertIsDisplayed()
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
        detail("Ins Reichslager übertragen · 1 Kohle und 1 Wolle").performScrollTo().assertIsDisplayed()
        detail("Zurück").performScrollTo().performClick()
        detail("Örtliches Lager · 1 Kohle und 1 Wolle").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun baenkeUndGebaeudepaareBleibenBeiSchmalerLegendeNebeneinander() {
        compose.setContent {
            val dichte = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(dichte.density, fontScale = 1.25f)) {
                KatalogTestTheme {
                    KatalogInhalt(Modifier.widthIn(max = 790.dp), startZiel = katalogTreffer("Großbahnhof").first().einstieg)
                }
            }
        }
        val grenze = pruefePaar("ZENTRALBANK", "GESCHAEFTSBANK")
        assertEquals(grenze, pruefePaar("BAHNHOF", "GROSSBAHNHOF"), .5f)
        compose.onNodeWithTag("katalog-eintrag-GROSSBAHNHOF").assertIsSelected()
        compose.onNodeWithTag("katalog-titel-GROSSBAHNHOF").assertIsDisplayed()
        katalogBild("regelbuch-schmale-legende")
        waehlen("HAFEN")
        assertEquals(grenze, pruefePaar("HAFEN", "GROSSHAFEN"), .5f)
        compose.onNodeWithTag("katalog-gruppe-INFRASTRUKTUR").performClick()
        compose.onNodeWithTag("katalog-gruppe-WIRTSCHAFT").performClick()
        waehlen("RAFFINERIE")
        assertEquals(grenze, pruefePaar("RAFFINERIE", "SYNTHETIK_RAFFINERIE"), .5f)
    }

    @Test
    fun wirtschaftsgebaeudeStehenPaarweiseInDerListeUndOeffnenDenRichtigenAbschnitt() {
        compose.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        val paare = listOf(
            "FOERSTER" to "SCHREINER", "LEHMINE" to "ZIEGELBRENNER",
            "BOHRTURM" to "BOHRINSEL", "RAFFINERIE" to "SYNTHETIK_RAFFINERIE",
        )
        val grenze = pruefePaar("ZENTRALBANK", "GESCHAEFTSBANK")
        for ((links, rechts) in paare) {
            waehlen(links)
            assertEquals(grenze, pruefePaar(links, rechts), .5f)
            compose.onNodeWithTag("katalog-titel-$links").assertIsDisplayed()
            waehlen(rechts)
            compose.onNodeWithTag("katalog-titel-$rechts").assertIsDisplayed()
        }
    }

    @Test
    fun gemeinsameHafenseiteBehaeltScrollpositionUndGetrennteErtragsringe() {
        val restore = StateRestorationTester(compose)
        val hafen = katalogTreffer("Hafen").first().einstieg
        restore.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize(), startZiel = hafen) } }
        val ring = compose.onNodeWithTag("ertragsring-2")
        val gross = compose.onNodeWithTag("katalog-eintrag-GROSSHAFEN")
        scrolleZu("ertragsringe")
        ring.performScrollTo().performClick().assertIsSelected()
        gross.performClick()
        scrolleZu("aufwertung-ertragsringe")
        ring.assertIsNotSelected()
        val vorher = ring.fetchSemanticsNode().boundsInRoot
        restore.emulateSavedInstanceStateRestore()
        gross.assertIsSelected()
        assertEquals(vorher, ring.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithTag("katalog-eintrag-HAFEN").performClick()
        scrolleZu("ertragsringe")
        ring.assertIsSelected()
    }

    @Test
    fun truppenvergleichMerktBeideGruppenJeArtikelUndZeigtAlleAusgaenge() {
        val restore = StateRestorationTester(compose)
        val militaer = KatalogBereich.MILITAER
        val ziel = KatalogZiel(militaer, militaer.eintraege().single { it.id == "PANZER" })
        restore.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize(), startZiel = ziel) } }
        fun pruefe(rolle: String, uebrig: Int, verloren: Int) {
            compose.onNodeWithTag("bilanz-$rolle").assertTextContains("$uebrig übrig").assertTextContains("$verloren verloren")
        }

        scrolleZu("truppenvergleich")
        detail("5 Panzer").assertIsDisplayed()
        pruefe("Angreifer", 3, 2)
        pruefe("Verteidiger", 0, 3)
        compose.onNodeWithContentDescription("Angreifer verkleinern").performClick()
        pruefe("Angreifer", 1, 3)
        compose.onNodeWithContentDescription("Verteidiger vergrößern").performClick()
        detail("Gleichstand – beide Gruppen gehen verloren").assertIsDisplayed()
        pruefe("Angreifer", 0, 4)
        pruefe("Verteidiger", 0, 4)
        detail("6 gegen 3").performClick()
        detail("Sieg für den Angreifer").assertIsDisplayed()
        pruefe("Angreifer", 6, 0)
        detail("Seiten tauschen").performClick()
        detail("Sieg für den Verteidiger").assertIsDisplayed()
        pruefe("Angreifer", 0, 3)
        pruefe("Verteidiger", 6, 0)

        waehlen("KRIEGSSCHIFF")
        scrolleZu("truppenvergleich")
        detail("5 Kriegsschiffe").assertIsDisplayed()
        compose.onNodeWithContentDescription("Gruppengröße Angreifer")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.onNodeWithContentDescription("Gruppengröße Verteidiger")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
        detail("1 Kriegsschiff").assertIsDisplayed()
        compose.onNodeWithContentDescription("Angreifer verkleinern").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Verteidiger vergrößern").assertIsNotEnabled()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("katalog-eintrag-KRIEGSSCHIFF").assertIsSelected()
        scrolleZu("truppenvergleich")
        pruefe("Angreifer", 0, 1)
        pruefe("Verteidiger", 20, 0)
        waehlen("PANZER")
        scrolleZu("truppenvergleich")
        pruefe("Verteidiger", 6, 0)
    }

    @Test
    fun gruppenLassenSichUnabhaengigOeffnenUndDurchsuchen() {
        val restore = StateRestorationTester(compose)
        restore.setContent { KatalogTestTheme { KatalogInhalt(Modifier.fillMaxSize()) } }
        val wirtschaft = compose.onNodeWithTag("katalog-gruppe-WIRTSCHAFT")
        val infrastruktur = compose.onNodeWithTag("katalog-gruppe-INFRASTRUKTUR")
        val viehhof = compose.onNodeWithTag("katalog-eintrag-VIEHHOF")
        val bahnhof = compose.onNodeWithTag("katalog-eintrag-BAHNHOF")
        viehhof.assertIsDisplayed()
        bahnhof.assertDoesNotExist()
        infrastruktur.performClick()
        viehhof.assertIsDisplayed()
        bahnhof.assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        viehhof.assertIsDisplayed()
        bahnhof.assertIsDisplayed()
        wirtschaft.performClick()
        viehhof.assertDoesNotExist()
        compose.onNodeWithTag("katalog-eintrag-GESCHAEFTSBANK").assertIsDisplayed()
        bahnhof.assertIsDisplayed()
        infrastruktur.performClick()
        bahnhof.assertDoesNotExist()
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Bohrinsel")
        compose.onNodeWithTag("katalog-eintrag-BOHRINSEL").assertIsDisplayed().assertIsSelected()
        detail("Bohrinsel").assertIsDisplayed()
        suche.performTextReplacement("")
        viehhof.assertDoesNotExist()
        bahnhof.assertDoesNotExist()
        wirtschaft.performClick()
        waehlen("BOHRINSEL")
        detail("Bohrinsel").assertIsDisplayed()
    }

    private fun pruefePaar(links: String, rechts: String): Float {
        fun feld(id: String) = compose.onNodeWithTag("katalog-eintrag-$id").assertIsDisplayed()
        val a = feld(links).fetchSemanticsNode().boundsInRoot
        val b = feld(rechts).fetchSemanticsNode().boundsInRoot
        assertTrue(a.top == b.top && a.right < b.left && a.bottom == b.bottom)
        for (id in listOf(links, rechts)) {
            val layouts = mutableListOf<TextLayoutResult>()
            feld(id).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val name = layouts.single()
            assertEquals(id, 1, name.lineCount)
            assertTrue("$id muss vollständig lesbar sein (Felder $a, $b, Text ${name.size}, " +
                "benötigt ${name.multiParagraph.width} × ${name.multiParagraph.height}, " +
                "Schrift ${name.layoutInput.style.fontSize}, Überbreite ${name.didOverflowWidth})",
                !name.hasVisualOverflow && !name.isLineEllipsized(0))
        }
        return (a.right + b.left) / 2
    }

    private fun waehlen(id: String) {
        val seite = katalogTreffer("").single { treffer -> treffer.seite.ziele.any { it.eintrag.id == id } }.seite
        compose.onNodeWithTag("katalog-liste").performScrollToKey(seite.id)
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
