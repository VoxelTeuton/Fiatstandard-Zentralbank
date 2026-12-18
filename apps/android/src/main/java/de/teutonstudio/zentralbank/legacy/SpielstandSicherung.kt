package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.anwendung.istNeustartbasis
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht

internal data class SpielstandSicherung(
    val spielstand: GespeichertesSpiel,
    val uebersicht: SpielstandUebersicht,
)

/** Metadaten aus derselben autoritativen Revision, ohne die Historie erneut abzuspielen. */
internal fun SpielSitzung.sicherungsSnapshot(
    id: Long,
    arbeitsbereiche: Map<String, SpielerArbeitsbereichDatensatz>,
): SpielstandSicherung = synchronized(this) {
    val stand = zustand
    SpielstandSicherung(
        alsGespeichertesSpiel(id, arbeitsbereiche = arbeitsbereiche.toMap()),
        SpielstandUebersicht(id, stand.spieler.map { it.name }, stand.rundenzähler,
            alleinspiel = stand.alleinspiel, hatRundeNull = startzustand.istNeustartbasis),
    )
}
