package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.SpielSchrittErgebnis
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.JsonElement
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Orchestriert Laden, serverseitige Validierung und Speichern ohne Transportwissen. */
class SpielDienst(
    private val spielAblage: SpielAblage,
    private val engine: SpielEngine = StandardSpielEngine(automatischenProzugBeginnen = false),
) {
    private val spielSperren = ConcurrentHashMap<Long, Mutex>()

    suspend fun spielErstellen(
        id: Long,
        startzustand: SpielZustand,
        seed: Long? = null,
    ): GespeichertesSpiel = mitSpielsperre(id) {
        require(id >= 0) { "Spielstand-ID darf nicht negativ sein." }
        require(spielAblage.spielLaden(id) == null) { "Spielstand $id existiert bereits." }
        GespeichertesSpiel(id = id, startzustand = startzustand, seed = seed).also {
            spielAblage.spielSpeichern(it)
        }
    }

    suspend fun spielLaden(id: Long): GespeichertesSpiel? =
        spielAblage.spielLaden(id)?.also(::pruefeMk2Kompatibilitaet)

    suspend fun zustandLaden(id: Long): SpielZustand? = spielLaden(id)?.aktuellerZustand()

    suspend fun erlaubteAktionen(id: Long, spieler: SpielerId): List<SpielAktion> =
        spielLaden(id)?.let { gespeichert ->
            gespeichert.sitzung(engine).erlaubteAktionen(spieler)
        }.orEmpty()

    suspend fun aktionAusfuehren(
        id: Long,
        aktion: SpielAktion,
    ): Result<SpielSchrittErgebnis> = mitSpielsperre(id) {
        runCatching {
            val gespeichert = requireNotNull(spielAblage.spielLaden(id)) {
                "Spielstand $id wurde nicht gefunden."
            }.also(::pruefeMk2Kompatibilitaet)
            val sitzung = gespeichert.sitzung(engine)
            val ergebnis = sitzung.planungsAktionAnwenden(aktion).getOrThrow()
            spielAblage.spielSpeichern(
                sitzung.alsGespeichertesSpiel(
                    id = id,
                    seed = gespeichert.seed,
                    arbeitsbereiche = gespeichert.arbeitsbereiche,
                ),
            )
            ergebnis
        }
    }

    suspend fun planAendern(
        id: Long,
        spieler: SpielerId,
        eintragId: String?,
        ersatz: SpielAktion? = null,
        legacyPreis: de.teutonstudio.zentralbank.fachlogik.modell.Geld? = null,
    ): Result<Unit> = mitSpielsperre(id) {
        runCatching {
            val gespeichert = requireNotNull(spielLaden(id)) { "Spielstand nicht gefunden." }
            val sitzung = gespeichert.sitzung(engine)
            if (legacyPreis != null) {
                require(ersatz == null && eintragId != null)
                sitzung.planLegacyPreisAendern(spieler, eintragId, legacyPreis).getOrThrow()
            } else if (eintragId == null) sitzung.planZuruecksetzen(spieler).getOrThrow()
            else sitzung.planEintragAendern(spieler, eintragId, ersatz).getOrThrow()
            spielAblage.spielSpeichern(sitzung.alsGespeichertesSpiel(id, gespeichert.seed, gespeichert.arbeitsbereiche))
        }
    }

    suspend fun arbeitsbereichLaden(
        id: Long,
        spieler: SpielerId,
    ): SpielerArbeitsbereichDatensatz? = spielLaden(id)?.let { gespeichert ->
        require(gespeichert.startzustand.spieler.any { it.id == spieler }) {
            "Spieler ${spieler.wert} gehoert nicht zu Spiel $id."
        }
        gespeichert.arbeitsbereiche[spieler.wert]
    }

    suspend fun arbeitsbereichSpeichern(
        id: Long,
        spieler: SpielerId,
        eventSchemaVersion: Int,
        inhalt: JsonElement,
    ): SpielerArbeitsbereichDatensatz = mitSpielsperre(id) {
        require(eventSchemaVersion > 0) { "Die Event-Schemaversion muss positiv sein." }
        val gespeichert = requireNotNull(spielAblage.spielLaden(id)) {
            "Spielstand $id wurde nicht gefunden."
        }.also(::pruefeMk2Kompatibilitaet)
        require(gespeichert.startzustand.spieler.any { it.id == spieler }) {
            "Spieler ${spieler.wert} gehoert nicht zu Spiel $id."
        }
        val vorher = gespeichert.arbeitsbereiche[spieler.wert]
        val neu = SpielerArbeitsbereichDatensatz(
            revision = (vorher?.revision ?: 0L) + 1L,
            eventSchemaVersion = eventSchemaVersion,
            inhalt = inhalt,
        )
        spielAblage.spielSpeichern(
            gespeichert.copy(arbeitsbereiche = gespeichert.arbeitsbereiche + (spieler.wert to neu)),
        )
        neu
    }

    private suspend fun <T> mitSpielsperre(id: Long, block: suspend () -> T): T =
        spielSperren.computeIfAbsent(id) { Mutex() }.withLock { block() }

    private fun pruefeMk2Kompatibilitaet(spiel: GespeichertesSpiel) {
        require(spiel.schemaVersion == AKTUELLE_SPIELSTAND_SCHEMA_VERSION) {
            "Spielstand ${spiel.id} verwendet Schema ${spiel.schemaVersion}; mk2 benötigt " +
                "$AKTUELLE_SPIELSTAND_SCHEMA_VERSION. Der alte Spielstand bleibt unverändert erhalten."
        }
        require(spiel.engineVersion == AKTUELLE_ENGINE_VERSION) {
            "Spielstand ${spiel.id} verwendet ${spiel.engineVersion}; mk2 benötigt " +
                "$AKTUELLE_ENGINE_VERSION. Der alte Spielstand bleibt unverändert erhalten."
        }
        require(spiel.startzustand.regelprofilId ==
            de.teutonstudio.zentralbank.fachlogik.modell.Regelprofil.MK2_ID) {
            "Spielstand ${spiel.id} verwendet kein kompatibles mk2-Regelprofil."
        }
    }
}
