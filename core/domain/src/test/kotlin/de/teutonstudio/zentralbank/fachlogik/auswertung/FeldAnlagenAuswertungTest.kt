package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class FeldAnlagenAuswertungTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")

    private fun pruefe(karte: Spielkarte, konflikte: Set<Konflikt> = emptySet()) {
        val ergebnis = KartenAuswertung.feldAnlagenAuswertung(karte, konflikte)
        assertEquals(karte.belegung.felder.map { it.position }, ergebnis.keys.toList())
        val preise = listOf(
            Rohstoff.entries.associateWith { Geld.cent(101L + it.ordinal * 2) },
            mapOf(Rohstoff.BRETTER to Geld.mark(7), Rohstoff.ZIEGEL to Geld.NULL, Rohstoff.STAHL to Geld.cent(-1)),
        )
        for (spieler in listOf(anna, bernd)) {
            val staerken = KartenAuswertung.anschlussStaerkenFuerSpieler(karte, spieler, konflikte)
            for (feld in karte.landNachPosition.keys) {
                assertEquals("Baufläche $feld für $spieler", KartenAuswertung.transportWeg(karte, feld, spieler, konflikte)
                    ?.anschlussStaerke ?: 0, staerken.getOrDefault(feld, 0))
            }
            val ertrag = KartenAuswertung.anlagenErtrag(karte, spieler, ergebnis)
            assertEquals(KartenAuswertung.abbauErtrag(karte, spieler, konflikte), ertrag.abbau)
            val verarbeitung = KartenAuswertung.verarbeitungsStandorte(karte, spieler, konflikte)
                .flatMap { standort -> standort.ertragJeLauf.map { it.key to it.value * standort.maximaleLaeufe } }
                .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            assertEquals(verarbeitung, ertrag.verarbeitung)
            for (preiseImSnapshot in preise) {
                val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")),
                    karte = karte, konflikte = konflikte, marktpreise = preiseImSnapshot)
                val bewertungVorher = MarktAuswertung.spielerBewertung(zustand, spieler) { k, feld ->
                    KartenAuswertung.angeschlosseneSpieler(k, feld, konflikte)
                }
                assertEquals(bewertungVorher, MarktAuswertung.spielerBewertung(zustand, spieler))
                assertEquals(bewertungVorher, MarktAuswertung.spielerBewertung(zustand, spieler, ergebnis))
                val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler).eigeneWirtschaft
                assertEquals(bewertungVorher.bekannterWert, beobachtung.marktwert)
                assertEquals(Rohstoff.entries.map { verarbeitung.getOrDefault(it, 0) },
                    beobachtung.produktionsmengenJeRohstoff.map { it.menge })
                assertEquals(Rohstoff.entries.map { ertrag.abbau.getOrDefault(it, 0) + verarbeitung.getOrDefault(it, 0) },
                    beobachtung.gesamtertragJeRunde.map { it.menge })
            }
        }
        karte.belegung.felder.forEach { anlage ->
            val erwartet = KartenAuswertung.anschlussStaerke(karte, anlage.position, konflikte)
            assertEquals("Anschluss ${anlage.position}", erwartet, ergebnis.getValue(anlage.position).anschlussStaerken)
            assertEquals("Zustand ${anlage.position}", KartenAuswertung.effektiverZustand(karte, anlage, konflikte),
                ergebnis.getValue(anlage.position).zustand)
        }
    }

    @Test fun gemischteNetzeMitBlockadenEntsprechenDenEinzelnenTransportwegen() {
        val zufall = Random(8217)
        val hexagon = KartenHexagon(radius = 4)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val kanten = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in positionen } }
        val ecken = kanten.flatMap { listOf(it.anfang, it.ende) }.distinct()
        val anlagenTypen = listOf(FeldAnlage.Geschaeftsbank, FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG)) +
            BauteilTyp.entries.filter { it != BauteilTyp.ANGLER && it.produktionsArt == ProduktionsArt.VERARBEITUNG || it in setOf(BauteilTyp.VIEHHOF, BauteilTyp.GESCHAEFTSBANK) }
                .map { FeldAnlage.Wirtschaftsregion(it) }
        repeat(16) { variante ->
            val gebaeude = ecken.filterIndexed { i, _ -> i < 2 || zufall.nextInt(100) < 20 }
                .mapIndexed { i, ecke ->
                    val zustand = if (i < 2) BauwerkZustand.INTAKT else BauwerkZustand.entries[i % 3]
                    EckBelegung(ecke,
                        if (i < 2) EckGebaeudeTyp.HAUPTBAHNHOF else EckGebaeudeTyp.entries[1 + i % 4],
                        if (zustand == BauwerkZustand.ZERSTOERT) null else if (i % 2 == 0) anna else bernd, zustand)
                }
            val schienen = kanten.filter { zufall.nextInt(100) < 25 + variante * 4 }
                .mapIndexed { i, k -> KantenBelegung(k, if (i % 7 == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT,
                    erbautVon = if (i % 2 == 0) anna else bernd) }
            val truppen = kanten.take(8).mapIndexed { i, k -> KriegsEinheitBelegung("p$i", KriegsEinheitTyp.PANZER,
                if (i % 2 == 0) anna else bernd, ort = KartenOrt.Kante(k)) }
            val karte = Spielkarte(id = "anlagen", name = "Anlagen", nahrungskette = true, hexagon = hexagon, gelaendefelder = land,
                belegung = KartenBelegung(ecken = gebaeude, kanten = schienen,
                    felder = land.mapIndexed { i, f -> FeldBelegung(f.position, anlagenTypen[i % anlagenTypen.size], AnlagenZustand.entries[i % 3]) },
                    kriegseinheiten = truppen))
            pruefe(karte)
            pruefe(karte, setOf(Konflikt(anna, bernd)))
        }
    }

    @Test fun snapshotsOhneVerbindungUndOhneHauptbahnhofBehaltenIhreEigenenZustaende() {
        val feld = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
        val ecke = feld.ecken().first()
        val karte = Spielkarte(id = "wechsel", name = "Wechsel", hexagon = KartenHexagon(radius = 4),
            gelaendefelder = listOf(GelaendeFeld(feld, GelaendeTyp.EBENE)), belegung = KartenBelegung(
                ecken = listOf(EckBelegung(ecke, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                felder = listOf(FeldBelegung(feld, FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG)))))
        val vorher = KartenAuswertung.feldAnlagenAuswertung(karte)
        assertEquals(mapOf(anna to 3), vorher.getValue(feld).anschlussStaerken)
        val neu = karte.copy(belegung = karte.belegung.copy(ecken = listOf(karte.belegung.ecken.single().copy(besitzer = bernd))))
        pruefe(neu)
        assertEquals(mapOf(bernd to 3), KartenAuswertung.feldAnlagenAuswertung(neu).getValue(feld).anschlussStaerken)
        val zerstoert = neu.copy(belegung = neu.belegung.copy(felder = listOf(neu.belegung.felder.single().copy(zustand = AnlagenZustand.ZERSTOERT))))
        pruefe(zerstoert)
        assertEquals(mapOf(bernd to 3), KartenAuswertung.feldAnlagenAuswertung(zerstoert).getValue(feld).anschlussStaerken)
        pruefe(karte.copy(belegung = karte.belegung.copy(ecken = emptyList())))
        pruefe(karte.copy(belegung = karte.belegung.copy(ecken = listOf(karte.belegung.ecken.single().copy(zustand = BauwerkZustand.BELAGERT)))))
        assertEquals(vorher, KartenAuswertung.feldAnlagenAuswertung(karte))
        assertTrue(KartenAuswertung.feldAnlagenAuswertung(karte.copy(belegung = KartenBelegung())).isEmpty())
    }
}
