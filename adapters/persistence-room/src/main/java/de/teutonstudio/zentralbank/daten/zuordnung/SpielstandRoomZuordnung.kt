package de.teutonstudio.zentralbank.daten.zuordnung

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielPlanungsDatensatz
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.daten.raumdatenbank.entitaet.SpielstandEntitaet
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val AKTUELLE_ROOM_FORMAT_VERSION = 5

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
    planungJson = spielstandJson.encodeToString(SpielPlanungsDatensatz(planungen, einigungen, planungsRevision)),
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
        engineVersion = if (formatVersion >= 5) de.teutonstudio.zentralbank.anwendung.AKTUELLE_ENGINE_VERSION else "4.1.0-mk2",
        planungen = planung.planungen,
        einigungen = planung.einigungen,
        planungsRevision = planung.revision,
        startzustand = spielstandJson.decodeFromString(
            SpielZustand.serializer(),
            startzustandJson,
        ),
        ereignisse = spielstandJson.decodeFromString(ereignisListe, ereignisseJson),
        arbeitsbereiche = runCatching {
            spielstandJson.decodeFromString(arbeitsbereichKarte, arbeitsbereicheJson)
        }.getOrDefault(emptyMap()),
    )
}
