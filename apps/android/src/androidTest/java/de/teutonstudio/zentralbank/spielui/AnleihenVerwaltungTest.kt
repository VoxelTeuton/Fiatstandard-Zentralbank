package de.teutonstudio.zentralbank.spielui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AnleihenVerwaltungTest {
    @get:Rule val compose = createComposeRule()
    private val ich = SpielerId("a")
    private val b = SpielerId("b")
    private val ort = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
    private val papier = Anleihe(AnleiheId("Nr-1"), ich, Geld.cent(10025), 200, 3,
        Geld.cent(201), emissionsRunde = 1, emittentenZeichen = "Ausgabe")
    private val stand = SpielZustand(spieler = listOf(Spieler(ich, "Anna", geldkonto = Geld.mark(120)),
        Spieler(b, "Bert", geldkonto = Geld.mark(220))), aktiverSpieler = ich,
        zugStatus = ZugStatus(7, ich, ZugPhase.Zug, ProzugStatus(begonnen = true)),
        anleihen = mapOf(papier.id to papier), bankAnleihen = listOf(papier.id), leitzins = Basispunkte(200),
        anleiheBankstandorte = mapOf(papier.id to ort), naechsteAnleiheNummer = 2, rundenzähler = 2).neuesRegelprofil()
    private fun sicht(plaetze: Int) = BeobachtungsAuswertung.fuerSpieler(stand, ich, mitBankdetails = true).let { s ->
        s.copy(bankangebote = listOf(AnleihenAuswertung.Bankangebot(ort, 5, plaetze, 1, ich, null)),
            finanzierung = s.finanzierung!!.copy(freieAltplaetze = null),
            spieler = s.spieler.map { it.copy(marktwert = Geld.mark(1100)) })
    }

    private fun taste(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun zeichnen(kuerzel: String, taste: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(taste).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(taste).assertIsNotEnabled()
        taste("Kürzel eingeben")
        compose.onNode(hasSetTextAction() and hasText("Kürzel · ", substring = true)).performTextReplacement(kuerzel)
        taste(taste)
    }

    private fun mitBot(buchen: (AnleiheAuftrag) -> Unit) {
        val fremd = papier.copy(emittent = SpielerId("c"))
        val s = stand.copy(anleihen = mapOf(fremd.id to fremd), anleiheBankstandorte = emptyMap(),
            bankAnleihen = emptyList(), spieler = listOf(stand.spieler.first().copy(anleihen = listOf(fremd.id)),
                stand.spieler.last().copy(steuerung = SpielerSteuerung.BOT), Spieler(fremd.emittent, "Clara")))
        val daten = BeobachtungsAuswertung.fuerSpieler(s, ich, mitBankdetails = true)
        compose.setContent { CZBTheme {
            AnleihenVerwaltung(daten, s, emptyList(), emptyMap(), {}, { auftrag, fertig ->
                buchen(auftrag)
                fertig(true)
            }) {}
        } }
        taste("Angebote einholen")
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("gebot:b:neu").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun angeboteUebernehmenWunschbetragUndBotZeichnung() {
        var ergebnis: AnleiheAuftrag? = null
        mitBot { ergebnis = it }
        compose.onNodeWithTag("gebot-wunsch").performTextReplacement("20,25")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Zins je Runde · 2,65 % · 0,54 ℳ").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("gebot-dauer").performTextReplacement("3")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Zins je Runde · 3,01 % · 0,61 ℳ").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Bert · Kaufpreis 20,25 ℳ").assertExists()
        compose.onNodeWithText("Laufzeit +0,60 · Betrag +0,41 · Bonität +0,00").assertExists()
        compose.onNodeWithTag("gebot:b:neu").performScrollTo().performClick()
        compose.runOnIdle { assertNull(ergebnis) }
        zeichnen("Anna", "Zum Handelsvertrag")
        zeichnen("Verkauf", "Vertrag abschließen")
        compose.runOnIdle {
            val a = (ergebnis as AnleiheAuftrag.Aktion).wert as SpielAktion.AnleiheEmittieren
            assertEquals(KontoId.Spieler(b), a.erwerber)
            assertEquals(Geld.cent(2025), a.erloes)
            assertEquals(301, a.zinsBasispunkte)
            assertEquals(Geld.cent(61), a.zinsbetrag)
            assertEquals(3, a.laufzeitRunden)
            assertEquals("Bot · b", a.zeichnung?.vertrag?.kaeufer)
        }
    }

    @Test fun weiterverkaufAnBotBrauchtNurEigeneVertragsunterschrift() {
        var ergebnis: AnleiheAuftrag? = null
        mitBot { ergebnis = it }
        compose.onNodeWithTag("anleihen-gebote").performScrollToNode(hasTestTag("gebot:b:Nr-1"))
        compose.onNodeWithText("Bert · Kaufpreis 100,25 ℳ").assertExists()
        compose.onNodeWithText("Zins je Runde · 2,00 % · 2,01 ℳ").assertExists()
        compose.onNodeWithTag("gebot:b:Nr-1").performScrollTo().performClick()
        zeichnen("Anna", "Vertrag abschließen")
        compose.runOnIdle {
            val v = (ergebnis as AnleiheAuftrag.Verkauf).wert
            assertEquals(papier.id, v.anleihe)
            assertEquals(KontoId.Spieler(b), v.kaeufer)
            assertEquals(AnleiheUnterschriften("Anna", "Bot · b"), v.unterschriften)
        }
    }

    @Test fun archivFilterKombinierenArtWareUndRunde() {
        val import = Aussenhandelsbeleg(2, 5L, ich, AussenhandelsArt.IMPORT, Rohstoff.EISEN, 3, Geld.cent(179))
        val export = import.copy(runde = 3, art = AussenhandelsArt.EXPORT, preis = Geld.cent(112))
        val archiv = stand.copy(aussenhandelsbelege = listOf(import, export, export.copy(rohstoff = Rohstoff.LEHM))).archiv(ich)
        compose.setContent { CZBTheme { UrkundenInhalt(emptyList(), archiv) } }
        compose.onNodeWithTag("archiv:Rohstoff").performClick()
        compose.onNodeWithText("Eisen").performClick()
        compose.onNodeWithText("Export · 3 Lehm · Runde 3").assertDoesNotExist()
        compose.onNodeWithText("Export · 3 Eisen · Runde 3").assertExists()
        compose.onNodeWithTag("archiv:Runde").performClick()
        compose.onNodeWithText("Runde 2").performClick()
        compose.onNodeWithText("Export · 3 Eisen · Runde 3").assertDoesNotExist()
        compose.onNodeWithText("Import · 3 Eisen · Runde 2").assertExists()
        compose.onNodeWithText("1,79 ℳ").assertExists()
        compose.onNodeWithText("Ausland → Anna").assertExists()
        compose.onNodeWithText("Export").performClick()
        compose.onNodeWithText("Keine Verträge in dieser Auswahl.").assertExists()
        compose.onNodeWithTag("archiv:Runde").performClick()
        compose.onNodeWithText("Alle Runden").performClick()
        compose.onNodeWithText("Export · 3 Eisen · Runde 3").assertExists()
        compose.onNodeWithText("1,12 ℳ").assertExists()
        compose.onNodeWithText("Anna → Ausland").assertExists()
    }

    @Test fun emissionPrueftGrenzenUndBehaeltEntwurfOhneUnterschrift() {
        val daten = sicht(2)
        val test = StateRestorationTester(compose)
        var aktion: SpielAktion? = null
        test.setContent {
            CZBTheme {
                AnleihenVerwaltung(daten, null, emptyList(), emptyMap(), {}, { auftrag, fertig ->
                    aktion = (auftrag as AnleiheAuftrag.Aktion).wert
                    fertig(true)
                }) {}
            }
        }
        taste("Neue Anleihe emittieren")
        val nennwert = compose.onNodeWithTag("nennwert")
        nennwert.performScrollTo().performTextReplacement("110,01")
        compose.onNodeWithText("Anleihe prüfen").assertIsNotEnabled()
        compose.onNodeWithText("Kürzel eingeben").assertDoesNotExist()
        nennwert.performTextReplacement("100,25")
        compose.onAllNodesWithText("2,00 % · 2,01 ℳ").assertCountEquals(2)
        taste("Mark je Runde")
        compose.onNodeWithTag("zins").assertTextContains("2,01").performTextReplacement("2,00")
        compose.onNodeWithText("Anleihe prüfen").assertIsNotEnabled()
        compose.onNodeWithTag("zins").performTextReplacement("2,01")
        test.emulateSavedInstanceStateRestore()
        nennwert.assertTextContains("100,25")
        taste("Anleihe prüfen")
        zeichnen("Anna", "Zum Handelsvertrag")
        taste("Entwurf ändern")
        nennwert.performScrollTo().performTextReplacement("100")
        taste("Anleihe prüfen")
        zeichnen("Neu", "Zum Handelsvertrag")
        zeichnen("Verkauf", "Vertrag abschließen")
        compose.runOnIdle {
            val a = aktion as SpielAktion.AnleiheEmittieren
            assertEquals(Geld.mark(100), a.nennwert)
            assertEquals(Geld.cent(201), a.zinsbetrag)
            assertEquals("Neu", a.zeichnung?.emittent)
        }
    }

    @Test fun neuverschuldungNutztBelegtenPlatzUndZeigtTeiltilgung() {
        val daten = sicht(1)
        var ergebnis: SpielAktion? = null
        compose.setContent {
            CZBTheme {
                AnleihenVerwaltung(daten, null, emptyList(), emptyMap(), {}, { auftrag, fertig ->
                    ergebnis = (auftrag as AnleiheAuftrag.Aktion).wert
                    fertig(true)
                }) {}
            }
        }
        taste("Neuverschuldung")
        compose.onNodeWithTag("laufzeit").performScrollTo().performTextReplacement("6")
        compose.onNodeWithText("Anleihe prüfen").assertIsNotEnabled()
        compose.onNodeWithTag("laufzeit").performTextReplacement("5")
        compose.onNodeWithTag("nennwert").performTextReplacement("80,40")
        compose.onNodeWithText("Teiltilgung aus Eigenkapital").assertExists()
        compose.onNodeWithText("19,85 ℳ").assertExists()
        taste("Anleihe prüfen")
        zeichnen("Anna", "Zum Handelsvertrag")
        zeichnen("Verkauf", "Vertrag abschließen")
        compose.runOnIdle {
            val a = ergebnis as SpielAktion.AnleiheAufstocken
            assertEquals(Geld.cent(161), a.zinsbetrag)
            assertEquals(5, a.laufzeitRunden)
            assertEquals(papier.id, a.alteAnleihe)
        }
    }

    @Test fun gesperrteNeuverschuldungBleibtSichtbar() {
        val daten = sicht(0)
        compose.setContent { CZBTheme { AnleihenVerwaltung(daten, null, emptyList(), emptyMap(), {}, { _, _ -> fail() }) {} } }
        compose.onNodeWithText("Neuverschuldung").assertIsNotEnabled()
        compose.onNodeWithText("keinen nutzbaren Anschluss", substring = true).assertExists()
    }

    @Test fun lokalerBankrueckkaufOhneWeiteresFenster() {
        val daten = sicht(1)
        var kauf: SpielAktion? = null
        compose.setContent {
            CZBTheme { AnleihenVerwaltung(daten, stand, emptyList(), emptyMap(), {}, { auftrag, fertig ->
                kauf = (auftrag as AnleiheAuftrag.Aktion).wert
                fertig(true)
            }) {} }
        }
        compose.onNodeWithTag("rueckkauf:Nr-1").performScrollTo().performClick()
        taste("Zum Handelsvertrag")
        zeichnen("Anna", "Vertrag abschließen")
        compose.runOnIdle {
            assertEquals(papier.nennwert, (kauf as SpielAktion.AnleiheFreiwilligZurueckkaufen).preis)
        }
    }

    @Test fun archivZeigtVertragUndEmittentenpapierAuchNachTilgung() {
        val v = AnleiheVertrag(papier, KontoId.Spieler(b), KontoId.Spieler(ich), Geld.mark(91), 3,
            AnleiheUnterschriften("Bert", "Anna"))
        val archiv = stand.copy(anleiheVertraege = listOf(v)).archiv(ich)
        compose.setContent { CZBTheme { UrkundenInhalt(emptyList(), archiv) } }
        compose.onNodeWithText("Rohstoffe").performClick()
        compose.onNodeWithText("Keine Verträge in dieser Auswahl.").assertExists()
        compose.onNodeWithText("Anleihen").performClick()
        taste("Rückkauf · Nr-1 · Runde 3")
        compose.onNodeWithText("Kürzel · Anna").assertExists()
        compose.onNodeWithText("Kürzel · Bert").assertExists()
        taste("Anleihe")
        compose.onNodeWithText("Kürzel · Ausgabe").assertExists()
    }
}
