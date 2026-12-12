package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable

@Serializable
data class ZonenLager(
    val spieler: SpielerId,
    val standort: KartenEcke,
    val bestand: Map<Rohstoff, Int>,
)

@Serializable
data class ZonenAbbauertrag(
    val feld: KartenFeld,
    val standort: KartenEcke,
    val mengen: Map<Rohstoff, Int>,
)

@Serializable
data class Bohrinsel(
    val feld: KartenFeld,
    val besitzer: SpielerId,
    val rohoel: Int = 0,
) {
    companion object {
        const val ROHOEL_JE_PROZUG = 1
    }
}

/** Jede Gruppe umfasst gleich besessene Bohrinseln mit einer gemeinsamen Feldkante. */
fun List<Bohrinsel>.bohrinselgruppen(): Map<KartenFeld, List<KartenFeld>> {
    val nachKante = buildMap<Pair<SpielerId, KartenKante>, MutableList<KartenFeld>> {
        this@bohrinselgruppen.forEach { insel ->
            insel.feld.kanten().forEach { kante ->
                getOrPut(insel.besitzer to kante) { mutableListOf() }.add(insel.feld)
            }
        }
    }
    val besucht = hashSetOf<KartenFeld>()
    return buildMap {
        this@bohrinselgruppen.forEach { insel ->
            if (!besucht.add(insel.feld)) return@forEach
            val gruppe = mutableListOf<KartenFeld>()
            val offen = ArrayDeque(listOf(insel.feld))
            while (offen.isNotEmpty()) {
                val feld = offen.removeFirst()
                gruppe.add(feld)
                feld.kanten().forEach { kante ->
                    nachKante[insel.besitzer to kante].orEmpty().filter(besucht::add).forEach(offen::addLast)
                }
            }
            val sortiert = gruppe.sortedWith(compareBy({ it.zeile }, { it.spalte }, { it.haelfte }))
            sortiert.forEach { put(it, sortiert) }
        }
    }
}

@Serializable
data class Oelauftrag(
    val schiff: String,
    val spieler: SpielerId,
    val insel: KartenFeld,
    val hafen: KartenEcke,
    val eigenerFrachter: Boolean,
)

@Serializable
data class Oelabholung(
    val auftrag: Oelauftrag,
    val menge: Int,
    val wasserweg: List<KartenKante>,
)

internal fun SpielZustand.zonenBestand(
    spieler: SpielerId,
    ecke: KartenEcke,
): Map<Rohstoff, Int> = zonenLager.firstOrNull {
    it.spieler == spieler && it.standort == ecke
}?.bestand.orEmpty().let { puffer ->
    val vorrat = lagerwirtschaft?.gebaeude.orEmpty().filter {
        it.besitzer == spieler && it.standort == ecke &&
            karte?.belegung?.felderNachPosition?.get(it.feld)?.zustand == AnlagenZustand.AKTIV
    }
    if (vorrat.isEmpty()) puffer else Rohstoff.entries.associateWith { art ->
        puffer.getOrDefault(art, 0) + vorrat.sumOf { it.bestand.getOrDefault(art, 0) }
    }.filterValues { it > 0 }
}
