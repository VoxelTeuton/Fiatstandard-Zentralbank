package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable

/** Versionierte Parameter, die eine mk2-Partie fachlich eindeutig bestimmen. */
@Serializable
data class Regelprofil(
    val id: String,
    val einzugBahnhof: Int,
    val einzugGrossgebaeude: Int,
    val einzugHauptbahnhof: Int,
    val produktionsfaktorBahnhof: Int,
    val produktionsfaktorGrossgebaeude: Int,
    val produktionsfaktorHauptbahnhof: Int,
    val aussenhandelSpreadBasispunkte: Int,
    val bankanleiheMarktwertTeiler: Int,
    val ereignismodulAktiv: Boolean,
) {
    companion object {
        const val MK2_ID = "fiatstandard-mk2"

        val MK2 = Regelprofil(
            id = MK2_ID,
            einzugBahnhof = 1,
            einzugGrossgebaeude = 2,
            einzugHauptbahnhof = 3,
            produktionsfaktorBahnhof = 1,
            produktionsfaktorGrossgebaeude = 2,
            produktionsfaktorHauptbahnhof = 3,
            aussenhandelSpreadBasispunkte = 3_000,
            bankanleiheMarktwertTeiler = 10,
            ereignismodulAktiv = false,
        )
    }
}
