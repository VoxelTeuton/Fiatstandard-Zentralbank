package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi

@JvmInline
@Serializable
value class SpielerId(val wert: String)

@Serializable
enum class SpielerFarbe {
    ORANGE,
    OCKER,
    GRUEN,
    TUERKIS,
    BLAU,
    VIOLETT,
    MAGENTA,
}

@Serializable
sealed interface KontoId {
    @Serializable
    data class Spieler(val id: SpielerId) : KontoId

    @Serializable
    data object Bank : KontoId

    @Serializable
    data object Ausland : KontoId
}

@Serializable
enum class Rohstoff {
    NAHRUNG,
    LEHM,
    ZIEGEL,
    HOLZ,
    ROHOEL,
    SCHWEROEL,
    DIESEL,
    KOHLE,
    STAHL,
    EISEN,
}

@Serializable
data class RohstoffMenge(
    val rohstoff: Rohstoff,
    val menge: Int,
) {
    init {
        require(menge >= 0) { "Rohstoffmenge darf nicht negativ sein." }
    }
}

@Serializable
enum class SpielerSteuerung { MENSCH, BOT }

@Serializable
enum class BotProfil { VORSICHTIG, WIRTSCHAFTSORIENTIERT, AGGRESSIV }

@Serializable
data class Spieler(
    val id: SpielerId,
    val name: String,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val passwortHash: String = "",
    val rohstoffe: Map<Rohstoff, Int> = emptyMap(),
    val geldkonto: Geld = Geld.NULL,
    val anleihen: List<AnleiheId> = emptyList(),
    val bauteile: Map<BauteilTyp, Int> = emptyMap(),
    val spielstil: SpielerStil = SpielerStil.VORSICHTIG,
    val steuerung: SpielerSteuerung = SpielerSteuerung.MENSCH,
    val botProfil: BotProfil = BotProfil.VORSICHTIG,
    val botStrategieVersion: Int = 1,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val farbe: SpielerFarbe? = null,
)

@JvmInline
@Serializable
value class AnleiheId(val wert: String)

@Serializable
data class Anleihe(
    val id: AnleiheId,
    val emittent: SpielerId,
    val nennwert: Geld,
    val zinsBasispunkte: Int,
    val laufzeitRunden: Int,
    val zinsbetrag: Geld? = null,
    val emissionsRunde: Int = 0,
    val faelligkeitsRunde: Int = emissionsRunde + laufzeitRunden + 1,
    val geleisteteZinszahlungen: Int = 0,
) {
    init {
        require(laufzeitRunden > 0) { "Laufzeit muss positiv sein." }
        require(emissionsRunde >= 0) { "Emissionsrunde darf nicht negativ sein." }
        require(faelligkeitsRunde > emissionsRunde) {
            "Fälligkeitsrunde muss nach der Emissionsrunde liegen."
        }
        require(geleisteteZinszahlungen >= 0) {
            "Die Zahl geleisteter Zinszahlungen darf nicht negativ sein."
        }
    }
}

@Serializable
data class SpielZustand(
    val regelprofilId: String = Regelprofil.MK2_ID,
    val spieler: List<Spieler>,
    val karte: Spielkarte? = null,
    val spielabschnitt: Spielabschnitt = Spielabschnitt.REGULAER,
    /** Noch zu platzierende, bereits zum Startbestand der Spieler gehörende Bauwerke. */
    val rundeNullRestbestand: Map<SpielerId, Map<BauteilTyp, Int>>? = null,
    /** Frei wählbare Wirtschaftsregionen, die in Runde 0 ohne Baukosten gesetzt werden. */
    val rundeNullFreieWirtschaftseinheiten: Map<SpielerId, Int> = emptyMap(),
    val bankkonto: Geld = Geld.NULL,
    val auslandskonto: Geld = Geld.NULL,
    val bankAnleihen: List<AnleiheId> = emptyList(),
    /** Bearbeitbarer Vergleichskorb für die Anzeige. */
    val warenkorb: Map<Rohstoff, Int> = emptyMap(),
    /** Bei der Gründung festgelegte Gewichte für Inflation und Geldpolitik. */
    val inflationsWarenkorb: Map<Rohstoff, Int> = warenkorb.filterValues { it > 0 }
        .ifEmpty { Rohstoff.entries.associateWith { 1 } },
    val anleihen: Map<AnleiheId, Anleihe> = emptyMap(),
    val konflikte: Set<Konflikt> = emptySet(),
    val friedensvertraege: List<Friedensvertrag> = emptyList(),
    val belagerungen: List<Belagerung> = emptyList(),
    val zentralbankGeldschoepfungen: List<ZentralbankGeldschoepfung> = emptyList(),
    val schuldenstriche: List<Schuldenstrich> = emptyList(),
    val marktpreise: Map<Rohstoff, Geld> = emptyMap(),
    /** Preisstand vor dem ersten Geschäft der laufenden Runde. */
    val rundenStartMarktpreise: Map<Rohstoff, Geld> = marktpreise,
    val leitzins: Basispunkte = Basispunkte.NULL,
    /** Einzelpreise der laufenden Runde; daraus entstehen die Preise der Folgerunde. */
    val marktpreisBeobachtungen: Map<Rohstoff, List<Geld>> = emptyMap(),
    val geldpolitik: Geldpolitik = Geldpolitik(),
    val rundenwerte: List<Rundenwerte> = emptyList(),
    /**
     * Autoritative Preisstände nach abgeschlossenen Spielerzügen.  Anders als
     * [rundenwerte] ist diese Historie bewusst zugaufgelöst; sie wird nie aus
     * Rundendaten interpoliert.
     */
    val preisHistorie: List<PreisSnapshot> = emptyList(),
    /** Kumulierte Außenhandelsbilanz je Runde für Salden und Diagramme. */
    val aussenhandelsHistorie: List<AussenhandelsBilanz> = emptyList(),
    val ausgeschiedeneSpieler: Set<SpielerId> = emptySet(),
    val ausscheidensReihenfolge: List<SpielerId> = emptyList(),
    val ergebnis: SpielErgebnis? = null,
    val naechsteAnleiheNummer: Long = 1L,
    val naechsteSeewegNummer: Long = 1L,
    val naechsteEinheitenNummer: Long = 1L,
    val handelsAngebote: List<HandelsAngebot> = emptyList(),
    val anleihenAngebote: List<AnleihenAngebot> = emptyList(),
    val naechsteAngebotsNummer: Long = 1L,
    val naechsteKriegNummer: Long = 1L,
    val naechsteFriedensvertragNummer: Long = 1L,
    val rundenzähler: Int = 0,
    val aktiverSpieler: SpielerId? = spieler.firstOrNull()?.id,
    val zugStatus: ZugStatus? = aktiverSpieler?.let {
        ZugStatus(zugId = 1L, spieler = it, phase = ZugPhase.Prozug)
    },
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val zonenwirtschaftAktiv: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val zonenLager: List<ZonenLager> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val lagerwirtschaft: Lagerwirtschaft? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val bohrinseln: List<Bohrinsel> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val oelauftraege: List<Oelauftrag> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val bankUndOffshoreRegelnAktiv: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val anleiheBankstandorte: Map<AnleiheId, KartenFeld> = emptyMap(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val dualzugRegelnAktiv: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val flotte: List<Frachter> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val handelsbelege: List<Handelsbeleg> = emptyList(),
) {
    val mk3: Boolean get() = regelprofilId == Regelprofil.MK3_ID
    val regelVersion: String get() = if (mk3) de.teutonstudio.zentralbank.fachlogik.engine.AKTUELLE_REGEL_VERSION
        else de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_MK2

    /** Ausschließlich bei Neuanlage, nie beim Laden einer bestehenden Partie. */
    fun neuesRegelprofil() = copy(
        regelprofilId = Regelprofil.MK3_ID,
        karte = karte?.mitFestemGelaende(),
        geldpolitik = Geldpolitik(normaleAbweichung = Basispunkte(50), starkeAbweichung = Basispunkte(200)),
    )
}

/**
 * Ganzzahlige Entsprechung der bisherigen Android-Geldpolitik. Alle Werte sind
 * Basispunkte, damit die Domain weder Float noch Double für Geldregeln benötigt.
 */
@Serializable
data class Zinsstufe(val abstand: Int, val aenderung: Int) {
    init {
        require(abstand > 0 && aenderung > 0) { "Abstand und Zinsänderung müssen positiv sein." }
    }
}

@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class Geldpolitik(
    val inflationsziel: Basispunkte = Basispunkte.prozent(2),
    val normaleAbweichung: Basispunkte = Basispunkte.prozent(1),
    val starkeAbweichung: Basispunkte = Basispunkte.prozent(3),
    val leitzinsSchritt: Basispunkte = Basispunkte.prozent(1),
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val stufen: List<Zinsstufe> = emptyList(),
) {
    init {
        require(normaleAbweichung.wert >= 0) { "Normale Abweichung darf nicht negativ sein." }
        require(starkeAbweichung.wert >= normaleAbweichung.wert) {
            "Starke Abweichung muss mindestens so groß wie die normale Abweichung sein."
        }
        require(stufen.zipWithNext().all { (a, b) -> a.abstand < b.abstand && a.aenderung <= b.aenderung }) {
            "Zinsschwellen müssen streng steigen, die Zinsschritte dürfen nicht sinken."
        }
        require(leitzinsSchritt.wert >= 0) { "Leitzinsschritt darf nicht negativ sein." }
    }
}

@Serializable
data class Rundenwerte(
    val runde: Int,
    val marktpreise: Map<Rohstoff, Geld>,
    val leitzins: Basispunkte,
    val preisinflation: Basispunkte? = null,
)

@Serializable
data class AussenhandelsBilanz(
    val runde: Int,
    /** Positiv bedeutet Export, negativ Import. */
    val geldNachRohstoff: Map<Rohstoff, Geld> = emptyMap(),
    /** Positiv bedeutet Exportmenge, negativ Importmenge. */
    val mengeNachRohstoff: Map<Rohstoff, Int> = emptyMap(),
) {
    init {
        require(runde >= 0) { "Die Runde der Außenhandelsbilanz darf nicht negativ sein." }
    }
}

/** Übernimmt den letzten kumulierten Stand, wenn eine neue Runde beginnt. */
fun List<AussenhandelsBilanz>.fortschreibenBis(runde: Int): List<AussenhandelsBilanz> {
    if (runde < 0 || lastOrNull()?.runde == runde) return this
    val letzterStand = lastOrNull()
    val start = (letzterStand?.runde ?: -1) + 1
    if (start > runde) return this
    return this + (start..runde).map { zielRunde ->
        AussenhandelsBilanz(
            runde = zielRunde,
            geldNachRohstoff = letzterStand?.geldNachRohstoff.orEmpty(),
            mengeNachRohstoff = letzterStand?.mengeNachRohstoff.orEmpty(),
        )
    }
}

/** Eine stabile Position auf der Preisachse; Sitzplätze bleiben auch nach einem Ausscheiden stabil. */
@Serializable
data class PreisZeitpunkt(
    val runde: Int,
    val spielerSitz: Int,
    val sitzeInDerRunde: Int,
    val zugId: Long,
) {
    init {
        require(runde >= 0)
        require(spielerSitz in 0 until sitzeInDerRunde)
        require(zugId > 0)
    }

    /** Rundengrenzen liegen bei Vielfachen der kanonischen Sitzanzahl. */
    val achsenPosition: Int get() = runde * sitzeInDerRunde + spielerSitz + 1
}

@Serializable
data class PreisSnapshot(
    val zeitpunkt: PreisZeitpunkt,
    val marktpreise: Map<Rohstoff, Geld>,
)

@Serializable
enum class Spielabschnitt {
    RUNDE_NULL,
    REGULAER,
}
