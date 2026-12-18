package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.mitAktuellenSeewegen
import kotlinx.serialization.KSerializer
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.*

/** Nur Archivdaten dürfen vorübergehend einen inzwischen geschlossenen Wasserweg enthalten. */
object SpielstandStart : KSerializer<SpielZustand> {
    private val standard = SpielZustand.serializer()
    override val descriptor = standard.descriptor
    override fun serialize(encoder: Encoder, value: SpielZustand) = standard.serialize(encoder, value)

    override fun deserialize(decoder: Decoder): SpielZustand {
        if (decoder !is JsonDecoder) return standard.deserialize(decoder)
        val daten = decoder.decodeJsonElement()
        return try {
            decoder.json.decodeFromJsonElement(standard, daten)
        } catch (_: FehlenderWasserweg) {
            historisch(decoder.json, daten.jsonObject)
        }
    }

    /** Room kann den üblichen Fall ohne zusätzlichen JSON-Baum direkt einlesen. */
    fun lesen(json: Json, daten: String): SpielZustand = try {
        json.decodeFromString(standard, daten)
    } catch (_: FehlenderWasserweg) {
        historisch(json, json.parseToJsonElement(daten).jsonObject)
    }

    private fun historisch(json: Json, daten: JsonObject): SpielZustand {
        val karte = daten.getValue("karte").jsonObject
        val alt = JsonObject(karte + ("historischeWasserwege" to JsonPrimitive(true)))
        return json.decodeFromJsonElement(standard, JsonObject(daten + ("karte" to alt)))
    }
}

/**
 * Die Karte bleibt während einer Partie geometrisch gleich. Auch aufgelöste und umgelegte
 * Verbindungen müssen bis zum damaligen Zugende für die alten Lieferungen nutzbar bleiben.
 * Ein abschließendes Ereignis stellt nur die noch aktiven Routen auf die neuen Regeln um.
 */
internal fun GespeichertesSpiel.pruefeArchivSeewege(): GespeichertesSpiel {
    val karte = startzustand.karte ?: return this
    if (SpielEreignis.SeewegeAktualisiert in ereignisse) return this
    if (ereignisse.isEmpty()) {
        val geprueft = startzustand.mitAktuellenSeewegen()
        return if (geprueft === startzustand) this else copy(startzustand = geprueft)
    }

    var oelfahrtPruefen = false
    var aussenhandel = false
    val neueHaefen = mutableSetOf<KartenEcke>()
    fun betroffen(e: SpielEreignis): Boolean = when (e) {
        is SpielEreignis.SeewegEingerichtet -> karte.kuerzesterWasserweg(e.hafenA, e.hafenB) == null
        is SpielEreignis.SeewegRouteGeaendert -> karte.kuerzesterWasserweg(e.hafenA, e.hafenB) == null
        is SpielEreignis.EckGebaeudeGebaut -> {
            if (e.typ.frachterLiegeplaetze > 0) neueHaefen.add(e.ecke)
            e.seeanschluss?.let { karte.kuerzesterWasserweg(e.ecke, it.gegenhafen) == null } == true
        }
        is SpielEreignis.OffshoreAusgefuehrt -> {
            val auftrag = e.aktion as? SpielAktion.Offshore.OelauftragSetzen
            if (auftrag != null && auftrag.feld.ecken().none { karte.kuerzesterWasserweg(auftrag.hafen, it) != null }) {
                // Ein anderer Teil der Bohrinselgruppe kann weiterhin erreichbar sein.
                oelfahrtPruefen = true
            }
            false
        }
        is SpielEreignis.ZugplanGebucht -> e.posten.any { betroffen(it.ereignis) }
        is SpielEreignis.AuslandsHandel -> { aussenhandel = true; false }
        else -> false
    }
    if (!karte.historischeWasserwege && startzustand.mitAktuellenSeewegen() === startzustand &&
        !ereignisse.any(::betroffen)
    ) {
        // Ein abgeschlossener Import am heutigen Binnenmeer behält den damals geprüften Preis.
        if (!oelfahrtPruefen) {
            if (!aussenhandel) return this
            val haefen = karte.belegung.ecken.filter { it.typ.frachterLiegeplaetze > 0 }.map { it.position } + neueHaefen
            if (haefen.all(karte.gewaesser::hatMeereszugang)) return this
        }
        try {
            SpielAblauf(startzustand, ereignisse)
            return this
        } catch (_: IllegalArgumentException) {
            // Im zweiten Durchlauf werden auch historische Preise und alle übrigen Regeln geprüft.
        }
    }
    val start = startzustand.copy(karte = karte.copy(historischeWasserwege = true))
    return copy(startzustand = start, ereignisse = ereignisse + SpielEreignis.SeewegeAktualisiert)
}
