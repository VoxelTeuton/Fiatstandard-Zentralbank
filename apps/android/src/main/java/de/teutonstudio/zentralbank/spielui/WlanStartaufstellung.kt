package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Nur die für Runde 0 sichtbaren Daten bilden die unverbindliche lokale Bauvorschau. */
internal fun SpielBeobachtung.alsStartbauzustand(): SpielZustand? {
    val start = startaufstellung ?: return null
    val karte = karte ?: return null
    return SpielZustand(
        spieler = spieler.map { Spieler(it.id, it.name) },
        karte = Spielkarte(
            id = karte.id,
            name = karte.name,
            formatVersion = start.kartenFormatVersion,
            hexagon = karte.hexagon,
            ausrichtung = karte.ausrichtung,
            gelaendefelder = karte.gelaendefelder,
            spezialfelder = karte.spezialfelder,
            vorkommen = karte.vorkommen,
            belegung = KartenBelegung(
                ecken = karte.eckBauwerke.map { EckBelegung(it.position, it.typ, it.besitzer, it.zustand) },
                kanten = karte.handelslinien.map { KantenBelegung(it.position, it.zustand, erbautVon = it.erbautVon) },
                felder = karte.feldAnlagen.map { FeldBelegung(it.position, it.anlage, it.zustand) },
            ),
        ),
        spielabschnitt = Spielabschnitt.RUNDE_NULL,
        aktiverSpieler = betrachtenderSpieler,
        rundeNullRestbestand = start.restbestand,
        rundeNullFreieWirtschaftseinheiten = start.freieWirtschaftseinheiten,
    )
}
