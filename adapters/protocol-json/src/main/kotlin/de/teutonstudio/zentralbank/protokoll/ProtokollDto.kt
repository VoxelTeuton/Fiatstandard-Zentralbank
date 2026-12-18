package de.teutonstudio.zentralbank.protokoll

import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsKosten
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.Rundenwerte
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

const val API_VERSION = 5

@Serializable
data class LobbyKonfigurationDto(
    val name: String = "Fiatstandard WLAN-Spiel",
    val spielVorlageId: String = "freier-aufbau",
    val maximaleSpieler: Int = 7,
    val karte: KartenVorlage,
    val leitzinsBasispunkte: Int = 200,
    val inflationszielBasispunkte: Int = 200,
    val normaleAbweichungBasispunkte: Int = 50,
    val starkeAbweichungBasispunkte: Int = 200,
    val leitzinsSchrittBasispunkte: Int = 100,
    val zinsstufen: List<de.teutonstudio.zentralbank.fachlogik.modell.Zinsstufe> = emptyList(),
    val warenkorb: Map<String, Int> = de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.entries
        .associate { it.name to 1 },
    val startGuthabenCent: String = "10000",
    val startRohstoffe: Map<String, Int> = mapOf("NAHRUNG" to 6, "KOHLE" to 6),
    val startBauteile: Map<String, Int> = mapOf(
        "HAUPTBAHNHOF" to 1,
        "EISENBAHNLINIE" to 9,
    ),
    val freieStartWirtschaftseinheiten: Int = de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN,
    val seed: Long? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val inflationsRunden: Int = 5,
)

@Serializable
data class LobbyErstellenAnfrageDto(
    val version: Int = API_VERSION,
    val konfiguration: LobbyKonfigurationDto,
)

@Serializable
data class LobbyErstelltDto(
    val version: Int = API_VERSION,
    val lobbyId: String,
    val hostToken: String,
    val lobby: LobbyDto,
)

@Serializable
data class LobbySpielerRegistrierenDto(
    val version: Int = API_VERSION,
    val name: String,
    val passwort: String,
    val farbe: String,
)

@Serializable
data class LobbySpielerAendernDto(
    val version: Int = API_VERSION,
    val name: String? = null,
    val farbe: String? = null,
    val bereit: Boolean? = null,
)

@Serializable
data class LobbySpielerDto(
    val id: String,
    val name: String,
    val farbe: String,
    val bereit: Boolean,
    val verbunden: Boolean,
)

@Serializable
data class LobbyDto(
    val version: Int = API_VERSION,
    val lobbyId: String,
    val revision: Long,
    val status: String,
    val konfiguration: LobbyKonfigurationDto,
    val spieler: List<LobbySpielerDto>,
    val spielId: String? = null,
)

@Serializable
data class LobbySitzungDto(
    val version: Int = API_VERSION,
    val lobbyId: String,
    val spielerId: String,
    val sessionToken: String,
    val lobby: LobbyDto,
)

@Serializable
data class LobbyGestartetDto(
    val version: Int = API_VERSION,
    val lobbyId: String,
    val spielId: String,
    val lobby: LobbyDto,
)

@Serializable
data class SpielErstellenAnfrageDto(
    val version: Int = API_VERSION,
    val spielerNamen: List<String>,
    val seed: Long? = null,
    val spielstile: List<String> = emptyList(),
)

@Serializable
data class SpielErstelltDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val zustand: SpielZustandDto,
    val revision: Long = 0,
)

@Serializable
data class SpielerAnmeldungDto(
    val spielerName: String,
    val passwort: String,
)

@Serializable
data class SpielBeitretenAnfrageDto(
    val version: Int = API_VERSION,
    val spielerName: String = "",
    val passwort: String = "",
    val anmeldungen: List<SpielerAnmeldungDto> = emptyList(),
    val betrachteterSpieler: String? = null,
)

@Serializable
data class SpielSitzungDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val spielerId: String,
    val spielerIds: List<String> = listOf(spielerId),
    val sessionToken: String,
    val revision: Long,
)

@Serializable
data class SpielBeobachtungAntwortDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val spieler: String,
    val revision: Long,
    val beobachtung: SpielBeobachtung,
    val plan: PhasenPlan? = null,
    val planKonflikte: List<PlanKonflikt> = emptyList(),
    val einigungen: List<PhasenEinigung> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val rohstoffPlan: de.teutonstudio.zentralbank.fachlogik.planung.PhasenRohstoffBestand? = null,
    // Nur auf ausdrückliche Anfrage, damit ältere Clients mit strengem JSON-Decoder funktionieren.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val planVerlauf: de.teutonstudio.zentralbank.fachlogik.planung.PlanVerlauf? = null,
    // Preise bei Rundenbeginn. Die Preisstände einzelner Züge reichen für die Inflationsreihen nicht aus.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val rundenwerte: List<Rundenwerte>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val kapitalverlauf: List<de.teutonstudio.zentralbank.fachlogik.auswertung.Kapitalreihe>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val gegenzeichnungen: List<de.teutonstudio.zentralbank.fachlogik.planung.Rueckabwicklungsvertrag> = emptyList(),
)

@Serializable
data class PlanAlternativenDto(val aktionen: List<SpielAktionDto>)

/** null als Eintrags-ID setzt den gesamten Phasenplan zurück. */
@Serializable
data class PlanAendernAnfrageDto(
    val version: Int = API_VERSION,
    val expectedRevision: Long,
    val eintragId: String? = null,
    val ersatz: SpielAktionDto? = null,
    val legacyPreis: de.teutonstudio.zentralbank.fachlogik.modell.Geld? = null,
    val bereich: de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag? = null,
)

@Serializable
data class ArbeitsbereichAntwortDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val spieler: String,
    val revision: Long = 0,
    val eventSchemaVersion: Int = 1,
    val inhalt: JsonElement = JsonObject(emptyMap()),
)

@Serializable
data class ArbeitsbereichSpeichernAnfrageDto(
    val version: Int = API_VERSION,
    val eventSchemaVersion: Int = 1,
    val inhalt: JsonElement = JsonObject(emptyMap()),
)

@Serializable
data class SpielLadenAntwortDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val engineVersion: String,
    val zustand: SpielZustandDto,
)

@Serializable
data class SpielerDto(
    val id: String,
    val name: String,
    val rohstoffe: Map<String, Int>,
    val geldCent: String,
    val anleihen: List<String>,
    val bauteile: Map<String, Int>,
    val spielstil: String,
)

@Serializable
data class ZugDto(
    val zugId: Long,
    val spieler: String,
    val phase: String,
    val prozugBegonnen: Boolean,
    val prozugAbgeschlossen: Boolean,
)

@Serializable
data class SpielZustandDto(
    val spieler: List<SpielerDto>,
    val spielabschnitt: String,
    val runde: Int,
    val aktiverSpieler: String?,
    val zug: ZugDto?,
    val bankkontoCent: String,
    val auslandskontoCent: String,
    val zustandsHash: String,
)

@Serializable
data class ErlaubteAktionenDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val spieler: String,
    val aktionen: List<SpielAktionDto>,
    val revision: Long = 0,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val bewegungsStapel: List<BewegungsStapelDto>? = null,
    /** Konkrete Ziele für die einmalig angefragte Auswahl, ohne die IDs je Ziel zu wiederholen. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val erreichbareKanten: List<KartenKante>? = null,
    /** Nur bei expliziter Vorschau für ein einzelnes Ziel. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val bewegungskosten: BewegungsKosten? = null,
)

@Serializable
data class BewegungsStapelDto(val titel: String, val einheitenIds: List<String>, val position: de.teutonstudio.zentralbank.fachlogik.modell.KartenKante? = null)

@Serializable
data class BewegungsZieleAnfrageDto(
    val version: Int = API_VERSION,
    val einheitenIds: List<String>,
    val expectedRevision: Long,
)

@Serializable
data class AktionAusfuehrenAnfrageDto(
    val version: Int = API_VERSION,
    val aktion: SpielAktionDto,
    val commandId: String = "",
    val expectedRevision: Long? = null,
    /** Nur für die erneute Freigabe auf einem von mehreren Spielern geteilten Gerät. */
    val spielerPasswort: String = "",
    /** Spieler-ID zu Passwort; beim Zugwechsel werden abgebender und übernehmender Spieler geprüft. */
    val spielerPasswoerter: Map<String, String> = emptyMap(),
)

@Serializable
data class AktionErgebnisDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val zustand: SpielZustandDto,
    val ereignisse: List<SpielEreignisDto>,
    val revision: Long = 0,
    val commandId: String? = null,
)

@Serializable
data class FehlerAntwortDto(
    val version: Int = API_VERSION,
    val code: String,
    val meldung: String,
    val details: Map<String, String> = emptyMap(),
)

@Serializable
data class SpielEreignisDto(
    val typ: String,
    val daten: JsonElement,
)

@Serializable
data class EreignisstromDto(
    val version: Int = API_VERSION,
    val spielId: String,
    val abPosition: Int,
    val ereignisse: List<SpielEreignisDto>,
)

@Serializable
data class SimulationsschrittDto(
    val version: Int = API_VERSION,
    val episodeId: String,
    val engineVersion: String,
    val seed: Long,
    @SerialName("step")
    val schritt: Int,
    @SerialName("actor")
    val akteur: String,
    @SerialName("observation")
    val beobachtung: SpielZustandDto,
    @SerialName("legalActions")
    val erlaubteAktionen: List<SpielAktionDto>,
    @SerialName("chosenAction")
    val gewaehlteAktion: SpielAktionDto,
    @SerialName("rewardComponents")
    val belohnungsKomponenten: Map<String, Double>,
    @SerialName("nextObservation")
    val naechsteBeobachtung: SpielZustandDto,
    @SerialName("terminated")
    val beendet: Boolean,
    @SerialName("winner")
    val gewinner: String? = null,
    @SerialName("events")
    val ereignisse: List<SpielEreignisDto>,
)

@Serializable
data class LagerberichtAnfrageDto(
    val version: Int = API_VERSION,
    val expectedRevision: Long,
    val aktion: de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.LagerAktion.Verlagern,
)
