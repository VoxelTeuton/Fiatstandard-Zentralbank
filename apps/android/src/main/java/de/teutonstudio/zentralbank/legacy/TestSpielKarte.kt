/* LEGACY-TESTDATEN: Die Geografie stammt trotzdem aus dem gemeinsamen Kartenkatalog. */
package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.modell.*

private fun baueTestSpielEuropaKarte(): Spielkarte {
    val vorlage = KartenRessourcen.vorlage("europa-5-kontinental.json")
    val land = vorlage.landNachPosition.keys
    val kandidaten = land.flatMap { it.ecken() }.distinct().sorted()
        .filter { ecke -> angrenzendeFelder(ecke).all { it in land } }
    val standorte = mutableListOf<KartenEcke>()
    repeat(testSpielerNamen.size) {
        val naechster = kandidaten.filter { it !in standorte }.maxBy { kandidat ->
            standorte.minOfOrNull { bisher ->
                val dx = kandidat.x.toLong() - bisher.x
                val dy = kandidat.y.toLong() - bisher.y
                dx * dx + dy * dy
            } ?: 0L
        }
        standorte += naechster
    }
    return vorlage.alsSpielkarte("testspiel-europa-5-kontinental").copy(
        name = "Testspiel – Europa / Eurasien – Kontinental",
        belegung = KartenBelegung(ecken = testSpielerNamen.zip(standorte) { name, ort ->
            EckBelegung(position = ort, typ = EckGebaeudeTyp.HAUPTBAHNHOF,
                besitzer = SpielerId(name), gebautInRunde = 0)
        }),
    )
}

internal val testSpielKarte = baueTestSpielEuropaKarte()
