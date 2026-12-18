package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*

/** Bereits vom Anbieter gezeichnete Verkäufe brauchen auf dem zweiten Gerät nur die Kaufzeichnung. */
internal fun AngebotBeobachtung.AnleihenHandel.annahmeMoeglich(
    papier: AnleiheBeobachtung, ich: SpielerId, aktionen: List<SpielAktion>,
) = Unterschrift.gueltig(verkaeuferZeichen) && papier.glaeubiger == KontoId.Spieler(anbieter) &&
    anleihe == papier.id && status == HandelsAngebotStatus.OFFEN.name &&
    (empfaenger == null || empfaenger == ich) &&
    aktionen.any { it is SpielAktion.AnleihenangebotAnnehmen && it.angebot == id && it.spieler == ich }

internal val AnleiheBeobachtung.offeneZinsen: Geld
    get() = rundenzins * (laufzeitRunden - geleisteteZinszahlungen).coerceAtLeast(0)

internal fun AnleiheBeobachtung.rueckkaufSperre(rahmen: Bankrahmen): String? =
    if (glaeubiger == KontoId.Bank && rahmen.verfuegbar(this) < nennwert)
        "Für den Rückkauf fehlen ${(nennwert - rahmen.verfuegbar(this)).zuMarkString()}." else null
