package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BaukandidatenAufbauLastTest {
    @Test fun grosseKarteOhneBaumittelErzeugtKeineUnbezahlbarenBaukandidaten() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val hq = land.first().position.ecken().first()
        val karte = Spielkarte(id = "bauaufbau", name = "Bauaufbau", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(ecken = listOf(EckBelegung(hq, EckGebaeudeTyp.HAUPTBAHNHOF, anna))))
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")), karte = karte,
            rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        var kandidaten = 0
        lateinit var aktionen: List<SpielAktion>
        val dauer = measureNanoTime {
            aktionen = AktionsAuswertung.erlaubteAktionen(zustand, anna) { kandidaten++; true }.aktionen
        }
        val engine = StandardSpielEngine()
        val erwartet = listOf(SpielAktion.BelegungAbreissen(anna, KartenOrt.Ecke(hq)), SpielAktion.ZugBeenden,
            SpielAktion.KriegErklaeren(anna, bernd)).filter { engine.pruefe(zustand, it).isSuccess }
            .sortedBy(AktionsAuswertung::aktionsSchluessel)
        assertEquals(erwartet, aktionen)
        assertTrue(aktionen.isNotEmpty())
        println("BAUKANDIDATEN_AUFBAU land=6144 rohstoffe=0 kandidaten=$kandidaten erlaubte_aktionen=${aktionen.size} dauer_ms=${dauer / 1e6}")
        assertTrue("$kandidaten Kandidaten ohne Baumittel", kandidaten <= 10)
    }
    @Test fun finanzierbareSeewegeBehaltenBeideRichtungenUndKapazitaetspruefung() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val grund = Spielkarte(id = "seeaufbau", name = "Seeaufbau", hexagon = KartenHexagon(radius = 3))
        val kante = grund.wasserKanten().first()
        val enden = listOf(kante.anfang, kante.ende).sorted()
        val haefen = enden.map { EckBelegung(it, EckGebaeudeTyp.HAFEN, anna) }
        val kandidaten = FrachtRichtung.entries.map { SpielAktion.SeewegEinrichten(anna, enden[0], enden[1], it) }
        val engine = StandardSpielEngine()
        var beideErhalten = false
        for (stahl in listOf(0, 1, 2, 10)) for (bereitsBelegt in listOf(false, true)) {
            val seewege = if (bereitsBelegt) listOf(SeewegBelegung("seeweg-1", enden[0], enden[1], anna, FrachtRichtung.A_NACH_B)) else emptyList()
            val karte = grund.copy(belegung = KartenBelegung(ecken = haefen, seewege = seewege))
            val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.STAHL to stahl),
                bauteile = mapOf(BauteilTyp.HAFEN to 2, BauteilTyp.FRACHTSCHIFF to seewege.size)), Spieler(bernd, "Bernd")),
                karte = karte, rundenzähler = 1, naechsteSeewegNummer = 2,
                zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
            val erwartet = kandidaten.filter { engine.pruefe(zustand, it).isSuccess }.sortedBy(AktionsAuswertung::aktionsSchluessel)
            val bekommen = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen.filterIsInstance<SpielAktion.SeewegEinrichten>()
            assertEquals("Stahl=$stahl Vorhanden=$bereitsBelegt", erwartet, bekommen)
            if (stahl >= 2 && !bereitsBelegt) { assertEquals(2, bekommen.size); beideErhalten = true }
            if (bereitsBelegt) assertTrue(bekommen.isEmpty())
        }
        assertTrue(beideErhalten)
    }

}
