package de.teutonstudio.zentralbank.fachlogik.beobachtung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

@Serializable
data class WirtschaftsBeobachtung(
    val aktuell: WirtschaftsStand,
    val naechsterProzug: WirtschaftsStand? = null,
    val bohrinseln: List<Bohrinsel> = emptyList(),
    val handelswege: List<WirtschaftsHandelsweg> = emptyList(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val bohrinselBausperren: Set<KartenFeld> = emptySet(),
)

@Serializable
data class WirtschaftsStand(
    val zonen: List<ZonenBeobachtung>,
    val reichsSaldo: Map<Rohstoff, Int>,
    val inselFluesse: List<GebaeudeWirtschaft> = emptyList(),
)

@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class ZonenBeobachtung(
    val standort: KartenEcke,
    val typ: EckGebaeudeTyp,
    val zustand: ZonenVerbindung,
    val versorgung: ZonenVersorgung,
    val grund: String?,
    val saldo: Map<Rohstoff, Int>,
    val lager: Map<Rohstoff, Int>,
    val fehlend: Map<Rohstoff, Int>,
    val gebaeude: List<GebaeudeWirtschaft>,
    val belagerer: SpielerId? = null,
    val gespeicherterErtrag: Map<Rohstoff, Int> = emptyMap(),
    val weg: List<KartenKante> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val versorgungOptional: Boolean = zustand == ZonenVerbindung.ABGETRENNT,
    val laufenderFehlbedarf: Map<Rohstoff, Int> = emptyMap(),
    val eigenversorgung: Boolean = versorgung == ZonenVersorgung.SELBSTVERSORGER,
    val lagerdecktFehlbedarf: Boolean = false,
)

@Serializable
enum class ZonenVerbindung { ANGESCHLOSSEN, ABGETRENNT, BELAGERT }

@Serializable
enum class ZonenVersorgung { SELBSTVERSORGER, VERSORGT, DECKBAR, UNTERVERSORGT, GESPERRT }

@Serializable
data class GebaeudeWirtschaft(
    val ort: KartenOrt,
    val name: String,
    val plus: Map<Rohstoff, Int>,
    val minus: Map<Rohstoff, Int>,
    val buchung: WirtschaftsBuchung,
)

@Serializable
enum class WirtschaftsBuchung { GEBUCHT, GEPLANT, VORSCHAU, MOEGLICH, RUHT }

@Serializable
data class WirtschaftsHandelsweg(
    val id: String,
    val von: KartenOrt,
    val nach: KartenOrt,
    val kanten: List<KartenKante>,
    val zustand: HandelswegZustand,
    val schienenweg: Boolean = false,
)

@Serializable
enum class HandelswegZustand { OFFEN, BLOCKIERT, OELABHOLUNG, UNTERBROCHEN }
