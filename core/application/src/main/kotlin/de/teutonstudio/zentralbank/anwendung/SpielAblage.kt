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

    /** Die abgeschlossenen Züge werden nach ihrem ursprünglichen Ereignisverlauf rekonstruiert. */
    fun fuerAktuelleWaffenstillstandsregeln(): GespeichertesSpiel {
        if (schemaVersion != AKTUELLE_SPIELSTAND_SCHEMA_VERSION ||
            engineVersion !in setOf(AKTUELLE_ENGINE_VERSION, "4.3.0-mk2", "4.2.0-mk2", "4.1.0-mk2") ||
            startzustand.regelprofilId != de.teutonstudio.zentralbank.fachlogik.modell.Regelprofil.MK2_ID
        ) return this
        val ausstehendeAnnahmen = planungen.values.flatMap { it.eintraege }
            .filter { it.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.WaffenstillstandAnnehmen }
        val aufgehoben = if (engineVersion == "4.1.0-mk2" || ausstehendeAnnahmen.isNotEmpty()) {
            de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung
                .ungueltigeAngebote(aktuellerZustand())
        } else emptyList()
        if (engineVersion == AKTUELLE_ENGINE_VERSION && ausstehendeAnnahmen.isEmpty()) return this
        val eintragIds = ausstehendeAnnahmen.mapTo(mutableSetOf()) { it.id }
        val einigungsIds = ausstehendeAnnahmen.mapNotNullTo(mutableSetOf()) { it.einigungId }
        return copy(
            engineVersion = AKTUELLE_ENGINE_VERSION,
            ereignisse = ereignisse + aufgehoben,
            planungen = planungen.mapValues { (_, plan) ->
                plan.copy(eintraege = plan.eintraege.filterNot { it.id in eintragIds })
            },
            einigungen = einigungen.map {
                if (it.id in einigungsIds &&
                    it.status == de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSSTEHEND
                ) it.copy(status = de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUFGEHOBEN) else it
            },
            planungsRevision = planungsRevision + if (ausstehendeAnnahmen.isEmpty()) 0L else 1L,
        )
    }

    fun fuerAktuelleRegeln(): GespeichertesSpiel {
        val aktuell = fuerAktuelleWaffenstillstandsregeln()
        val umstellung = SpielEreignis.BankUndOffshoreRegelnAktiviert
        if (engineVersion == AKTUELLE_ENGINE_VERSION || aktuell.kompatibilitaetsFehler() != null ||
            aktuell.startzustand.bankUndOffshoreRegelnAktiv || umstellung in aktuell.ereignisse
        ) return aktuell
        return aktuell.copy(ereignisse = aktuell.ereignisse + umstellung)
    }

    fun zuUebersicht(): SpielstandUebersicht {
        val aktuell = fuerAktuelleRegeln()
        if (aktuell !== this) return aktuell.zuUebersicht()
        val fehler = kompatibilitaetsFehler()
        if (fehler != null) {
            val runde = ereignisse.maxOfOrNull {
                when (it) {
                    is SpielEreignis.PartieBeendet -> it.ergebnis.endRunde
                    is SpielEreignis.RundeBegonnen -> it.runde
                    is SpielEreignis.RundenwerteAktualisiert -> it.runde
                    else -> startzustand.rundenzähler
                }
            } ?: startzustand.rundenzähler
            return SpielstandUebersicht(id, startzustand.spieler.map { it.name }, runde, fehler)
        }
        val zustand = aktuellerZustand()
        return SpielstandUebersicht(
            id = id,
            spielerNamen = zustand.spieler.map { spieler -> spieler.name },
            runde = zustand.rundenzähler,
        )
    }

    internal fun kompatibilitaetsFehler(): String? = when {
        schemaVersion != AKTUELLE_SPIELSTAND_SCHEMA_VERSION ->
            "Spielstand $id verwendet Schema $schemaVersion; mk2 benötigt " +
                "$AKTUELLE_SPIELSTAND_SCHEMA_VERSION. Der alte Spielstand bleibt unverändert erhalten."
        engineVersion != AKTUELLE_ENGINE_VERSION ->
            "Spielstand $id verwendet $engineVersion; mk2 benötigt " +
                "$AKTUELLE_ENGINE_VERSION. Der alte Spielstand bleibt unverändert erhalten."
        startzustand.regelprofilId != de.teutonstudio.zentralbank.fachlogik.modell.Regelprofil.MK2_ID ->
            "Spielstand $id verwendet kein kompatibles mk2-Regelprofil."
        else -> null
    }
}

interface SpielAblage {
    fun spielstaendeBeobachten(): Flow<List<SpielstandUebersicht>>

    suspend fun spielLaden(id: Long): GespeichertesSpiel?

    suspend fun spielSpeichern(spiel: GespeichertesSpiel)

    suspend fun spielLoeschen(id: Long)
}
