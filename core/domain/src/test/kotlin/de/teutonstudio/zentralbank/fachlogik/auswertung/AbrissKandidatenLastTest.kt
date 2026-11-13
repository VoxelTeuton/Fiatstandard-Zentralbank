package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class AbrissKandidatenLastTest {
    @Test fun grosseSchienenbelegungErzeugtNurAbrissberechtigteKandidaten() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { f -> f in positionen } }.take(1000)
            .mapIndexed { i, k -> KantenBelegung(k, if (i % 10 == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) }
        val karte = Spielkarte(id = "abriss-last", name = "Abriss", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(kanten = schienen, ecken = listOf(
                EckBelegung(schienen.first().position.anfang, EckGebaeudeTyp.HAUPTBAHNHOF, anna),
                EckBelegung(schienen.last().position.ende, EckGebaeudeTyp.HAUPTBAHNHOF, bernd))))
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")), karte = karte,
            rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val engine = StandardSpielEngine()
        val erwartet = schienen.map { SpielAktion.BelegungAbreissen(anna, KartenOrt.Kante(it.position)) }
            .filter { engine.pruefe(zustand, it).isSuccess }.sortedBy(AktionsAuswertung::aktionsSchluessel)
        var kandidaten = 0
        lateinit var aktionen: List<SpielAktion>
        val dauer = measureNanoTime {
            aktionen = AktionsAuswertung.erlaubteAktionen(zustand, anna) {
                if (it is SpielAktion.BelegungAbreissen && it.ort is KartenOrt.Kante) kandidaten++
                true
            }.aktionen.filter { it is SpielAktion.BelegungAbreissen && it.ort is KartenOrt.Kante }
        }
        assertEquals(erwartet, aktionen)
        assertTrue(aktionen.isNotEmpty())
        assertEquals(1000, karte.belegung.kanten.size)
        println("ABRISS_KANDIDATEN schienen=1000 kandidaten=$kandidaten erlaubt=${aktionen.size} dauer_ms=${dauer / 1e6}")
        assertEquals(erwartet.size, kandidaten)
    }
    @Test fun beideSpielerBehaltenAbrissrechteAnOffenenGeteiltenUndZerstoertenRouten() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val punkte = (0..4).map { KartenEcke(it * 2, 0) }
        val kette = punkte.zipWithNext(KartenKante::zwischen)
        val varianten = listOf(kette, kette + KartenKante.zwischen(punkte[2], KartenEcke(5, 2)),
            (kette + KartenFeld(0, 0, DreieckHaelfte.UNTEN).kanten()).distinct())
        val hexagon = KartenHexagon(radius = 8)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val engine = StandardSpielEngine()
        var zerstörteSchieneAbrissbar = false
        for (linien in varianten) for (statusA in BauwerkZustand.entries)
            for (statusB in BauwerkZustand.entries) for (ruinen in listOf(false, true)) {
                val schienen = linien.mapIndexed { i, k -> KantenBelegung(k,
                    if (ruinen && i % 2 == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) }
                val karte = Spielkarte(id = "abriss-rechte", name = "Rechte", hexagon = hexagon, gelaendefelder = land,
                    belegung = KartenBelegung(kanten = schienen, ecken = listOf(
                        EckBelegung(punkte.first(), EckGebaeudeTyp.HAUPTBAHNHOF, if (statusA == BauwerkZustand.ZERSTOERT) null else anna, statusA),
                        EckBelegung(punkte.last(), EckGebaeudeTyp.HAUPTBAHNHOF, if (statusB == BauwerkZustand.ZERSTOERT) null else bernd, statusB))))
                for (spieler in listOf(anna, bernd)) {
                    val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")), karte = karte,
                        aktiverSpieler = spieler, rundenzähler = 1, zugStatus = ZugStatus(1, spieler, ZugPhase.Epizug,
                            ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
                    val erwartet = schienen.map { SpielAktion.BelegungAbreissen(spieler, KartenOrt.Kante(it.position)) }
                        .filter { engine.pruefe(zustand, it).isSuccess }.sortedBy(AktionsAuswertung::aktionsSchluessel)
                    var kandidaten = 0
                    val bekommen = AktionsAuswertung.erlaubteAktionen(zustand, spieler) {
                        if (it is SpielAktion.BelegungAbreissen && it.ort is KartenOrt.Kante) kandidaten++
                        true
                    }.aktionen.filterIsInstance<SpielAktion.BelegungAbreissen>().filter { it.ort is KartenOrt.Kante }
                    assertEquals("Spieler=$spieler Status=$statusA/$statusB", erwartet, bekommen)
                    assertEquals(erwartet.size, kandidaten)
                    zerstörteSchieneAbrissbar = zerstörteSchieneAbrissbar || bekommen.any {
                        karte.belegung.kantenNachPosition[(it.ort as KartenOrt.Kante).position]?.zustand == BauwerkZustand.ZERSTOERT
                    }
                }
            }
        assertTrue(zerstörteSchieneAbrissbar)
    }

}
