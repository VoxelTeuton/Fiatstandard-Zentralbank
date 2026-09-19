package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp

object MarktAuswertung {
    fun aktuellerPreis(
        zustand: SpielZustand,
        rohstoff: Rohstoff,
    ): Geld = zustand.marktpreise[rohstoff] ?: Geld.NULL

    fun bauteilMarktwert(
        zustand: SpielZustand,
        bauteil: BauteilTyp,
    ): Geld = bauteil.kosten.entries.fold(Geld.NULL) { summe, (rohstoff, menge) ->
        summe + aktuellerPreis(zustand, rohstoff) * menge
    }

    fun spielerMarktwert(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): Geld {
        require(zustand.spieler.any { kandidat -> kandidat.id == spieler }) {
            "Unbekannter Spieler: ${spieler.wert}"
        }
        val kartenwert = zustand.karte?.let { karte ->
            val verwaltung = karte.belegung.ecken.filter {
                it.besitzer == spieler && it.zustand != BauwerkZustand.ZERSTOERT
            }
                .fold(Geld.NULL) { summe, standort ->
                    val typ = when (standort.typ) {
                        de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF
                        de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
                        de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
                        de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
                        de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
                    }
                    summe + bauteilMarktwert(zustand, typ)
                }
            val schienen = karte.belegung.kanten.count {
                it.erbautVon == spieler && it.zustand != BauwerkZustand.ZERSTOERT
            }
            val fracht = karte.belegung.seewege.count { it.besitzer == spieler }
            val einheiten = karte.belegung.kriegseinheiten.filter { it.besitzer == spieler }
                .fold(Geld.NULL) { summe, einheit ->
                    val kosten = when (einheit.typ) {
                        de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp.PANZER ->
                            mapOf(Rohstoff.STAHL to 3, Rohstoff.DIESEL to 2)
                        de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp.KRIEGSSCHIFF ->
                            mapOf(Rohstoff.STAHL to 3, Rohstoff.SCHWEROEL to 2)
                    }
                    summe + kosten.entries.fold(Geld.NULL) { teil, (rohstoff, menge) ->
                        teil + aktuellerPreis(zustand, rohstoff) * menge
                    }
                }
            val wirtschaft = karte.belegung.felder
                .filter { it.zustand != AnlagenZustand.ZERSTOERT }
                .fold(Geld.NULL) { summe, feld ->
                    val nutzer = KartenAuswertung.angeschlosseneSpieler(
                        karte,
                        feld.position,
                        zustand.konflikte,
                    ).sortedBy { it.wert }
                    if (spieler !in nutzer || nutzer.isEmpty()) return@fold summe
                    val typ = when (val anlage = feld.anlage) {
                        FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK
                        is FeldAnlage.Wirtschaftsregion -> anlage.bauteil
                        is FeldAnlage.Abbaueinheit -> BauteilTyp.entries.firstOrNull {
                            it.produktionsArt == de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsArt.ABBAU &&
                                it.ertrag.containsKey(anlage.rohstoff)
                        } ?: BauteilTyp.GESCHAEFTSBANK
                    }
                    summe + bauteilMarktwert(zustand, typ).geteiltDurch(nutzer.size)
                }
            verwaltung +
                bauteilMarktwert(zustand, BauteilTyp.EISENBAHNLINIE) * schienen +
                bauteilMarktwert(zustand, BauteilTyp.FRACHTSCHIFF) * fracht +
                einheiten + wirtschaft
        } ?: Geld.NULL
        return kartenwert
    }
}
