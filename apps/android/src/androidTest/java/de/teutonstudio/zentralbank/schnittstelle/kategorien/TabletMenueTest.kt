package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import de.teutonstudio.zentralbank.spielui.LokalerSpielabschluss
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
import de.teutonstudio.zentralbank.spielui.VertragsZeichen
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

    @Test fun zeichnungUebernehmenUndDurchKuerzelErsetzen() {
        val zeichen = mutableStateOf("")
        compose.setContent {
            CZBTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column {
                    VertragsZeichen("Clara", zeichen.value) { zeichen.value = it }
                }
            }
        }
        compose.onNodeWithText("Mit Stift oder Finger zeichnen").performClick()
        compose.onNodeWithText("Übernehmen").assertIsNotEnabled()
        compose.onNodeWithTag("vertrag-zeichnung").performTouchInput { swipeRight() }
        compose.onNodeWithText("Übernehmen").performClick()
        compose.onNodeWithContentDescription("Handschriftlich bestätigt").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, stiftZeichnung(zeichen.value)?.striche?.size) }
        compose.onNodeWithText("Zeichnung entfernen").performClick()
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
        compose.onNodeWithText("Mit Stift oder Finger zeichnen").assertDoesNotExist()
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

    @Test fun gegenzeichnungZeigtNurDieEigeneFreigabe() {
        val handel = RohstoffHandel(LokalerSpieler("Clara", emptyMap()), LokalerSpieler("Bruno", emptyMap()),
            20.toZahlungsmittel(), 2, Rohstoffe.STAHL)
        var ergebnis = emptyMap<String, String>()
        compose.setContent { CZBTheme { VertragsPruefung(handel, {}, "Bruno") { ergebnis = it } } }
        compose.onNodeWithText("Kürzel · Bruno").performClick().performTextInput("Br")
        compose.onNodeWithText("Zur Gegenzeichnung").performScrollTo().performClick()
        compose.onNodeWithText("2 Stahl").assertDoesNotExist()
        compose.onNodeWithText("Weiter als Clara").performClick()
        compose.onNodeWithText("Br").assertDoesNotExist()
        compose.onNodeWithText("Verbindlich vereinbaren").assertIsNotEnabled()
        compose.onNodeWithText("Kürzel · Clara").performClick().performTextInput("Cl")
        compose.onNodeWithText("Verbindlich vereinbaren").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(mapOf("Bruno" to "Br", "Clara" to "Cl"), ergebnis) }
    }

    @Test fun leeresArchivBleibtVerlassbar() {
        val offen = mutableStateOf(true)
        compose.setContent { CZBTheme { if (offen.value) UrkundenArchiv(emptyList()) { offen.value = false } } }
        compose.onNodeWithText("Für dich liegen noch keine Handelsurkunden vor.").assertIsDisplayed()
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
        compose.onNodeWithText("Handelsurkunden (1)").assertDoesNotExist()
        compose.runOnIdle { requireNotNull(weiter).invoke() }
        compose.onNodeWithText("Handelsurkunden (1)").performScrollTo().performClick()
        compose.onNodeWithText("Urkunde H-12-03").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Rückblick · Runde 12").assertIsDisplayed()
        bild("rueckblick")
        compose.onNodeWithText("Zum Brett").performClick()
        compose.onNodeWithText("Spielergebnis").performClick()
        compose.onNodeWithText("Rückblick · Runde 12").assertIsDisplayed()
        compose.onNodeWithText("Handelsurkunden (1)").assertDoesNotExist()
    }

    @Test fun planPasstInTabletHochformatUndGeteiltesFenster(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val daten = requireNotNull(sitzung.planAuswertung(bruno))
        data class Fenster(val b: Int, val h: Int, val schrift: Float, val nacht: Boolean)
        val faelle = buildList {
            for ((b, h) in listOf(1280 to 800, 1024 to 768, 800 to 1280, 600 to 960, 512 to 640)) {
                for (schrift in listOf(1f, 1.5f)) for (nacht in listOf(false, true)) add(Fenster(b, h, schrift, nacht))
            }
            add(Fenster(390, 844, 2f, true))
        }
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
