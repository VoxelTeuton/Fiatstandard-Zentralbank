package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.regelwerk.mitAktuellenSeewegen

data class Buchung(
    val ereignis: Int,
    val runde: Int,
    val spieler: SpielerId,
    val betrag: Geld,
    val rohstoffe: Map<Rohstoff, Int>,
    val urkunde: String?,
)

data class Spielhistorie(
    val rundenbeginn: Map<Int, Int>,
    val journal: List<Buchung>,
    val schluss: SpielZustand,
) {
    /** Abweichungen nach Ereignis, Sitz und Urkunde, einschließlich verlorener oder doppelter Gegenbuchungen. */
    fun abgleichen(ist: List<Buchung>): List<Buchung> {
        val bleibt = (ist + journal.map { soll ->
            soll.copy(betrag = Geld.NULL - soll.betrag, rohstoffe = soll.rohstoffe.mapValues { -it.value })
        }).groupBy { Triple(it.ereignis, it.spieler, it.urkunde) }
        return bleibt.values.mapNotNull { zeilen ->
            val geld = zeilen.fold(Geld.NULL) { summe, zeile -> summe + zeile.betrag }
            val waren = Rohstoff.entries.associateWith { art ->
                zeilen.fold(0) { summe, zeile -> Math.addExact(summe, zeile.rohstoffe[art] ?: 0) }
            }.filterValues { it != 0 }
            if (geld.istNull() && waren.isEmpty()) null else zeilen.first().copy(betrag = geld, rohstoffe = waren)
        }
    }
}

/** Die Verbindung zweier Bereiche verändert nur die Erreichbarkeit, nicht den Gesamtbestand. */
private fun SpielZustand.journalBestand(konto: Spieler): Map<Rohstoff, Int> {
    val lager = lagerwirtschaft
    val summe = (lager?.hauptbestaende?.get(konto.id) ?: konto.rohstoffe).toMutableMap()
    fun addiere(bestand: Map<Rohstoff, Int>) {
        bestand.forEach { (art, n) -> summe[art] = Math.addExact(summe[art] ?: 0, n) }
    }
    for (depot in lager?.gebaeude.orEmpty()) if (depot.besitzer == konto.id) addiere(depot.bestand)
    for (depot in zonenLager) if (depot.spieler == konto.id) addiere(depot.bestand)
    return summe
}

/** Ausschließlich bestätigte Ereignisse, ohne Entwürfe. Der Index zählt angewandte Ereignisse. */
fun GespeichertesSpiel.historie(): Spielhistorie {
    if (mitGeprueftenSeewegen !== this) return mitGeprueftenSeewegen.historie()
    var vorher = startzustand
    val index = linkedMapOf(vorher.rundenzähler to 0)
    val journal = mutableListOf<Buchung>()
    ereignisse.forEachIndexed { i, ereignis ->
        val nachher = SpielRegelwerk.wendeAn(vorher, ereignis).getOrThrow()
        if (nachher.rundenzähler != vorher.rundenzähler || ereignis is SpielEreignis.RundeBegonnen) {
            index[nachher.rundenzähler] = i + 1
        }
        // Ein Zug kann mehrere Verträge sowie Bau- und Fixkosten enthalten.
        // Jede Urkunde erhält genau zwei Gegenbuchungen. Den Rest getrennt ausweisen.
        val vertraege = nachher.handelsbelege.drop(vorher.handelsbelege.size)
        nachher.spieler.forEach { konto ->
            val alt = vorher.spieler.singleOrNull { it.id == konto.id }
            var geld = konto.geldkonto - (alt?.geldkonto ?: Geld.NULL)
            val bestand = if (nachher.einzelzug && alt != null) vorher.journalBestand(alt) else alt?.rohstoffe.orEmpty()
            val neu = if (nachher.einzelzug) nachher.journalBestand(konto) else konto.rohstoffe
            if (vertraege.isEmpty() && geld.istNull() && neu == bestand) return@forEach
            val waren = Rohstoff.entries.associateWith { art ->
                (neu[art] ?: 0) - (bestand[art] ?: 0)
            }.toMutableMap()
            for (beleg in vertraege) {
                val leistung = beleg.leistung
                val anbieter = konto.id == leistung.anbieter
                if (!anbieter && konto.id != beleg.kaeuferOderPartner) continue
                val saldo = leistung.geforderterGeldbetrag - leistung.angebotenerGeldbetrag
                val betrag = if (anbieter) saldo else -saldo
                val menge = Rohstoff.entries.associateWith { art ->
                    val n = (leistung.geforderteRohstoffe[art] ?: 0) - (leistung.angeboteneRohstoffe[art] ?: 0)
                    if (anbieter) n else -n
                }.filterValues { it != 0 }
                journal += Buchung(i + 1, beleg.runde, konto.id, betrag, menge, beleg.nummer)
                geld -= betrag
                menge.forEach { (art, n) -> waren[art] = Math.subtractExact(waren.getValue(art), n) }
            }
            val rest = waren.filterValues { it != 0 }
            if (!geld.istNull() || rest.isNotEmpty())
                journal += Buchung(i + 1, nachher.rundenzähler, konto.id, geld, rest, null)
        }
        vorher = nachher
    }
    return Spielhistorie(index, journal, vorher)
}

fun GespeichertesSpiel.rundenkopie(
    neueId: Long,
    runde: Int,
    zugaenge: Map<SpielerId, String>,
    bots: Set<SpielerId> = emptySet(),
): GespeichertesSpiel {
    if (mitGeprueftenSeewegen !== this) return mitGeprueftenSeewegen.rundenkopie(neueId, runde, zugaenge, bots)
    require(neueId >= 0 && id != neueId) { "Die Kopie braucht eine eigene Spiel-ID." }
    val grenze = requireNotNull(historie().rundenbeginn[runde]) { "Diese Runde fehlt im Verlauf." }
    val stand = de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf(startzustand, ereignisse.take(grenze)).zustand.mitAktuellenSeewegen()
    val sitze = stand.spieler.map { it.id }.toSet()
    require(sitze.containsAll(bots) && zugaenge.keys == sitze - bots) { "Jeder menschliche Sitz braucht einen neuen Zugang." }
    val besetzung = stand.spieler.map { spieler ->
        if (spieler.id in bots) spieler.copy(passwortHash = "", steuerung = SpielerSteuerung.BOT)
        else {
            val zugang = zugaenge.getValue(spieler.id)
            require(spieler.passwortHash.isEmpty() || !spieler.pruefePasswort(zugang)) { "Bisherigen Zugang bitte ersetzen." }
            spieler.copy(passwortHash = hasheSpielerPasswort(zugang), steuerung = SpielerSteuerung.MENSCH)
        }
    }
    return GespeichertesSpiel(neueId, stand.copy(spieler = besetzung), seed = seed,
        herkunft = Herkunft(id, runde, grenze))
}

/** Eine Fortsetzung behält die gesamte Historie, aber keine offenen Pläne oder Sitzungen der Mitspieler. */
fun SpielSitzung.alleinspielKopie(originalId: Long, seed: Long?): GespeichertesSpiel = synchronized(this) {
    val ende = requireNotNull(zustand.ergebnis) { "Die Partie läuft noch." }
    require(ende.gewinner != null) { "Die Partie hat keinen Sieger." }
    val verlauf = fachEreignisse
    GespeichertesSpiel(
        id = 0L, startzustand = startzustand, seed = seed,
        ereignisse = verlauf + SpielEreignis.AlleinspielBegonnen(gleitendeInflation = true),
        herkunft = Herkunft(originalId, ende.endRunde, verlauf.size),
        engineVersion = zustand.regelVersion,
    ).fuerAktuelleRegeln()
}

val SpielZustand.istNeustartbasis: Boolean
    get() = rundenzähler == 0 && ergebnis == null && !alleinspiel

/** Eine neue Partie übernimmt die exakte Ausgangslage vor dem ersten Zug, auch aus einer Solokopie. */
fun GespeichertesSpiel.neustart(): GespeichertesSpiel {
    require(startzustand.istNeustartbasis) { "Dieser Spielstand enthält keine Ausgangslage für Runde 0." }
    val neu = GespeichertesSpiel(
        id = 0L,
        startzustand = startzustand.mitAktuellenSeewegen(),
        seed = seed,
        herkunft = Herkunft(id, 0, 0),
    )
    require(neu.kompatibilitaetsFehler() == null) { "Die Ausgangslage verwendet nicht unterstützte Spielregeln." }
    return neu.fuerAktuelleRegeln()
}
