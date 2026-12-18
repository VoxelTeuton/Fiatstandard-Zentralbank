package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*

data class SachwertBewertung(val bekannterWert: Geld, val fehlendePreise: Set<Rohstoff>) {
    val vollstaendig: Boolean get() = fehlendePreise.isEmpty()
}

object MarktAuswertung {
    fun schienenerstattung(zustand: SpielZustand): Geld =
        (bauteilMarktwert(zustand, BauteilTyp.EISENBAHNLINIE) * 3).geteiltDurch(5)

    fun bewertungsKosten(bauteil: BauteilTyp): Map<Rohstoff, Int> {
        val grund = when (bauteil) {
            BauteilTyp.GROSSBAHNHOF -> BauteilTyp.BAHNHOF.kosten
            BauteilTyp.GROSSHAFEN -> BauteilTyp.HAFEN.kosten
            else -> emptyMap()
        }
        return (grund.keys + bauteil.kosten.keys).associateWith {
            grund.getOrDefault(it, 0) + bauteil.kosten.getOrDefault(it, 0)
        }
    }

    /** Unbekannte Teilwerte tragen nichts zur beleihbaren, bekannten Summe bei. */
    fun bauteilBewertbar(zustand: SpielZustand, typ: BauteilTyp): Boolean =
        bewertungsKosten(typ).keys.all { zustand.marktpreise[it]?.let { p -> p > Geld.NULL } == true }

    fun aktuellerPreis(
        zustand: SpielZustand,
        rohstoff: Rohstoff,
    ): Geld? = zustand.marktpreise[rohstoff]?.takeIf { it > Geld.NULL }

    /** Der gesamte Bestand zählt, auch wenn ein Teil noch über der Lagerkapazität liegt. */
    fun lagerBewertung(bestand: Map<Rohstoff, Int>, marktpreise: Map<Rohstoff, Geld>): SachwertBewertung {
        var wert = Geld.NULL
        val fehlend = mutableSetOf<Rohstoff>()
        for ((ware, menge) in bestand) {
            if (menge <= 0) continue
            val preis = marktpreise[ware]
            if (preis == null || preis <= Geld.NULL) fehlend += ware
            else wert += preis * menge
        }
        return SachwertBewertung(wert, fehlend)
    }

    fun bauteilMarktwert(
        zustand: SpielZustand,
        bauteil: BauteilTyp,
    ): Geld = if (!bauteilBewertbar(zustand, bauteil)) Geld.NULL else
        bewertungsKosten(bauteil).entries.fold(Geld.NULL) { summe, (rohstoff, menge) ->
            summe + requireNotNull(aktuellerPreis(zustand, rohstoff)) * menge
        }

    internal fun gemeinsameAnschluesse(zustand: SpielZustand): (Spielkarte, KartenFeld) -> Set<SpielerId> {
        val auswertung by lazy(LazyThreadSafetyMode.NONE) {
            KartenAuswertung.feldAnlagenAuswertung(requireNotNull(zustand.karte), zustand.konflikte)
        }
        return { _, feld -> auswertung.getValue(feld).anschlussStaerken.keys }
    }

    fun spielerBewertung(zustand: SpielZustand, spieler: SpielerId): SachwertBewertung =
        spielerBewertung(zustand, spieler, gemeinsameAnschluesse(zustand))

    // Der Aufrufer verwendet die Auswertung desselben unveränderlichen Snapshots.
    internal fun spielerBewertung(
        zustand: SpielZustand,
        spieler: SpielerId,
        auswertung: Map<KartenFeld, FeldAnlagenAuswertung>,
    ): SachwertBewertung = spielerBewertung(zustand, spieler) { _, feld ->
        auswertung.getValue(feld).anschlussStaerken.keys
    }

    internal fun spielerBewertung(
        zustand: SpielZustand,
        spieler: SpielerId,
        angeschlosseneSpieler: (Spielkarte, KartenFeld) -> Set<SpielerId>,
    ): SachwertBewertung {
        val karte = zustand.karte ?: return SachwertBewertung(Geld.NULL, emptySet())
        val benoetigt = mutableSetOf<Rohstoff>()
        fun kosten(typ: BauteilTyp) { benoetigt += bewertungsKosten(typ).keys }
        karte.belegung.ecken.filter { it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT }.forEach {
            kosten(when (it.typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF
                EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
                EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
                EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
                EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
            })
        }
        if (spieler in karte.belegung.intakteSchienenJeErbauer) kosten(BauteilTyp.EISENBAHNLINIE)
        if (zustand.flotte.any { it.besitzer == spieler } || karte.belegung.seewege.any { it.besitzer == spieler }) kosten(BauteilTyp.FRACHTSCHIFF)
        karte.belegung.kriegseinheiten.filter { it.besitzer == spieler }.forEach {
            benoetigt += Rohstoff.STAHL
            benoetigt += if (it.typ == KriegsEinheitTyp.PANZER) Rohstoff.DIESEL else Rohstoff.SCHWEROEL
        }
        if (karte.belegung.felder.any { it.zustand == AnlagenZustand.AKTIV &&
            spieler in angeschlosseneSpieler(karte, it.position) }) kosten(BauteilTyp.GESCHAEFTSBANK)
        return SachwertBewertung(spielerMarktwert(zustand, spieler, angeschlosseneSpieler), benoetigt.filter { aktuellerPreis(zustand, it) == null }.toSet())
    }

    fun spielerMarktwert(zustand: SpielZustand, spieler: SpielerId): Geld =
        spielerMarktwert(zustand, spieler, gemeinsameAnschluesse(zustand))

    internal fun spielerMarktwert(
        zustand: SpielZustand,
        spieler: SpielerId,
        angeschlosseneSpieler: (Spielkarte, KartenFeld) -> Set<SpielerId>,
    ): Geld {
        require(zustand.spieler.any { kandidat -> kandidat.id == spieler }) {
            "Unbekannter Spieler: ${spieler.wert}"
        }
        val kartenwert = zustand.karte?.let { karte ->
            val verwaltung = karte.belegung.ecken.filter {
                it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT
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
            val schienen = karte.belegung.intakteSchienenJeErbauer.getOrDefault(spieler, 0)
            val fracht = if (zustand.mk3) zustand.flotte.count { it.besitzer == spieler } else karte.belegung.seewege.count { it.besitzer == spieler }
            val einheiten = karte.belegung.kriegseinheiten.filter { it.besitzer == spieler }
                .fold(Geld.NULL) { summe, einheit ->
                    val kosten = when (einheit.typ) {
                        de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp.PANZER ->
                            mapOf(Rohstoff.STAHL to 3, Rohstoff.DIESEL to 2)
                        de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp.KRIEGSSCHIFF ->
                            mapOf(Rohstoff.STAHL to 3, Rohstoff.SCHWEROEL to 2)
                    }
                    summe + (if (kosten.keys.any { aktuellerPreis(zustand, it) == null }) Geld.NULL else kosten.entries.fold(Geld.NULL) { teil, (rohstoff, menge) ->
                        teil + requireNotNull(aktuellerPreis(zustand, rohstoff)) * menge
                    })
                }
            val wirtschaft = karte.belegung.felder
                .filter { it.zustand == AnlagenZustand.AKTIV }
                .fold(Geld.NULL) { summe, feld ->
                    val nutzer = angeschlosseneSpieler(karte, feld.position).sortedBy { it.wert }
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
