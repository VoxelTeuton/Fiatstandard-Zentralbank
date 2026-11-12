package de.teutonstudio.zentralbank.adapter.json

import de.teutonstudio.zentralbank.anwendung.AKTUELLE_ENGINE_VERSION
import de.teutonstudio.zentralbank.anwendung.AKTUELLE_SPIELSTAND_SCHEMA_VERSION
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlinx.serialization.Serializable
import de.teutonstudio.zentralbank.fachlogik.planung.*

const val AKTUELLE_JSON_SCHEMA_VERSION = 4

@Serializable
data class GespeichertesSpielFormat(
    val schemaVersion: Int = AKTUELLE_JSON_SCHEMA_VERSION,
    val engineVersion: String = AKTUELLE_ENGINE_VERSION,
    val spielId: String,
    val startzustand: SpielZustand,
    val ereignisse: List<SpielEreignis>,
    val arbeitsbereiche: Map<String, SpielerArbeitsbereichDatensatz> = emptyMap(),
    val seed: Long? = null,
    val planungen: Map<String, PhasenPlan> = emptyMap(),
    val einigungen: List<PhasenEinigung> = emptyList(),
    val planungsRevision: Long = 0L,
)

internal fun GespeichertesSpiel.zuJsonFormat(): GespeichertesSpielFormat =
    GespeichertesSpielFormat(
        engineVersion = engineVersion,
        spielId = id.toString(),
        startzustand = startzustand,
        ereignisse = ereignisse,
        arbeitsbereiche = arbeitsbereiche,
        seed = seed,
        planungen = planungen,
        einigungen = einigungen,
        planungsRevision = planungsRevision,
    )

internal fun GespeichertesSpielFormat.zuGespeichertemSpiel(): GespeichertesSpiel {
    require(schemaVersion in 1..AKTUELLE_JSON_SCHEMA_VERSION) {
        "Nicht unterstützte JSON-Schema-Version $schemaVersion."
    }
    val id = spielId.toLongOrNull()
        ?: error("Die Spiel-ID '$spielId' ist für diesen Ablage-Port ungültig.")
    return GespeichertesSpiel(
        id = id,
        startzustand = startzustand,
        ereignisse = ereignisse,
        arbeitsbereiche = arbeitsbereiche,
        schemaVersion = if (schemaVersion == 3) {
            AKTUELLE_SPIELSTAND_SCHEMA_VERSION
        } else {
            schemaVersion
        },
        engineVersion = engineVersion,
        seed = seed,
        planungen = planungen,
        einigungen = einigungen,
        planungsRevision = planungsRevision,
    )
}
