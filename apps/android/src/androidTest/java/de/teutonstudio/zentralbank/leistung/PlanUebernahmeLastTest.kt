package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.PaddingValues
import android.os.SystemClock
import android.util.Log
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.eingabe.HandelDialog
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PlanUebernahmeLastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun handelsentwurfWirdNachTausendPlanschrittenErstBeimPhasenabschlussVerbindlich() {
        val spieler = List(7) { Spieler(SpielerId("Spieler $it"), "Spieler $it", geldkonto = Geld.mark(100000), rohstoffe = mapOf(Rohstoff.BRETTER to 100000)) }
        val anna = spieler[0].id
        val bert = spieler[1].id
        val basis = SpielZustand(spieler = spieler, rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val plan = PhasenPlan(anna, 1, ZugPhase.Epizug, 0, List(1000) { index ->
            PlanEintrag("p$index", SpielAktion.RohstoffHandeln(
                if (index % 2 == 0) anna else bert, if (index % 2 == 0) bert else anna, Rohstoff.BRETTER, 1, Geld.mark(1)))
        })
        val sitzung = SpielSitzung(basis, planungen = mapOf(anna.wert to plan))
        assertTrue(requireNotNull(sitzung.planAuswertung(anna)).konflikte.isEmpty())
        var revision by mutableIntStateOf(0)
        val phase = SpielEvent("phase", SpielEventInhalt.Phase(1, "Epizug"))
        val entwurf = SpielEvent("handel", SpielEventInhalt.Handelsentwurf())
        var bereich by mutableStateOf(SpielEventArbeitsbereich("handel", listOf(phase) + List(62) {
            SpielEvent("x$it", SpielEventInhalt.Aktionsentwurf("BAUEN"))
        } + entwurf))
        val legacy = VieleAnleihenPartie.spiel
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            val aktuellerPlan = remember(revision) { sitzung.planFuer(anna) }
            val auswertung = remember(revision) { sitzung.planAuswertung(anna) }
            SpielEventHost(bereich, { bereich = it }, spielbrett = { fenster ->
                Text("Spielbrett")
                fenster(PaddingValues())
            }) { event, _ ->
                if (event.id == "handel") HandelDialog(legacy, {}, { handel ->
                    val start = SystemClock.elapsedRealtimeNanos()
                    sitzung.planungsAktionAnwenden(SpielAktion.RohstoffHandeln(
                        SpielerId(handel.erwerber.name), SpielerId(handel.besitzer.name), Rohstoff.BRETTER,
                        handel.anzahl, Geld.mark(requireNotNull(handel.betrag.toIntOderNull()).toLong()))).getOrThrow()
                    Log.i("UI_LASTTEST", "plan_1000_handelsentwurf_planen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
                    revision++
                    bereich = SpielEventReducer.schliessen(bereich, "handel").copy(aktivesEventId = "phase")
                }, {}, initialerRohstoff = de.teutonstudio.zentralbank.datenbank.Rohstoffe.BRETTER,
                    initialerBesitzer = legacy.spielerListe[1], initialerErwerber = legacy.spielerListe[0], alsDialog = false)
                else if (aktuellerPlan != null && auswertung != null) PhasenPlanUebersicht(
                    aktuellerPlan, auswertung.konflikte,
                    beiAendern = { id, ersatz -> sitzung.planEintragAendern(anna, id, ersatz).getOrThrow(); revision++ },
                    beiZuruecksetzen = { sitzung.planZuruecksetzen(anna).getOrThrow(); revision++ },
                    beiAbschluss = {
                        val start = SystemClock.elapsedRealtimeNanos()
                        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
                        Log.i("UI_LASTTEST", "plan_1001_phase_uebernehmen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
                        revision++
                    }, beiAlternativen = { id, antwort -> antwort(sitzung.planAlternativen(anna, id)) })
                else Text("Verbindlich übernommen")
            }
        } }
        compose.onNodeWithText("Menge (Stk)").performTextReplacement("3")
        compose.onNodeWithText("Gesamtpreis (ℳ)").performTextReplacement("25")
        compose.onNodeWithText("Speichern").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(basis, sitzung.zustand)
            assertTrue(sitzung.fachEreignisse.isEmpty())
            assertEquals(1001, sitzung.planFuer(anna)?.eintraege?.size)
            assertEquals(100003, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.BRETTER])
        }
        compose.onNodeWithText("Zugplan (1001)").performClick()
        compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog())).performScrollToIndex(1001)
        compose.onNodeWithText("Abschluss prüfen").performClick()
        compose.onNodeWithText("Epizug beenden").assertIsEnabled().performClick()
        compose.onNodeWithText("Verbindlich übernommen").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(100003, sitzung.zustand.spieler[0].rohstoffe[Rohstoff.BRETTER])
            assertEquals(99997, sitzung.zustand.spieler[1].rohstoffe[Rohstoff.BRETTER])
            assertEquals(Geld.mark(99975), sitzung.zustand.spieler[0].geldkonto)
            assertEquals(Geld.mark(100025), sitzung.zustand.spieler[1].geldkonto)
            assertEquals(bert, sitzung.zustand.aktiverSpieler)
            val anzahl = sitzung.fachEreignisse.size
            assertTrue(anzahl >= 1001)
            assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
            assertEquals(anzahl, sitzung.fachEreignisse.size)
        }
    }
}
