package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheZeichnung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.FaelligeVerbindlichkeit
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitArt
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitId

object AnleihenAuswertung {
    /** Vollständige Prüfung am unveränderten Vorschauzustand, ohne eine Zeichnung zu speichern. */
    fun pruefeEntwurf(zustand: SpielZustand, aktion: SpielAktion): Result<Unit> =
        de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
            .pruefe(zustand, aktion.zurAnleihePruefung(zustand))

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

    @kotlinx.serialization.Serializable
    data class Bankangebot(
        val standort: KartenFeld,
        val maxLaufzeit: Int,
        val plaetze: Int,
        val belegt: Int,
        val spieler: SpielerId,
        val anschluss: EckBelegung?,
    ) {
        val frei: Int get() = (plaetze - belegt).coerceAtLeast(0)
    }

    /** Die Laufzeit und der Ringbonus sind unabhängige Maxima. Jede Filiale teilt ihre Plätze
     * über alle Emittenten. Wegfallende Anschlüsse ändern niemals den gehaltenen Bestand. */
    fun bankangebote(zustand: SpielZustand, spieler: SpielerId): List<Bankangebot> {
        val karte = zustand.karteMitHandelswegen() ?: return emptyList()
        val banken = karte.belegung.felder.asSequence()
            .filter { it.zustand != AnlagenZustand.ZERSTOERT && istGeschaeftsbank(it.anlage) }
            .map { it.position }.toHashSet()
        if (banken.isEmpty()) return emptyList()
        val belegt = zustand.anleiheBankstandorte.values.groupingBy { it }.eachCount()
        val angebote = mutableMapOf<KartenFeld, Bankangebot>()
        val anschlussFaktoren = mutableMapOf<KartenFeld, Int>()
        val historisch = zustand.entwurf?.historischeGleisnutzung == true
        KartenAuswertung.fuerJedenAnschluss(karte, spieler, zustand.konflikte,
            belagertenHauptbahnhofAlsNetzknotenNutzen = true, historischeGleisnutzung = historisch) { feld, gebaeude, faktor ->
            if (feld !in banken) return@fuerJedenAnschluss
            val laufzeit = when (gebaeude?.typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> 15
                EckGebaeudeTyp.GROSSBAHNHOF, EckGebaeudeTyp.GROSSHAFEN -> 8
                EckGebaeudeTyp.BAHNHOF, EckGebaeudeTyp.HAFEN -> 5
                null -> if (historisch) 3 else 2
            }
            val bisher = angebote[feld]
            // Bei gleicher Laufzeit entscheiden der bessere Ring und dann die Kartenposition.
            val bisherigerFaktor = anschlussFaktoren[feld] ?: 0
            val plaetze = maxOf(faktor, bisher?.plaetze ?: 0)
            if (bisher == null || laufzeit > bisher.maxLaufzeit || laufzeit == bisher.maxLaufzeit &&
                (faktor > bisherigerFaktor || faktor == bisherigerFaktor &&
                    compareValues(gebaeude?.position, bisher.anschluss?.position) < 0)) {
                angebote[feld] = Bankangebot(feld, laufzeit, plaetze, belegt[feld] ?: 0, spieler, gebaeude)
                anschlussFaktoren[feld] = faktor
            } else if (plaetze > bisher.plaetze) {
                angebote[feld] = bisher.copy(plaetze = plaetze)
            }
        }
        // Kurze Anleihen belegen nach Möglichkeit keine Plätze für längere Laufzeiten.
        return angebote.values.sortedWith(compareBy({ it.maxLaufzeit }, { it.standort.zeile },
            { it.standort.spalte }, { it.standort.haelfte }))
    }

    /** Eine geteilte Filiale kann für jeden Spieler einen anderen Anschluss haben. */
    fun alleBankangebote(zustand: SpielZustand): List<Bankangebot> =
        zustand.spieler.flatMap { bankangebote(zustand, it.id) }

    /** Auch der Wegfall der offenen Zahlung kann eine Finanzierung ermöglichen. */
    fun finanziertPflichten(zustand: SpielZustand, id: AnleiheId, nennwert: Geld): Boolean {
        val alt = zustand.anleihen[id] ?: return false
        if (nennwert > alt.nennwert) return true
        val prozug = zustand.zugStatus?.prozug ?: return false
        return prozug.verbindlichkeiten.any {
            it.id.anleihe == id && it.id !in prozug.beglicheneVerbindlichkeiten &&
                (it.id.art == VerbindlichkeitArt.RUECKKAUF ||
                    it.empfaenger == KontoId.Bank && it.betrag > alt.nennwert - nennwert)
        }
    }

    /** Beim Ersetzen einer Anleihe wird ihr bisheriger Platz wiederverwendet. */
    fun laufzeitBeiAbloesung(angebote: List<Bankangebot>, standort: KartenFeld?): Int =
        angebote.filter { it.kannBelegen(standort) }.maxOfOrNull { it.maxLaufzeit } ?: 0

    private fun Bankangebot.kannBelegen(bisher: KartenFeld?): Boolean =
        if (bisher == null) frei > 0 else standort == bisher && belegt <= plaetze

    internal fun bankplatz(
        zustand: SpielZustand,
        anleihe: Anleihe,
        bisherigerStandort: KartenFeld? = null,
    ): KartenFeld {
        val frei = bankangebote(zustand, anleihe.emittent).filter { it.kannBelegen(bisherigerStandort) }
        require(frei.isNotEmpty()) { "Kein freier Geschäftsbankplatz mit aktivem Anschluss." }
        return requireNotNull(frei.firstOrNull { it.maxLaufzeit >= anleihe.laufzeitRunden }) {
            "Die verfügbaren Geschäftsbankplätze erlauben höchstens ${frei.maxOf { it.maxLaufzeit }} Runden Laufzeit."
        }.standort
    }

    /** Ursprüngliche Einzelbelegung beim Wiedergeben älterer Käufe. */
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
        if (zustand.bankUndOffshoreRegelnAktiv) return bankangebote(zustand, spieler).sumOf { it.frei }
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

    /** Nur neue Konditionen aufrunden. Altverträge ohne Betrag behalten ihre bisherige Berechnung. */
    fun zinsAufCent(nennwert: Geld, basispunkte: Int): Geld {
        require(nennwert >= Geld.NULL && basispunkte >= 0)
        return (nennwert * basispunkte + Geld.cent(9999)).geteiltDurch(10_000)
    }

    fun zinsInBasispunkten(nennwert: Geld, betrag: Geld): Int {
        require(nennwert > Geld.NULL && betrag >= Geld.NULL)
        return (betrag.centWert * 10_000.toBigInteger() / nennwert.centWert).intValueExact()
    }

    fun pruefeBankgrenzen(marktwert: Geld, leitzins: Int, nennwert: Geld, basispunkte: Int) {
        require(basispunkte >= leitzins) { "Der Anleihezins darf den Leitzins nicht unterschreiten." }
        val grenze = marktwert.geteiltDurch(10)
        require(grenze > Geld.NULL && nennwert <= grenze) {
            "Die Bankanleihe überschreitet die Einzelgrenze von Marktwert / 10 (${grenze.zuMarkString()})."
        }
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

/** Die Aktionsauswahl und die Suche nach einer möglichen Umschuldung prüfen noch
 * ununterzeichnete Entwürfe. Diese Kopie bleibt in der Simulation und wird niemals
 * als Aktion zurückgegeben, im Zugplan abgelegt oder über das Netzwerk versandt. */
internal fun SpielAktion.zurAnleihePruefung(zustand: SpielZustand): SpielAktion = when (this) {
    is SpielAktion.AnleiheEmittieren -> copy(zeichnung = AnleiheZeichnung("Vorschau", AnleiheUnterschriften(
        "Vorschau", if (erwerber == KontoId.Bank) AnleiheUnterschriften.BANK else "Vorschau")))
    is SpielAktion.AnleiheAufstocken -> if (
        zustand.mk3 || !zustand.anleihen[this.alteAnleihe]?.emittentenZeichen.isNullOrBlank()
    ) this.copy(zeichnung = AnleiheZeichnung("Vorschau", AnleiheUnterschriften("Vorschau",
        if (this.alteAnleihe in zustand.bankAnleihen) AnleiheUnterschriften.BANK else "Vorschau"
    ))) else this
    is SpielAktion.AnleihenangebotErstellen -> this.copy(verkaeuferZeichen = "Vorschau")
    is SpielAktion.AnleihenangebotAnnehmen -> if (zustand.anleihenAngebote.any {
        it.id == this.angebot && it.verkaeuferZeichen.isNotBlank()
    }) this.copy(kaeuferZeichen = "Vorschau") else this
    is SpielAktion.AnleiheFreiwilligZurueckkaufen -> if (
        zustand.mk3 || !zustand.anleihen[this.anleihe]?.emittentenZeichen.isNullOrBlank()
    ) this.copy(unterschriften = AnleiheUnterschriften(
        if (this.anleihe in zustand.bankAnleihen) AnleiheUnterschriften.BANK else "Vorschau",
        "Vorschau",
    )) else this
    else -> this
}
