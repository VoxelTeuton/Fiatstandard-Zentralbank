package de.teutonstudio.zentralbank.fachlogik.aktion

import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheZeichnung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotId
import de.teutonstudio.zentralbank.fachlogik.modell.AnleihenAngebotId
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitId
import de.teutonstudio.zentralbank.fachlogik.modell.KriegId
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsSeite
import de.teutonstudio.zentralbank.fachlogik.modell.Friedensvertrag
import de.teutonstudio.zentralbank.fachlogik.modell.FriedensvertragId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

/**
 * Eine Absicht des Benutzers oder eines Agenten. Erst die [SpielEngine] entscheidet, ob daraus
 * akzeptierte [SpielEreignis]-Objekte entstehen. Aktionen werden deshalb nie als Verlauf
 * gespeichert.
 */
@Serializable
sealed interface SpielAktion {
    /** Persistente Spielerkonfiguration; kein lokaler UI-Schalter. */
    @Serializable
    sealed interface LagerAktion : SpielAktion {
        val spieler: SpielerId

        @Serializable
        @SerialName("lagerVerlagern")
        data class Verlagern(
            override val spieler: SpielerId,
            val von: KartenOrt,
            val nach: KartenOrt,
            val mengen: Map<Rohstoff, Int>,
            val erwarteteGebuehr: Geld? = null,
        ) : LagerAktion

        @Serializable
        @SerialName("lagerUeberschuss")
        data class UeberschussBehandeln(
            override val spieler: SpielerId,
            val standort: KartenEcke?,
            val exportieren: Map<Rohstoff, Int>,
            val entsorgen: Map<Rohstoff, Int>,
        ) : LagerAktion

        @Serializable
        @SerialName("lagerPluendern")
        data class Pluendern(
            override val spieler: SpielerId,
            val standort: KartenEcke,
            val lager: KartenOrt,
            val mengen: Map<Rohstoff, Int>,
        ) : LagerAktion
    }

    @Serializable
    data class SpielerStilSetzen(
        val spieler: SpielerId,
        val stil: SpielerStil,
    ) : SpielAktion

    @Serializable
    data class HauptbahnhofPlatzieren(
        val spieler: SpielerId,
        val ecke: KartenEcke,
    ) : SpielAktion

    @Serializable
    data class StartaufstellungBestaetigen(
        val spieler: SpielerId,
        val platzierungen: List<SpielAktion>,
    ) : SpielAktion

    @Serializable
    data class EckGebaeudeBauen(
        val spieler: SpielerId,
        val ecke: KartenEcke,
        val typ: EckGebaeudeTyp,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val seeanschluss: de.teutonstudio.zentralbank.fachlogik.modell.Seeanschluss? = null,
    ) : SpielAktion

    @Serializable
    data class EckGebaeudeAufwerten(
        val spieler: SpielerId,
        val ecke: KartenEcke,
        val zu: EckGebaeudeTyp,
    ) : SpielAktion

    @Serializable
    data class SchieneBauen(
        val spieler: SpielerId,
        val kante: KartenKante,
    ) : SpielAktion

    @Serializable
    data class AnlageErrichten(
        val spieler: SpielerId,
        val feld: KartenFeld,
        val anlage: FeldAnlage,
    ) : SpielAktion

    @Serializable
    data class BelegungAbreissen(
        val spieler: SpielerId,
        val ort: KartenOrt,
    ) : SpielAktion

    /** Die Kennung wird vom Spielkern vergeben. */
    @Serializable
    data class FrachtschiffBauen(val spieler: SpielerId, val hafen: KartenEcke) : SpielAktion

    @Serializable
    data class SeewegEinrichten(
        val spieler: SpielerId,
        val hafenA: KartenEcke,
        val hafenB: KartenEcke,
        val richtung: FrachtRichtung = FrachtRichtung.BEIDE,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val frachter: String? = null,
    ) : SpielAktion

    @Serializable
    data class SeewegEntfernen(
        val spieler: SpielerId,
        val id: String,
    ) : SpielAktion

    @Serializable
    sealed interface Offshore : SpielAktion {
        val spieler: SpielerId
        val feld: KartenFeld

        @Serializable
        data class BohrinselBauen(override val spieler: SpielerId, override val feld: KartenFeld) : Offshore

        @Serializable
        data class OelauftragSetzen(
            override val spieler: SpielerId,
            override val feld: KartenFeld,
            val hafen: KartenEcke,
            val vorhandenerFrachter: String? = null,
        ) : Offshore

        @Serializable
        data class OelauftragEntfernen(
            override val spieler: SpielerId,
            override val feld: KartenFeld,
        ) : Offshore

        @Serializable
        data class BohrinselUeberfallen(
            override val spieler: SpielerId,
            override val feld: KartenFeld,
            val kriegsschiff: String,
        ) : Offshore
    }

    /** Die Kennung wird vom Spielkern vergeben. */
    @Serializable
    data class KriegsEinheitBauen(
        val spieler: SpielerId,
        val typ: KriegsEinheitTyp,
        val kante: KartenKante,
    ) : SpielAktion

    /** Kompatible Einsetzentscheidung; die Kennung wird vom Spielkern vergeben. */
    @Serializable
    data class KriegsEinheitEinsetzen(
        val spieler: SpielerId,
        val gegner: SpielerId,
        val typ: KriegsEinheitTyp,
        val ort: KartenOrt,
    ) : SpielAktion

    @Serializable
    data class KriegsEinheitBewegen(
        val spieler: SpielerId,
        val id: String,
        val naechsteKante: KartenKante,
    ) : SpielAktion

    @Serializable
    data class KriegsEinheitenBewegen(
        val spieler: SpielerId,
        val ids: List<String>,
        val naechsteKante: KartenKante,
    ) : SpielAktion

    @Serializable
    data class VerwaltungsruineReparieren(
        val spieler: SpielerId,
        val ecke: KartenEcke,
    ) : SpielAktion

    @Serializable
    data class VerwaltungsruineAbreissen(
        val spieler: SpielerId,
        val ecke: KartenEcke,
    ) : SpielAktion

    /** Die Anleihe-ID und die Emissionsrunde bestimmt ausschließlich der Spielkern. */
    @Serializable
    data class AnleiheEmittieren(
        val spieler: SpielerId,
        val nennwert: Geld,
        val zinsBasispunkte: Int,
        val laufzeitRunden: Int,
        val zinsbetrag: Geld? = null,
        val erwerber: KontoId = KontoId.Bank,
        val erloes: Geld = nennwert,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val zeichnung: AnleiheZeichnung? = null,
    ) : SpielAktion

    @Serializable
    data class AnleiheFreiwilligZurueckkaufen(
        val spieler: SpielerId,
        val anleihe: AnleiheId,
        val preis: Geld,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val unterschriften: AnleiheUnterschriften? = null,
    ) : SpielAktion

    /** Ersetzt [alteAnleihe] vollständig; nur die Nennwertdifferenz wird ausgezahlt. */
    @Serializable
    data class AnleiheAufstocken(
        val spieler: SpielerId,
        val alteAnleihe: AnleiheId,
        val neuerNennwert: Geld,
        val zinsBasispunkte: Int,
        val laufzeitRunden: Int,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val zeichnung: AnleiheZeichnung? = null,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val zinsbetrag: Geld? = null,
    ) : SpielAktion

    @Serializable
    data class SchuldenstrichDurchfuehren(
        val spieler: SpielerId,
        val entfernteBahnwege: Int = 0,
    ) : SpielAktion

    /** mk3 reserviert die Leistung bis zur Antwort oder zum Ablauf. */
    @Serializable
    data class HandelsangebotErstellen(
        val spieler: SpielerId,
        val empfaenger: SpielerId? = null,
        val angeboteneRohstoffe: Map<Rohstoff, Int> = emptyMap(),
        val geforderteRohstoffe: Map<Rohstoff, Int> = emptyMap(),
        val angebotenerGeldbetrag: Geld = Geld.NULL,
        val geforderterGeldbetrag: Geld = Geld.NULL,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val mindestabnahme: Int? = null,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val gegenangebotZu: HandelsAngebotId? = null,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val kuerzel: String = "",
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val bereich: KartenEcke? = null,
    ) : SpielAktion

    @Serializable
    data class HandelsangebotAnnehmen(
        val spieler: SpielerId,
        val angebot: HandelsAngebotId,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val teilmenge: Int? = null,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val kuerzel: String = "",
    ) : SpielAktion

    @Serializable
    data class HandelsangebotAblehnen(
        val spieler: SpielerId,
        val angebot: HandelsAngebotId,
    ) : SpielAktion

    @Serializable
    data class HandelsangebotZurueckziehen(
        val spieler: SpielerId,
        val angebot: HandelsAngebotId,
    ) : SpielAktion

    @Serializable
    data class AnleihenangebotErstellen(
        val spieler: SpielerId,
        val empfaenger: SpielerId? = null,
        val anleihe: AnleiheId,
        val preis: Geld,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val verkaeuferZeichen: String = "",
    ) : SpielAktion

    @Serializable
    data class AnleihenangebotAnnehmen(
        val spieler: SpielerId,
        val angebot: AnleihenAngebotId,
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
        val kaeuferZeichen: String = "",
    ) : SpielAktion

    @Serializable
    data class AnleihenangebotAblehnen(
        val spieler: SpielerId,
        val angebot: AnleihenAngebotId,
    ) : SpielAktion

    @Serializable
    data class AnleihenangebotZurueckziehen(
        val spieler: SpielerId,
        val angebot: AnleihenAngebotId,
    ) : SpielAktion

    @Serializable
    data class ProzugBeginnen(val zugId: Long) : SpielAktion

    @Serializable
    data class VerarbeitungAusfuehren(
        val zugId: Long,
        val feld: KartenFeld,
        val laeufe: Int = 1,
        @OptIn(ExperimentalSerializationApi::class)
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val zutat: Rohstoff? = null,
    ) : SpielAktion

    @Serializable
    data class VerwaltungsstandortVersorgen(
        val zugId: Long,
        val ecke: KartenEcke,
    ) : SpielAktion

    @Serializable
    data class VerbindlichkeitBegleichen(
        val zugId: Long,
        val verbindlichkeit: VerbindlichkeitId,
    ) : SpielAktion

    /** Wendet eine vom Fachkern berechnete, geordnete Prozug-Variante atomar an. */
    @Serializable
    data class ProzugVarianteAnwenden(
        val zugId: Long,
        val schritte: List<ProzugVariantenSchritt>,
    ) : SpielAktion

    @Serializable
    sealed interface ProzugVariantenSchritt {
        @Serializable
        data class Versorgen(val ecke: KartenEcke) : ProzugVariantenSchritt

        @Serializable
        data class Verarbeiten(
            val feld: KartenFeld,
            @OptIn(ExperimentalSerializationApi::class)
            @EncodeDefault(EncodeDefault.Mode.NEVER)
            val zutat: Rohstoff? = null,
        ) : ProzugVariantenSchritt
    }

    @Serializable
    data class ProzugAbschliessen(val zugId: Long) : SpielAktion

    /** Autoritative letzte Prüfung, nachdem sämtliche normalen Rettungswege ausgeschöpft sind. */
    @Serializable
    data class ZahlungsunfaehigkeitFeststellen(
        val spieler: SpielerId,
        val zugId: Long,
    ) : SpielAktion

    @Serializable
    data object ZugBeenden : SpielAktion

    @Serializable
    data class WarenkorbAendern(val warenkorb: Map<Rohstoff, Int>) : SpielAktion

    @Serializable
    data class RohstoffHandeln(
        val kaeufer: SpielerId,
        val verkaeufer: SpielerId,
        val rohstoff: Rohstoff,
        val menge: Int,
        val preis: Geld,
    ) : SpielAktion

    @Serializable
    data class MitAuslandHandeln(
        val spieler: SpielerId,
        val rohstoff: Rohstoff,
        val menge: Int,
        val preis: Geld,
        @SerialName("handelsart") val art: AussenhandelsArt,
    ) : SpielAktion

    @Serializable
    data class KriegErklaeren(
        val aggressor: SpielerId,
        val verteidiger: SpielerId,
    ) : SpielAktion

    @Serializable
    data class KriegsAllianzBeitreten(
        val spieler: SpielerId,
        val krieg: KriegId,
        val seite: KriegsSeite,
    ) : SpielAktion

    @Serializable
    data class WaffenstillstandAnbieten(
        val spieler: SpielerId,
        val krieg: KriegId,
        val gegner: SpielerId,
    ) : SpielAktion

    @Serializable
    data class WaffenstillstandAnnehmen(
        val spieler: SpielerId,
        val krieg: KriegId,
        val von: SpielerId,
    ) : SpielAktion

    @Serializable
    data class WaffenstillstandAblehnen(
        val spieler: SpielerId,
        val krieg: KriegId,
        val von: SpielerId,
    ) : SpielAktion

    @Serializable
    data class WaffenstillstandZurueckziehen(
        val spieler: SpielerId,
        val krieg: KriegId,
        val an: SpielerId,
    ) : SpielAktion

    @Serializable
    data class KriegKapitulieren(
        val spieler: SpielerId,
        val krieg: KriegId,
    ) : SpielAktion

    @Serializable
    data class KriegsurkundeBeantworten(
        val spieler: SpielerId, val vertrag: FriedensvertragId, val fassung: Int,
        val ablehnen: Boolean = false, val zeichen: String = "",
    ) : SpielAktion

    @Serializable
    data class FriedensvertragVorschlagen(
        val spieler: SpielerId,
        val vertrag: Friedensvertrag,
    ) : SpielAktion

    @Serializable
    data class FriedensvertragAnnehmen(
        val spieler: SpielerId,
        val vertrag: FriedensvertragId,
    ) : SpielAktion

    @Serializable
    data class UnabhaengigenFriedenSchliessen(
        val spieler: SpielerId,
        val krieg: KriegId,
        val gegner: SpielerId,
    ) : SpielAktion

    @Serializable
    data class RessourcenUebertragen(
        val spieler: SpielerId,
        val empfaenger: SpielerId,
        val rohstoffe: Map<Rohstoff, Int> = emptyMap(),
        val geld: Geld = Geld.NULL,
    ) : SpielAktion

}
