package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

@Serializable
sealed interface ZugPhase {
    @Serializable
    data object Zug : ZugPhase

    // Nur zur Rekonstruktion historischer Spielstände.
    @Serializable
    data object Prozug : ZugPhase

    @Serializable
    data object Epizug : ZugPhase
}

@Serializable
data class ZugStatus(
    val zugId: Long,
    val spieler: SpielerId,
    val phase: ZugPhase,
    val prozug: ProzugStatus = ProzugStatus(),
)

@Serializable
data class VerwaltungsVerpflichtungId(
    val zugId: Long,
    val ecke: KartenEcke,
)

@Serializable
data class ProduktionsStandortId(
    val feld: KartenFeld,
)

@Serializable
enum class VerbindlichkeitArt {
    UNVERMOEGEN,
    RUECKKAUF,
}

@Serializable
data class VerbindlichkeitId(
    val anleihe: AnleiheId,
    val zugId: Long,
    val art: VerbindlichkeitArt,
)

@Serializable
data class VerwaltungsVerpflichtung(
    val id: VerwaltungsVerpflichtungId,
    val typ: EckGebaeudeTyp,
    /** Rohstoffe, die nach Verrechnung der Eigenproduktion noch vom Spieler kommen müssen. */
    val bedarf: Map<Rohstoff, Int>,
    /** Anteil des Standortertrags, der unmittelbar dessen eigenen Bedarf deckt. */
    val eigenversorgung: Map<Rohstoff, Int> = emptyMap(),
    /** Nach Eigenversorgung verbleibender Ertrag, der erst bei Versorgung gutgeschrieben wird. */
    val auszahlbarerErtrag: Map<Rohstoff, Int> = emptyMap(),
)

@Serializable
data class FaelligeVerbindlichkeit(
    val id: VerbindlichkeitId,
    val schuldner: SpielerId,
    val empfaenger: KontoId,
    val betrag: Geld,
)

@Serializable
data class ProduktionsBuchung(
    val standort: ProduktionsStandortId,
    val laeufe: Int,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val zutat: Rohstoff? = null,
)

@Serializable
data class ProzugStatus(
    val begonnen: Boolean = false,
    val abbauErtraege: Map<Rohstoff, Int> = emptyMap(),
    val verwaltungsVerpflichtungen: List<VerwaltungsVerpflichtung> = emptyList(),
    val verbindlichkeiten: List<FaelligeVerbindlichkeit> = emptyList(),
    val produktionsBuchungen: List<ProduktionsBuchung> = emptyList(),
    val versorgteStandorte: Set<VerwaltungsVerpflichtungId> = emptySet(),
    val beglicheneVerbindlichkeiten: Set<VerbindlichkeitId> = emptySet(),
    val erfolgreichAbgeschlossen: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val abgetrennteStandorte: Set<KartenEcke> = emptySet(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val oelabholungen: List<Oelabholung> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val abgebautesOel: Set<KartenFeld> = emptySet(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val uebertrageneZonenlager: List<ZonenLager> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val zonenAbbauertraege: List<ZonenAbbauertrag> = emptyList(),
)
