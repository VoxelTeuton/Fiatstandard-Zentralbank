package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class BotSkeptikerStartTest {
    @Test fun sechsFestgelegteAnlagenWerdenAufJederVorlagePlatziert() {
        val basis = Json { classDiscriminator = "art"; ignoreUnknownKeys = true }
            .decodeFromString<SpielZustand>(requireNotNull(
                javaClass.getResource("/bot/begrenzte-vorkommen.json")).readText())
        val ausstattung = mapOf(
            BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.BAHNHOF to 1,
            BauteilTyp.EISENBAHNLINIE to 6, BauteilTyp.VIEHHOF to 1,
            BauteilTyp.LEHMINE to 1, BauteilTyp.FOERSTER to 1,
            BauteilTyp.BOHRTURM to 1, BauteilTyp.KOHLEMINE to 1, BauteilTyp.EISENMINE to 1)
        for (datei in KartenRessourcen.vorlagenDateien) {
            val start = basis.copy(
                karte = KartenRessourcen.vorlage(datei).alsSpielkarte(),
                spieler = basis.spieler.mapIndexed { index, p ->
                    if (index == 0) p.copy(name = "Skeptiker", botProfil = BotProfil.VORSICHTIG)
                    else p.copy(steuerung = SpielerSteuerung.MENSCH)
                },
                rundeNullRestbestand = basis.spieler.associate { it.id to ausstattung })
            val sitzung = SpielSitzung(start)
            val bots = BotKoordinator(sitzung)
            repeat(14) { schritt ->
                assertTrue("$datei Schritt $schritt: ${sitzung.botFortschritt.meldung}", bots.schritt())
            }
            assertEquals(datei, start.spieler[1].id, sitzung.zustand.aktiverSpieler)
            assertFalse(datei, sitzung.botFortschritt.pausiert)
            val karte = requireNotNull(sitzung.zustand.karte)
            assertEquals(datei, 2, karte.belegung.ecken.size)
            assertEquals(datei, 6, karte.belegung.kanten.size)
            assertEquals(datei, ausstattung.filterKeys { it.art == BauteilArt.WIRTSCHAFTSREGION },
                karte.belegung.felder.map { (it.anlage as FeldAnlage.Wirtschaftsregion).bauteil }
                    .groupingBy { it }.eachCount())
        }
    }
}
