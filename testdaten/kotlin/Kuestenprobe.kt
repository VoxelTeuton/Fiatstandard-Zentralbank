package de.teutonstudio.zentralbank.testdaten

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Halbinsel mit freier Westküste, ein Gleis vom Hauptbahnhof zum Osthafen. */
object Kuestenprobe {
    val bruno = SpielerId("Bruno")
    val clara = SpielerId("Clara")
    val ost = KartenEcke(0, 0)
    val west = KartenEcke(-8, 0)
    val hbf = KartenEcke(4, -8)
    val wasserOel = KartenFeld(2, 0, DreieckHaelfte.UNTEN)

    fun mitWasseroel(schiff: Boolean = true): SpielZustand {
        val s = start(stahl = 2, schiff = schiff)
        val lager = s.spieler.first().rohstoffe + (Rohstoff.BRETTER to 3)
        return s.copy(
            zonenwirtschaftAktiv = true, bankUndOffshoreRegelnAktiv = true,
            spieler = s.spieler.map { if (it.id == bruno) it.copy(rohstoffe = lager) else it },
            karte = requireNotNull(s.karte).copy(vorkommen = listOf(RohstoffVorkommen(wasserOel, VorkommensArt.WASSEROEL))),
        )
    }

    val bau = SpielAktion.EckGebaeudeBauen(bruno, west, EckGebaeudeTyp.HAFEN, Seeanschluss(ost, "frachter-1"))
    val angebot = SpielAktion.HandelsangebotErstellen(bruno, clara, geforderteRohstoffe = mapOf(Rohstoff.STAHL to 2),
        angebotenerGeldbetrag = Geld.mark(20), kuerzel = "B")
    val annahme = SpielAktion.HandelsangebotAnnehmen(clara, HandelsAngebotId(3), kuerzel = "C")

    fun start(stahl: Int = 0, schiff: Boolean = true): SpielZustand {
        val hexagon = KartenHexagon(radius = 6)
        val gleise = (0..4).map { KartenEcke(it, -2 * it) }.zipWithNext { a, b ->
            KantenBelegung(KartenKante.zwischen(a, b), erbautVon = bruno)
        }
        val karte = Spielkarte(id = "kueste", name = "Hafenprobe", hexagon = hexagon,
            gelaendefelder = hexagon.felder().filter { it.zeile < 0 }.map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, bruno),
                EckBelegung(ost, EckGebaeudeTyp.HAFEN, bruno)), kanten = gleise))
        return SpielZustand(
            spieler = listOf(
                Spieler(bruno, bruno.wert, geldkonto = Geld.mark(91),
                    rohstoffe = mapOf(Rohstoff.BRETTER to 2, Rohstoff.ZIEGEL to 4, Rohstoff.STAHL to stahl).filterValues { it > 0 },
                    bauteile = mapOf(BauteilTyp.HAFEN to 1, BauteilTyp.FRACHTSCHIFF to if (schiff) 1 else 0)),
                Spieler(clara, clara.wert, rohstoffe = mapOf(Rohstoff.STAHL to 2)),
                Spieler(SpielerId("Anna"), "Anna"),
            ),
            karte = karte, rundenzähler = 12, dualzugRegelnAktiv = true,
            zugStatus = ZugStatus(34, bruno, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            flotte = if (schiff) listOf(Frachter("frachter-1", bruno, ost)) else emptyList(),
            naechsteAngebotsNummer = 3, naechsteSeewegNummer = if (schiff) 2 else 1,
        ).neuesRegelprofil()
    }
}
