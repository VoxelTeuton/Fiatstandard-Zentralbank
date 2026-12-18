package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class StandardSpielEngineTest {
    private val anna = SpielerId("Anna")
    private val start = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(10))),
        bankkonto = Geld.mark(100),
    )
    private val engine = StandardSpielEngine()

    @Test
    fun ungueltigeAktionVeraendertDenEingangszustandNicht() {
        val vorher = start.copy()

        val ergebnis = engine.anwenden(start, SpielAktion.ProzugAbschliessen(999L))

        assertTrue(ergebnis.isFailure)
        assertEquals(vorher, start)
    }

    @Test
    fun inkonsistenterEingangszustandWirdVorDerAktionAbgelehnt() {
        val fehlerhafterStart = start.copy(
            spieler = listOf(
                start.spieler.single().copy(rohstoffe = mapOf(Rohstoff.BRETTER to -1)),
            ),
        )

        val ergebnis = engine.anwenden(
            fehlerhafterStart,
            SpielAktion.ProzugBeginnen(1L),
        )

        assertTrue(ergebnis.isFailure)
        assertEquals(-1, fehlerhafterStart.spieler.single().rohstoffe[Rohstoff.BRETTER])
    }

    @Test
    fun prozugVarianteWirdAtomarGebuchtUndEineVeralteteAuswahlAbgelehnt() {
        val ecke = KartenEcke(1, 2)
        val verpflichtung = VerwaltungsVerpflichtung(
            VerwaltungsVerpflichtungId(7L, ecke),
            EckGebaeudeTyp.HAUPTBAHNHOF,
            bedarf = mapOf(Rohstoff.NAHRUNG to 1),
            auszahlbarerErtrag = mapOf(Rohstoff.BRETTER to 2),
        )
        val prozug = SpielZustand(
            spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.NAHRUNG to 1))),
            aktiverSpieler = anna,
            zugStatus = ZugStatus(7L, anna, ZugPhase.Prozug, ProzugStatus(
                begonnen = true,
                verwaltungsVerpflichtungen = listOf(verpflichtung),
            )),
        )
        val schritte = listOf<SpielAktion.ProzugVariantenSchritt>(
            SpielAktion.ProzugVariantenSchritt.Versorgen(ecke),
        )
        val aktion = SpielAktion.ProzugVarianteAnwenden(7L, schritte)

        val ergebnis = engine.anwenden(prozug, aktion).getOrThrow()

        assertEquals(ZugPhase.Epizug, ergebnis.zustand.zugStatus?.phase)
        assertEquals(2, ergebnis.zustand.spieler.single().rohstoffe[Rohstoff.BRETTER])
        assertEquals(2, ergebnis.ereignisse.size)

        val veraendert = prozug.copy(spieler = listOf(Spieler(anna, "Anna")))
        assertTrue(engine.anwenden(veraendert, aktion).isFailure)
        assertEquals(prozug.zugStatus, veraendert.zugStatus)
    }

    @Test
    fun erlaubteAktionenFuehrenMitDerselbenEngineDurchEinenZug() {
        val begonnen = engine.anwenden(start, SpielAktion.ProzugBeginnen(1L)).getOrThrow()
        val abschliessen = engine.erlaubteAktionen(begonnen.zustand, anna)
            .single { it is SpielAktion.ProzugAbschliessen }
        val epizug = engine.anwenden(begonnen.zustand, abschliessen).getOrThrow()

        assertTrue(SpielAktion.ZugBeenden in engine.erlaubteAktionen(epizug.zustand, anna))
        assertEquals(1, begonnen.ereignisse.size)
    }

    @Test
    fun gleicherSeedLiefertGleicheAuswahlfolge() {
        val links = SeedZufallsquelle(42)
        val rechts = SeedZufallsquelle(42)

        assertEquals(
            List(100) { links.naechsteGanzzahl(17) },
            List(100) { rechts.naechsteGanzzahl(17) },
        )
    }

    @Test
    fun zweiVollstaendigeRundenLaufenMitRundenwertenNurInDerDomain() {
        val bert = SpielerId("Bert")
        var zustand = SpielZustand(
            spieler = listOf(
                Spieler(
                    anna,
                    "Anna",
                    geldkonto = Geld.mark(100),
                    rohstoffe = mapOf(Rohstoff.BRETTER to 1),
                ),
                Spieler(
                    bert,
                    "Bert",
                    geldkonto = Geld.mark(100),
                    rohstoffe = mapOf(Rohstoff.BRETTER to 3),
                ),
            ),
            warenkorb = mapOf(Rohstoff.BRETTER to 1),
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(5)),
            marktpreisBeobachtungen = mapOf(
                Rohstoff.BRETTER to listOf(Geld.mark(10), Geld.mark(20)),
            ),
            leitzins = Basispunkte.prozent(2),
        )
        val verlauf = mutableListOf<SpielEreignis>()

        fun ausfuehren(aktion: SpielAktion) {
            val schritt = engine.anwenden(zustand, aktion).getOrThrow()
            zustand = schritt.zustand
            verlauf += schritt.ereignisse
        }

        ausfuehren(SpielAktion.ProzugBeginnen(1L))
        ausfuehren(SpielAktion.ProzugAbschliessen(1L))
        ausfuehren(SpielAktion.ZugBeenden)
        ausfuehren(SpielAktion.ProzugAbschliessen(2L))
        ausfuehren(SpielAktion.ZugBeenden)

        assertEquals(1, zustand.rundenzähler)
        assertEquals(Geld.mark(15), zustand.marktpreise[Rohstoff.BRETTER])
        assertTrue(zustand.zugStatus?.prozug?.begonnen == true)

        ausfuehren(
            SpielAktion.RohstoffHandeln(
                kaeufer = anna,
                verkaeufer = bert,
                rohstoff = Rohstoff.BRETTER,
                menge = 1,
                preis = Geld.mark(20),
            ),
        )
        ausfuehren(SpielAktion.ProzugAbschliessen(3L))
        ausfuehren(SpielAktion.ZugBeenden)
        ausfuehren(SpielAktion.ProzugAbschliessen(4L))
        ausfuehren(SpielAktion.ZugBeenden)

        assertEquals(2, zustand.rundenzähler)
        assertEquals(Geld.mark(20), zustand.marktpreise[Rohstoff.BRETTER])
        assertEquals(Basispunkte.prozent(4), zustand.leitzins)
        assertEquals(2, zustand.rundenwerte.size)
        assertEquals(4, zustand.preisHistorie.size)
        assertEquals(listOf(1, 2, 3, 4), zustand.preisHistorie.map { it.zeitpunkt.achsenPosition })
        assertEquals(listOf(0, 0, 1, 1), zustand.preisHistorie.map { it.zeitpunkt.runde })
        // Inflation bleibt eine Vollrundengröße und folgt nicht der Zahl der Preis-Snapshots.
        assertEquals(2, zustand.rundenwerte.mapNotNull { it.preisinflation }.size)
        assertEquals(
            zustand,
            SpielAblauf(
                startzustand = SpielZustand(
                    spieler = listOf(
                        Spieler(
                            anna,
                            "Anna",
                            geldkonto = Geld.mark(100),
                            rohstoffe = mapOf(Rohstoff.BRETTER to 1),
                        ),
                        Spieler(
                            bert,
                            "Bert",
                            geldkonto = Geld.mark(100),
                            rohstoffe = mapOf(Rohstoff.BRETTER to 3),
                        ),
                    ),
                    warenkorb = mapOf(Rohstoff.BRETTER to 1),
                    marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(5)),
                    marktpreisBeobachtungen = mapOf(
                        Rohstoff.BRETTER to listOf(Geld.mark(10), Geld.mark(20)),
                    ),
                    leitzins = Basispunkte.prozent(2),
                ),
                ereignisse = verlauf,
            ).zustand,
        )
    }

    @Test
    fun reguläresAusscheidenFuehrtSofortZumLetztenSpielerUndBeendeterZustandLehntAktionenAb() {
        val bert = SpielerId("Bert")
        val carla = SpielerId("Carla")
        val hexagon = KartenHexagon(radius = 2)
        val felder = hexagon.felder()
        val ecken = felder.flatMap { it.ecken() }.distinct().sorted().take(3)
        val startMitDrei = SpielZustand(
            spieler = listOf(
                Spieler(anna, "Anna"),
                Spieler(bert, "Bert"),
                Spieler(carla, "Carla"),
            ),
            karte = Spielkarte(
                id = "ausscheiden",
                name = "Ausscheiden",
                hexagon = hexagon,
                gelaendefelder = felder.map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(anna, bert, carla).mapIndexed { index, spieler ->
                        EckBelegung(ecken[index], EckGebaeudeTyp.HAUPTBAHNHOF, spieler)
                    },
                ),
            ),
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(1) },
        )
        val begonnenAnna = engine.anwenden(startMitDrei, SpielAktion.ProzugBeginnen(1L))
            .getOrThrow().zustand
        val ersterSchritt = engine.anwenden(
            begonnenAnna,
            SpielAktion.ZahlungsunfaehigkeitFeststellen(anna, 1L),
        ).getOrThrow()

        assertNull(ersterSchritt.zustand.ergebnis)
        assertEquals(bert, ersterSchritt.zustand.aktiverSpieler)
        assertTrue(ersterSchritt.zustand.zugStatus?.prozug?.begonnen == true)

        val letzterSchritt = engine.anwenden(
            ersterSchritt.zustand,
            SpielAktion.ZahlungsunfaehigkeitFeststellen(bert, 2L),
        ).getOrThrow()
        val ergebnis = requireNotNull(letzterSchritt.zustand.ergebnis)

        assertEquals(carla, ergebnis.gewinner)
        assertEquals(listOf(carla, bert, anna), ergebnis.platzierungen)
        assertNull(letzterSchritt.zustand.aktiverSpieler)
        assertTrue(engine.erlaubteAktionen(letzterSchritt.zustand, carla).isEmpty())
        assertTrue(
            engine.anwenden(letzterSchritt.zustand, SpielAktion.ProzugBeginnen(3L)).isFailure,
        )
        val replay = SpielAblauf(
            startMitDrei,
            listOf(SpielEreignis.ProzugBegonnen(1L)) + ersterSchritt.ereignisse +
                letzterSchritt.ereignisse,
        ).zustand
        assertEquals(letzterSchritt.zustand, replay)
    }

    @Test
    fun bankanleiheOhneAngeschlosseneGeschaeftsbankWirdAbgelehnt() {
        val begonnen = engine.anwenden(start, SpielAktion.ProzugBeginnen(1L)).getOrThrow()
        val ergebnis = engine.anwenden(
            begonnen.zustand,
            SpielAktion.AnleiheEmittieren(
                spieler = anna,
                nennwert = Geld.mark(10),
                zinsBasispunkte = 200,
                laufzeitRunden = 2,
            ),
        )

        assertTrue(ergebnis.isFailure)
        assertTrue(ergebnis.exceptionOrNull()?.message.orEmpty().contains("Geschäftsbankplatz"))
    }
}
