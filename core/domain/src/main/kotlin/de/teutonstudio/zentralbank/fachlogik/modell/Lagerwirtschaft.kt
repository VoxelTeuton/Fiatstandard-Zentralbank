package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable

const val HAUPTLAGER_KAPAZITAET = 80
const val LAGER_KAPAZITAET = 40

@Serializable
data class LagerGebaeude(
    val feld: KartenFeld,
    val standort: KartenEcke,
    val besitzer: SpielerId?,
    val bestand: Map<Rohstoff, Int> = emptyMap(),
)

@Serializable
data class Belagerungsbeute(
    val spieler: SpielerId,
    val standort: KartenEcke,
    val runde: Int,
    val mengen: Map<Rohstoff, Int>,
)

@Serializable
data class EroberteFeldanlage(val feld: KartenFeld, val standort: KartenEcke)

@Serializable
data class Lagerwirtschaft(
    val hauptbestaende: Map<SpielerId, Map<Rohstoff, Int>> = emptyMap(),
    val gebaeude: List<LagerGebaeude> = emptyList(),
    val offeneBeute: List<Belagerungsbeute> = emptyList(),
    val beuteVerluste: List<Belagerungsbeute> = emptyList(),
    val eroberteFeldanlagen: List<EroberteFeldanlage> = emptyList(),
)
