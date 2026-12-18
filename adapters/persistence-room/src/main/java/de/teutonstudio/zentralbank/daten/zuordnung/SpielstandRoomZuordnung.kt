package de.teutonstudio.zentralbank.daten.zuordnung

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielPlanungsDatensatz
import de.teutonstudio.zentralbank.anwendung.SpielstandStart
import de.teutonstudio.zentralbank.anwendung.neustart
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.daten.raumdatenbank.entitaet.SpielstandEntitaet
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val AKTUELLE_ROOM_FORMAT_VERSION = 6

private val spielstandJson = Json {
    classDiscriminator = "art"
    encodeDefaults = true
    ignoreUnknownKeys = true
}
private val ereignisListe = ListSerializer(SpielEreignis.serializer())
private val arbeitsbereichKarte = MapSerializer(
    String.serializer(),
    SpielerArbeitsbereichDatensatz.serializer(),
)

fun GespeichertesSpiel.zuEntitaet(): SpielstandEntitaet = SpielstandEntitaet(
    spielId = id,
    formatVersion = AKTUELLE_ROOM_FORMAT_VERSION,
    startzustandJson = spielstandJson.encodeToString(SpielZustand.serializer(), startzustand),
    ereignisseJson = spielstandJson.encodeToString(ereignisListe, ereignisse),
    arbeitsbereicheJson = spielstandJson.encodeToString(arbeitsbereichKarte, arbeitsbereiche),
    planungJson = spielstandJson.encodeToString(SpielPlanungsDatensatz(planungen, einigungen, planungsRevision, engineVersion, seed, auftraege, herkunft)),
)

fun SpielstandEntitaet.zuGespeichertemSpiel(): GespeichertesSpiel {
    require(formatVersion in 2..AKTUELLE_ROOM_FORMAT_VERSION) {
        if (formatVersion == 1) {
            "Spielstand $spielId verwendet das alte Zugformat 1. " +
                "Es enthält keine nachweisbaren Prozug-Buchungen und kann deshalb nicht sicher geladen werden."
        } else {
            "Spielstand $spielId verwendet die nicht unterstützte Formatversion $formatVersion."
        }
    }
    val planung = spielstandJson.decodeFromString<SpielPlanungsDatensatz>(planungJson)
    return GespeichertesSpiel(
        id = spielId,
        engineVersion = when (formatVersion) {
            6 -> requireNotNull(planung.engineVersion) { "Die Regelversion fehlt." }
            5 -> de.teutonstudio.zentralbank.fachlogik.engine.REGEL_VERSION_MK2
            else -> "4.1.0-mk2"
        },
        seed = planung.seed,
        auftraege = planung.auftraege,
        herkunft = planung.herkunft,
        planungen = planung.planungen,
        einigungen = planung.einigungen,
        planungsRevision = planung.revision,
        startzustand = SpielstandStart.lesen(spielstandJson, startzustandJson),
        ereignisse = spielstandJson.decodeFromString(ereignisListe, ereignisseJson),
        arbeitsbereiche = runCatching {
            spielstandJson.decodeFromString(arbeitsbereichKarte, arbeitsbereicheJson)
        }.getOrDefault(emptyMap()),
    )
}

/** Runde 0 liegt in einer eigenen Spalte. Selbst unlesbare Buchungen oder Pläne sind hier unerheblich. */
fun SpielstandEntitaet.alsNeustart(): GespeichertesSpiel {
    val start = SpielstandStart.lesen(spielstandJson, startzustandJson)
    val seed = runCatching {
        spielstandJson.parseToJsonElement(planungJson).jsonObject["seed"]?.jsonPrimitive?.longOrNull
    }.getOrNull()
    return GespeichertesSpiel(spielId, start, seed = seed).neustart()
}
