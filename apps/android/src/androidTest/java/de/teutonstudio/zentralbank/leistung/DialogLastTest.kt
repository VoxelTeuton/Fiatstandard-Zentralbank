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
    fun wiederholteEingabenMitZweitausendAnleihenBehaltenLesestandUndVertrag() {
        val daten = VieleAnleihenPartie
        val lesestand = daten.spiel.anleihen
        var vertrag: Anleihenhandel? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            AnleiheDialog(daten.spiel, "Spieler 0", {}, { vertrag = it },
                initialerNennwert = 1500, initialerZins = 30, initialeLaufzeit = 12)
        } }
        val nennwert = compose.onNodeWithText("Sondervermögen / Nennwert (ℳ)")
        nennwert.assertIsDisplayed()
        UiBildzeiten(dialog = true).use { bilder ->
            repeat(20) { nennwert.performTextReplacement((1500 + it).toString()) }
            compose.onNodeWithText("Speichern").assertIsEnabled()
            bilder.protokolliere("anleihe_2000_wiederholte_eingaben")
        }
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle {
            assertSame(lesestand, daten.spiel.anleihen)
            assertEquals(2000, lesestand.size)
            assertEquals(1519.toZahlungsmittel(), vertrag?.preis)
            assertEquals(1519.toZahlungsmittel(), vertrag?.anleihe?.sondervermögen)
            assertEquals(30.toZahlungsmittel(), vertrag?.anleihe?.unvermögen)
            assertEquals(12, vertrag?.anleihe?.laufzeit)
        }
    }

    @Test
    fun emissionMitZweitausendAnleihenPrueftEingabenUndLetztenErwerber() {
        val daten = VieleAnleihenPartie
        var vertrag: Anleihenhandel? = null
        var formular: AnleiheFormularZustand? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            AnleiheDialog(daten.spiel, "Spieler 0", {}, { vertrag = it },
                beiZustandAenderung = { formular = it })
        } }
        val nennwert = compose.onNodeWithText("Sondervermögen / Nennwert (ℳ)")
        val zins = compose.onNodeWithText("Unvermögen / Zahlung je Runde (ℳ)")
        val laufzeit = compose.onNodeWithText("Laufzeit (Runden)")
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        nennwert.performTextReplacement("0")
        compose.onNodeWithText("Der Nennwert muss größer als 0 sein.").assertExists()
        nennwert.performTextReplacement("2147483648")
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        val start = SystemClock.elapsedRealtimeNanos()
        nennwert.performTextReplacement("1500")
        zins.performTextReplacement("30")
        laufzeit.performTextReplacement("12")
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "emission_2000_drei_eingaben_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        laufzeit.performTextReplacement("0")
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        laufzeit.performTextReplacement("12")
        compose.onNodeWithText("Erster Erwerber: Geschäftsbank").performScrollTo().performClick()
        compose.onNodeWithText("Spieler 6").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle {
            assertEquals(AnleiheFormularZustand("Spieler 0", 1500, 30, 12), formular)
            val handel = requireNotNull(vertrag)
            assertEquals(daten.spieler.first(), handel.besitzer)
            assertEquals(daten.spieler.last(), handel.erwerber)
            assertEquals(1500.toZahlungsmittel(), handel.preis)
            assertEquals(1500.toZahlungsmittel(), handel.anleihe.sondervermögen)
            assertEquals(30.toZahlungsmittel(), handel.anleihe.unvermögen)
            assertEquals(12, handel.anleihe.laufzeit)
        }
    }

    @Test
    fun rohstoffhandelMitDreissigtausendBuchungenValidiertUndWechseltPartner() {
        val spiel = GrosseWirtschaftPartie.spiel
        var vertrag: RohstoffHandel? = null
        var formular: HandelsFormularZustand? = null
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            HandelDialog(spiel, {}, { vertrag = it }, {}, initialerRohstoff = Rohstoffe.HOLZ,
                beiZustandAenderung = { formular = it })
        } }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "handel_30000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        val menge = compose.onNodeWithText("Menge (Stk)")
        val preis = compose.onNodeWithText("Gesamtpreis (ℳ)")
        val eingabeStart = SystemClock.elapsedRealtimeNanos()
        preis.performTextReplacement("25000")
        menge.performTextReplacement("1000")
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "handel_30000_zwei_eingaben_ms=${(SystemClock.elapsedRealtimeNanos() - eingabeStart) / 1e6}")
        menge.performTextReplacement("0")
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        menge.performTextReplacement("1000")
        compose.onNodeWithText("Verkäufer: Spieler 0").performScrollTo().performClick()
        compose.onNodeWithText("Ausland").performScrollTo().performClick()
        compose.onNodeWithText("Erwerber: Spieler 1").performScrollTo().performClick()
        compose.onNodeWithText("Spieler 6").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle {
            assertEquals(HandelsFormularZustand("Ausland", "Spieler 6", "ROHSTOFF", "HOLZ", 1000, 25000), formular)
            val handel = requireNotNull(vertrag)
            assertEquals(Ausland, handel.besitzer)
            assertEquals(spiel.spielerListe.last(), handel.erwerber)
            assertEquals(Rohstoffe.HOLZ, handel.rohstoff)
            assertEquals(1000, handel.anzahl)
            assertEquals(25000.toZahlungsmittel(), handel.betrag)
        }
    }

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
    fun finanzierungVerkauftLetztenBesitzAnAnderenSpieler() {
        val daten = VieleAnleihenPartie
        val eigentuemer = daten.spieler.last()
        val spiel = Spiel(MutableList(2) { Runde(it, 2f) }, daten.spieler,
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(mutableListOf(daten.anleihen.map {
                Anleihenhandel(it.schuldiger, eigentuemer, it, it.sondervermögen)
            }.toSet(), emptySet())), konflikt = Kriegsregister(MutableList(2) { emptySet() }))
        var vertrag: Anleihenhandel? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            AnleiheDialog(spiel, eigentuemer.name, {}, { vertrag = it })
        } }
        compose.onNodeWithText("Emittent: Spieler 6", substring = true).performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2000)
        val letzter = daten.anleihen.last()
        compose.onNodeWithText("Besitz verkaufen · Spieler 0 · ${letzter.sondervermögen.zuMark()}").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").assertIsNotEnabled()
        compose.onNodeWithText("Verkaufspreis (ℳ)").performTextReplacement("900")
        compose.onNodeWithText("Käufer: Geschäftsbank").performScrollTo().performClick()
        compose.onNodeWithText("Spieler 5").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle {
            val handel = requireNotNull(vertrag)
            assertSame(letzter, handel.anleihe)
            assertEquals(eigentuemer, handel.besitzer)
            assertEquals(daten.spieler[5], handel.erwerber)
            assertEquals(900.toZahlungsmittel(), handel.preis)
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
        compose.onNodeWithText("Weitergeben").assertIsNotEnabled()
        namen.forEachIndexed { index, name ->
            if (index > 0) compose.onNodeWithText("Passwort von ${namen[index - 1]}").assertDoesNotExist()
            compose.onNodeWithText("Passwort von $name").performTextReplacement("falsch")
            compose.onNodeWithText(if (index == namen.lastIndex) "Bestätigen" else "Weitergeben").performClick()
        }
        compose.onNodeWithText("Mindestens ein Passwort ist falsch.").assertExists()
        namen.forEachIndexed { index, name ->
            if (index > 0) compose.onNodeWithText("Passwort von ${namen[index - 1]}").assertDoesNotExist()
            compose.onNodeWithText("Passwort von $name").performTextReplacement("probe")
            compose.onNodeWithText(if (index == namen.lastIndex) "Bestätigen" else "Weitergeben").performClick()
        }
        compose.runOnIdle { assertTrue(bestaetigt) }
    }
}
