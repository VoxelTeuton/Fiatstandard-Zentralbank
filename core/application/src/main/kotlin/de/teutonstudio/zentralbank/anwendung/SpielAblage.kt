package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.engine.AKTUELLE_REGEL_VERSION
import de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_EINZELZUG
import de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_GLEITENDE_INFLATION
import de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_MENGENGEWICHTET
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
    val alleinspiel: Boolean = false,
    val hatRundeNull: Boolean = true,
) {
    val istLadbar: Boolean
        get() = ladeFehler == null
}

/** Verweis auf die bei einer Annahme tatsächlich bestätigte Ereignisfolge. */
@Serializable
data class Auftragsbeleg(
    val spieler: de.teutonstudio.zentralbank.fachlogik.modell.SpielerId,
    val aktion: de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion,
    val basis: Long?,
    val revision: Long,
    val von: Int,
    val bis: Int,
)

@Serializable
data class Herkunft(val spielId: Long, val runde: Int, val ereignisse: Int)

/** Persistierbarer, vom UI-Arbeitsbereich unabhängiger Planungsstand. */
@Serializable
data class SpielPlanungsDatensatz(
    val planungen: Map<String, PhasenPlan> = emptyMap(),
    val einigungen: List<PhasenEinigung> = emptyList(),
    val revision: Long = 0L,
    val engineVersion: String? = null,
    val seed: Long? = null,
    val auftraege: Map<String, Auftragsbeleg> = emptyMap(),
    val herkunft: Herkunft? = null,
)

@Serializable
data class GespeichertesSpiel(
    val id: Long,
    @Serializable(with = SpielstandStart::class) val startzustand: SpielZustand,
    val ereignisse: List<SpielEreignis> = emptyList(),
    val arbeitsbereiche: Map<String, SpielerArbeitsbereichDatensatz> = emptyMap(),
    val schemaVersion: Int = AKTUELLE_SPIELSTAND_SCHEMA_VERSION,
    val engineVersion: String = startzustand.regelVersion,
    val seed: Long? = null,
    val planungen: Map<String, PhasenPlan> = emptyMap(),
    val einigungen: List<PhasenEinigung> = emptyList(),
    val planungsRevision: Long = 0L,
    val auftraege: Map<String, Auftragsbeleg> = emptyMap(),
    val herkunft: Herkunft? = null,
) {
    val revision: Long get() = ereignisse.size.toLong() + planungsRevision

    internal val mitGeprueftenSeewegen by lazy { pruefeArchivSeewege() }

    fun sitzung(engine: de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(automatischenProzugBeginnen = false)): SpielSitzung =
        mitGeprueftenSeewegen.run {
            SpielSitzung(startzustand, ereignisse, engine, planungen, einigungen, planungsRevision, auftraege, herkunft)
        }.also { sitzung ->
            arbeitsbereiche["__bot_laufzeit_v1"]?.let {
                sitzung.botFortschritt = kotlinx.serialization.json.Json.decodeFromJsonElement(BotFortschritt.serializer(), it.inhalt)
            }
        }

    fun aktuellerZustand(): SpielZustand = mitGeprueftenSeewegen.run { SpielAblauf(startzustand, ereignisse).zustand }

    /** Die abgeschlossenen Züge werden nach ihrem ursprünglichen Ereignisverlauf rekonstruiert. */
    fun fuerAktuelleWaffenstillstandsregeln(): GespeichertesSpiel {
        if (schemaVersion != AKTUELLE_SPIELSTAND_SCHEMA_VERSION ||
            engineVersion !in setOf(AKTUELLE_ENGINE_VERSION, "4.4.0-mk2", "4.3.0-mk2", "4.2.0-mk2", "4.1.0-mk2") ||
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

    // Abgeschlossene Runden enthalten die festgestellten Preise, Raten und Zinsen als Ereignisse.
    private fun hatFruehereEinzelzugregeln() =
        (engineVersion == REGEL_VERSION_EINZELZUG || engineVersion == REGEL_VERSION_MENGENGEWICHTET ||
            engineVersion == REGEL_VERSION_GLEITENDE_INFLATION) &&
            (startzustand.einzelzug || SpielEreignis.EinzelzugAktiviert in ereignisse)

    /** Erst die unveränderte Historie lesen, dann einmalig auf den gemeinsamen Zug umstellen. */
    fun fuerAktuelleRegeln(): GespeichertesSpiel {
        if (mitGeprueftenSeewegen !== this) return mitGeprueftenSeewegen.fuerAktuelleRegeln()
        if (hatFruehereEinzelzugregeln()) return copy(engineVersion = AKTUELLE_ENGINE_VERSION)
        if (startzustand.einzelzug || SpielEreignis.EinzelzugAktiviert in ereignisse) return this
        val alt = alteRegelnUebernehmen()
        if (alt.kompatibilitaetsFehler() != null) return alt
        val stand = runCatching { alt.aktuellerZustand() }.getOrNull() ?: return alt
        if (stand.ergebnis != null) return alt
        val phase = de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase.Zug
        return alt.copy(engineVersion = AKTUELLE_ENGINE_VERSION,
            ereignisse = alt.ereignisse + SpielEreignis.EinzelzugAktiviert,
            planungen = alt.planungen.mapValues { (_, plan) ->
                plan.copy(phase = phase, basisRevision = alt.revision + 1, eintraege = plan.eintraege.filterNot {
                    it.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.VerwaltungsstandortVersorgen ||
                        it.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.VerbindlichkeitBegleichen
                })
            },
            einigungen = alt.einigungen.map {
                if (it.status == de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSSTEHEND)
                    it.copy(phase = phase) else it
            })
    }

    private fun alteRegelnUebernehmen(): GespeichertesSpiel {
        val aktuell = fuerAktuelleWaffenstillstandsregeln()
        if (engineVersion == startzustand.regelVersion || engineVersion == AKTUELLE_ENGINE_VERSION || aktuell.kompatibilitaetsFehler() != null) return aktuell
        val umstellungen = buildList {
            val bankUmstellung = SpielEreignis.BankUndOffshoreRegelnAktiviert
            if (engineVersion != "4.4.0-mk2" && !aktuell.startzustand.bankUndOffshoreRegelnAktiv &&
                bankUmstellung !in aktuell.ereignisse
            ) add(bankUmstellung)
            val zugUmstellung = SpielEreignis.DualzugRegelnAktiviert
            if (!aktuell.startzustand.dualzugRegelnAktiv && zugUmstellung !in aktuell.ereignisse) add(zugUmstellung)
        }
        return aktuell.copy(ereignisse = aktuell.ereignisse + umstellungen)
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
            return SpielstandUebersicht(id, startzustand.spieler.map { it.name }, runde, fehler,
                hatRundeNull = runCatching { neustart() }.isSuccess)
        }
        val zustand = aktuellerZustand()
        return SpielstandUebersicht(
            id = id,
            spielerNamen = zustand.spieler.map { spieler -> spieler.name },
            runde = zustand.rundenzähler,
            alleinspiel = zustand.alleinspiel,
            hatRundeNull = startzustand.istNeustartbasis,
        )
    }

    fun kompatibilitaetsFehler(): String? = when {
        schemaVersion != AKTUELLE_SPIELSTAND_SCHEMA_VERSION ->
            "Spielstand $id verwendet Schema $schemaVersion; mk2 benötigt " +
                "$AKTUELLE_SPIELSTAND_SCHEMA_VERSION. Der alte Spielstand bleibt unverändert erhalten."
        engineVersion != AKTUELLE_ENGINE_VERSION && engineVersion != startzustand.regelVersion &&
            !hatFruehereEinzelzugregeln() ->
            "Spielstand $id verwendet $engineVersion; mk2 benötigt " +
                "$AKTUELLE_ENGINE_VERSION. Der alte Spielstand bleibt unverändert erhalten."
        startzustand.karte?.gitterringe?.let { it != startzustand.mk3 } == true ->
            "Spielstand $id enthält eine Karte mit abweichendem Regelprofil."
        !startzustand.mk3 && startzustand.regelprofilId != de.teutonstudio.zentralbank.fachlogik.modell.Regelprofil.MK2_ID ->
            "Spielstand $id verwendet kein kompatibles mk2-Regelprofil."
        else -> null
    }
}

interface SpielAblage {
    fun spielstaendeBeobachten(): Flow<List<SpielstandUebersicht>>

    suspend fun spielLaden(id: Long): GespeichertesSpiel?

    /** Die Ausgangslage ist unabhängig von der Lesbarkeit des späteren Spielverlaufs. */
    suspend fun neustartLaden(id: Long): GespeichertesSpiel? = spielLaden(id)?.neustart()

    suspend fun spielSpeichern(spiel: GespeichertesSpiel)

    suspend fun speichernFallsAktuell(bisher: GespeichertesSpiel, neu: GespeichertesSpiel) {
        require(bisher.id == neu.id && spielLaden(neu.id)?.fuerAktuelleRegeln() == bisher) {
            "Spielstand wurde inzwischen geändert."
        }
        spielSpeichern(neu)
    }

    suspend fun spielLoeschen(id: Long)
}
