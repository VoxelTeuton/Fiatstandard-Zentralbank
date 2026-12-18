package de.teutonstudio.zentralbank.leistung

import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsUntergrund
import de.teutonstudio.zentralbank.fachlogik.auswertung.KantenKosten
import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsKosten
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielui.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WlanTruppenAuswahlLastTest {
    @get:Rule val compose = createComposeRule()
    @Test fun hudUebernimmtGespeichertenBewegungsentwurfMitEinemEinzigenArbeitsbereichUpdate() {
        val anna = SpielerId("anna")
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna")), rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug))
        val beobachtung = de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(zustand, anna)
        val ids = listOf("e-0", "e-9999")
        val bereich = SpielEventArbeitsbereich("bewegung", listOf(
            SpielEvent("phase:1:Epizug", SpielEventInhalt.Phase(1, "Epizug")), SpielEvent("bewegung",
            SpielEventInhalt.Kartenentwurf("krieg:Einheit bewegen", ausgewaehlteTruppen = ids))))
        val antwort = de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto(spielId = "7", spieler = anna.wert,
            revision = 1, eventSchemaVersion = SPIEL_EVENT_SCHEMA_VERSION, inhalt = SpielEventArbeitsbereichCodec.kodieren(bereich))
        val gespeichert = mutableListOf<SpielEventArbeitsbereich>()
        val ausgefuehrt = mutableListOf<SpielInteraktion>()
        val ziel = KartenHexagon(radius = 1).felder().first().kanten().first()
        val aktion = SpielAktion.KriegsEinheitenBewegen(anna, ids, ziel)
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            WlanPartieHud(SpielUiZustand(beobachtung = beobachtung, revision = 1,
                bewegungsStapel = listOf(TruppenStapelAuswahl("Gespeicherter Stapel", List(10000) { "e-$it" }))),
                ausgefuehrt::add, {}, arbeitsbereichAntwort = antwort, beiArbeitsbereichAenderung = gespeichert::add,
                beiBewegungsZiele = { auswahl, rev -> assertEquals(ids.toSet(), auswahl); assertEquals(1L, rev); listOf(aktion) },
                beiBewegungskosten = { auswahl, rev, kante ->
                    assertEquals(ids.toSet(), auswahl)
                    assertEquals(1L, rev)
                    assertEquals(ziel, kante)
                    BewegungsKosten(KriegsEinheitTyp.KRIEGSSCHIFF, 2, listOf(KantenKosten(ziel, BewegungsUntergrund.SEE, 1)), 4)
                })
        } }
        compose.onNodeWithText("2 von 10000 Einheiten ausgewählt").assertIsDisplayed()
        compose.runOnIdle { gespeichert.clear() }
        compose.onNodeWithText("Ziele prüfen").performClick()
        compose.onNodeWithText(bewegungsZielText(aktion)).performClick()
        compose.onNodeWithText("Seekante").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("1 × Schweröl").assertCountEquals(2)
        compose.onAllNodesWithText("Schweröl", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Übernehmen").performClick()
        compose.runOnIdle {
            assertEquals(listOf(aktion), ausgefuehrt.map { it.aktion })
            assertEquals(1, gespeichert.size)
            assertNull(gespeichert.single().aktivesEventId)
            assertEquals(ids, (gespeichert.single().events.single { it.id == "bewegung" }.inhalt as SpielEventInhalt.Kartenentwurf).ausgewaehlteTruppen)
        }
    }

    @Test fun gespeicherteTeilgruppeWirdNichtDurchDenGesamtenStapelErsetzt() {
        val ids = List(10000) { "e-$it" }
        val vorauswahl = setOf("e-0", "e-9999")
        var geprueft: Set<String>? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            WlanTruppenAuswahl(listOf(TruppenStapelAuswahl("Gespeicherter Stapel", ids)), 1,
                { auswahl, _ -> geprueft = auswahl; emptyList() }, {}, {}, vorauswahl)
        } }
        compose.onNodeWithText("2 von 10000 Einheiten ausgewählt").assertIsDisplayed()
        compose.onNodeWithText("Ziele prüfen").performClick()
        compose.runOnIdle { assertEquals(vorauswahl, geprueft) }
        compose.onNodeWithText("Keine legale Bewegung für diese Auswahl.").assertIsDisplayed()
        compose.onNodeWithText("Schließen").assertIsDisplayed()
    }

    @Test fun zehntausendIdsErlaubenBeliebigeTeilgruppeMitHostpruefungUndBestaetigung() {
        val anna = SpielerId("anna")
        val ziel = KartenHexagon(radius = 1).felder().first().kanten().first()
        val stapel = listOf(TruppenStapelAuswahl("10000 Kriegsschiffe", List(10000) { "e-$it" }))
        var revision by mutableLongStateOf(1)
        var offen by mutableStateOf(true)
        val anfragen = mutableListOf<Pair<Set<String>, Long>>()
        val antworten = mutableListOf<CompletableDeferred<List<SpielAktion>>>()
        var ausgewaehlt: SpielAktion? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            if (offen) WlanTruppenAuswahl(stapel, revision, { ids, rev ->
                anfragen += ids to rev
                CompletableDeferred<List<SpielAktion>>().also { antworten += it }.await()
            }, { ausgewaehlt = it.aktion; offen = false }, { offen = false })
        } }
        compose.onNodeWithText("10000 Kriegsschiffe").performClick()
        UiBildzeiten(dialog = true).use { messung ->
            val liste = compose.onNode(hasScrollToIndexAction())
            compose.onNodeWithText("Keine").performClick()
            liste.performScrollToIndex(10000)
            compose.onNodeWithText("e-9999").assertIsDisplayed().performClick()
            liste.performScrollToIndex(1)
            compose.onNodeWithText("e-0").assertIsDisplayed().performClick()
            liste.performScrollToIndex(0)
            compose.onNodeWithText("2 von 10000 Einheiten ausgewählt").assertIsDisplayed()
            assertTrue(compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().size < 100)
            compose.onNodeWithText("Ziele prüfen").performClick()
            compose.waitUntil { anfragen.size == 1 }
            val aktion = SpielAktion.KriegsEinheitenBewegen(anna, listOf("e-0", "e-9999"), ziel)
            // Ein Revisionswechsel verwirft die noch laufende alte Antwort.
            compose.runOnIdle { revision = 2; antworten[0].complete(listOf(aktion)) }
            compose.waitForIdle()
            compose.onAllNodesWithText(bewegungsZielText(aktion)).assertCountEquals(0)
            compose.onNodeWithText("Ziele prüfen").performClick()
            compose.waitUntil { anfragen.size == 2 }
            compose.runOnIdle { antworten[1].complete(listOf(aktion)) }
            compose.onNodeWithText(bewegungsZielText(aktion)).assertIsDisplayed().performClick()
            compose.onNodeWithText("Bewegung übernehmen?").assertIsDisplayed()
            compose.onNodeWithText("Abbrechen").performClick()
            compose.runOnIdle { assertNull(ausgewaehlt) }
            compose.onNodeWithText(bewegungsZielText(aktion)).performClick()
            compose.onNodeWithText("Übernehmen").performClick()
            compose.runOnIdle {
                assertEquals(aktion, ausgewaehlt)
                assertEquals(listOf(setOf("e-0", "e-9999") to 1L, setOf("e-0", "e-9999") to 2L), anfragen)
            }
            messung.protokolliere("wlan_truppen_10000_ids_teilgruppe_hostpruefung_revision_bestaetigung")
        }
    }
}
