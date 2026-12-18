package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.SpielEndeAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AlleinspielTest {
    @Test fun siegerSpieltAlleineWeiterUndOriginalBleibtBeendet() = with(Kuestenprobe) {
        val basis = start()
        val genug = rohstoffe(Rohstoff.NAHRUNG to 20, Rohstoff.KOHLE to 20, Rohstoff.SCHWEROEL to 10)
        val start = basis.copy(
            spieler = basis.spieler.map { if (it.id == bruno) it.copy(
                steuerung = SpielerSteuerung.BOT, rohstoffe = genug) else it },
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus = ZugStatus(34, bruno, ZugPhase.Zug),
            zonenwirtschaftAktiv = true, lagerwirtschaft = Lagerwirtschaft(),
        )
        val raus = listOf(clara, SpielerId("Anna"))
        val ergebnis = SpielErgebnis(bruno, listOf(bruno) + raus.reversed(), raus.toSet(),
            SpielEndeGrund.LETZTER_SPIELFAEHIGER_SPIELER, 12)
        val original = SpielSitzung(start, raus.map {
            SpielEreignis.SpielerAusgeschieden(it, AusscheidensGrund.INSOLVENZ)
        } + SpielEreignis.PartieBeendet(ergebnis))
        val kopie = original.alleinspielKopie(17, 91)
        assertEquals(Herkunft(17, 12, 3), kopie.herkunft)
        assertEquals(original.fachEreignisse, kopie.ereignisse.dropLast(1))
        assertTrue(kopie.zuUebersicht().alleinspiel)
        var spiel = kopie.sitzung()
        assertEquals(SpielerSteuerung.MENSCH, spiel.zustand.spieler.first().steuerung)
        assertEquals(genug, spiel.zustand.spieler.first().rohstoffe)
        assertEquals(original.zustand.karte, spiel.zustand.karte)
        repeat(3) { n ->
            assertNull(SpielEndeAuswertung.ergebnisFallsBeendet(spiel.zustand))
            assertEquals(bruno, spiel.zustand.aktiverSpieler)
            assertEquals(12 + n, spiel.zustand.rundenzähler)
            assertEquals(raus.toSet(), spiel.zustand.ausgeschiedeneSpieler)
            spiel.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
            val json = Json.encodeToString(GespeichertesSpiel.serializer(), spiel.alsGespeichertesSpiel(18))
            val geladen = Json.decodeFromString(GespeichertesSpiel.serializer(), json).sitzung()
            assertEquals(spiel.zustand, geladen.zustand)
            spiel = geladen
        }
        assertEquals(15, spiel.zustand.rundenzähler)
        assertEquals(ergebnis, original.zustand.ergebnis)
        assertNull(original.zustand.aktiverSpieler)
        assertTrue(original.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertTrue(runCatching { spiel.alleinspielKopie(18, null) }.isFailure)
    }

    @Test fun fortsetzungStartetKeinenZweitenSiegerzugInDerselbenRunde() = with(Kuestenprobe) {
        val basis = start()
        val raus = basis.spieler.drop(1).map { it.id }
        val ende = basis.copy(aktiverSpieler = null, zugStatus = null,
            ausgeschiedeneSpieler = raus.toSet(), ausscheidensReihenfolge = raus,
            ergebnis = SpielErgebnis(bruno, listOf(bruno) + raus, raus.toSet(), SpielEndeGrund.LETZTER_SPIELFAEHIGER_SPIELER, 12),
            preisHistorie = listOf(PreisSnapshot(PreisZeitpunkt(12, 0, 3, 80), emptyMap())))
        val neu = SpielSitzung(ende).alleinspielKopie(1, null).aktuellerZustand()
        assertEquals(13, neu.rundenzähler)
        assertEquals(81L, neu.zugStatus?.zugId)
        assertEquals(13, neu.rundenwerte.last().runde)
        assertEquals(13, neu.aussenhandelsHistorie.last().runde)
        val leer = ende.copy(ergebnis = ende.ergebnis!!.copy(gewinner = null))
        assertTrue(runCatching { SpielSitzung(leer).alleinspielKopie(1, null) }.isFailure)
    }

    @Test fun alteSolokopieBehaeltIhrenDamalsFestgestelltenZins() = with(Kuestenprobe) {
        val basis = start()
        val raus = basis.spieler.drop(1).map { it.id }
        val preise = mapOf(Rohstoff.BRETTER to Geld.mark(10))
        val ende = basis.copy(aktiverSpieler = null, zugStatus = null,
            ausgeschiedeneSpieler = raus.toSet(), ausscheidensReihenfolge = raus,
            ergebnis = SpielErgebnis(bruno, listOf(bruno) + raus, raus.toSet(), SpielEndeGrund.LETZTER_SPIELFAEHIGER_SPIELER, 12),
            marktpreise = preise, rundenStartMarktpreise = preise,
            handelsumsaetze = mapOf(Rohstoff.BRETTER to Handelsumsatz(Geld.mark(14), 1)),
            preisHistorie = listOf(PreisSnapshot(PreisZeitpunkt(12, 0, 3, 80), preise)))
        val alt = Json.decodeFromString<SpielEreignis>(
            """{"type":"de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AlleinspielBegonnen"}""")
        for (version in listOf("5.2.0-mk3", "5.3.0-mk3", "5.4.0-mk3")) {
            val kopie = GespeichertesSpiel(17, ende, listOf(alt), engineVersion = version)
            assertNull(kopie.kompatibilitaetsFehler())
            val geladen = kopie.fuerAktuelleRegeln()
            assertEquals(AKTUELLE_ENGINE_VERSION, geladen.engineVersion)
            assertEquals(Basispunkte.prozent(40), geladen.aktuellerZustand().rundenwerte.last().preisinflation)
            assertEquals(Basispunkte.prozent(2), geladen.aktuellerZustand().leitzins)
        }
        val neu = SpielSitzung(ende).alleinspielKopie(17, null).aktuellerZustand()
        // Für neue Solokopien reicht bereits der erste vorhandene Preisvergleich.
        assertEquals(Basispunkte.prozent(40), neu.rundenwerte.last().preisinflation)
        assertEquals(Basispunkte.prozent(2), neu.leitzins)
    }
}
