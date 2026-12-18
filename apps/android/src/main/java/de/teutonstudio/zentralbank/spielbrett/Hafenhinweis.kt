package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal const val BINNENHAFEN_WARNUNG =
    "Binnenmeer · Nur Frachtschiffverbindungen. Kein Import oder Export."

internal fun SpielEreignis?.istBinnenhafenbau(karte: Spielkarte?): Boolean {
    val ort = when (this) {
        is SpielEreignis.EckGebaeudeGebaut -> ecke.takeIf { typ.frachterLiegeplaetze > 0 }
        is SpielEreignis.EckGebaeudeAufgewertet -> ecke.takeIf { zu.frachterLiegeplaetze > 0 }
        else -> null
    } ?: return false
    return karte?.gewaesser?.hatMeereszugang(ort) == false
}

internal fun SpielAktion.hafenbauort(): KartenEcke? = when (this) {
    is SpielAktion.EckGebaeudeBauen -> ecke.takeIf { typ.frachterLiegeplaetze > 0 }
    is SpielAktion.EckGebaeudeAufwerten -> ecke.takeIf { zu.frachterLiegeplaetze > 0 }
    else -> null
}
