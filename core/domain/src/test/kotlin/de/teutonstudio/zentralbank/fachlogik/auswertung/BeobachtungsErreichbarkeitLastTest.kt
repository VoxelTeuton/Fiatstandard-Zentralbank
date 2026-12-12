package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BeobachtungsErreichbarkeitLastTest {
    @Test fun grosseBeobachtungVerwendetErreichbarkeitJeSpielerGemeinsam() {
        val hexagon = KartenHexagon(radius = 16)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in positionen } }.take(1000).map(::KantenBelegung)
        val ids = listOf(SpielerId("Anna"), SpielerId("Bernd"))
        val gebaeude = schienen.flatMap { listOf(it.position.anfang, it.position.ende) }.distinct().take(20)
            .mapIndexed { i, ecke -> EckBelegung(ecke,
                if (i < 2) EckGebaeudeTyp.HAUPTBAHNHOF else EckGebaeudeTyp.BAHNHOF, ids[i % 2]) }
        val anlagen = land.take(600).mapIndexed { i, feld -> FeldBelegung(feld.position,
            FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG), AnlagenZustand.entries[i % 3]) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<KantenBelegung>() {
            override val size get() = schienen.size
            override fun get(index: Int): KantenBelegung { gelesen++; return schienen[index] }
        }
        val karte = Spielkarte(id = "beobachtung-last", name = "Beobachtung", hexagon = hexagon,
            gelaendefelder = land, belegung = KartenBelegung(ecken = gebaeude, kanten = gezaehlt, felder = anlagen))
        val zustand = SpielZustand(spieler = ids.map { Spieler(it, it.wert) }, karte = karte)
        val erwartetEcken = ids.associateWith { ErreichbarkeitsAuswertung.erreichbareEcken(karte, it, emptySet()) }
        val erwartetFelder = ids.associateWith { ErreichbarkeitsAuswertung.erreichbareWirtschaftsstandorte(karte, it, emptySet()) }
        gelesen = 0
        lateinit var beobachtung: SpielBeobachtung
        val dauer = measureNanoTime { beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, ids.first()) }
        println("BEOBACHTUNG_ERREICHBARKEIT anlagen=600 schienen=1000 spieler=2 schienenlesungen=$gelesen dauer_ms=${dauer / 1e6}")
        val messLesungen = gelesen
        val brett = requireNotNull(beobachtung.karte)
        assertEquals(land.size, brett.felder.size)
        assertEquals(1000, brett.handelslinien.size)
        assertEquals(600, brett.feldAnlagen.size)
        brett.erreichbarkeit.forEach {
            assertEquals(erwartetEcken.getValue(it.spieler), it.ecken.toSet())
            assertEquals(erwartetFelder.getValue(it.spieler), it.wirtschaftsstandorte.toSet())
        }
        beobachtung.spieler.forEach {
            assertEquals(erwartetFelder.getValue(it.id), it.erreichbareWirtschaftsstandorte.toSet())
            assertEquals(MarktAuswertung.spielerMarktwert(zustand, it.id), it.marktwert)
            assertEquals(MarktAuswertung.spielerBewertung(zustand, it.id).fehlendePreise, it.marktwertFehlendePreise)
            val abbau = KartenAuswertung.abbauErtrag(karte, it.id)
            val verarbeitung = KartenAuswertung.verarbeitungsStandorte(karte, it.id)
                .flatMap { standort -> standort.ertragJeLauf.map { eintrag -> eintrag.key to eintrag.value * standort.maximaleLaeufe } }
                .groupBy({ wert -> wert.first }, { wert -> wert.second }).mapValues { wert -> wert.value.sum() }
            assertEquals(Rohstoff.entries.map { rohstoff -> verarbeitung.getOrDefault(rohstoff, 0) },
                it.produktionsmengenJeRohstoff.map { wert -> wert.menge })
            assertEquals(Rohstoff.entries.map { rohstoff -> abbau.getOrDefault(rohstoff, 0) + verarbeitung.getOrDefault(rohstoff, 0) },
                it.gesamtertragJeRunde.map { wert -> wert.menge })
        }
        brett.feldAnlagen.forEach { anlage ->
            assertEquals(ids.filter { anlage.position in erwartetFelder.getValue(it) }.sortedBy { it.wert }, anlage.kontrolliertVon)
        }
        assertEquals(beobachtung, Json.decodeFromString<SpielBeobachtung>(Json.encodeToString(beobachtung)))
        val zweiterBetrachter = BeobachtungsAuswertung.fuerSpieler(zustand, ids.last())
        assertEquals(beobachtung.copy(betrachtenderSpieler = ids.last(), wirtschaft = null),
            zweiterBetrachter.copy(wirtschaft = null))
        assertTrue(requireNotNull(zweiterBetrachter.wirtschaft).aktuell.zonen.all {
            karte.belegung.eckenNachPosition[it.standort]?.besitzer == ids.last()
        })
        // Erreichbarkeit und Produktionsanschluss werden je Spieler gemeinsam
        // aufgebaut; die übrige Bewertung darf nur wenige Listendurchläufe benötigen.
        assertTrue("Schienenliste wurde $messLesungen Mal gelesen", messLesungen <= 10 * schienen.size)
    }
    @Test fun konflikteWaffenstillstandBelagerungUndAusscheidenBehaltenIhreErreichbarkeitsregeln() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val ecken = (0..3).map { KartenEcke(it * 2, 0) }
        val schienen = ecken.zipWithNext(KartenKante::zwischen)
        val land = schienen.flatMap(::angrenzendeFelder).distinct().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val karte = Spielkarte(id = "wechsel", name = "Wechsel", hexagon = KartenHexagon(radius = 8),
            gelaendefelder = land, belegung = KartenBelegung(
                ecken = listOf(EckBelegung(ecken.first(), EckGebaeudeTyp.HAUPTBAHNHOF, anna, BauwerkZustand.BELAGERT),
                    EckBelegung(ecken.last(), EckGebaeudeTyp.HAUPTBAHNHOF, bernd)),
                kanten = schienen.map(::KantenBelegung),
                felder = land.map { FeldBelegung(it.position, FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG)) },
                kriegseinheiten = listOf(KriegsEinheitBelegung("p", KriegsEinheitTyp.PANZER, bernd,
                    ort = KartenOrt.Kante(schienen[1])))))
        val grund = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")), karte = karte)
        val krieg = Konflikt(anna, bernd)
        val ruhe = krieg.copy(waffenstillstaende = setOf(SpielerPaar.aus(anna, bernd)))
        val frieden = BeobachtungsAuswertung.fuerSpieler(grund, anna)
        val kriegsBeobachtung = BeobachtungsAuswertung.fuerSpieler(grund.copy(konflikte = setOf(krieg)), anna)
        val ruheBeobachtung = BeobachtungsAuswertung.fuerSpieler(grund.copy(konflikte = setOf(ruhe)), anna)
        fun eckenVonAnna(b: SpielBeobachtung) = requireNotNull(b.karte).erreichbarkeit.single { it.spieler == anna }.ecken
        assertEquals(4, eckenVonAnna(frieden).size)
        assertEquals(2, eckenVonAnna(kriegsBeobachtung).size)
        assertEquals(eckenVonAnna(frieden), eckenVonAnna(ruheBeobachtung))
        // Die Erreichbarkeit erlaubt den belagerten Hauptbahnhof. Die getrennte
        // Produktionsauswertung verlangt dagegen einen intakten Hauptbahnhof.
        assertTrue(land.all { anna !in KartenAuswertung.anschlussStaerke(karte, it.position) })
        val zerstoert = karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken.map {
            if (it.besitzer == anna) it.copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT) else it
        }))
        for (snapshot in listOf(grund, grund.copy(konflikte = setOf(krieg)), grund.copy(konflikte = setOf(ruhe)),
            grund.copy(ausgeschiedeneSpieler = setOf(bernd)), grund.copy(karte = zerstoert))) {
            val beobachtung = BeobachtungsAuswertung.fuerSpieler(snapshot, anna)
            val k = requireNotNull(snapshot.karte)
            val aktiv = snapshot.spieler.map { it.id }.filterNot { it in snapshot.ausgeschiedeneSpieler }
            beobachtung.spieler.forEach { spieler ->
                assertEquals(ErreichbarkeitsAuswertung.erreichbareWirtschaftsstandorte(k, spieler.id, snapshot.konflikte),
                    spieler.erreichbareWirtschaftsstandorte.toSet())
            }
            val brett = requireNotNull(beobachtung.karte)
            assertEquals(aktiv.sortedBy { it.wert }, brett.erreichbarkeit.map { it.spieler })
            brett.erreichbarkeit.forEach {
                assertEquals(ErreichbarkeitsAuswertung.erreichbareEcken(k, it.spieler, snapshot.konflikte).sorted(), it.ecken)
            }
            brett.feldAnlagen.forEach {
                assertEquals(ErreichbarkeitsAuswertung.kontrollierendeSpieler(k, it.position, aktiv, snapshot.konflikte)
                    .sortedBy { id -> id.wert }, it.kontrolliertVon)
            }
        }
        assertEquals(frieden, BeobachtungsAuswertung.fuerSpieler(grund, anna))
        assertNull(BeobachtungsAuswertung.fuerSpieler(grund.copy(karte = null), anna).karte)
    }

}
