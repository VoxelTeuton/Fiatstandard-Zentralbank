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
        GespeichertesSpiel(id = id, startzustand = de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.aktivieren(startzustand), seed = seed).also {
            spielAblage.spielSpeichern(it)
        }
    }

    suspend fun abzweigen(
        quelle: Long, neueId: Long, runde: Int,
        zugaenge: Map<SpielerId, String>, bots: Set<SpielerId> = emptySet(),
    ): GespeichertesSpiel = mitSpielsperre(neueId) {
        require(spielAblage.spielLaden(neueId) == null) { "Die Ziel-ID ist bereits vergeben." }
        val original = requireNotNull(spielLaden(quelle)) { "Die Ursprungspartie fehlt." }
        original.rundenkopie(neueId, runde, zugaenge, bots).also { spielAblage.spielSpeichern(it) }
    }

    suspend fun spielLaden(id: Long): GespeichertesSpiel? =
        spielAblage.spielLaden(id)?.fuerAktuelleRegeln()?.also(::pruefeMk2Kompatibilitaet)

    suspend fun zustandLaden(id: Long): SpielZustand? = spielLaden(id)?.aktuellerZustand()

    suspend fun erlaubteAktionen(id: Long, spieler: SpielerId): List<SpielAktion> =
        spielLaden(id)?.let { gespeichert ->
            gespeichert.sitzung(engine).erlaubteAktionen(spieler)
        }.orEmpty()

    suspend fun aktionAusfuehren(
        id: Long,
        aktion: SpielAktion,
        auftrag: String? = null,
        akteur: SpielerId? = null,
        erwartet: Long? = null,
    ): Result<SpielSchrittErgebnis> = mitSpielsperre(id) {
        runCatching {
            val gespeichert = requireNotNull(spielLaden(id)) {
                "Spielstand $id wurde nicht gefunden."
            }
            require(erwartet == null || gespeichert.revision == erwartet) { "Veraltete Spielversion." }
            require(auftrag == null || auftrag !in gespeichert.auftraege) { "Dieser Auftrag ist bereits verbucht." }
            val sitzung = gespeichert.sitzung(engine)
            val ergebnis = sitzung.planungsAktionAnwenden(aktion).getOrThrow()
            val neu = sitzung.alsGespeichertesSpiel(id, gespeichert.seed, gespeichert.arbeitsbereiche)
            val mitBeleg = if (auftrag == null) neu else neu.copy(auftraege = neu.auftraege + (auftrag to
                Auftragsbeleg(requireNotNull(akteur), aktion, erwartet, neu.revision,
                    gespeichert.ereignisse.size, neu.ereignisse.size)))
            spielAblage.speichernFallsAktuell(gespeichert, mitBeleg)
            ergebnis
        }
    }

    suspend fun planAendern(
        id: Long,
        spieler: SpielerId,
        eintragId: String?,
        ersatz: SpielAktion? = null,
        legacyPreis: de.teutonstudio.zentralbank.fachlogik.modell.Geld? = null,
        bereich: de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag? = null,
    ): Result<Unit> = mitSpielsperre(id) {
        runCatching {
            val gespeichert = requireNotNull(spielLaden(id)) { "Spielstand nicht gefunden." }
            val sitzung = gespeichert.sitzung(engine)
            if (bereich != null) {
                require(eintragId == null && ersatz == null && legacyPreis == null)
                sitzung.bereichAendern(spieler, bereich).getOrThrow()
            } else if (legacyPreis != null) {
                require(ersatz == null && eintragId != null)
                sitzung.planLegacyPreisAendern(spieler, eintragId, legacyPreis).getOrThrow()
            } else if (eintragId == null) sitzung.planZuruecksetzen(spieler).getOrThrow()
            else sitzung.planEintragAendern(spieler, eintragId, ersatz).getOrThrow()
            spielAblage.speichernFallsAktuell(gespeichert, sitzung.alsGespeichertesSpiel(id, gespeichert.seed, gespeichert.arbeitsbereiche))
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
        val gespeichert = requireNotNull(spielLaden(id)) {
            "Spielstand $id wurde nicht gefunden."
        }
        require(gespeichert.startzustand.spieler.any { it.id == spieler }) {
            "Spieler ${spieler.wert} gehoert nicht zu Spiel $id."
        }
        val vorher = gespeichert.arbeitsbereiche[spieler.wert]
        val neu = SpielerArbeitsbereichDatensatz(
            revision = (vorher?.revision ?: 0L) + 1L,
            eventSchemaVersion = eventSchemaVersion,
            inhalt = inhalt,
        )
        spielAblage.speichernFallsAktuell(gespeichert,
            gespeichert.copy(arbeitsbereiche = gespeichert.arbeitsbereiche + (spieler.wert to neu)),
        )
        neu
    }

    private suspend fun <T> mitSpielsperre(id: Long, block: suspend () -> T): T =
        spielSperren.computeIfAbsent(id) { Mutex() }.withLock { block() }

    private fun pruefeMk2Kompatibilitaet(spiel: GespeichertesSpiel) {
        val fehler = spiel.kompatibilitaetsFehler()
        if (fehler != null) throw IllegalArgumentException(fehler)
    }
}
