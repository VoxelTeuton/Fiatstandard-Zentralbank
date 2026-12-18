package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.BRETTER
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.STAHL
import org.junit.Assert.*
import org.junit.Test

class PreisinflationTest {
    private val start = SpielZustand(
        spieler = emptyList(),
        warenkorb = mapOf(BRETTER to 1),
        leitzins = Basispunkte.prozent(2),
    ).neuesRegelprofil()

    // Änderungen in Zehntelbasispunkten, ohne Rundung der einzelnen Preise.
    private fun preise(vararg aenderungen: Int) =
        aenderungen.runningFold(100_000.toBigInteger().pow(aenderungen.size)) { preis, delta ->
            preis / 100_000.toBigInteger() * (100_000 + delta).toBigInteger()
        }.map { mapOf(BRETTER to Geld.cent(it)) }

    private fun abschluss(
        preise: List<Map<Rohstoff, Geld>>,
        spiel: SpielZustand = start,
    ): Rundenwerte {
        val historie = preise.dropLast(1).mapIndexed { i, preis ->
            // Auch nach dem Laden zählen die Preise, nicht die bereits festgestellten Raten.
            Rundenwerte(i + 1, preis, spiel.leitzins, Basispunkte.prozent(90))
        }
        return RundenAuswertung.naechsteRundenwerte(spiel.copy(
            rundenzähler = preise.size,
            rundenwerte = historie,
            marktpreise = historie.last().marktpreise,
            rundenStartMarktpreise = historie.last().marktpreise,
            handelsumsaetze = preise.last().mapValues { Handelsumsatz(it.value * 2, 2) },
        ))
    }

    @Test fun jederZugVerdraengtGenauDenGleichliegendenZugVorZweiRunden() {
        fun preis(p: Long) = mapOf(BRETTER to Geld.cent(p))
        fun zug(r: Int, sitz: Int, p: Long?) = PreisSnapshot(
            PreisZeitpunkt(r, sitz, 2, r * 2L + sitz), emptyMap(), p?.let(::preis))
        val basis = start.copy(
            rundenzähler = 3, geldpolitik = start.geldpolitik.copy(inflationsRunden = 2),
            rundenwerte = listOf(Rundenwerte(1, preis(100), start.leitzins),
                Rundenwerte(2, preis(120), start.leitzins), Rundenwerte(3, preis(180), start.leitzins)),
            rundenStartMarktpreise = preis(180), marktpreise = preis(180),
            preisHistorie = listOf(zug(1, 0, 200), zug(1, 1, null), zug(2, 0, 150), zug(2, 1, null),
                zug(3, 0, 198)),
        )
        // +100 % entfällt. Es bleiben -40 %, +25 %, +20 % und +10 %.
        assertEquals(Basispunkte(375), RundenAuswertung.aktuellePreisinflation(basis))
        val ende = basis.copy(rundenzähler = 4, preisHistorie = basis.preisHistorie + zug(3, 1, null),
            handelsumsaetze = mapOf(BRETTER to Handelsumsatz(Geld.cent(198), 1)))
        // Der letzte Zug hält den Preis. 0 % ersetzt -40 % genau einmal.
        assertEquals(Basispunkte(1375), RundenAuswertung.naechsteRundenwerte(ende).preisinflation)
    }

    @Test fun derErsteVergleichZaehltUndSpitzenBleibenImMittel() {
        val folge = preise(40000, -25000, 3000, 5000)
        assertEquals(Basispunkte.prozent(40), abschluss(folge.take(2)).preisinflation)
        assertEquals(Basispunkte(750), abschluss(folge.take(3)).preisinflation)
        assertEquals(Basispunkte.prozent(6), abschluss(folge.take(4)).preisinflation)
        assertEquals(Basispunkte(575), abschluss(folge).preisinflation)
    }

    @Test fun fensterLaesstNurAeltereRundenWeg() {
        val folge = preise(-70000, 3000, 50000, 1000, -10000, 5000)
        fun mittel(n: Int) = abschluss(folge, start.copy(geldpolitik = start.geldpolitik.copy(inflationsRunden = n)))
        assertEquals(5, start.geldpolitik.inflationsRunden)
        assertEquals(Basispunkte(980), abschluss(folge).preisinflation)
        assertEquals(Basispunkte(500), mittel(1).preisinflation)
        assertEquals(Basispunkte(-250), mittel(2).preisinflation)
        assertEquals(Basispunkte(-350), mittel(10).preisinflation)
        assertThrows(IllegalArgumentException::class.java) { mittel(0) }
    }

    @Test fun beispieleDerZentralbankMitDreiUndFuenfRundenUndFehlendemVergleich() {
        fun preise(b: Long, s: Long) = mapOf(BRETTER to Geld.cent(b), STAHL to Geld.cent(s))
        val spiel = start.copy(inflationsWarenkorb = mapOf(BRETTER to 2, STAHL to 1))
        val drei = listOf(preise(10000, 5000), preise(11000, 5150), preise(11000, 5150), preise(9900, 5459))
        val werte = abschluss(drei, spiel)
        assertEquals(Basispunkte(100), werte.preisinflation)
        assertEquals(Basispunkte(100), werte.leitzins)
        val luecke = listOf(drei.first() - STAHL) + drei.drop(1)
        assertEquals(Basispunkte(75), abschluss(luecke, spiel).preisinflation)
        val exakt = drei.map { runde -> runde.mapValues { it.value * 10000 } }
        val vier = exakt.last().mapValues { Geld.cent(it.value.centWert * 104.toBigInteger() / 100.toBigInteger()) }
        val fuenf = vier.mapValues { Geld.cent(it.value.centWert * 103.toBigInteger() / 100.toBigInteger()) }
        assertEquals(Basispunkte(200), abschluss(exakt + listOf(vier, fuenf), spiel).preisinflation)
    }

    @Test fun stufenVergleichenDenExaktenMittelwertAuchBeiSehrGrossenPreisen() {
        val spiel = start.copy(geldpolitik = start.geldpolitik.copy(stufen = listOf(Zinsstufe(50, 25))))
        fun werte(delta: Int) = abschluss(preise(1000, 1499, delta, 1501, 2000), spiel)
        assertEquals(Basispunkte(150), werte(1500).preisinflation)
        assertEquals(Basispunkte(175), werte(1500).leitzins)
        assertEquals(Basispunkte(150), werte(1501).preisinflation)
        assertEquals(Basispunkte(200), werte(1501).leitzins)
    }

    @Test fun erstnotierungHatKeinGewichtUndHandelspauseZaehltAlsNull() {
        val leer = emptyMap<Rohstoff, Geld>()
        val brett = mapOf(BRETTER to Geld.mark(5))
        assertNull(abschluss(listOf(leer, brett)).preisinflation)
        val pause = abschluss(listOf(leer, brett, mapOf(BRETTER to Geld.mark(6)), leer))
        assertEquals(Geld.mark(6), pause.marktpreise[BRETTER])
        assertEquals(Basispunkte.prozent(10), pause.preisinflation)
    }
}
