package de.teutonstudio.zentralbank.fachlogik.beobachtung

import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.Serializable

/** Nur die für die eigene Finanzierung benötigten Daten, auch im WLAN. */
@Serializable
data class Finanzierung(
    val freieAltplaetze: Int?,
    val zahlungen: List<FaelligeVerbindlichkeit>,
    val vorgemerkt: Boolean,
    val einzelzug: Boolean,
    val handelMoeglich: Boolean,
) {
    companion object {
        fun fuer(stand: SpielZustand, spieler: SpielerId): Finanzierung {
            val zug = stand.zugStatus
            val pflicht = zug?.prozug
            return Finanzierung(
                if (stand.bankUndOffshoreRegelnAktiv) null else AnleihenAuswertung.freieGeschaeftsbankPlaetze(stand, spieler),
                pflicht?.verbindlichkeiten?.filter {
                    it.schuldner == spieler && it.id !in pflicht.beglicheneVerbindlichkeiten
                }.orEmpty(),
                stand.entwurf?.let { it.spieler == spieler && it.vorgemerkt > Geld.NULL } == true,
                stand.einzelzug,
                stand.ergebnis == null && stand.spielabschnitt == Spielabschnitt.REGULAER &&
                    stand.aktiverSpieler == spieler && (zug == null || zug.spieler == spieler &&
                    (zug.phase != ZugPhase.Prozug || zug.prozug.begonnen)),
            )
        }
    }
}

/** Derselbe Rechenweg für lokale und übertragene Vorschauen. */
class Bankrahmen(private val sicht: SpielBeobachtung) {
    val spieler = sicht.eigeneWirtschaft
    val angebote = sicht.bankangebote.orEmpty().filter { it.spieler == spieler.id }
    val grenze = spieler.marktwert.geteiltDurch(10)
    val frei = sicht.freiVerfuegbar?.geld ?: spieler.geld
    val plaetze = sicht.finanzierung?.freieAltplaetze ?: angebote.sumOf { it.frei }
    val leitzins = sicht.markt.leitzinsBasispunkte
    val zahlungen = sicht.finanzierung?.zahlungen.orEmpty().associateBy { it.id.anleihe }

    fun laufzeit(alt: AnleiheBeobachtung?): Int {
        if (sicht.finanzierung?.freieAltplaetze != null) {
            return if (alt != null || plaetze > 0) Int.MAX_VALUE - sicht.runde - 1 else 0
        }
        return AnleihenAuswertung.laufzeitBeiAbloesung(angebote, alt?.bankstandort)
    }

    fun verfuegbar(alt: AnleiheBeobachtung?): Geld {
        val zahlung = alt?.let { zahlungen[it.id] }
        if (sicht.finanzierung?.vorgemerkt != true || zahlung == null) return frei
        // Beim Rückkauf wird der offene Zins frei, bei Fälligkeit ersetzt die Bankablösung die Tilgung.
        return if (zahlung.id.art == VerbindlichkeitArt.UNVERMOEGEN || zahlung.empfaenger == KontoId.Bank)
            frei + zahlung.betrag else frei
    }

    fun minimum(alt: AnleiheBeobachtung?): Geld = if (alt == null) Geld.cent(1)
        else (alt.nennwert - verfuegbar(alt).coerceAtLeast(Geld.NULL)).coerceAtLeast(Geld.cent(1))

    fun sperre(alt: AnleiheBeobachtung?): String? = when {
        sicht.finanzierung?.handelMoeglich == false -> "Im eigenen Zug verfügbar."
        alt != null && (alt.emittent != spieler.id || alt.glaeubiger != KontoId.Bank) ->
            "Nur eigene Geschäftsbankanleihen lassen sich ablösen."
        alt != null && zahlungen[alt.id]?.id?.art == VerbindlichkeitArt.RUECKKAUF &&
            sicht.finanzierung?.freieAltplaetze != null -> "Die Tilgung ist bereits fällig."
        laufzeit(alt) == 0 && alt?.bankstandort != null -> "Der bisherige Bankplatz hat keinen nutzbaren Anschluss."
        laufzeit(alt) == 0 -> "Kein freier Geschäftsbankplatz mit aktivem Anschluss."
        grenze < minimum(alt) -> "Der Mindestnennwert von ${minimum(alt).zuMarkString()} übersteigt die Bankgrenze von ${grenze.zuMarkString()}."
        else -> null
    }

    fun pruefe(alt: AnleiheBeobachtung?, nominal: Geld, punkte: Int, zins: Geld, dauer: Int): String? {
        sperre(alt)?.let { return it }
        return runCatching {
            require(nominal >= minimum(alt)) { "Mindestens ${minimum(alt).zuMarkString()} Nennwert für eine gedeckte Teiltilgung nötig." }
            AnleihenAuswertung.pruefeBankgrenzen(spieler.marktwert, leitzins, nominal, punkte)
            require(zins >= AnleihenAuswertung.zinsAufCent(nominal, leitzins.coerceAtLeast(0))) {
                "Der Zinsbetrag liegt unter dem Mindestzins."
            }
            require(dauer in 1..laufzeit(alt)) { "Die Bank erlaubt 1 bis ${laufzeit(alt)} Runden Laufzeit." }
        }.exceptionOrNull()?.message
    }
}
