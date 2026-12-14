package de.teutonstudio.zentralbank.fachlogik.planung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.Serializable

@Serializable
data class PlanEintrag(
    val id: String,
    val aktion: SpielAktion? = null,
    val einigungId: String? = null,
    val fest: Boolean = false,
    /** Übergangsbrücke für lokale Anleihengeschäfte ohne Aktionsgegenstück. */
    val legacyEreignis: SpielEreignis? = null,
) {
    init { require((aktion == null) != (legacyEreignis == null)) { "Ein Planschritt braucht genau eine Aktion oder ein Legacy-Ereignis." } }
}

@Serializable
data class PhasenPlan(
    val spieler: SpielerId,
    val zugId: Long,
    val phase: ZugPhase,
    val basisRevision: Long,
    val eintraege: List<PlanEintrag> = emptyList(),
)

@Serializable
data class PlanKonflikt(
    val eintragId: String,
    val meldung: String,
    val grund: String = "REGEL",
    val fehlmengen: Map<Rohstoff, Int> = emptyMap(),
    val position: Int? = null,
    val objekt: String? = null,
    val alternativen: List<String> = emptyList(),
)

/** Kontostände der Vorschau, ohne Rückverweise auf die vollständigen Spielzustände. */
data class PlanBestand(val geld: Geld, val rohstoffe: Map<Rohstoff, Int>)

data class PlanVerlauf(
    val anfang: PlanBestand,
    val nachSchritt: Map<String, PlanBestand>,
)

data class PlanAuswertung(
    val vorschau: SpielZustand,
    val konflikte: List<PlanKonflikt>,
    val ereignisse: List<SpielEreignis> = emptyList(),
    val rohstoffeVorPlan: Map<Rohstoff, Int> = emptyMap(),
    val verlauf: PlanVerlauf? = null,
)

@Serializable
data class PhasenRohstoffBestand(
    val spieler: SpielerId,
    val zugId: Long,
    val phase: ZugPhase,
    val phasenstart: Map<Rohstoff, Int>,
    val ohnePlan: Map<Rohstoff, Int>,
    val mitPlan: Map<Rohstoff, Int>,
)

/** Reine Vorschau: weder Ereignisverlauf noch verbindliche Bestände werden verändert. */
object PhasenPlanAuswertung {
    fun auswerten(basis: SpielZustand, plan: PhasenPlan, engine: SpielEngine): PlanAuswertung {
        val zug = basis.zugStatus
        if (zug == null || zug.zugId != plan.zugId || zug.phase != plan.phase || zug.spieler != plan.spieler) {
            return PlanAuswertung(basis, listOf(PlanKonflikt("", "Die Planung gehört nicht zur aktuellen Phase.")))
        }
        var vorschau = basis
        val konflikte = mutableListOf<PlanKonflikt>()
        val ereignisse = mutableListOf<SpielEreignis>()
        // Automatische Erträge gehören ebenfalls zur Vorschau der Prozugphase.
        if (zug.phase == ZugPhase.Prozug && !zug.prozug.begonnen) {
            engine.anwenden(vorschau, SpielAktion.ProzugBeginnen(zug.zugId)).fold(
                onSuccess = { vorschau = it.zustand; ereignisse += it.ereignisse },
                onFailure = { konflikte += PlanKonflikt("", it.message ?: "Prozug kann nicht vorbereitet werden.") },
            )
        }
        fun bestand() = vorschau.spieler.firstOrNull { it.id == plan.spieler }?.let {
            PlanBestand(it.geldkonto, it.rohstoffe)
        }
        val anfang = bestand()
        val schritte = linkedMapOf<String, PlanBestand>()
        plan.eintraege.forEach { eintrag ->
            val aktuellerZug = vorschau.zugStatus
            if (vorschau.ergebnis != null || aktuellerZug == null || aktuellerZug.zugId != plan.zugId ||
                aktuellerZug.spieler != plan.spieler || aktuellerZug.phase != plan.phase) {
                konflikte += PlanKonflikt(eintrag.id, "Ein vorheriger Planschritt beendet diese Phase bereits.")
                return@forEach
            }
            val aktion = eintrag.aktion
            val legacy = eintrag.legacyEreignis
            if (legacy != null) {
                SpielRegelwerk.wendeAn(vorschau, legacy).fold(
                    onSuccess = { vorschau = it; ereignisse += legacy },
                    onFailure = { konflikte += PlanKonflikt(eintrag.id, it.message ?: "Geschäft ist nicht mehr ausführbar.") },
                )
            } else if (aktion == null || aktion.istPhasenSteuerung() || aktion.istSofortigeVerhandlung()) {
                konflikte += PlanKonflikt(eintrag.id, "Diese Aktion kann nicht als Planschritt ausgeführt werden.")
            } else {
                engine.anwenden(vorschau, aktion).fold(
                    onSuccess = { vorschau = it.zustand; ereignisse += it.ereignisse },
                    onFailure = { fehler ->
                        val kosten = aktion.baukosten()
                        val frei = vorschau.frei(plan.spieler).rohstoffe
                        val fehlt = kosten.mapValues { (art, menge) -> menge - frei.getOrDefault(art, 0) }.filterValues { it > 0 }
                        val schiff = (aktion as? SpielAktion.EckGebaeudeBauen)?.seeanschluss?.frachter
                        konflikte += PlanKonflikt(eintrag.id, fehler.message ?: "Aktion ist nicht mehr ausführbar.",
                            when {
                                fehlt.isNotEmpty() -> "FEHLMENGE"
                                schiff != null && schiff !in de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
                                    .freieFrachter(vorschau, plan.spieler).map { it.id } -> "FRACHTER_NICHT_FREI"
                                else -> "REGEL"
                            }, fehlt, plan.eintraege.indexOf(eintrag) + 1, schiff,
                            if (fehlt.isEmpty()) emptyList() else listOf("Produktion", "Import", "Handel"))
                    },
                )
            }
            bestand()?.let { schritte[eintrag.id] = it }
        }
        return PlanAuswertung(vorschau, konflikte, ereignisse, anfang?.rohstoffe.orEmpty(),
            anfang?.let { PlanVerlauf(it, schritte) })
    }
}

fun SpielAktion.istPhasenSteuerung(): Boolean = this is SpielAktion.ProzugBeginnen ||
    this is SpielAktion.ProzugAbschliessen || this is SpielAktion.ProzugVarianteAnwenden || this == SpielAktion.ZugBeenden

fun SpielAktion.istAnnahme(): Boolean = this is SpielAktion.HandelsangebotAnnehmen ||
    this is SpielAktion.AnleihenangebotAnnehmen || this is SpielAktion.FriedensvertragAnnehmen

fun SpielAktion.istSofortigeVerhandlung(): Boolean = when (this) {
    is SpielAktion.HandelsangebotErstellen, is SpielAktion.HandelsangebotAblehnen,
    is SpielAktion.HandelsangebotZurueckziehen, is SpielAktion.AnleihenangebotErstellen,
    is SpielAktion.AnleihenangebotAblehnen, is SpielAktion.AnleihenangebotZurueckziehen,
    is SpielAktion.FriedensvertragVorschlagen, is SpielAktion.WaffenstillstandAnbieten -> true
    else -> istWaffenstillstandsAntwort()
}

fun SpielAktion.istWaffenstillstandsAntwort(): Boolean = when (this) {
    is SpielAktion.WaffenstillstandAnnehmen, is SpielAktion.WaffenstillstandAblehnen,
    is SpielAktion.WaffenstillstandZurueckziehen -> true
    else -> false
}

@Serializable
enum class EinigungsStatus { AUSSTEHEND, AUFGEHOBEN, AUSGEFUEHRT }

/** Öffentliche Verhandlungsinformation; die Ausführung bleibt ein regulärer Engine-Schritt. */
@Serializable
data class PhasenEinigung(
    val id: String,
    val aktion: SpielAktion,
    val spieler: SpielerId,
    val zugId: Long,
    val phase: ZugPhase,
    val beteiligte: Set<SpielerId>,
    val status: EinigungsStatus = EinigungsStatus.AUSSTEHEND,
)

fun SpielAktion.baukosten(): Map<Rohstoff, Int> = when (this) {
    is SpielAktion.EckGebaeudeBauen -> BauteilTyp.valueOf(typ.name).kosten
    is SpielAktion.EckGebaeudeAufwerten -> BauteilTyp.valueOf(zu.name).kosten
    is SpielAktion.SchieneBauen -> BauteilTyp.EISENBAHNLINIE.kosten
    is SpielAktion.FrachtschiffBauen -> BauteilTyp.FRACHTSCHIFF.kosten
    is SpielAktion.SeewegEinrichten -> if (frachter == null) BauteilTyp.FRACHTSCHIFF.kosten else emptyMap()
    is SpielAktion.AnlageErrichten -> when (val typ = anlage) {
        FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK.kosten
        is FeldAnlage.Wirtschaftsregion -> typ.bauteil.kosten
        else -> emptyMap()
    }
    else -> emptyMap()
}
