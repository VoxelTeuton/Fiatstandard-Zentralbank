package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt

/** Behält Reihenfolge und sämtliche Alternativen des vom Host gelieferten Katalogs. */
internal class SpielKartenAktionsIndex(katalog: List<SpielInteraktion>) {
    val nachOrt: Map<KartenOrt, List<SpielInteraktion>>
    val globaleAktionen: List<SpielInteraktion>

    init {
        val orte = linkedMapOf<KartenOrt, MutableList<SpielInteraktion>>()
        val global = mutableListOf<SpielInteraktion>()
        katalog.forEach { interaktion ->
            when (val bezug = interaktion.bezug) {
                is SpielInteraktionsBezug.KartenOrt -> {
                    orte.getOrPut(bezug.ort) { mutableListOf() }.add(interaktion)
                    // Der Host sortiert Hafenpaare unabhängig vom Heimathafen des Frachters.
                    val aktion = interaktion.aktion
                    if (aktion is SpielAktion.SeewegEinrichten) {
                        val zweiter = KartenOrt.Ecke(aktion.hafenB)
                        if (zweiter != bezug.ort) orte.getOrPut(zweiter) { mutableListOf() }.add(interaktion)
                    }
                }
                SpielInteraktionsBezug.KeineBenutzerInteraktion -> Unit
                else -> global.add(interaktion)
            }
        }
        nachOrt = orte
        globaleAktionen = global
    }

    fun amOrt(ort: KartenOrt?): List<SpielInteraktion> = nachOrt[ort].orEmpty()

    fun trefferauswahl(orte: List<KartenOrt>): KartenOrt? =
        orte.firstOrNull { it in nachOrt } ?: orte.firstOrNull()
}
