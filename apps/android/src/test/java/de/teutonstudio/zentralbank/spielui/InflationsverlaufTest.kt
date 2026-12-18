package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.beobachtung.InflationswertBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.*
import org.junit.Assert.*
import org.junit.Test

class InflationsverlaufTest {
    private val fest = mapOf(STAMM to 3, EISEN to 1, NAHRUNG to 1, ZIEGEL to 4)
    private val koerbe = inflationskoerbe(fest)
    private fun runde(nr: Int, vararg preise: Pair<Rohstoff, Long>) =
        Rundenwerte(nr, preise.toMap().mapValues { Geld.mark(it.value) }, Basispunkte(200))

    @Test fun gleicheWarenAufBeidenSeitenMitEinheitsUndSpielmengen() {
        val alt = runde(2, STAMM to 10L, EISEN to 10L, LEHM to 70L, NAHRUNG to 10L, ZIEGEL to 10L)
        val neu = runde(3, STAMM to 12L, EISEN to 10L, KOHLE to 100L, NAHRUNG to 5L, ZIEGEL to 10L)
            .copy(preisinflation = Basispunkte(-23))
        val daten = inflationsverlauf(koerbe, listOf(alt, neu))
        fun wert(id: String) = daten.reihen.getValue(id).last()!!
        assertEquals(6, daten.reihen.size)
        assertEquals(-23, wert("fest").rate.wert)
        assertEquals(Inflationswert(Basispunkte(1000), 2, 9), wert("erzeuger"))
        assertEquals("+10,00 % · Teilwert · 2/9 Waren", wert("erzeuger").text())
        assertEquals(Inflationswert(Basispunkte(1500), 2, 2), wert("erzeuger-teil"))
        assertEquals(Inflationswert(Basispunkte(-2500), 2, 7), wert("verbraucher"))
        assertEquals("-10,00 %", wert("verbraucher-teil").text())
        assertTrue(daten.reihen.values.all { it.first() == null })
    }

    @Test fun fischpreisWirktNurAufBeideErzeugerreihen() {
        val reihen = inflationskoerbe(mapOf(FISCH to 3, FLEISCH to 1, NAHRUNG to 1))
        val daten = inflationsverlauf(reihen, listOf(
            runde(1, FISCH to 10L, FLEISCH to 10L, NAHRUNG to 10L),
            runde(2, FISCH to 12L, FLEISCH to 10L, NAHRUNG to 10L)))
        fun rate(id: String) = daten.reihen.getValue(id).last()!!.rate.wert
        assertEquals(1000, rate("erzeuger"))
        assertEquals(1500, rate("erzeuger-teil"))
        assertEquals(0, rate("verbraucher"))
        assertEquals(0, rate("verbraucher-teil"))
    }

    @Test fun ohneVergleichspreisBleibenAmtlicheInflationUndRundenaenderungOffen() {
        val daten = inflationsverlauf(inflationskoerbe(mapOf(STAMM to 1)), listOf(
            runde(1, STAMM to 0L, LEHM to 1L), runde(2, STAMM to 1L, LEHM to 0L)))
        assertNull(daten.reihen.getValue("fest").last())
        assertNull(daten.reihen.getValue("rundenrate").last())
        assertEquals(0, daten.reihen.getValue("erzeuger").last()!!.rate.wert)
        assertNull(daten.reihen.getValue("verbraucher-teil").last())
    }

    @Test fun rohstoffpreiseVergleichenExakteRundenUndFehlendePreiseSindNeutral() {
        val preise = listOf(runde(1, BRETTER to 10L), runde(5, BRETTER to 20L),
            runde(6, BRETTER to 15L, LEHM to 12L)).associateBy { it.runde }
        assertEquals(-2500, rohstoffinflation(preise, 6, BRETTER, 1)?.wert)
        assertEquals(5000, rohstoffinflation(preise, 6, BRETTER, 5)?.wert)
        assertEquals(0, rohstoffinflation(preise, 6, LEHM, 1)?.wert)
        assertEquals(0, rohstoffinflation(preise, 6, FISCH, 5)?.wert)
        assertNull(rohstoffinflation(preise, 5, BRETTER, 5))
    }

    @Test fun vollstaendigerBauwertEnthaeltGrundgebaeudeUndBrauchtAlleMaterialpreise() {
        val kosten = gebaeudekosten()
        assertFalse("HAUPTBAHNHOF" in kosten)
        assertFalse("FRACHTSCHIFF" in kosten)
        assertEquals(kosten["BOHRTURM"], kosten.getValue("BOHRINSEL"))
        assertEquals(mapOf(BRETTER to 3, ZIEGEL to 5, STAHL to 6), kosten.getValue("GROSSHAFEN"))
        val bahnhof = Inflationsreihe("GROSSBAHNHOF", "Großbahnhof", kosten.getValue("GROSSBAHNHOF"))
        assertEquals(mapOf(BRETTER to 6, ZIEGEL to 5, STAHL to 3), bahnhof.mengen)
        val basis = runde(1, BRETTER to 10L, ZIEGEL to 10L, STAHL to 10L)
        assertNull(bahnhof.vergleichen(basis, runde(2, BRETTER to 20L, STAHL to 10L)))
        assertEquals(4285, bahnhof.vergleichen(basis, runde(2, BRETTER to 20L, ZIEGEL to 10L, STAHL to 10L))!!.rate.wert)
    }

    @Test fun lueckenNichtUeberspannenUndNullProzentAlsWertZeigen() {
        val bretter = Inflationsreihe("BRETTER", "Bretter", mapOf(BRETTER to 1))
        val daten = inflationsverlauf(listOf(bretter), listOf(
            runde(1, BRETTER to 3L), runde(2, BRETTER to 3L), runde(3), runde(4, BRETTER to 2L),
            runde(5, BRETTER to 1L), runde(6, BRETTER to 4L), runde(8, BRETTER to 2L)))
        assertEquals(listOf(null, 0, 0, 0, -5000, 30000, null),
            daten.reihen.getValue("BRETTER").map { it?.rate?.wert })
        assertEquals(listOf(1..5), daten.abschnitte("BRETTER"))
    }

    @Test fun zwischenwerteNutzenDenRundenbeginnUndNurDerWechselIstGanzzahlig() {
        val alt = runde(2, FISCH to 100L, ZIEGEL to 100L)
        val neu = runde(3, FISCH to 110L, ZIEGEL to 100L).copy(preisinflation = Basispunkte(1000))
        val zuege = listOf(
            PreisSnapshot(PreisZeitpunkt(2, 0, 3, 4), alt.marktpreise, mapOf(FISCH to Geld.mark(120))),
            PreisSnapshot(PreisZeitpunkt(2, 1, 3, 5), alt.marktpreise, mapOf(FISCH to Geld.mark(90))),
            PreisSnapshot(PreisZeitpunkt(2, 2, 3, 6), alt.marktpreise),
            PreisSnapshot(PreisZeitpunkt(3, 0, 3, 7), neu.marktpreise, emptyMap()),
        )
        val korb = mapOf(FISCH to 1)
        val reihen = inflationskoerbe(korb) + Inflationsreihe("FISCH", "Fisch", korb) +
            Inflationsreihe("bau", "Bauwert", mapOf(FISCH to 1, ZIEGEL to 1))
        val daten = inflationsverlauf(reihen, listOf(alt, neu), zugpreise = zuege)
        assertEquals(listOf(2.0, 2 + 1.0 / 3, 2 + 2.0 / 3, 3.0, 3 + 1.0 / 3), daten.zeitpunkte.map { it.x })
        assertEquals("Runde 2 · nach Zug 5", daten.zeitpunkte[2].beschriftung)
        assertEquals("Runde 3", daten.zeitpunkte[3].beschriftung)
        fun raten(id: String) = daten.reihen.getValue(id).map { it?.rate?.wert }
        assertEquals(listOf(null, 2000, -250, 1000, 430), raten("fest"))
        for (id in listOf("rundenrate", "erzeuger", "erzeuger-teil", "FISCH")) {
            assertEquals(listOf(null, 2000, -1000, 1000, 0), raten(id))
            assertEquals(listOf(1..4), daten.abschnitte(id))
        }
        assertEquals(listOf(null, 1000, -500, 500, 0), raten("bau"))
        assertEquals(listOf(null, 0, 0, 0, 0), raten("verbraucher"))
        assertEquals(Inflationswert(Basispunkte(2000), 1, 9), daten.reihen.getValue("erzeuger")[1])
        val wlan = zuege.map {
            de.teutonstudio.zentralbank.fachlogik.beobachtung.PreisSnapshotBeobachtung(
                it.zeitpunkt, emptyList(), it.zwischenpreise)
        }
        assertEquals(daten, inflationsverlauf(reihen, listOf(alt, neu), zugpreise = wlan))
    }

    @Test fun leitzinsGiltAbRundenwechselAuchBeiStarkSchwankendenZugpreisen() {
        val alt = runde(1, BRETTER to 10L).copy(leitzins = Basispunkte(250))
        val neu = runde(2, BRETTER to 12L).copy(leitzins = Basispunkte(175))
        val zuege = listOf(
            PreisSnapshot(PreisZeitpunkt(1, 0, 3, 1), alt.marktpreise, mapOf(BRETTER to Geld.mark(20))),
            PreisSnapshot(PreisZeitpunkt(1, 1, 3, 2), alt.marktpreise, mapOf(BRETTER to Geld.mark(5))),
            PreisSnapshot(PreisZeitpunkt(2, 0, 3, 4), neu.marktpreise, emptyMap()),
        )
        val zins = listOf(Leitzinsreihe)
        val daten = inflationsverlauf(zins + koerbe, listOf(alt, neu), zugpreise = zuege)
        assertEquals(listOf(250, 250, 250, 175, 175), daten.reihen.getValue("leitzins").map { it?.rate?.wert })
        assertEquals("2,50 %", daten.reihen.getValue("leitzins").first()!!.text())
        assertEquals(listOf(0..4), daten.abschnitte("leitzins"))
        val allein = inflationsverlauf(zins, listOf(alt, neu), zugpreise = zuege)
        assertEquals(daten.reihen["leitzins"], allein.reihen["leitzins"])
        assertEquals(setOf("leitzins"), allein.reihen.keys)
        val luecke = inflationsverlauf(zins, listOf(alt, neu.copy(runde = 3)))
        assertEquals(listOf(0..0, 1..1), luecke.abschnitte("leitzins"))
    }

    @Test fun alteHostsLiefernNurDieOffizielleReiheMitEchtenRundennummern() {
        val daten = inflationsverlauf(koerbe + Leitzinsreihe, null, listOf(
            InflationswertBeobachtung(2, Basispunkte(35)), InflationswertBeobachtung(5, Basispunkte(-12))))
        assertEquals(listOf(2, 5), daten.zeitpunkte.map { it.runde })
        assertEquals(listOf(0..0, 1..1), daten.abschnitte("fest"))
        assertTrue(daten.abschnitte("verbraucher").isEmpty())
        assertTrue(daten.abschnitte("leitzins").isEmpty())
    }

    @Test fun centBetraegeBleibenAuchOberhalbVonLongExakt() {
        val preis = Geld.cent("9999999999999999999999999999")
        val alt = runde(1).copy(marktpreise = mapOf(BRETTER to preis))
        val neu = runde(2).copy(marktpreise = mapOf(BRETTER to preis * 2))
        val bretter = Inflationsreihe("BRETTER", "Bretter", mapOf(BRETTER to 3))
        assertEquals(10_000, bretter.vergleichen(alt, neu)!!.rate.wert)
    }
}
