package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable

@Serializable
data class Frachter(val id: String, val besitzer: SpielerId, val heimathafen: KartenEcke)

@Serializable
data class Seeanschluss(
    val gegenhafen: KartenEcke,
    val frachter: String,
    val richtung: FrachtRichtung = FrachtRichtung.A_NACH_B,
)
