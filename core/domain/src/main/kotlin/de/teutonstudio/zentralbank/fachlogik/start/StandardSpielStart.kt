package de.teutonstudio.zentralbank.fachlogik.start

import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.GelaendeFeld
import de.teutonstudio.zentralbank.fachlogik.modell.GelaendeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.RohstoffVorkommen
import de.teutonstudio.zentralbank.fachlogik.modell.Spezialfeld
import de.teutonstudio.zentralbank.fachlogik.modell.SpezialfeldTyp
import de.teutonstudio.zentralbank.fachlogik.modell.VorkommensArt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.felder
import de.teutonstudio.zentralbank.fachlogik.technik.bodenModulo

/**
 * Plattformneutraler Startzustand für lokale Clients und reproduzierbare Tests.
 * Android und Browser können denselben Zustand an dieselbe [de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine]
 * übergeben; Darstellung und Persistenz bleiben plattformspezifisch.
 */
fun erstelleStandardSpiel(
    spielerNamen: List<String>,
    seed: Long = 0L,
): SpielZustand {
    val namen = spielerNamen.map(String::trim).filter(String::isNotBlank)
    require(namen.size in 3..7) { "Ein Spiel benötigt drei bis sieben Spieler." }
    require(namen.distinct().size == namen.size) { "Spielernamen müssen eindeutig sein." }

    val ids = namen.indices.map { SpielerId("spieler-${it + 1}") }
    val hexagon = KartenHexagon(radius = maxOf(5, namen.size + 1))
    val felder = hexagon.felder()
    val startBauteile = mapOf(
        BauteilTyp.HAUPTBAHNHOF to 1,
        BauteilTyp.EISENBAHNLINIE to 9,
    )
    // Die vollständig mit Land gefüllte Standardkarte hat keine natürliche Küste.
    val teiche = listOf(KartenEcke(0, 0), KartenEcke(6, 0), KartenEcke(-6, 0),
        KartenEcke(3, 6), KartenEcke(-3, 6), KartenEcke(3, -6), KartenEcke(-3, -6))
        .map { Spezialfeld(SpezialfeldTyp.TEICH, it) }
    val teichfelder = teiche.flatMap { it.positionen }.toSet()
    val gelaende = felder.mapIndexed { index, feld ->
        GelaendeFeld(feld, GelaendeTyp.entries[bodenModulo(seed + index, GelaendeTyp.entries.size)])
    }
    val karte = Spielkarte(
        id = "standard-$seed",
        name = "Fiatstandard – Standardkarte",
        hexagon = hexagon,
        gelaendefelder = gelaende,
        spezialfelder = teiche,
        vorkommen = gelaende.filter { it.gelaende == GelaendeTyp.GEBIRGE && it.position !in teichfelder }
            .map { RohstoffVorkommen(it.position, VorkommensArt.KOHLE) },
        belegung = KartenBelegung(),
    )

    return SpielZustand(
        dualzugRegelnAktiv = true,
        zonenwirtschaftAktiv = true,
        bankUndOffshoreRegelnAktiv = true,
        lagerwirtschaft = de.teutonstudio.zentralbank.fachlogik.modell.Lagerwirtschaft(),
        spieler = namen.mapIndexed { index, name ->
            Spieler(
                id = ids[index],
                name = name,
                rohstoffe = mapOf(Rohstoff.NAHRUNG to 6, Rohstoff.KOHLE to 6),
                geldkonto = Geld.mark(100),
                bauteile = startBauteile,
                spielstil = SpielerStil.entries[index % SpielerStil.entries.size],
            )
        },
        karte = karte,
        spielabschnitt = Spielabschnitt.RUNDE_NULL,
        rundeNullRestbestand = ids.associateWith { startBauteile },
        rundeNullFreieWirtschaftseinheiten = ids.associateWith { SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN },
        bankkonto = Geld.NULL,
        auslandskonto = Geld.NULL,
        warenkorb = Rohstoff.entries.associateWith { 1 },
        marktpreise = emptyMap(),
        leitzins = Basispunkte.prozent(2),
    ).neuesRegelprofil()
}
