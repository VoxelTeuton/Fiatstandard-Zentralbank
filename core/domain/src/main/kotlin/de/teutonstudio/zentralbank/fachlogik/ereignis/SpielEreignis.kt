package de.teutonstudio.zentralbank.fachlogik.ereignis

import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.AutomatikBetrieb
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitId
import de.teutonstudio.zentralbank.fachlogik.modell.AusscheidensGrund
import de.teutonstudio.zentralbank.fachlogik.modell.SpielErgebnis
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebot
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotId
import de.teutonstudio.zentralbank.fachlogik.modell.AnleihenAngebot
import de.teutonstudio.zentralbank.fachlogik.modell.AnleihenAngebotId
import de.teutonstudio.zentralbank.fachlogik.modell.KriegId
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsSeite
import de.teutonstudio.zentralbank.fachlogik.modell.Friedensvertrag
import de.teutonstudio.zentralbank.fachlogik.modell.FriedensvertragId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerPaar
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

@Serializable
sealed interface SpielEreignis {
    @Serializable
    @SerialName("lagerAktionAusgefuehrt")
    data class LagerAktionAusgefuehrt(val aktion: SpielAktion.LagerAktion) : SpielEreignis

    @Serializable
    data class SpielerStilGesetzt(
        val spieler: SpielerId,
        val stil: SpielerStil,
    ) : SpielEreignis

    @Serializable
    data class HandelsangebotErstellt(val angebot: HandelsAngebot) : SpielEreignis

    @Serializable
    data class HandelsangebotAngenommen(
        val angebot: HandelsAngebotId,
        val angenommenVon: SpielerId,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val teilmenge: Int? = null,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val kuerzel: String = "",
    ) : SpielEreignis

    @Serializable
    data class HandelsangebotAbgelehnt(
        val angebot: HandelsAngebotId,
        val abgelehntVon: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class HandelsangebotZurueckgezogen(
        val angebot: HandelsAngebotId,
        val spieler: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class AnleihenangebotErstellt(val angebot: AnleihenAngebot) : SpielEreignis

    @Serializable
    data class AnleihenangebotAngenommen(
        val angebot: AnleihenAngebotId,
        val angenommenVon: SpielerId,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val kaeuferZeichen: String = "",
    ) : SpielEreignis

    @Serializable
    data class AnleihenangebotAbgelehnt(
        val angebot: AnleihenAngebotId,
        val abgelehntVon: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class AnleihenangebotZurueckgezogen(
        val angebot: AnleihenAngebotId,
        val spieler: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class AngeboteAbgelaufen(
        val handelsangebote: List<HandelsAngebotId>,
        val anleihenangebote: List<AnleihenAngebotId>,
    ) : SpielEreignis

    @Serializable
    data class SpielerAusgeschieden(
        val spieler: SpielerId,
        val grund: AusscheidensGrund,
    ) : SpielEreignis

    @Serializable
    data class PartieBeendet(val ergebnis: SpielErgebnis) : SpielEreignis

    /** Nur beim Anlegen einer eigenen Fortsetzung, keine Spieleraktion. */
    @Serializable
    data class AlleinspielBegonnen(val gleitendeInflation: Boolean = false) : SpielEreignis

    @Serializable
    data object BankUndOffshoreRegelnAktiviert : SpielEreignis

    @Serializable
    data object DualzugRegelnAktiviert : SpielEreignis

    @Serializable
    data object EinzelzugAktiviert : SpielEreignis

    /** Abschluss der historischen Wasserregeln. Neue Spielzüge verwenden nur offene Durchfahrten. */
    @Serializable
    data object SeewegeAktualisiert : SpielEreignis

    @Serializable
    data class ZugplanGebucht(
        val zugId: Long,
        val posten: List<de.teutonstudio.zentralbank.fachlogik.planung.Zugposten>,
        /** Ältere gebuchte Züge haben den damals offenen Rundenzins noch bezahlt. */
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val zinsentfall: Boolean = false,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val automatik: Set<AutomatikBetrieb> = emptySet(),
        /** Frühere Buchungen erlaubten an jedem Gleis fremde Betriebe und drei Zinsrunden. */
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val standortpruefung: Boolean = false,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val unversorgt: Set<KartenEcke> = emptySet(),
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val rueckabwicklungen: List<de.teutonstudio.zentralbank.fachlogik.planung.Rueckabwicklungsvertrag> = emptyList(),
        /** Ältere Buchungen zählten auch Häfen mit ausgesetzter Instandhaltung. */
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val hafenversorgung: Boolean = false,
    ) : SpielEreignis

    @Serializable
    data class ProzugBegonnen(
        val zugId: Long,
        // Frühere Ereignisse bezogen vom Förster direkt den Baustoff.
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val holzkette: Boolean = false,
        // Vor 5.5 wurden bei der Zugeröffnung nur 1 bzw. 2 Schweröl reserviert.
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val erhoehterHafenbedarf: Boolean = false,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val hafenkohle: Boolean = false,
    ) : SpielEreignis {
        constructor(zugId: Long) : this(zugId, holzkette = true, hafenkohle = true)
    }

    @Serializable
    data class VerarbeitungAusgefuehrt(
        val zugId: Long,
        val feld: KartenFeld,
        val laeufe: Int,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val zutat: Rohstoff? = null,
    ) : SpielEreignis

    @Serializable
    data class VerwaltungsstandortVersorgt(
        val zugId: Long,
        val ecke: KartenEcke,
    ) : SpielEreignis

    @Serializable
    data class VerbindlichkeitBeglichen(
        val zugId: Long,
        val verbindlichkeit: VerbindlichkeitId,
    ) : SpielEreignis

    @Serializable
    data class ProzugErfolgreichAbgeschlossen(
        val zugId: Long,
    ) : SpielEreignis

    @Serializable
    data class WarenkorbGeaendert(
        val warenkorb: Map<Rohstoff, Int>,
    ) : SpielEreignis

    @Serializable
    data class RohstoffEinnahme(
        val spieler: SpielerId,
        val mengen: Map<Rohstoff, Int>,
    ) : SpielEreignis

    @Serializable
    data class RohstoffAusgabe(
        val spieler: SpielerId,
        val mengen: Map<Rohstoff, Int>,
    ) : SpielEreignis

    @Serializable
    data class Transaktion(
        val von: KontoId,
        val an: KontoId,
        val betrag: Geld,
        val grund: TransaktionsGrund,
    ) : SpielEreignis

    @Serializable
    data class AnleiheGekauft(
        val anleihe: AnleiheId,
        val kaeufer: SpielerId,
        val verkaeufer: KontoId,
        val preis: Geld,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val unterschriften: AnleiheUnterschriften? = null,
    ) : SpielEreignis

    @Serializable
    data class AnleiheVerkauft(
        val anleihe: AnleiheId,
        val verkaeufer: SpielerId,
        val kaeufer: KontoId,
        val preis: Geld,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val mitStandortbonus: Boolean = false,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val unterschriften: AnleiheUnterschriften? = null,
    ) : SpielEreignis {
        // Alte Speicherstände ohne Kennzeichen behalten die damalige Einzelbelegung.
        constructor(anleihe: AnleiheId, verkaeufer: SpielerId, kaeufer: KontoId, preis: Geld) :
            this(anleihe, verkaeufer, kaeufer, preis, mitStandortbonus = kaeufer == KontoId.Bank)
    }

    @Serializable
    data class AnleiheFaellig(
        val anleihe: AnleiheId,
    ) : SpielEreignis

    @Serializable
    data class AnleiheEmittiert(
        val anleihe: Anleihe,
        val erwerber: KontoId,
        val erloes: Geld,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val mitStandortbonus: Boolean = false,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val unterschriften: AnleiheUnterschriften? = null,
    ) : SpielEreignis {
        // Alte Speicherstände ohne Kennzeichen behalten die damalige Einzelbelegung.
        constructor(anleihe: Anleihe, erwerber: KontoId, erloes: Geld) :
            this(anleihe, erwerber, erloes, mitStandortbonus = erwerber == KontoId.Bank)
    }

    @Serializable
    data class AnleiheFreiwilligZurueckgekauft(
        val anleihe: AnleiheId,
        val emittent: SpielerId,
        val preis: Geld,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val unterschriften: AnleiheUnterschriften? = null,
    ) : SpielEreignis

    @Serializable
    data class AnleiheAufgestockt(
        val alteAnleihe: AnleiheId,
        val neueAnleihe: Anleihe,
        val glaeubiger: KontoId,
        val liquiditaetsDifferenz: Geld,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val mitStandortbonus: Boolean = false,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val unterschriften: AnleiheUnterschriften? = null,
    ) : SpielEreignis {
        // Alte Speicherstände ohne Kennzeichen behalten die damalige Einzelbelegung.
        constructor(alteAnleihe: AnleiheId, neueAnleihe: Anleihe, glaeubiger: KontoId, liquiditaetsDifferenz: Geld) :
            this(alteAnleihe, neueAnleihe, glaeubiger, liquiditaetsDifferenz, mitStandortbonus = glaeubiger == KontoId.Bank)
    }

    @Serializable
    data class RohstoffHandel(
        val kaeufer: SpielerId,
        val verkaeufer: SpielerId,
        val rohstoff: Rohstoff,
        val menge: Int,
        val preis: Geld,
    ) : SpielEreignis

    @Serializable
    data class AuslandsHandel(
        val spieler: SpielerId,
        val rohstoff: Rohstoff,
        val menge: Int,
        val preis: Geld,
        @SerialName("handelsart") val art: AussenhandelsArt,
        // Bereits gespeicherte Geschäfte wurden noch mit konstantem Hafentarif abgerechnet.
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val mengenpreis: Boolean = false,
    ) : SpielEreignis

    @Serializable
    /** Kompatibilitätsereignis für bestehende Ereignisverläufe ohne Kartenort. */
    data class Expansion(
        val spieler: SpielerId,
        val bauteil: BauteilTyp,
    ) : SpielEreignis

    @Serializable
    data class HauptbahnhofPlatziert(
        val spieler: SpielerId,
        val ecke: KartenEcke,
    ) : SpielEreignis

    @Serializable
    data class EckGebaeudeGebaut(
        val spieler: SpielerId,
        val ecke: KartenEcke,
        val typ: EckGebaeudeTyp,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val seeanschluss: de.teutonstudio.zentralbank.fachlogik.modell.Seeanschluss? = null,
    ) : SpielEreignis

    @Serializable
    data class EckGebaeudeAufgewertet(
        val spieler: SpielerId,
        val ecke: KartenEcke,
        val zu: EckGebaeudeTyp,
    ) : SpielEreignis

    @Serializable
    data class SchieneGebaut(
        val spieler: SpielerId,
        val kante: KartenKante,
    ) : SpielEreignis

    @Serializable
    data class NeutraleAnlageErrichtet(
        val errichter: SpielerId,
        val feld: KartenFeld,
        val anlage: FeldAnlage,
    ) : SpielEreignis

    @Serializable
    data class KartenBelegungEntfernt(
        val spieler: SpielerId,
        val ort: KartenOrt,
        val grund: KartenAenderungsGrund = KartenAenderungsGrund.SPIELERAKTION,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val schienenerstattung: Boolean = false,
    ) : SpielEreignis

    @Serializable
    data class KartenBauwerkZustandGeaendert(
        val spieler: SpielerId,
        val ort: KartenOrt,
        val zustand: BauwerkZustand,
        val grund: KartenAenderungsGrund,
    ) : SpielEreignis

    @Serializable
    data class FeldAnlagenZustandGeaendert(
        val spieler: SpielerId,
        val feld: KartenFeld,
        val zustand: AnlagenZustand,
        val grund: KartenAenderungsGrund,
    ) : SpielEreignis

    @Serializable
    data class FrachtschiffGebaut(val spieler: SpielerId, val hafen: KartenEcke) : SpielEreignis

    @Serializable
    data class SeewegEingerichtet(
        val id: String,
        val spieler: SpielerId,
        val hafenA: KartenEcke,
        val hafenB: KartenEcke,
        val richtung: FrachtRichtung,
    ) : SpielEreignis

    @Serializable
    data class SeewegEntfernt(
        val spieler: SpielerId,
        val id: String,
    ) : SpielEreignis

    @Serializable
    data class SeewegRouteGeaendert(
        val spieler: SpielerId,
        val id: String,
        val hafenA: KartenEcke,
        val hafenB: KartenEcke,
    ) : SpielEreignis

    @Serializable
    data class OffshoreAusgefuehrt(val aktion: SpielAktion.Offshore) : SpielEreignis

    @Serializable
    data class KriegsEinheitEingesetzt(
        val id: String,
        val spieler: SpielerId,
        val gegner: SpielerId,
        val typ: KriegsEinheitTyp,
        val ort: KartenOrt,
    ) : SpielEreignis

    @Serializable
    data class KriegsEinheitGebaut(
        val id: String,
        val spieler: SpielerId,
        val typ: KriegsEinheitTyp,
        val kante: KartenKante,
    ) : SpielEreignis

    @Serializable
    data class KriegsEinheitBewegt(
        val spieler: SpielerId,
        val id: String,
        /** Jede Kante ist ein einzelner Schritt nach der aktuellen Position. */
        val weg: List<KartenKante>,
        /** Wegindizes, an denen der Frachter unter einer befahrbaren Schienenbrücke durchfährt. */
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val unterBruecken: Set<Int>? = null,
    ) : SpielEreignis

    @Serializable
    data class KriegsEinheitenBewegt(
        val spieler: SpielerId,
        val ids: List<String>,
        /** Jede Kante ist ein gemeinsamer Schritt nach der aktuellen Position. */
        val weg: List<KartenKante>,
        /** Wegindizes, an denen der Frachter unter einer befahrbaren Schienenbrücke durchfährt. */
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val unterBruecken: Set<Int>? = null,
    ) : SpielEreignis

    @Serializable
    data class KriegsEinheitEntfernt(
        val spieler: SpielerId,
        val id: String,
    ) : SpielEreignis

    @Serializable
    data class KampfAufgeloest(
        val angreifer: SpielerId,
        val verteidiger: SpielerId,
        val typ: KriegsEinheitTyp,
        val kante: KartenKante,
        val angreiferVorher: Int,
        val verteidigerVorher: Int,
        val angreiferNachher: Int,
        val verteidigerNachher: Int,
    ) : SpielEreignis

    @Serializable
    data class KriegErklaert(
        val aggressor: SpielerId,
        val verteidiger: SpielerId,
        val krieg: KriegId = KriegId(
            listOf(aggressor.wert, verteidiger.wert).sorted()
                .joinToString(prefix = "krieg-", separator = "-"),
        ),
    ) : SpielEreignis

    @Serializable
    data class KriegsAllianzBeigetreten(
        val krieg: KriegId,
        val spieler: SpielerId,
        val seite: KriegsSeite,
    ) : SpielEreignis

    @Serializable
    data class WaffenstillstandAngeboten(
        val krieg: KriegId,
        val von: SpielerId,
        val an: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class WaffenstillstandGeschlossen(
        val krieg: KriegId,
        val paar: SpielerPaar,
        val angenommenVon: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class WaffenstillstandAbgelehnt(
        val krieg: KriegId,
        val von: SpielerId,
        val an: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class WaffenstillstandZurueckgezogen(
        val krieg: KriegId,
        val von: SpielerId,
        val an: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class WaffenstillstandsangebotAufgehoben(
        val krieg: KriegId,
        val von: SpielerId,
        val an: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class BelagerungGewonnen(val krieg: KriegId) : SpielEreignis

    @Serializable
    data class AllianzVerlassen(val krieg: KriegId, val spieler: SpielerId) : SpielEreignis

    @Serializable
    data class KriegsurkundeBeantwortet(
        val spieler: SpielerId, val vertrag: FriedensvertragId, val fassung: Int,
        val ablehnen: Boolean, val zeichen: String,
    ) : SpielEreignis

    @Serializable
    data class KriegKapituliert(
        val krieg: KriegId,
        val spieler: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class FriedensvertragVorgeschlagen(val vertrag: Friedensvertrag) : SpielEreignis

    @Serializable
    data class FriedensvertragAngenommen(
        val vertrag: FriedensvertragId,
        val spieler: SpielerId,
    ) : SpielEreignis

    @Serializable
    data class FriedensvertragAbgeschlossen(val vertrag: Friedensvertrag) : SpielEreignis

    @Serializable
    data class Schuldenstrich(
        val spieler: SpielerId,
        val entfernteBahnwege: Int,
    ) : SpielEreignis

    @Serializable
    data class ZentralbankgeldGeschoepft(
        val spieler: SpielerId,
        val betrag: Geld,
        val grund: String,
    ) : SpielEreignis

    @Serializable
    data class VerwaltungsruineRepariert(
        val spieler: SpielerId,
        val ecke: KartenEcke,
    ) : SpielEreignis

    @Serializable
    data class VerwaltungsruineAbgerissen(
        val spieler: SpielerId,
        val ecke: KartenEcke,
    ) : SpielEreignis

    @Serializable
    data class BelagerungAktualisiert(
        val standort: KartenEcke,
        val rundeFortschreiben: Boolean = false,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val holzkette: Boolean = false,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val nurBahnhofsverbindungen: Boolean = false,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val siegMelden: Boolean = false,
    ) : SpielEreignis {
        constructor(standort: KartenEcke, rundeFortschreiben: Boolean = false) :
            this(standort, rundeFortschreiben, holzkette = true, nurBahnhofsverbindungen = true,
                    siegMelden = rundeFortschreiben)
    }

    @Serializable
    data class RessourcenUebertragen(
        val von: SpielerId,
        val an: SpielerId,
        val rohstoffe: Map<Rohstoff, Int>,
        val geld: Geld,
    ) : SpielEreignis

    @Serializable
    data class RundenwerteAktualisiert(
        val runde: Int,
        val marktpreise: Map<Rohstoff, Geld>,
        val leitzins: Basispunkte,
    ) : SpielEreignis

    /** Autoritativer Preisstand unmittelbar nach dem Ende eines Spielerzuges. */
    @Serializable
    data class PreisstandNachZugGespeichert(
        val zeitpunkt: de.teutonstudio.zentralbank.fachlogik.modell.PreisZeitpunkt,
        val marktpreise: Map<Rohstoff, Geld>,
    ) : SpielEreignis

    /** Vollständig vom Domain-Kern berechneter Beginn einer neuen Runde. */
    @Serializable
    data class RundeBegonnen(
        val runde: Int,
        val marktpreise: Map<Rohstoff, Geld>,
        val leitzins: Basispunkte,
        val preisinflation: Basispunkte? = null,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val mengengewichtet: Boolean = false,
    ) : SpielEreignis

    @Serializable
    data object ZugBeendet : SpielEreignis
}

@Serializable
enum class AussenhandelsArt {
    IMPORT,
    EXPORT,
}

@Serializable
enum class TransaktionsGrund {
    ROHSTOFFHANDEL,
    ANLEIHENHANDEL,
    ZINS,
    RUECKZAHLUNG,
    ANLEIHE_AUFSTOCKUNG,
    KRIEGSSCHULD,
    ZENTRALBANK_SCHULDENSTRICH,
    SONSTIGES,
}

@Serializable
enum class KartenAenderungsGrund {
    SPIELERAKTION,
    BELAGERUNG,
    SCHULDENSTRICH,
    REGELFOLGE,
}
