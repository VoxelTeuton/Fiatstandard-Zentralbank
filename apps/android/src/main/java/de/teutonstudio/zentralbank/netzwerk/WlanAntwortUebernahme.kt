package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.protokoll.*

internal fun WlanMehrspielerZustand.passtZu(anfrage: SpielSitzungDto): Boolean =
    sitzung?.let { it.sessionToken == anfrage.sessionToken && it.spielId == anfrage.spielId &&
        it.spielerId == anfrage.spielerId } == true

/** Spiel- und Arbeitsbereichsrevisionen sind unabhängig und dürfen jeweils nur vorwärts gehen. */
internal fun WlanMehrspielerZustand.antwortenUebernehmen(
    anfrage: SpielSitzungDto,
    neueBeobachtung: SpielBeobachtungAntwortDto,
    neueAktionen: ErlaubteAktionenDto,
    neuerArbeitsbereich: ArbeitsbereichAntwortDto,
): WlanMehrspielerZustand {
    if (!passtZu(anfrage) || neueBeobachtung.spielId != anfrage.spielId || neueBeobachtung.spieler != anfrage.spielerId ||
        neueAktionen.spielId != anfrage.spielId || neueAktionen.spieler != anfrage.spielerId ||
        neuerArbeitsbereich.spielId != anfrage.spielId || neuerArbeitsbereich.spieler != anfrage.spielerId) return this
    val sicht = beobachtung?.takeIf { it.revision >= neueBeobachtung.revision } ?: neueBeobachtung
    val aktionen = erlaubteAktionen?.takeIf { it.revision >= neueAktionen.revision } ?: neueAktionen
    val bereich = arbeitsbereich?.takeIf { it.revision >= neuerArbeitsbereich.revision } ?: neuerArbeitsbereich
    if (sicht === beobachtung && aktionen === erlaubteAktionen && bereich === arbeitsbereich) {
        return if (fehler != null && neueBeobachtung.revision == sicht.revision && neueAktionen.revision == aktionen.revision)
            copy(fehler = null) else this
    }
    return copy(beobachtung = sicht, erlaubteAktionen = aktionen, arbeitsbereich = bereich, fehler = null)
}

internal fun WlanMehrspielerZustand.arbeitsbereichUebernehmen(
    anfrage: SpielSitzungDto,
    antwort: ArbeitsbereichAntwortDto,
): WlanMehrspielerZustand {
    if (!passtZu(anfrage) || antwort.spielId != anfrage.spielId || antwort.spieler != anfrage.spielerId ||
        (arbeitsbereich?.revision ?: -1L) >= antwort.revision) return this
    return copy(arbeitsbereich = antwort, fehler = null)
}
