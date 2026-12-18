package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Echte HUD-Effects und Bedienung; der Kartenrenderer und Netzwerktransport sind hier nicht beteiligt. */
class WlanArbeitsbereichLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun allgemeineAktionenErreichenLetztenVertragUndKartenwerkzeugImHud() {
        val spieler = Spieler(SpielerId("p0"), "Spieler")
        val zustand = SpielZustand(spieler = listOf(spieler), rundenzähler = 1,
            zugStatus = ZugStatus(1, spieler.id, ZugPhase.Epizug))
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler.id)
        val direkte = List(10000) { index -> SpielAktion.AnleiheFreiwilligZurueckkaufen(
            spieler.id, AnleiheId("a$index"), Geld.mark(index + 1L)) }
        val krieg = KartenHexagon(radius = 32).felder().map { feld ->
            SpielAktion.KriegsEinheitBauen(spieler.id, KriegsEinheitTyp.PANZER, feld.kanten().first())
        }
        val gespeichert = mutableListOf<SpielEventArbeitsbereich>()
        val ausgefuehrt = mutableListOf<SpielInteraktion>()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                WlanPartieHud(SpielUiZustand(beobachtung, revision = 1, erlaubteAktionen = direkte + krieg),
                    ausgefuehrt::add, beiVerlassen = {}, beiArbeitsbereichAenderung = gespeichert::add)
            }
        }
        val liste = compose.onNodeWithContentDescription("WLAN-Aktionen")
        compose.onNodeWithText("Allgemeine Aktionen").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Anleihe zurückkaufen").fetchSemanticsNodes().size < 100)
        liste.performScrollToIndex(10000)
        compose.onNodeWithTag("wlan-direkt:9999").performClick()
        compose.onNodeWithText("Übernehmen").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SpielInteraktionsKatalog.zuordnen(direkte.last())), ausgefuehrt)
            val aktiv = gespeichert.last().events.single { it.id == gespeichert.last().aktivesEventId }
            assertEquals(direkte.last().toString(), (aktiv.inhalt as SpielEventInhalt.Aktionsentwurf).felder["aktion"])
        }
        compose.onNodeWithText("Minimieren").performClick()
        compose.onNodeWithTag("spiel_eventleiste").assertDoesNotExist()
        compose.onNodeWithText("Mehr").performScrollTo().performClick()
        compose.onNodeWithText("Entwürfe").performClick()
        compose.onNodeWithTag("spiel_entwuerfe").assertIsDisplayed()
        compose.onNodeWithText("Aktion").performClick()
        compose.onNodeWithText("Übernehmen").assertIsDisplayed()
        compose.onNodeWithText("Minimieren").performClick()
        compose.onNodeWithText("Aktionen").performClick()
        // 6.144 ortsgebundene Aktionen bilden weiterhin ein gemeinsames Werkzeug.
        liste.performScrollToIndex(10002)
        compose.onNodeWithText("Panzer bauen").performClick()
        compose.onNodeWithText("Ort auf dem Spielbrett auswählen").assertIsDisplayed()
        compose.runOnIdle {
            val aktiv = gespeichert.last().events.single { it.id == gespeichert.last().aktivesEventId }
            val entwurf = aktiv.inhalt as SpielEventInhalt.Kartenentwurf
            assertEquals("krieg:Panzer bauen", entwurf.werkzeug)
            assertTrue(entwurf.ortsauswahlAktiv)
            assertEquals(1, ausgefuehrt.size)
        }
    }

    @Test fun neueSpielrevisionErhaeltLokaleAenderungenBeiZehntausendAktionenUnd64Events() {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = spieler), spieler.first().id)
        val aktionen = List(10000) { index -> SpielAktion.AnleiheFreiwilligZurueckkaufen(
            spieler.first().id, AnleiheId("a$index"), Geld.mark(index + 1L)) }
        var ui by mutableStateOf(SpielUiZustand(beobachtung = beobachtung, revision = 1, erlaubteAktionen = aktionen))
        val bereich = SpielEventArbeitsbereich("entwurf:0", List(64) { index ->
            SpielEvent("entwurf:$index", if (index < 63) {
                SpielEventInhalt.Aktionsentwurf("Rückkauf $index", mapOf("aktion" to aktionen[9999 - index].toString()))
            } else SpielEventInhalt.Handelsentwurf(menge = 8765), basisRevision = 1)
        })
        // Dieser Host-Arbeitsbereich bleibt absichtlich auf Revision 1 stehen.
        val hostAntwort = ArbeitsbereichAntwortDto(spielId = "lasttest", spieler = spieler.first().id.wert,
            revision = 1, inhalt = SpielEventArbeitsbereichCodec.kodieren(bereich))
        val gespeichert = mutableListOf<SpielEventArbeitsbereich>()
        val ausgefuehrt = mutableListOf<SpielInteraktion>()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                WlanPartieHud(ui, ausgefuehrt::add, beiVerlassen = {}, arbeitsbereichAntwort = hostAntwort,
                    beiArbeitsbereichAenderung = gespeichert::add)
            }
        }
        compose.onNodeWithText("Übernehmen").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(SpielInteraktionsKatalog.zuordnen(aktionen.last())), ausgefuehrt) }
        // Eine lokale Änderung muss bei einer neuen Spielrevision vor dem alten Hoststand geschützt bleiben.
        compose.onNodeWithText("Schließen").performClick()
        compose.runOnIdle {
            assertEquals(63, gespeichert.last().events.size)
            assertNull(gespeichert.last().aktivesEventId)
            assertFalse(gespeichert.last().events.any { it.id == "entwurf:0" })
            ui = ui.copy(revision = 2, erlaubteAktionen = emptyList())
        }
        compose.runOnIdle {
            val aktuell = gespeichert.last()
            assertEquals(63, aktuell.events.size)
            assertNull(aktuell.aktivesEventId)
            assertFalse(aktuell.events.any { it.id == "entwurf:0" })
            assertEquals(62, aktuell.events.count { it.ungueltig })
            assertEquals(bereich.events.drop(1).map { it.inhalt }, aktuell.events.map { it.inhalt })
            assertEquals(8765, (aktuell.events.last().inhalt as SpielEventInhalt.Handelsentwurf).menge)
            ui = ui.copy(revision = 3, erlaubteAktionen = aktionen)
        }
        compose.runOnIdle {
            val aktuell = gespeichert.last()
            assertEquals(63, aktuell.events.size)
            assertTrue(aktuell.events.none { it.ungueltig })
            assertTrue(aktuell.events.all { it.basisRevision == 1L })
            assertEquals(bereich.events.drop(1).map { it.inhalt }, aktuell.events.map { it.inhalt })
        }
        compose.onAllNodesWithText("Übernehmen").assertCountEquals(0)
    }
}
