package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.eingabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

internal object VieleAnleihenPartie {
    val spieler = List(7) { Spieler("Spieler $it", MutableList(2) { emptyMap<Bauteil, Int>() }, MutableList(2) { emptyMap<Wirtschaftsregionen, Int>() }) }
    val anleihen = List(2_000) { Anleihe(spieler.first(), (100 + it).toZahlungsmittel(), 2.toZahlungsmittel(), 4) }
    val spiel = Spiel(MutableList(2) { Runde(it, 2f) }, spieler, inflationsziel = Triple(2f, 1f, 3f),
        handel = Handelsregister(mutableListOf(anleihen.map { Anleihenhandel(it.schuldiger, Geschäftsbank, it, it.sondervermögen) }.toSet(), emptySet())),
        konflikt = Kriegsregister(MutableList(2) { emptySet() }))
}

class DialogLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun finanzierungMitZweitausendAnleihenErreichtLetztenRueckkauf() {
        val daten = VieleAnleihenPartie
        var vertrag: Anleihenhandel? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            AnleiheDialog(daten.spiel, "Spieler 0", {}, { vertrag = it })
        } }
        val start = SystemClock.elapsedRealtimeNanos()
        compose.onNodeWithText("Emittent: Spieler 0", substring = true).performClick()
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "finanzierung_2000_auswahl_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val letzter = daten.anleihen.last()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2_000)
        compose.onNodeWithText("Eigene Anleihe zurückkaufen · bei Geschäftsbank · ${letzter.sondervermögen.zuMark()}").performScrollTo().performClick()
        compose.onNodeWithText("Rückkaufpreis (ℳ)").performTextReplacement("17")
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle {
            assertSame(letzter, vertrag?.anleihe)
            assertEquals(Geschäftsbank, vertrag?.besitzer)
            assertEquals(daten.spieler.first(), vertrag?.erwerber)
            assertEquals(17.toZahlungsmittel(), vertrag?.preis)
        }
    }

    @Test
    fun handelBewahrtPreisBeimWechselVonRohstoffZuLetzterAnleihe() {
        val daten = VieleAnleihenPartie
        var rohstoff: RohstoffHandel? = null
        var anleihe: Anleihenhandel? = null
        var abbruch = false
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            HandelDialog(daten.spiel, { abbruch = true }, { rohstoff = it }, { anleihe = it },
                initialerRohstoff = Rohstoffe.HOLZ, initialerGesamtpreis = 25.toZahlungsmittel(), initialeMenge = 3)
        } }
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle { assertEquals(3, rohstoff?.anzahl); assertEquals(25.toZahlungsmittel(), rohstoff?.betrag) }
        val start = SystemClock.elapsedRealtimeNanos()
        compose.onNodeWithText("Handelsgut: holz").performClick()
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "handel_2000_auswahl_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val letzter = daten.anleihen.last()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(Rohstoffe.entries.size + 2_001)
        compose.onNodeWithText("Spieler 0 · ${letzter.sondervermögen.zuMark()} · fällig R5").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle { assertSame(letzter, anleihe?.anleihe); assertEquals(25.toZahlungsmittel(), anleihe?.preis) }
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertTrue(abbruch) }
    }

    @Test
    fun passwortdialogMitAllenSiebenSpielernPrueftFehlerUndKorrektur() {
        val namen = List(7) { "Spieler $it" }
        var bestaetigt = false
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            SpielerPasswortDialog(namen, {}, { werte -> werte.values.all { it == "probe" }.also { bestaetigt = it } })
        } }
        compose.onNodeWithText("Bestätigen").assertIsNotEnabled()
        namen.forEach { compose.onNodeWithText("Passwort von $it").performTextReplacement("falsch") }
        compose.onNodeWithText("Bestätigen").performClick()
        compose.onNodeWithText("Mindestens ein Passwort ist falsch.").assertExists()
        namen.forEach { compose.onNodeWithText("Passwort von $it").performTextReplacement("probe") }
        compose.onNodeWithText("Bestätigen").performClick()
        compose.runOnIdle { assertTrue(bestaetigt) }
    }
}
