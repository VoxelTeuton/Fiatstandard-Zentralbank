package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht
import de.teutonstudio.zentralbank.fachlogik.auswertung.OffenesWaffenstillstandsangebot
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.spielui.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TabletFolgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun brettPrueftDenVertragUndZaehltNurFreieSchritte(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot, "C").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val daten = requireNotNull(sitzung.planAuswertung(bruno))
        val brett = mutableStateOf(true)
        var buchungen = 0
        var verworfen = 0
        compose.setContent {
            CZBTheme {
                PhasenPlanUebersicht(plan, emptyList(), { _, _ -> }, { verworfen++ }, { buchungen++ },
                    { _, _ -> }, verlauf = daten.verlauf, belege = daten.vorschau.handelsbelege,
                    vomBrettPruefen = brett.value, anfrageVerbraucht = { brett.value = false })
            }
        }
        compose.onNodeWithText("4 → 2").assertIsDisplayed()
        compose.onAllNodesWithText("Weiterplanen").onLast().performClick()
        compose.onNodeWithText("Freie Schritte verwerfen").performClick()
        compose.onNodeWithText("1 freien Schritt verwerfen?").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertEquals(0, verworfen); assertEquals(0, buchungen) }
        compose.onNodeWithText("Abschluss prüfen").performClick()
        compose.onNodeWithText("Zug beenden").performClick()
        compose.runOnIdle { assertEquals(1, buchungen) }
    }

    @Test fun angeboteZeigenPassendeOffeneVertraegeAuchOhneBotUndOhneMengengleichheit(): Unit = with(Kuestenprobe) {
        val a = HandelsAngebot(HandelsAngebotId(1), clara, angeboteneRohstoffe = mapOf(Rohstoff.STAHL to 2),
            geforderterGeldbetrag = Geld.mark(18), erstelltInRunde = 12, erstelltInZug = 33, kuerzel = "C")
        val stand = start().copy(marktpreise = mapOf(Rohstoff.STAHL to Geld.mark(10)),
            handelsAngebote = listOf(a, a.copy(id = HandelsAngebotId(2), empfaenger = SpielerId("Anna")),
                a.copy(id = HandelsAngebotId(3), angeboteneRohstoffe = mapOf(Rohstoff.KOHLE to 1))))
        var ausgewaehlt: HandelsAngebotId? = null
        compose.setContent { CZBTheme {
            LokaleWirtschaftsSeite(EventDatenseite.MARKTPLATZ, stand, bruno,
                beiHandelMk2 = { _, _, _, _, _ -> }, beiVertrag = { _, _, _ -> }, beiAusland = {},
                beiMarktangebot = { ausgewaehlt = it }) {}
        } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Angebote einholen").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Angebote einholen").performClick()
        compose.onNodeWithTag("offenes-angebot:2").assertDoesNotExist()
        compose.onNodeWithTag("offenes-angebot:3").assertDoesNotExist()
        compose.onNodeWithTag("offenes-angebot:1").assertTextContains("2 Stahl", substring = true).performClick()
        compose.runOnIdle { assertEquals(a.id, ausgewaehlt) }
    }

    @Test fun botAnfrageUndAblehnungBehaltenDenMarktentwurf(): Unit = with(Kuestenprobe) {
        val basis = start()
        val stand = mutableStateOf(basis.copy(
            spieler = basis.spieler.map { if (it.id == clara) it.copy(steuerung = SpielerSteuerung.BOT) else it },
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(6))))
        compose.setContent { CZBTheme {
            LokaleWirtschaftsSeite(EventDatenseite.MARKTPLATZ, stand.value, bruno,
                beiHandelMk2 = { _, _, _, _, _ -> }, beiVertrag = { neu, gegen, fertig ->
                    assertTrue(neu.kuerzel.isEmpty())
                    assertEquals(null, gegen)
                    assertEquals(mapOf(Rohstoff.BRETTER to 2), neu.angeboteneRohstoffe)
                    assertEquals(Geld.cent(1325), neu.geforderterGeldbetrag)
                    fertig(true)
                    stand.value = stand.value.copy(naechsteAngebotsNummer = 4)
                }, beiAusland = {}, anfragen = { ich, ware, menge, kauf ->
                    listOf(marktangebot(ich, clara, ware, menge, kauf, Geld.mark(6)),
                        marktangebot(ich, clara, ware, 2, kauf, Geld.cent(1325)))
                }) {}
        } }
        fun warte() = compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("markt:gesamtpreis").fetchSemanticsNodes().isNotEmpty()
        }
        warte()
        compose.onNodeWithText("Verkaufen").performClick()
        compose.onNodeWithText("Angebote einholen").performClick()
        val alternative = "inlandsangebot:${clara.wert}:2"
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(alternative).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("inlandsangebot:${clara.wert}:1").assertExists()
        compose.onNodeWithTag(alternative).assertTextContains("+10,4 %", substring = true).performClick()
        compose.onNodeWithTag("markt:gesamtpreis").assertTextContains("13,25")
        compose.onNodeWithText("Angebot vorbereiten").performClick()
        compose.onNodeWithTag("vertrag-zeichnung").assertDoesNotExist()
        compose.onNodeWithText("Bot anfragen").performScrollTo().performClick()
        warte()
        compose.onNodeWithTag("markt:gesamtpreis").assertTextContains("13,25")
        compose.onNodeWithText("Verkaufen").assertIsSelected()
        compose.onNodeWithText("Clara").assertIsSelected()
        compose.onNodeWithText("2").assertExists()
    }

    @Test fun botAnfrageBleibtBeiDrehungErhaltenUndBrauchtKeinZeichen(): Unit = with(Kuestenprobe) {
        val start = start()
        val stand = start.copy(
            spieler = start.spieler.map { if (it.id == clara) it.copy(steuerung = SpielerSteuerung.BOT) else it },
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.cent(756)),
        )
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, bruno)
        val gesendet = mutableListOf<SpielAktion.HandelsangebotErstellen>()
        val probe = StateRestorationTester(compose)
        probe.setContent {
            CZBTheme {
                WirtschaftsSeite(EventDatenseite.MARKTPLATZ, sicht, stand,
                    beiVertrag = { neu, gegen, fertig ->
                        assertEquals(null, gegen)
                        gesendet.add(neu)
                        fertig(true)
                    }, beiAusland = {}) {}
            }
        }
        val preis = compose.onNodeWithTag("markt:gesamtpreis")
        val vorbereiten = compose.onNodeWithText("Angebot vorbereiten")
        compose.onNodeWithText("Clara").performClick()
        preis.assertTextContains("7,56").performTextReplacement("92,00")
        vorbereiten.assertIsNotEnabled()
        preis.performTextReplacement("2,004")
        vorbereiten.assertIsNotEnabled()
        compose.onNodeWithText("Verkaufen").performClick()
        compose.onNodeWithText("+").performClick()
        preis.assertTextContains("15,12")
        vorbereiten.performClick()
        compose.onNodeWithText("Zur Gegenzeichnung").assertDoesNotExist()
        compose.onNodeWithTag("vertrag-zeichnung").assertDoesNotExist()
        probe.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("vertrag-zeichnung").assertDoesNotExist()
        compose.onNodeWithText("Bot anfragen").assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(gesendet.single().kuerzel.isEmpty())
            assertEquals(Geld.cent(1512), gesendet.single().geforderterGeldbetrag)
            assertEquals(mapOf(Rohstoff.BRETTER to 2), gesendet.single().angeboteneRohstoffe)
        }
    }

    @Test fun wlanMarktplatzSendetErstNachUnterschriftUndWartetAufAntwort(): Unit = with(Kuestenprobe) {
        val stand = start().copy(karte = null, marktpreise = mapOf(Rohstoff.STAHL to Geld.mark(10)))
        val ui = SpielUiZustand(BeobachtungsAuswertung.fuerSpieler(stand, bruno))
        val gesendet = mutableListOf<SpielAktion>()
        var antwort: ((Boolean) -> Unit)? = null
        compose.setContent {
            CZBTheme {
                WlanPartieHud(ui, { error("Angebot ohne Rückmeldung") }, {},
                    beiEntwurfAusfuehren = { interaktion, fertig ->
                        gesendet += interaktion.aktion
                        antwort = fertig
                    })
            }
        }
        compose.onNodeWithText("Handel").performClick()
        compose.onNodeWithText("Clara").performClick()
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("Angebot vorbereiten").performClick()
        compose.onNodeWithText("Vertrag prüfen").assertDoesNotExist()
        val anbieten = compose.onNodeWithText("Zeichnen und anbieten")
        anbieten.assertIsNotEnabled()
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        compose.onNodeWithText("Kürzel · Bruno").performTextReplacement("B")
        anbieten.performScrollTo().performClick()
        anbieten.assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(angebot, gesendet.single())
            requireNotNull(antwort)(false)
        }
        anbieten.assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle { requireNotNull(antwort)(true) }
        anbieten.assertDoesNotExist()
    }

    @Test fun wlanEmpfaengerZeichnetAufDerZweitenLinie(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.planungsAktionAnwenden(angebot).getOrThrow()
        val sicht = BeobachtungsAuswertung.fuerSpieler(sitzung.zustand, clara)
        val gesendet = mutableListOf<SpielAktion>()
        compose.setContent {
            CZBTheme { Vertragstisch(sicht, listOf(annahme)) { gesendet += it.aktion } }
        }
        compose.onNodeWithText("Vertrag prüfen").performClick()
        compose.onNodeWithTag("rohstoff-start:STAHL", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed().assertTextEquals("2")
        val bestaetigen = compose.onNodeWithText("Verbindlich gegenzeichnen")
        bestaetigen.assertIsNotEnabled()
        compose.onNodeWithTag("vertrag-zeichnung").assert(hasAnyAncestor(hasTestTag("vertrag:unterschrift:1")))
            .performScrollTo().performTouchInput { swipeDown() }
        bestaetigen.assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle {
            val antwort = gesendet.single() as SpielAktion.HandelsangebotAnnehmen
            assertEquals(annahme.copy(kuerzel = antwort.kuerzel), antwort)
            assertEquals(1, stiftZeichnung(antwort.kuerzel)?.striche?.size)
        }
    }

    @Test fun mk2BehaeltSeinenDirekthandel(): Unit = with(Kuestenprobe) {
        val stand = start().copy(regelprofilId = Regelprofil.MK2_ID, marktpreise = mapOf(Rohstoff.STAHL to Geld.mark(10)))
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, bruno)
        var preis: String? = null
        compose.setContent {
            CZBTheme {
                WirtschaftsSeite(EventDatenseite.MARKTPLATZ, sicht, stand,
                    beiHandelMk2 = { _, _, _, _, gesamt -> preis = gesamt },
                    beiVertrag = { _, _, _ -> error("mk2 nutzt keine Vertragsfreigabe") },
                    beiAusland = {}) {}
            }
        }
        compose.onNodeWithTag("markt:gesamtpreis").assertDoesNotExist()
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("Angebot vorbereiten").performClick()
        compose.runOnIdle { assertEquals("20", preis) }
    }

    @Test fun botVertragWartetAufGegenzeichnungUndErlaubtEinenNeuenEntwurf(): Unit = with(Kuestenprobe) {
        val basis = start()
        val sitzung = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            if (it.id == bruno) it.copy(steuerung = SpielerSteuerung.BOT) else it
        }))
        sitzung.planungsAktionAnwenden(angebot.copy(kuerzel = "Bot Bruno")).getOrThrow()
        val stand = sitzung.vorschauZustand
        val offen = stand.handelsAngebote.single()
        val gesendet = mutableListOf<SpielAktion>()
        compose.setContent {
            CZBTheme {
                BotVertrag(stand, offen, false, {}) { _, aktion, fertig ->
                    gesendet += aktion
                    fertig(true)
                }
            }
        }
        compose.onNodeWithText("Gegenzeichnen").assertIsNotEnabled()
        compose.onNodeWithTag("rohstoff-start:STAHL", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed().assertTextEquals("2")
        compose.onNodeWithText("Gegenangebot").performScrollTo().performClick()
        compose.onNode(hasText("Abbrechen") or hasContentDescription("Abbrechen")).performClick()
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        compose.onNodeWithText("Kürzel · Clara").performTextReplacement("Cl")
        compose.onNodeWithText("Gegenzeichnen").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(SpielAktion.HandelsangebotAnnehmen(clara, offen.id, kuerzel = "Cl"), gesendet.single())
        }
    }

    @Test fun marktangebotZeigtDenFreienBestandDesAktivenSpielers(): Unit = with(Kuestenprobe) {
        val basis = start()
        val markt = HandelsAngebot(HandelsAngebotId(1), clara,
            angeboteneRohstoffe = mapOf(Rohstoff.STAHL to 2), geforderterGeldbetrag = Geld.mark(20),
            erstelltInZug = 33, erstelltInRunde = 12)
        val reserviert = markt.copy(id = HandelsAngebotId(2), anbieter = bruno,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), erstelltInZug = 34)
        val stand = basis.copy(handelsAngebote = listOf(markt, reserviert),
            marktpreise = mapOf(Rohstoff.STAHL to Geld.mark(8)),
            spieler = basis.spieler.map { if (it.id == clara) it.copy(steuerung = SpielerSteuerung.BOT) else it })
        compose.setContent {
            CZBTheme { BotVertrag(stand, markt, false, {}) { _, _, _ -> error("Keine Buchung erwartet") } }
        }
        compose.onNodeWithText("Frei verfügbar").assertIsDisplayed()
        compose.onNodeWithText("+25,0 %", substring = true).assertExists()
        compose.onNodeWithText("Import").assertExists()
        compose.onNodeWithText("Export").assertExists()
        compose.onNodeWithTag("rohstoff-start:BRETTER", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed().assertTextEquals("1")
    }

    @Test fun exportIstAuchBeiNochNegativemPlansaldoMoeglich(): Unit = with(Kuestenprobe) {
        val basis = start()
        val stand = basis.copy(spieler = basis.spieler.map {
            if (it.id == bruno) it.copy(geldkonto = -Geld.mark(90)) else it
        }, marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(5)))
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, bruno)
        compose.setContent {
            CZBTheme { WirtschaftsSeite(EventDatenseite.AUSSENHANDEL, sicht, stand,
                beiVertrag = { _, _, _ -> }, beiAusland = {}) {} }
        }
        compose.onNodeWithText("Export").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Hafenabschlag").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Für den Import fehlt Guthaben.").assertDoesNotExist()
        compose.onNodeWithText("Handel prüfen").assertIsEnabled()
    }

    @Test fun fremdkapitalZeigtEigeneAnleiheUndGlaeubiger(): Unit = with(Kuestenprobe) {
        val papier = Anleihe(AnleiheId("Anleihe 7"), bruno, Geld.cent(10025), 200, 3,
            zinsbetrag = Geld.cent(201), emissionsRunde = 12)
        val stand = start().copy(anleihen = mapOf(papier.id to papier), bankAnleihen = listOf(papier.id))
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, bruno)
        compose.setContent {
            CZBTheme { WirtschaftsSeite(EventDatenseite.SCHULDEN, sicht, stand,
                beiVertrag = { _, _, _ -> }, beiAusland = {}) {} }
        }
        compose.onNodeWithText("Anleihe 7 · Geschäftsbank").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2,01 ℳ Zins je Runde · 2,00 %").assertExists()
    }

    @Test fun neueFassungErfordertNeuesZeichen(): Unit = with(Kuestenprobe) {
        val test = StateRestorationTester(compose)
        val gesendet = mutableListOf<SpielAktion.HandelsangebotErstellen>()
        test.setContent {
            CZBTheme {
                Handelsentwurf(angebot, FreierBestand(Geld.mark(91), emptyMap()), {}) { neu, fertig ->
                    gesendet += neu
                    fertig(true)
                }
            }
        }
        compose.onNodeWithText("Vertrag prüfen").performClick()
        val absenden = compose.onNodeWithText("Zeichnen und anbieten")
        absenden.assertIsNotEnabled()
        val zeichen = compose.onNodeWithText("Kürzel · Bruno")
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        zeichen.performTextReplacement("  ")
        absenden.assertIsNotEnabled()
        zeichen.performTextReplacement("stift1:xxxx")
        absenden.assertIsNotEnabled()
        zeichen.performTextReplacement("B")
        absenden.assertIsEnabled()
        test.emulateSavedInstanceStateRestore()
        absenden.assertIsEnabled()
        compose.onNodeWithText("Entwurf ändern").performClick()
        compose.onNodeWithTag("vertrag:preis").performTextReplacement("21")
        compose.onNodeWithText("Vertrag prüfen").performClick()
        absenden.assertIsNotEnabled()
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        zeichen.performTextReplacement("Br")
        absenden.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(Geld.mark(21), gesendet.single().angebotenerGeldbetrag)
            assertEquals("Br", gesendet.single().kuerzel)
        }
    }

    @Test fun platzwechselVerdecktDenAltenStandBisZurUebergabe(): Unit = with(Kuestenprobe) {
        val sicht = de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(
            start().copy(karte = null), bruno)
        var wahl: String? = null
        compose.setContent {
            CZBTheme {
                WlanPartieHud(SpielUiZustand(sicht), {}, {}, geraeteSpieler = listOf("Bruno", "Clara"),
                    betrachteterSpieler = "Bruno", beiSpielerwechsel = { wahl = it })
            }
        }
        compose.onNodeWithText("Mehr").performClick()
        compose.onNodeWithText("An Clara übergeben").performClick()
        compose.onNodeWithText("Ansicht: Bruno").assertDoesNotExist()
        compose.onNodeWithText("Bestand").assertDoesNotExist()
        compose.runOnIdle { assertEquals(null, wahl) }
        compose.onNodeWithText("Weiter als Clara").performClick()
        compose.runOnIdle { assertEquals("Clara", wahl) }
    }

    @Test fun pruefungUndWiederherstellungBuchenNieSelbstaendig(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val verlauf = requireNotNull(sitzung.planAuswertung(bruno)?.verlauf)
        val test = StateRestorationTester(compose)
        var buchungen = 0
        test.setContent {
            CZBTheme { PhasenPlanUebersicht(plan, emptyList(), { _, _ -> }, {}, { buchungen++ }, { _, _ -> }, verlauf = verlauf) }
        }
        compose.onNodeWithText("Zugplan (0)").performClick()
        compose.onNodeWithText("Abschluss prüfen").performClick()
        test.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(0, buchungen) }
        compose.onNodeWithText("Abschluss prüfen").performClick()
        compose.onNodeWithText("Zug beenden").performClick()
        test.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(1, buchungen) }
        compose.onNodeWithText("Zugplan (0)").assertIsDisplayed()
    }

    @Test fun entscheidungImPlanZeigtNurDieFreigegebenenAntworten(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val verlauf = requireNotNull(sitzung.planAuswertung(bruno)?.verlauf)
        val angebot = OffenesWaffenstillstandsangebot(KriegId("probe"), clara, bruno)
        val offen = mutableStateOf(true)
        var antwort: SpielAktion? = null
        compose.setContent {
            CZBTheme {
                PhasenPlanUebersicht(plan, emptyList(), { _, _ -> }, {}, {}, { _, _ -> }, verlauf = verlauf,
                    abschlussSperre = if (offen.value) "Antwort erforderlich" else null,
                    angebote = {
                        WaffenstillstandsAnzeige(listOf(angebot), mapOf(bruno to "Bruno", clara to "Clara"),
                            darfHandeln = { id, _ -> id == bruno },
                            beiEntscheidung = { _, aktion -> antwort = aktion; offen.value = false })
                    })
            }
        }
        compose.onNodeWithText("Zugplan (0)").performClick()
        compose.onNodeWithText("Abschluss prüfen").assertIsNotEnabled()
        compose.onNodeWithText("Zurückziehen").assertDoesNotExist()
        compose.onNodeWithText("Annehmen").assertIsDisplayed()
        compose.onNodeWithText("Ablehnen").performClick()
        compose.runOnIdle { assertEquals(angebot.ablehnen(), antwort) }
        compose.onNodeWithText("Abschluss prüfen").assertIsEnabled()
        compose.onNodeWithText("Annehmen").assertDoesNotExist()
    }

    @Test fun lagerVorschauMitTastatureingabeUndUnterbrochenerVerbindung(): Unit = with(Kuestenprobe) {
        val quelle = LagerOrtBestand(KartenOrt.Ecke(ost), ost, 10, mapOf(Rohstoff.BRETTER to 4), true)
        val ziel = LagerOrtBestand(KartenOrt.Ecke(west), west, 9, emptyMap(), true)
        val lager = LagerBeobachtung(listOf(quelle, ziel), emptyList(), emptyMap(), setOf(Rohstoff.BRETTER),
            emptyList(), emptyList(), emptyList())
        val verbunden = mutableStateOf(true)
        var aufrufe = 0
        compose.setContent {
            CZBTheme(darkTheme = true) {
                val revision = verbunden.value
                LagerDialog(lager, bruno, ZugPhase.Epizug, Geld.mark(91), revision,
                    marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(10)), beiBericht = { aktion ->
                    check(revision) { "Die Verbindung ist unterbrochen." }
                    LagerVerlagerungsbericht(emptyList(), mapOf(Rohstoff.BRETTER to Geld.mark(10)), aktion.mengen,
                        Geld.mark(20), 1, 0, Geld.mark(20).geteiltDurch(1000), ziel.frei)
                }, beiAktion = { aufrufe++; true }, beiSchliessen = {})
            }
        }
        compose.onNodeWithText("Von hier verlagern").performClick()
        compose.onNodeWithText("9 frei", substring = true).performClick()
        compose.onNodeWithText("Bretter · 4 verfügbar").performClick().performTextInput("2")
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("4 → 2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0 → 2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Verlagerung vormerken").assertIsDisplayed().assertIsEnabled()
        compose.runOnIdle { verbunden.value = false }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("Die Verbindung ist unterbrochen.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Verlagerung vormerken").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, aufrufe) }
    }

    @Test fun schmaleWirtschaftsseiteMerktLeitzinsBeimWechsel() {
        val entwurf = SpielanlageEntwurf().apply { weiter(); bearbeiten(SpielanlageSeite.WIRTSCHAFT) }
        compose.setContent {
            CZBTheme { Box(Modifier.width(520.dp)) { SpielErstellen(entwurf, {}, { _, _ -> }, {}) } }
        }
        compose.onNodeWithText("Inflationswarenkorb").assertIsDisplayed()
        compose.onNodeWithText("Zentralbank").performClick()
        compose.onNodeWithText("Leitzinssatz").performTextReplacement("17.5")
        compose.onNodeWithText("Inflationswarenkorb").performClick()
        compose.onNodeWithText("Zentralbank").performClick()
        compose.onNodeWithText("Leitzinssatz").assertTextContains("17.5")
    }
}
