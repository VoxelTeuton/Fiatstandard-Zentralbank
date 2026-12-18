package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Rule
import org.junit.Test

class KatalogLernseitenBedienungTest {
    @get:Rule val compose = createComposeRule()

    private fun drehe(tag: String): String {
        val szene = compose.onNodeWithTag(tag).assertIsDisplayed()
        fun winkel() = szene.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        val vorher = winkel()
        szene.performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(300)
        val jetzt = winkel()
        check(vorher != jetzt) { "$tag blieb bei $vorher" }
        return jetzt
    }

    @Test fun standortModelleUndErtragsringeDrehenSichUnabhaengig() {
        compose.mainClock.autoAdvance = false
        val bereich = KatalogBereich.INFRASTRUKTUR
        val ziele = EckGebaeudeTyp.entries.map { typ ->
            KatalogZiel(bereich, bereich.eintraege().single { it.id == typ.name })
        }
        compose.setContent {
            CZBTheme {
                Column {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val groesse = minOf(184.dp, maxWidth / ziele.size)
                        Row { ziele.forEach { KatalogTitelModell(it, groesse) } }
                    }
                    KatalogErtragsringe(EckGebaeudeTyp.HAUPTBAHNHOF, "Hauptbahnhof")
                }
            }
        }
        for (ziel in ziele) compose.waitUntil(15_000) {
            compose.mainClock.advanceTimeBy(100)
            compose.onAllNodesWithContentDescription("3D-Modell von ${ziel.eintrag.titel}").fetchSemanticsNodes().isNotEmpty()
        }
        katalogBild("gleisvorschau")
        for (ziel in ziele) drehe("katalog-modell-${ziel.eintrag.id}")
        val ringe = "ertragsringe-HAUPTBAHNHOF"
        val winkel = drehe(ringe)
        compose.onNodeWithTag("katalog-brett-kamera").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(ringe).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, winkel))
        drehe(ringe)
        katalogBild("gleisvorschau-gedreht")
    }

    @Test fun verbindungenUndSzenarienLassenSichDrehen() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CZBTheme {
                Row {
                    Box(Modifier.weight(1f)) { KatalogVerbindung(false) }
                    Box(Modifier.weight(1f)) {
                        val beispiel = KatalogSzenario.BELAGERUNG
                        KatalogSzenarioBrett(beispiel, KatalogTrennungsbeispiel.SCHIENENBLOCKADE, beispiel.schritte().first(), 0)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        drehe("katalog-verbindung")
        drehe("katalog-3d-szene")
    }

    private fun oeffnen(eintrag: KatalogEintrag) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                CZBTheme {
                    KatalogInhalt(Modifier.fillMaxSize(), startZiel = KatalogZiel(KatalogBereich.INFRASTRUKTUR, eintrag))
                }
            }
        }
    }

    @Test fun preiseUndVergleicheImWarenkorb() {
        oeffnen(instandhaltung)
        compose.onNodeWithTag("katalog-eintrag-ZENTRALBANK").performClick()
        compose.onNodeWithTag("bank-runden-5").assertIsSelected()
        compose.onNodeWithText("2 % → 2 %").assertIsDisplayed()
        val bretter = compose.onNodeWithTag("bank-korb-BRETTER")
        val stahl = compose.onNodeWithTag("bank-korb-STAHL")
        bretter.assertIsDisplayed()
        stahl.assertIsDisplayed()
        val bretterMenge = bretter.onChildAt(0).assertTextEquals("2").getUnclippedBoundsInRoot()
        val bretterIcon = bretter.onChildAt(1).assertContentDescriptionEquals("Bretter").getUnclippedBoundsInRoot()
        val stahlMenge = stahl.onChildAt(0).assertTextEquals("1").getUnclippedBoundsInRoot()
        val stahlIcon = stahl.onChildAt(1).assertContentDescriptionEquals("Stahl").getUnclippedBoundsInRoot()
        check(bretterMenge.right < bretterIcon.left && stahlMenge.right < stahlIcon.left)
        check(bretterIcon.bottom < stahlIcon.top && bretterIcon.left == stahlIcon.left)
        katalogBild("bank")
        compose.onNodeWithTag("bank-runden-3").performClick()
        compose.onNodeWithText("2 % → 1 %").assertIsDisplayed()
        compose.onNodeWithTag("bank-preisluecke").performScrollTo().performClick()
        compose.onNodeWithText("0,75 %").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("bank-runden-5").performClick()
        compose.onNodeWithTag("bank-preisluecke").performScrollTo().performClick()
        compose.onNodeWithText("2 % → 2 %").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("bank-runden-6").performClick()
        compose.onNodeWithText("2 % → 3 %").assertIsDisplayed()
        katalogBild("bank-sechs")
        compose.onNodeWithTag("bank-runden-5").performClick()
        compose.onNodeWithText("2 % → 2 %").assertIsDisplayed()
        compose.onNodeWithTag("katalog-detail-liste").performScrollToKey("formeln")
        compose.onNodeWithText("5 × (2 + 1)").assertIsDisplayed()
        compose.onNodeWithText("110 % − 100 % =").assertIsDisplayed()
        compose.onNodeWithText("Einzelner Rohstoff").assertIsDisplayed()
        katalogBild("formeln")
        compose.onNodeWithText("Marktpreis").performScrollTo()
        compose.onNodeWithText("Marktpreis").assertIsDisplayed()
        pruefeMarktpreisSpalten()
    }

    @Test fun langeFormelnAufSchmalenBildschirmenVergroessernUndWiederEinpassen() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                CZBTheme { Box(Modifier.width(340.dp).fillMaxHeight()) { KatalogZentralbank() } }
            }
        }
        for ((key, bild, text) in listOf(
            Triple("formeln", R.drawable.formel_inflation, "Für die letzten fünf"),
            Triple("rohstoffrate", R.drawable.formel_preisrate, "Preisinflation eines Rohstoffs"),
        )) {
            compose.onNodeWithTag("katalog-detail-liste").performScrollToKey(key)
            val zoom = compose.onNodeWithTag("formel-zoom-$bild")
            zoom.assertTextEquals("Vergrößern").performClick().assertTextEquals("Einpassen")
            compose.onNodeWithContentDescription(text, substring = true).performTouchInput { swipeLeft() }
            zoom.performClick().assertTextEquals("Vergrößern")
        }
        compose.onNodeWithTag("katalog-detail-liste").performScrollToKey("marktpreis")
        pruefeMarktpreisSpalten()
    }

    private fun pruefeMarktpreisSpalten() {
        val zellen = compose.onNodeWithTag("bank-marktpreis").performScrollTo().onChildren()
        zellen.assertCountEquals(11)
        val bretter = zellen[0].assertContentDescriptionEquals("Bretter").fetchSemanticsNode().boundsInRoot
        val mark = zellen[1].assertContentDescriptionEquals("Mark").fetchSemanticsNode().boundsInRoot
        check(bretter.right < mark.left && bretter.top == mark.top)
        val spalten = listOf(bretter.center.x, (bretter.center.x + mark.center.x) / 2f, mark.center.x)
        val werte = listOf("2", "→", "10", "10", "→", "70", "1", "≈", "6,66")
        werte.forEachIndexed { index, wert ->
            val zelle = zellen[index + 2].assertTextEquals(wert).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            check(zelle.top >= bretter.bottom && kotlin.math.abs(zelle.center.x - spalten[index % 3]) <= 1f)
        }
    }

    @Test fun aussetzenUndWiederEinplanen() {
        oeffnen(instandhaltung)
        compose.onNodeWithTag("instand-mine").performClick()
        compose.onNodeWithText("Eigenversorgung").assertIsDisplayed()
        katalogBild("instandhaltung")
        compose.onNodeWithTag("instand-plan").performClick()
        compose.onNodeWithText("Schreiner pausiert").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("instand-mine").assertIsNotEnabled()
        compose.onNodeWithTag("instand-plan").performScrollTo().performClick()
        compose.onNodeWithText("Eigenversorgung").assertIsDisplayed()
        compose.onNodeWithTag("katalog-detail-liste").performScrollToKey("belagerung")
        compose.onNodeWithText("Eine frei").performClick()
        compose.onNodeWithText("Eine frei").assertIsSelected()
        compose.onNodeWithText("Beide blockiert").performClick()
    }

    @Test fun ausgewaehltesGebaeudeFolgtDerSichtbarenFlaecheInBeideRichtungen() {
        oeffnen(instandhaltung)
        val liste = compose.onNodeWithTag("katalog-detail-liste")
        val trenner = compose.onNodeWithTag("katalog-trenner")
        fun scrolleTrennerAuf(anteil: Float) {
            val fenster = liste.fetchSemanticsNode().boundsInRoot
            val y = trenner.fetchSemanticsNode().boundsInRoot.center.y
            liste.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y - fenster.top - fenster.height * anteil) }
            compose.waitForIdle()
            trenner.assertIsDisplayed()
            val position = trenner.fetchSemanticsNode().boundsInRoot.center.y
            check(kotlin.math.abs(position - (fenster.top + fenster.height * anteil)) <= 2f) {
                "Der Wechsel der Markierung hat den Trenner verschoben (y=$position)."
            }
        }
        for (id in listOf("BAHNHOF", "HAFEN")) {
            val grund = compose.onNodeWithTag("katalog-eintrag-$id")
            val gross = compose.onNodeWithTag("katalog-eintrag-GROSS$id")
            compose.onNodeWithTag("katalog-liste").performScrollToKey(id)
            val links = grund.fetchSemanticsNode().boundsInRoot
            val rechts = gross.fetchSemanticsNode().boundsInRoot
            check(links.right < rechts.left && links.top == rechts.top && links.bottom == rechts.bottom)
            gross.performClick().assertIsSelected()
            compose.onNodeWithTag("katalog-titel-GROSS$id").assertIsDisplayed()
            grund.assertIsNotSelected()
            liste.performScrollToKey("trenner")
            scrolleTrennerAuf(.68f)
            grund.assertIsSelected()
            gross.assertIsNotSelected()
            scrolleTrennerAuf(.32f)
            gross.assertIsSelected()
            grund.assertIsNotSelected()
            scrolleTrennerAuf(.68f)
            grund.assertIsSelected().performClick()
            compose.onNodeWithTag("katalog-titel-$id").assertIsDisplayed()
        }
    }

    @Test fun sucheUndRueckwegErhaltenDenAbschnittDesGrossgebaeudes() {
        oeffnen(instandhaltung)
        val suche = compose.onNodeWithText("Im Regelbuch suchen")
        suche.performTextReplacement("Großhafen")
        val gross = compose.onNodeWithTag("katalog-eintrag-GROSSHAFEN")
        gross.assertIsSelected()
        compose.onNodeWithTag("katalog-titel-GROSSHAFEN").assertIsDisplayed()
        compose.onNodeWithTag("katalog-eintrag-HAFEN").performClick().assertIsSelected()
        compose.onNodeWithTag("katalog-titel-HAFEN").assertIsDisplayed()
        gross.performClick()
        compose.onNodeWithTag("katalog-detail-liste").performScrollToKey("aufwertung-BAUKOSTEN")
        val bretter = compose.onNodeWithTag("graph-verbrauch-BRETTER")
        val vorher = bretter.fetchSemanticsNode().boundsInRoot
        bretter.performClick()
        compose.onNodeWithTag("katalog-titel-BRETTER").assertIsDisplayed()
        compose.onNodeWithTag("graph-zurueck").performClick()
        suche.assertTextContains("Großhafen")
        gross.assertIsSelected()
        check(vorher == bretter.fetchSemanticsNode().boundsInRoot)
    }

    @Test fun ertragsringeAnLandUndAnDerKueste() {
        oeffnen(instandhaltung)
        for (typ in EckGebaeudeTyp.entries) {
            compose.onNodeWithTag("katalog-detail-liste").performScrollToKey("standorte")
            compose.onNodeWithTag("instand-${typ.name}").performScrollTo().performClick()
            val ausbau = typ == EckGebaeudeTyp.GROSSBAHNHOF || typ == EckGebaeudeTyp.GROSSHAFEN
            compose.onNodeWithTag("katalog-titel-${typ.name}").assertIsDisplayed()
            compose.onNodeWithTag("katalog-detail-liste").performScrollToKey(
                if (ausbau) "aufwertung-ertragsringe" else "ertragsringe"
            )
            compose.onNodeWithTag("ertragsringe-${typ.name}").assertIsDisplayed()
            compose.onNodeWithTag("ertragsring-2").performScrollTo().performClick().assertIsSelected()
            compose.onNodeWithTag("katalog-brett-kamera").performScrollTo().performClick()
            compose.onNodeWithText("Schrägansicht").assertIsDisplayed()
            compose.onNodeWithTag("ringe-alle").performClick().assertIsNotEnabled()
            compose.onNodeWithTag("graph-zurueck").performClick()
        }
    }
}
