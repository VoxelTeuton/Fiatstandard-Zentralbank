package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Filtert fachfremde Kandidaten aus dem allgemeinen Aktionsraum für den Bot. */
internal object BotAktionsAuswahl {
    fun erlaubteAktionen(s: SpielZustand, id: SpielerId): List<SpielAktion> {
        val basis = auswahl(s, id, nurAufbau = false)
        return basis + (BotTauschAngebote.erzeugen(s, id) + BotHandelsPakete.erzeugen(s, id)).filter { it !in basis }
    }

    /** Dieselben Baukandidaten für Vorschauen; keine ungenutzten Handels- oder Militärprüfungen. */
    fun erlaubteAufbauAktionen(s: SpielZustand, id: SpielerId): List<SpielAktion> = auswahl(s, id, nurAufbau = true)

    private fun auswahl(s: SpielZustand, id: SpielerId, nurAufbau: Boolean): List<SpielAktion> {
        val k = s.karte
        val anschluss by lazy(LazyThreadSafetyMode.NONE) {
            k?.let { KartenAuswertung.anschlussStaerkenFuerSpieler(it, id, s.konflikte) }.orEmpty()
        }
        // Ohne aktiven Gegner bewertet die Strategie keine Bewegung positiv.
        val bewegungsziel = s.konflikte.any { id in it.teilnehmer && it.status != KriegsStatus.BEENDET }
        return AktionsAuswertung.erlaubteAktionen(s, id) { a ->
            if (nurAufbau && a !is SpielAktion.AnlageErrichten && a !is SpielAktion.EckGebaeudeBauen &&
                a !is SpielAktion.SchieneBauen) return@erlaubteAktionen false
            when (a) {
                is SpielAktion.KriegsEinheitBewegen, is SpielAktion.KriegsEinheitenBewegen -> bewegungsziel
                is SpielAktion.AnlageErrichten -> s.spielabschnitt == Spielabschnitt.RUNDE_NULL || a.feld in anschluss
                is SpielAktion.BelegungAbreissen, is SpielAktion.SeewegEntfernen,
                is SpielAktion.SeewegEinrichten,
                is SpielAktion.SpielerStilSetzen, is SpielAktion.KriegsEinheitEinsetzen,
                is SpielAktion.ProzugVarianteAnwenden -> false
                else -> true
            }
        }.aktionen
    }
}

/** Neue Anlagen dürfen auch den äußersten Ring und reine Schienennachbarn nutzen. */
internal fun Spielkarte.baufelder(id: SpielerId, konflikte: Set<Konflikt>): Set<KartenFeld> =
    if (gitterringe) KartenAuswertung.anschlussStaerkenFuerSpieler(this, id, konflikte).keys
    else belegung.ecken.filter { it.besitzer == id && it.zustand == BauwerkZustand.INTAKT }
        .flatMapTo(linkedSetOf()) { KartenAuswertung.felderImEinzugsgebiet(this, it.position, 3) }

internal fun Spielkarte.freierVerwaltungsstandort(ziel: KartenEcke): Boolean =
    belegung.ecken.none { nachbar ->
        val minimum = if (gitterringe && nachbar.typ == EckGebaeudeTyp.HAUPTBAHNHOF) 4 else 3
        kantenAbstand(nachbar.position, ziel, minimum - 1) != null
    }
