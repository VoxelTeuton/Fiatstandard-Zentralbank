package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.engine.AKTUELLE_REGEL_VERSION
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenPlan
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenEinigung
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

const val AKTUELLE_ENGINE_VERSION = AKTUELLE_REGEL_VERSION
const val AKTUELLE_SPIELSTAND_SCHEMA_VERSION = 4

/**
 * Nicht-fachlicher, spielerbezogener Arbeitsbereich einer Bedienoberflaeche.
 *
 * Der Application-Layer behandelt [inhalt] absichtlich opak. Dadurch koennen Android-Clients
 * ihre Event-Fenster persistieren, ohne UI-Typen in Domain, Replay oder Engine einzufuehren.
 */
@Serializable
data class SpielerArbeitsbereichDatensatz(
    val revision: Long = 0L,
    val eventSchemaVersion: Int = 1,
    val inhalt: JsonElement = JsonObject(emptyMap()),
)

@Serializable
data class SpielstandUebersicht(
    val id: Long,
    val spielerNamen: List<String>,
    val runde: Int,
    /**
     * Gesetzt, wenn der persistierte Spielstand zwar gelistet werden kann, seine Ereignisfolge
     * unter dem aktuellen Regelwerk aber nicht mehr rekonstruiert werden kann.
     *
     * Solche Einträge bleiben absichtlich sichtbar und löschbar, dürfen jedoch nicht geladen
     * oder als WLAN-Spiel gehostet werden.
     */
    val ladeFehler: String? = null,
) {
    val istLadbar: Boolean
        get() = ladeFehler == null
}

/** Persistierbarer, vom UI-Arbeitsbereich unabhängiger Planungsstand. */
@Serializable
data class SpielPlanungsDatensatz(
    val planungen: Map<String, PhasenPlan> = emptyMap(),
    val einigungen: List<PhasenEinigung> = emptyList(),
    val revision: Long = 0L,
)

@Serializable
data class GespeichertesSpiel(
    val id: Long,
    val startzustand: SpielZustand,
    val ereignisse: List<SpielEreignis> = emptyList(),
    val arbeitsbereiche: Map<String, SpielerArbeitsbereichDatensatz> = emptyMap(),
    val schemaVersion: Int = AKTUELLE_SPIELSTAND_SCHEMA_VERSION,
    val engineVersion: String = AKTUELLE_ENGINE_VERSION,
    val seed: Long? = null,
    val planungen: Map<String, PhasenPlan> = emptyMap(),
    val einigungen: List<PhasenEinigung> = emptyList(),
    val planungsRevision: Long = 0L,
) {
    val revision: Long get() = ereignisse.size.toLong() + planungsRevision

    fun sitzung(engine: de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(automatischenProzugBeginnen = false)): SpielSitzung =
        SpielSitzung(startzustand, ereignisse, engine, planungen, einigungen, planungsRevision).also { sitzung ->
            arbeitsbereiche["__bot_laufzeit_v1"]?.let {
                sitzung.botFortschritt = kotlinx.serialization.json.Json.decodeFromJsonElement(BotFortschritt.serializer(), it.inhalt)
            }
        }

    fun aktuellerZustand(): SpielZustand = SpielAblauf(startzustand, ereignisse).zustand

    fun zuUebersicht(): SpielstandUebersicht {
        val zustand = aktuellerZustand()
        return SpielstandUebersicht(
            id = id,
            spielerNamen = zustand.spieler.map { spieler -> spieler.name },
            runde = zustand.rundenzähler,
        )
    }
}

interface SpielAblage {
    fun spielstaendeBeobachten(): Flow<List<SpielstandUebersicht>>

    suspend fun spielLaden(id: Long): GespeichertesSpiel?

    suspend fun spielSpeichern(spiel: GespeichertesSpiel)

    suspend fun spielLoeschen(id: Long)
}
