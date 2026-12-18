package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import de.teutonstudio.zentralbank.fachlogik.planung.Rueckabwicklungsvertrag
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AnleiheDokumenteTest {
    @get:Rule val compose = createComposeRule()
    private val emittent = SpielerId("0")
    private val besitzer = SpielerId("1")
    private val papier = Anleihe(AnleiheId("anleihe-1"), emittent, Geld.mark(20), 500, 3,
        emittentenZeichen = "Urkunde")
    private val stand = SpielZustand(
        spieler = listOf(Spieler(emittent, "Spieler 0", geldkonto = Geld.mark(50)),
            Spieler(besitzer, "Spieler 1", anleihen = listOf(papier.id))),
        aktiverSpieler = besitzer, zugStatus = ZugStatus(7, besitzer, ZugPhase.Zug, ProzugStatus(begonnen = true)),
        anleihen = mapOf(papier.id to papier), naechsteAnleiheNummer = 2, rundenzähler = 2,
    ).neuesRegelprofil()

    private fun zeichnen(kuerzel: String, taste: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(taste).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(taste).assertIsNotEnabled()
        compose.onNodeWithText("Kürzel eingeben").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Kürzel · ", substring = true)).performTextReplacement(kuerzel)
        compose.onNodeWithText(taste).performScrollTo().performClick()
    }

    @Test fun rueckabwicklungVerlangtZweiGetrennteUnterschriften() {
        var vertrag by mutableStateOf(Rueckabwicklungsvertrag("handel", 7, besitzer, KontoId.Spieler(emittent),
            "Anleihe anleihe-1"))
        compose.setContent {
            CZBTheme {
                if (!vertrag.fertig) RueckabwicklungsDialog(vertrag, { auftrag ->
                    assertEquals(setOf("handel"), auftrag.schritte)
                    val zeichen = requireNotNull(auftrag.unterschrift)
                    vertrag = when (auftrag.art) {
                        Bereichsauftrag.Art.RUECKABWICKLUNG -> vertrag.copy(unterschrift = zeichen)
                        Bereichsauftrag.Art.GEGENZEICHNEN -> vertrag.copy(gegenzeichnung = zeichen)
                        else -> error("Falscher Auftrag")
                    }
                }, {})
            }
        }
        zeichnen("Anna", "Rückabwicklung unterzeichnen")
        compose.runOnIdle { assertFalse(vertrag.fertig) }
        zeichnen("Bruno", "Gegenzeichnen und aufheben")
        compose.runOnIdle {
            assertTrue(vertrag.fertig)
            assertEquals("Anna", vertrag.unterschrift)
            assertEquals("Bruno", vertrag.gegenzeichnung)
        }
    }

    @Test fun weiterverkaufBrauchtKeineNeueUrkundeUndZeigtBeideDokumente() {
        var archiv by mutableStateOf(false)
        val sitzung = SpielSitzung(stand)
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, besitzer, mitBankdetails = true)
        compose.setContent {
            CZBTheme {
                if (archiv) UrkundenInhalt(emptyList(), sitzung.vorschauZustand.archiv(besitzer))
                else WirtschaftsSeite(EventDatenseite.SCHULDEN, sicht, stand,
                    beiVertrag = { _, _, _ -> fail() }, beiAusland = { fail() },
                    beiAnleihe = { auftrag, fertig ->
                        val verkauf = (auftrag as AnleiheAuftrag.Verkauf).wert
                        assertEquals(besitzer, verkauf.verkaeufer)
                        assertEquals(KontoId.Spieler(emittent), verkauf.kaeufer)
                        sitzung.legacyEreignisPlanen(verkauf).getOrThrow()
                        fertig(true)
                        archiv = true
                    }) {}
            }
        }
        compose.onNodeWithText("Erworben (1)").performScrollTo().performClick()
        compose.onNodeWithText("Verkaufen").performScrollTo().performClick()
        compose.onNodeWithText("Zum Handelsvertrag").assertIsNotEnabled()
        compose.onNodeWithText("Spieler 0").performScrollTo().performClick()
        compose.onNodeWithText("Verkaufspreis (ℳ)").performScrollTo().performTextReplacement("19,70")
        compose.onNodeWithText("Zum Handelsvertrag").performScrollTo().performClick()
        compose.onNodeWithText("Zum Handelsvertrag").assertDoesNotExist()
        zeichnen("Verkauf", "Zur Gegenzeichnung")
        compose.onNodeWithText("Weiter als Spieler 0").performScrollTo().performClick()
        zeichnen("Kauf", "Vertrag abschließen")
        compose.onNodeWithText("Rückkauf · anleihe-1 · Runde 2").performClick()
        compose.onNodeWithText("Kaufpreis · 19,70 ℳ").assertExists()
        compose.onNodeWithText("Kürzel · Urkunde").assertDoesNotExist()
        compose.onNodeWithText("Kürzel · Verkauf").assertExists()
        compose.onNodeWithText("Kürzel · Kauf").assertExists()
        compose.onNodeWithText("Anleihe").performClick()
        compose.onNodeWithText("Kürzel · Urkunde").assertExists()
        compose.onNodeWithText("Kürzel · Verkauf").assertDoesNotExist()
    }

    private fun fremdkapital(bank: Boolean = false, bot: Boolean = false): SpielSitzung {
        val sitzung = SpielSitzung(stand.copy(aktiverSpieler = emittent, zugStatus = ZugStatus(8, emittent, ZugPhase.Zug),
            bankAnleihen = if (bank) listOf(papier.id) else emptyList(),
            spieler = stand.spieler.map {
                if (it.id != besitzer) it else it.copy(anleihen = if (bank) emptyList() else it.anleihen,
                    steuerung = if (bot) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH)
            }))
        var vorschau by mutableStateOf(sitzung.vorschauZustand)
        compose.setContent {
            CZBTheme {
                WirtschaftsSeite(EventDatenseite.SCHULDEN, BeobachtungsAuswertung.fuerSpieler(vorschau, emittent, mitBankdetails = true),
                    vorschau, beiVertrag = { _, _, _ -> fail() }, beiAusland = { fail() },
                    beiAnleihe = { auftrag, fertig ->
                        vorschau = sitzung.planungsAktionAnwenden((auftrag as AnleiheAuftrag.Aktion).wert).getOrThrow().zustand
                        fertig(true)
                    }) {}
            }
        }
        compose.onNodeWithTag("rueckkauf:${papier.id.wert}").performScrollTo().performClick()
        return sitzung
    }

    @Test fun bankRueckkaufIstUnterFremdkapitalDirektZumNennwertMoeglich() {
        val sitzung = fremdkapital(bank = true)
        compose.onNodeWithText("Entfallende Zinsen").assertExists()
        compose.onNodeWithText("30,00 ℳ").assertExists()
        compose.onNodeWithText("Zum Handelsvertrag").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Vertrag abschließen").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Kürzel · Geschäftsbank").assertExists()
        compose.onNodeWithText("Kaufpreis · 20,00 ℳ").assertExists()
        compose.onNodeWithText("Rückkaufpreis (ℳ)").assertDoesNotExist()
        zeichnen("Kauf", "Vertrag abschließen")
        compose.onNodeWithText("Keine offenen Anleihen für Spieler 0.").assertExists()
        compose.runOnIdle {
            assertEquals(Geld.mark(30), sitzung.vorschauZustand.frei(emittent).geld)
            assertEquals(KontoId.Bank, sitzung.vorschauZustand.anleiheVertraege.single().verkaeufer)
        }
    }

    @Test fun privaterRueckkaufBrauchtBeideUnterschriftenZumVerhandeltenPreis() {
        val sitzung = fremdkapital()
        compose.onNodeWithText("Rückkaufpreis (ℳ)").performTextReplacement("50,01")
        compose.onNodeWithText("Zum Handelsvertrag").assertIsNotEnabled()
        compose.onNodeWithText("Rückkaufpreis (ℳ)").performTextReplacement("50,00")
        compose.onNodeWithText("Zum Handelsvertrag").assertIsEnabled()
        compose.onNodeWithText("Rückkaufpreis (ℳ)").performTextReplacement("18,70")
        compose.onNodeWithText("Zum Handelsvertrag").performClick()
        zeichnen("Verkauf", "Zur Gegenzeichnung")
        compose.runOnIdle { assertTrue(sitzung.vorschauZustand.anleiheVertraege.isEmpty()) }
        compose.onNodeWithText("Weiter als Spieler 0").performScrollTo().performClick()
        zeichnen("Kauf", "Vertrag abschließen")
        compose.runOnIdle {
            val vertrag = sitzung.vorschauZustand.anleiheVertraege.single()
            assertEquals(Geld.cent(1870), vertrag.preis)
            assertEquals(AnleiheUnterschriften("Verkauf", "Kauf"), vertrag.unterschriften)
        }
    }

    @Test fun botKannOhneUnterschriftAblehnenUndZeichnetBeiZusageZuerst() {
        val sitzung = fremdkapital(bot = true)
        compose.onNodeWithText("Rückkaufpreis (ℳ)").performTextReplacement("1")
        compose.onNodeWithText("Bot anfragen").performClick()
        compose.onNodeWithText("Der Bot lehnt diesen Preis ab.").assertExists()
        compose.onNodeWithText("Kürzel eingeben").assertDoesNotExist()
        compose.onNodeWithText("Rückkaufpreis (ℳ)").performTextReplacement("20")
        compose.onNodeWithText("Bot anfragen").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Vertrag abschließen").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Kürzel · Bot · 1").assertExists()
        zeichnen("Kauf", "Vertrag abschließen")
        compose.runOnIdle { assertTrue(sitzung.vorschauZustand.anleihen.isEmpty()) }
    }

    @Test fun wlanInhaberKannDenVerkaufspreisSelbstFestlegen() {
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand, besitzer)
        val angebot = SpielAktion.AnleihenangebotErstellen(besitzer, emittent, papier.id, papier.nennwert)
        var gesendet: SpielAktion? = null
        compose.setContent {
            CZBTheme {
                WirtschaftsSeite(EventDatenseite.SCHULDEN, sicht, aktionen = listOf(angebot),
                    beiVertrag = { _, _, _ -> fail() }, beiAusland = { fail() }, beiAnleihe = { auftrag, fertig ->
                        gesendet = (auftrag as AnleiheAuftrag.Aktion).wert
                        fertig(true)
                    }) {}
            }
        }
        compose.onNodeWithText("Erworben (1)").performScrollTo().performClick()
        compose.onNodeWithText("Zum Verkauf anbieten").performScrollTo().performClick()
        compose.onNodeWithText("Verkaufspreis (ℳ)").performScrollTo().performTextReplacement("19,53")
        compose.onNodeWithText("Zum Handelsvertrag").performScrollTo().performClick()
        zeichnen("Verkauf", "Angebot unterschreiben")
        compose.runOnIdle {
            assertEquals(angebot.copy(preis = Geld.cent(1953), verkaeuferZeichen = "Verkauf"), gesendet)
        }
    }

    @Test fun wlanKaeuferZeichnetNurDenHandelsvertragGegen() {
        val angebot = AnleihenAngebot(AnleihenAngebotId(1), besitzer, emittent, papier.id,
            Geld.mark(20), 7, 2, verkaeuferZeichen = "Verkauf")
        val sicht = BeobachtungsAuswertung.fuerSpieler(stand.copy(anleihenAngebote = listOf(angebot)), emittent)
        val antwort = SpielAktion.AnleihenangebotAnnehmen(emittent, angebot.id)
        var gesendet: SpielAktion? = null
        compose.setContent {
            CZBTheme {
                WirtschaftsSeite(EventDatenseite.SCHULDEN, sicht, aktionen = listOf(antwort),
                    beiVertrag = { _, _, _ -> fail() }, beiAusland = { fail() }, beiAnleihe = { auftrag, fertig ->
                        gesendet = (auftrag as AnleiheAuftrag.Aktion).wert
                        fertig(true)
                    }) {}
            }
        }
        compose.onNodeWithText("Angebote (1)").performScrollTo().performClick()
        compose.onNodeWithText("Zurückkaufen · 20,00 ℳ").performScrollTo().performClick()
        compose.onNodeWithText("Zum Handelsvertrag").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Vertrag abschließen").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Kürzel · Verkauf").assertExists()
        zeichnen("Kauf", "Vertrag abschließen")
        compose.runOnIdle { assertEquals(antwort.copy(kaeuferZeichen = "Kauf"), gesendet) }
    }
}
