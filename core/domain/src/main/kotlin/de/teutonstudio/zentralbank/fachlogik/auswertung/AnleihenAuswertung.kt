package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.FaelligeVerbindlichkeit
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitArt
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitId

object AnleihenAuswertung {
    fun bankgehalteneAnleihenJeEmittent(zustand: SpielZustand): Map<SpielerId, Int> =
        zustand.bankAnleihen.asSequence()
            .mapNotNull(zustand.anleihen::get)
            .groupingBy(Anleihe::emittent)
            .eachCount()

    fun istGeschaeftsbank(anlage: FeldAnlage): Boolean =
        anlage == FeldAnlage.Geschaeftsbank ||
            (anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil == BauteilTyp.GESCHAEFTSBANK

    private fun nutzbareGeschaeftsbanken(zustand: SpielZustand, spieler: SpielerId): List<KartenFeld> {
        val karte = zustand.karte ?: return emptyList()
        return karte.belegung.felder.asSequence()
            .filter { istGeschaeftsbank(it.anlage) }
            .map { it.position }
            .filter { KartenAuswertung.kontrolliertGeschaeftsbank(karte, it, spieler, zustand.konflikte) }
            .sortedWith(compareBy({ it.zeile }, { it.spalte }, { it.haelfte }))
            .toList()
    }

    internal fun freieBankstandorte(zustand: SpielZustand, spieler: SpielerId): List<KartenFeld> {
        val belegt = zustand.anleiheBankstandorte.values.toHashSet()
        return nutzbareGeschaeftsbanken(zustand, spieler).filterNot(belegt::contains)
    }

    internal fun bankstandorteUebernehmen(zustand: SpielZustand): SpielZustand {
        if (zustand.bankUndOffshoreRegelnAktiv) return zustand
        val belegt = mutableSetOf<KartenFeld>()
        val zuordnung = buildMap {
            zustand.bankAnleihen.mapNotNull(zustand.anleihen::get)
                .sortedWith(compareBy({ it.emissionsRunde }, { it.id.wert }))
                .forEach { anleihe ->
                    nutzbareGeschaeftsbanken(zustand, anleihe.emittent).firstOrNull(belegt::add)?.let {
                        put(anleihe.id, it)
                    }
                }
        }
        return zustand.copy(bankUndOffshoreRegelnAktiv = true, anleiheBankstandorte = zuordnung)
    }

    fun bankModellstufe(runde: Int, emissionsRunde: Int, faelligkeitsRunde: Int): Int {
        if (runde >= faelligkeitsRunde) return 1
        val laufzeit = (faelligkeitsRunde.toLong() - emissionsRunde - 1).coerceAtLeast(1)
        val vergangen = (runde.toLong() - emissionsRunde - 1).coerceAtLeast(0)
        return 3 - (3 * vergangen / laufzeit).toInt().coerceAtMost(2)
    }

    fun freieGeschaeftsbankPlaetze(zustand: SpielZustand, spieler: SpielerId): Int {
        if (zustand.bankUndOffshoreRegelnAktiv) return freieBankstandorte(zustand, spieler).size
        val kapazitaet = nutzbareGeschaeftsbanken(zustand, spieler).size
        val belegt = zustand.anleihen.values.count { anleihe ->
            anleihe.emittent == spieler && besitzer(zustand, anleihe.id) == KontoId.Bank
        }
        return (kapazitaet - belegt).coerceAtLeast(0)
    }

    fun besitzer(
        zustand: SpielZustand,
        anleihe: AnleiheId,
    ): KontoId? {
        if (anleihe in zustand.bankAnleihen) return KontoId.Bank
        return zustand.spieler
            .firstOrNull { spieler -> anleihe in spieler.anleihen }
            ?.let { spieler -> KontoId.Spieler(spieler.id) }
    }

    fun zinszahlung(anleihe: Anleihe): Geld = anleihe.zinsbetrag
        ?: zinszahlung(anleihe.nennwert, anleihe.zinsBasispunkte)

    fun zinszahlung(nennwert: Geld, zinsBasispunkte: Int): Geld =
        (nennwert * zinsBasispunkte).geteiltDurch(10_000)

    fun zinszahlungInRunde(runde: Int, emissionsRunde: Int, faelligkeitsRunde: Int, betrag: Geld): Geld =
        if (istZinsrunde(runde, emissionsRunde, faelligkeitsRunde)) betrag.coerceAtLeast(Geld.NULL) else Geld.NULL

    private fun istZinsrunde(runde: Int, emissionsRunde: Int, faelligkeitsRunde: Int): Boolean =
        runde > emissionsRunde && runde < faelligkeitsRunde

    fun bankAnkaufZulaessig(anleihe: Anleihe, leitzins: Int, marktwert: Geld): Boolean =
        anleihe.zinsBasispunkte > leitzins && anleihe.nennwert * 10 < marktwert

    fun offeneForderung(anleihe: Anleihe): Geld =
        anleihe.nennwert + zinszahlung(anleihe) *
            (anleihe.laufzeitRunden - anleihe.geleisteteZinszahlungen).coerceAtLeast(0)

    fun gesamtschuld(anleihe: Anleihe): Geld =
        anleihe.nennwert + zinszahlung(anleihe) * anleihe.laufzeitRunden

    fun bankgehalteneSchuldensumme(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): Geld = zustand.anleihen.values
        .filter { anleihe ->
            anleihe.emittent == spieler && anleihe.id in zustand.bankAnleihen
        }
        .fold(Geld.NULL) { summe, anleihe -> summe + gesamtschuld(anleihe) }

    fun faelligeVerbindlichkeiten(
        zustand: SpielZustand,
        schuldner: SpielerId,
        zugId: Long,
    ): List<FaelligeVerbindlichkeit> = zustand.anleihen.values
        .asSequence()
        .filter { anleihe -> anleihe.emittent == schuldner }
        .mapNotNull { anleihe ->
            val empfaenger = besitzer(zustand, anleihe.id) ?: return@mapNotNull null
            if (empfaenger == KontoId.Spieler(schuldner)) return@mapNotNull null
            val art = when {
                zustand.rundenzähler == anleihe.faelligkeitsRunde ->
                    VerbindlichkeitArt.RUECKKAUF
                istZinsrunde(zustand.rundenzähler, anleihe.emissionsRunde, anleihe.faelligkeitsRunde) ->
                    VerbindlichkeitArt.UNVERMOEGEN
                else -> return@mapNotNull null
            }
            FaelligeVerbindlichkeit(
                id = VerbindlichkeitId(anleihe.id, zugId, art),
                schuldner = schuldner,
                empfaenger = empfaenger,
                betrag = if (art == VerbindlichkeitArt.RUECKKAUF) {
                    anleihe.nennwert
                } else {
                    zinszahlung(anleihe)
                },
            )
        }
        .filter { verbindlichkeit -> verbindlichkeit.betrag > Geld.NULL }
        .sortedWith(
            compareBy<FaelligeVerbindlichkeit> { it.id.art }
                .thenBy { it.id.anleihe.wert },
        )
        .toList()
}
