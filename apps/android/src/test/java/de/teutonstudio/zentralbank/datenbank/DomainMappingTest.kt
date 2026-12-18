package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoff
import de.teutonstudio.zentralbank.daten.zuordnung.zuSpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.EckBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kantenAbstand
import de.teutonstudio.zentralbank.fachlogik.modell.hasheSpielerPasswort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainMappingTest {
    @Test
    fun alteUndNeueBauteilmodelleVerwendenDieselbenBaukosten() {
        Bauteil.entries.forEach { bauteil ->
            val alteKosten = bauteil.kosten
                .filterValues { menge -> menge != 0 }
                .mapKeys { (rohstoff, _) -> rohstoff.zuRohstoff() }

            assertEquals(bauteil.str, bauteil.zuBauteilTyp().kosten, alteKosten)
        }
    }

    @Test
    fun verwaltungsstandorteVerwendenInBeidenModellenDenselbenProzugVerbrauch() {
        Verwaltungsstandort.entries.forEach { standort ->
            val alterVerbrauch = standort.verbrauch
                .filterValues { menge -> menge != 0 }
                .mapKeys { (rohstoff, _) -> rohstoff.zuRohstoff() }

            assertEquals(standort.str, standort.zuBauteilTyp().verbrauch, alterVerbrauch)
        }
    }

    @Test
    fun zahlungsmittelWirdAlsCentbasiertesDomainGeldAbgebildet() {
        assertEquals(Geld.cent(12_300), 123.toZahlungsmittel().zuGeld())
    }

    @Test
    fun testSpielWirdInDomainStateAbgebildet() {
        val state = TestSpiel.zuSpielZustand()

        assertEquals(TestSpiel.aktuelleRunde - 1, state.rundenzähler)
        assertEquals(TestSpiel.spielerStringListe, state.spieler.map { it.name })
        assertEquals(Basispunkte((TestSpiel.aktuellerLeitzinssatz * 100).toInt()), state.leitzins)
        assertEquals("testspiel-eurasien-afrika-5-kontinental", state.karte?.id)
        assertEquals(52, state.karte?.hexagon?.radius)
        assertEquals(
            de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
                .vorlage("eurasien-afrika-5-kontinental.json").gelaendefelder,
            state.karte?.gelaendefelder,
        )
        val karte = requireNotNull(state.karte)
        val hauptbahnhoefe = karte.belegung.ecken.filter { belegung ->
            belegung.typ == EckGebaeudeTyp.HAUPTBAHNHOF
        }
        assertEquals(
            state.spieler.map { spieler -> spieler.id }.toSet(),
            hauptbahnhoefe.mapNotNull(EckBelegung::besitzer).toSet(),
        )
        assertTrue(
            hauptbahnhoefe.all { hauptbahnhof ->
                angrenzendeFelder(hauptbahnhof.position).all { feld ->
                    feld in karte.landNachPosition
                }
            },
        )
        assertTrue(
            hauptbahnhoefe.indices.all { index ->
                hauptbahnhoefe.drop(index + 1).all { andererHauptbahnhof ->
                    kantenAbstand(
                        hauptbahnhoefe[index].position,
                        andererHauptbahnhof.position,
                        maximal = 2,
                    ) == null
                }
            },
        )
        assertTrue(state.marktpreise.keys.containsAll(Rohstoff.entries))
        assertEquals(
            setOf(
                Rohstoff.NAHRUNG,
                Rohstoff.LEHM,
                Rohstoff.ZIEGEL,
                Rohstoff.BRETTER,
                Rohstoff.ROHOEL,
                Rohstoff.DIESEL,
                Rohstoff.KOHLE,
                Rohstoff.STAHL,
                Rohstoff.EISEN,
            ),
            state.warenkorb.keys,
        )
        assertTrue(state.spieler.all { BauteilTyp.EISENBAHNLINIE in it.bauteile.keys })
    }

    @Test
    fun neuesKartenspielBeginntBeiErstemSpielerOhneHauptbahnhofInRundeNull() {
        val anna = Spieler("Anna", mapOf(Verwaltungsstandort.HAUPTBAHNHOF to 1))
        val bert = Spieler("Bert", mapOf(Verwaltungsstandort.HAUPTBAHNHOF to 1))
        val annaId = SpielerId("Anna")
        val karte = Spielkarte(
            id = "runde-null",
            name = "Runde Null",
            hexagon = KartenHexagon(radius = 6),
            belegung = KartenBelegung(
                ecken = listOf(
                    EckBelegung(
                        KartenFeld(0, 0, DreieckHaelfte.UNTEN).ecken().first(),
                        EckGebaeudeTyp.HAUPTBAHNHOF,
                        annaId,
                    ),
                ),
            ),
        )
        val spiel = Spiel(
            leitzinssatz = 0f,
            spieler = linkedMapOf(
                anna to Zahlungsmittel(),
                bert to Zahlungsmittel(),
            ),
            warenkorb = emptyMap(),
            inflationsziel = 2f,
            normaleAbweichung = 0.5f,
            starkeAbweichung = 2f,
            karte = karte,
        )

        val zustand = spiel.zuSpielZustand()

        assertEquals(Spielabschnitt.RUNDE_NULL, zustand.spielabschnitt)
        assertEquals(SpielerId("Bert"), zustand.aktiverSpieler)
        assertEquals(
            mapOf(BauteilTyp.HAUPTBAHNHOF to 1),
            zustand.rundeNullRestbestand?.get(SpielerId("Bert")),
        )
    }

    @Test
    fun neuesSpielUebernimmtStartrohstoffeInDenFachspielstand() {
        val anna = Spieler("Anna", mapOf(Verwaltungsstandort.HAUPTBAHNHOF to 1))
        val bert = Spieler("Bert", mapOf(Verwaltungsstandort.HAUPTBAHNHOF to 1))
        val spiel = Spiel(
            leitzinssatz = 0f,
            spieler = linkedMapOf(
                anna to Zahlungsmittel(),
                bert to Zahlungsmittel(),
            ),
            warenkorb = emptyMap(),
            inflationsziel = 2f,
            normaleAbweichung = 0.5f,
            starkeAbweichung = 2f,
            startRohstoffe = mapOf(
                "Anna" to mapOf(Rohstoffe.NAHRUNG to 4, Rohstoffe.KOHLE to 3),
                "Bert" to mapOf(Rohstoffe.SCHWERÖL to 2),
            ),
        )

        val zustand = spiel.zuSpielZustand()

        assertEquals(
            mapOf(Rohstoff.NAHRUNG to 4, Rohstoff.KOHLE to 3),
            zustand.spieler.first { it.name == "Anna" }.rohstoffe,
        )
        assertEquals(
            mapOf(Rohstoff.SCHWEROEL to 2),
            zustand.spieler.first { it.name == "Bert" }.rohstoffe,
        )
    }

    @Test
    fun neuesSpielUebernimmtNurDenPasswortHashInDenFachspielstand() {
        val hash = hasheSpielerPasswort("anna-geheim")
        val anna = Spieler(
            name = "Anna",
            runde0gebaut = mapOf(Verwaltungsstandort.HAUPTBAHNHOF to 1),
            passwortHash = hash,
        )
        val spiel = Spiel(
            leitzinssatz = 0f,
            spieler = linkedMapOf(anna to Zahlungsmittel()),
            warenkorb = emptyMap(),
            inflationsziel = 2f,
            normaleAbweichung = 0.5f,
            starkeAbweichung = 2f,
        )

        assertEquals(hash, spiel.zuSpielZustand().spieler.single().passwortHash)
    }
}
