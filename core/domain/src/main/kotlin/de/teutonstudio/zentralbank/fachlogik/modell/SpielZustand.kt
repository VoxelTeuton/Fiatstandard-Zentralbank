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
    // Bestehende Bestände, Preise und Verträge bleiben als Baustoff erhalten.
    @OptIn(ExperimentalSerializationApi::class)
    @kotlinx.serialization.json.JsonNames("HOLZ")
    BRETTER,
    ROHOEL,
    SCHWEROEL,
    DIESEL,
    KOHLE,
    STAHL,
    EISEN,
    FLEISCH,
    WOLLE,
    FISCH,
    @OptIn(ExperimentalSerializationApi::class)
    @kotlinx.serialization.json.JsonNames("WEIZEN")
    GETREIDE,
    MEHL,
    STAMM,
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
data class AutomatikBetrieb(val feld: KartenFeld, val typ: BauteilTyp)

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
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val automatik: Set<AutomatikBetrieb> = emptySet(),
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
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val emittentenZeichen: String = "",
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
    /** Einzelpreise aus alten Spielständen, bis zur ersten Runde mit Umsatz und Menge. */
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
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val zugHandel: Map<SpielerId, Handelsmengen> = emptyMap(),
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
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val einzelzug: Boolean = false,
    @kotlinx.serialization.Transient
    val entwurf: de.teutonstudio.zentralbank.fachlogik.planung.ZugRechnung? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val flotte: List<Frachter> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val handelsbelege: List<Handelsbeleg> = emptyList(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val letzteLandschlachten: List<Landschlacht> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val anleiheVertraege: List<AnleiheVertrag> = emptyList(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val alleinspiel: Boolean = false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val aussenhandelsbelege: List<Aussenhandelsbeleg> = emptyList(),
    /** null erhält die ungewichtete Auswertung historischer Runden. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val handelsumsaetze: Map<Rohstoff, Handelsumsatz>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val kriegsurkunden: List<Kriegsurkunde> = emptyList(),
    /** Erst alle Standorte auswerten, danach die Kriege des Rundenwechsels entscheiden. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val offeneSiege: List<Belagerungssieg> = emptyList(),
    /** Eine aufgehobene Teilurkunde darf auch bei späteren Käufen keine neue Leistung bezeichnen. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val aufgehobeneTeilverkaeufe: Set<String> = emptySet(),
) {
    val mk3: Boolean get() = regelprofilId == Regelprofil.MK3_ID
    val regelVersion: String get() = when {
        einzelzug -> de.teutonstudio.zentralbank.fachlogik.engine.AKTUELLE_REGEL_VERSION
        !mk3 -> de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_MK2
        karte?.nahrungskette == false -> de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_MK3_DIREKT
        else -> de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_MK3_DUAL
    }

    /** Ausschließlich bei Neuanlage, nie beim Laden einer bestehenden Partie. */
    fun neuesRegelprofil() = copy(
        handelsumsaetze = emptyMap(),
        einzelzug = true,
        dualzugRegelnAktiv = true,
        zugStatus = zugStatus?.copy(phase = ZugPhase.Zug, prozug = zugStatus.prozug.copy(erfolgreichAbgeschlossen = false)),
        regelprofilId = Regelprofil.MK3_ID,
        karte = karte?.mitFestemGelaende(),
        geldpolitik = geldpolitik.copy(normaleAbweichung = Basispunkte(50), starkeAbweichung = Basispunkte(200)),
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
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val inflationsRunden: Int = 5,
) {
    init {
        require(inflationsRunden > 0) { "Die Preisinflation braucht mindestens eine Runde." }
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
    /** Kumulierte Ausgaben. Die Exporterlöse sind Ausgaben plus Saldo.
     * Bei alten Startständen ohne Einzelbuchungen ist nur der Saldo bekannt. */
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val importausgaben: Map<Rohstoff, Geld>? = null,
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
            importausgaben = letzterStand?.importausgaben,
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

/** Preise der bisher in der Runde gehandelten Waren. Nicht gehandelte behalten den Startpreis.
 * null steht für den Rundenwechsel oder einen Altbestand ohne Zwischenwerte. */
interface Zugpreisstand {
    val zeitpunkt: PreisZeitpunkt
    val zwischenpreise: Map<Rohstoff, Geld>?
}

@Serializable
data class PreisSnapshot(
    override val zeitpunkt: PreisZeitpunkt,
    val marktpreise: Map<Rohstoff, Geld>,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    override val zwischenpreise: Map<Rohstoff, Geld>? = null,
) : Zugpreisstand

@Serializable
enum class Spielabschnitt {
    RUNDE_NULL,
    REGULAER,
}

/** Getrennte Zähler je Spieler, auch beim gleichzeitigen Handel im Netzwerk. */
@Serializable
data class Handelsmengen(
    val importe: Map<Rohstoff, Long> = emptyMap(),
    val exporte: Map<Rohstoff, Long> = emptyMap(),
)

@Serializable
data class Handelsumsatz(val betrag: Geld, val menge: Long) {
    init { require(menge > 0 && betrag > Geld.NULL) }
    val stueckpreis: Geld get() = Geld.cent(betrag.centWert / menge.toBigInteger())
}
