package de.teutonstudio.zentralbank.adapter.json

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class JsonDateiSpielAblage(
    private val verzeichnis: Path,
) : SpielAblage {
    private val sperre = sperren.computeIfAbsent(verzeichnis.toAbsolutePath().normalize()) { Mutex() }
    private val uebersichten = MutableStateFlow<List<SpielstandUebersicht>>(emptyList())

    init {
        Files.createDirectories(verzeichnis)
        uebersichten.value = ladeAlleSynchron().map(GespeichertesSpiel::zuUebersicht)
    }

    override fun spielstaendeBeobachten(): Flow<List<SpielstandUebersicht>> =
        uebersichten.asStateFlow()

    override suspend fun spielLaden(id: Long): GespeichertesSpiel? = withContext(Dispatchers.IO) {
        sperre.withLock { ladeSynchron(id) }
    }

    override suspend fun spielSpeichern(spiel: GespeichertesSpiel) = schreibe(spiel, null)

    override suspend fun speichernFallsAktuell(bisher: GespeichertesSpiel, neu: GespeichertesSpiel) =
        schreibe(neu, bisher)

    private suspend fun schreibe(spiel: GespeichertesSpiel, erwartet: GespeichertesSpiel?) = withContext(Dispatchers.IO) {
        require(spiel.id >= 0) { "Spielstand-ID darf nicht negativ sein." }
        sperre.withLock {
            val ziel = dateiFuer(spiel.id)
            if (erwartet != null) require(ladeSynchron(spiel.id)?.fuerAktuelleRegeln() == erwartet) {
                "Die gespeicherte Partie wurde inzwischen geändert."
            }
            val temporaer = Files.createTempFile(verzeichnis, ".spiel-${spiel.id}-", ".tmp")
            try {
                Files.writeString(temporaer, spielstandJson.encodeToString(spiel.zuJsonFormat()))
                java.nio.channels.FileChannel.open(temporaer, java.nio.file.StandardOpenOption.WRITE).use { it.force(true) }
                val probe = spielstandJson.decodeFromString<GespeichertesSpielFormat>(Files.readString(temporaer))
                check(probe == spiel.zuJsonFormat()) { "Wiederladeprüfung fehlgeschlagen." }
                if (Files.exists(ziel)) {
                    val sicherung = verzeichnis.resolve("spiel-${spiel.id}.bak")
                    if (!Files.exists(sicherung)) Files.copy(ziel, sicherung)
                }
                // Ein Dateisystem ohne atomaren Austausch darf die letzte Fassung nicht gefährden.
                Files.move(temporaer, ziel, ATOMIC_MOVE, REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temporaer)
            }
            aktualisiereUebersichten()
        }
    }

    override suspend fun spielLoeschen(id: Long) = withContext(Dispatchers.IO) {
        require(id >= 0) { "Spielstand-ID darf nicht negativ sein." }
        sperre.withLock {
            Files.deleteIfExists(dateiFuer(id))
            aktualisiereUebersichten()
        }
    }

    private fun ladeSynchron(id: Long): GespeichertesSpiel? {
        val datei = dateiFuer(id)
        if (!Files.exists(datei)) return null
        return spielstandJson.decodeFromString<GespeichertesSpielFormat>(Files.readString(datei))
            .zuGespeichertemSpiel()
            .also { require(it.id == id) { "Spiel-ID in ${datei.fileName} stimmt nicht überein." } }
    }

    private fun ladeAlleSynchron(): List<GespeichertesSpiel> {
        if (!Files.exists(verzeichnis)) return emptyList()
        return Files.list(verzeichnis).use { dateien ->
            dateien
                .filter { datei -> datei.fileName.toString().matches(SPIEL_DATEI_REGEX) }
                .map { datei ->
                    spielstandJson.decodeFromString<GespeichertesSpielFormat>(Files.readString(datei))
                        .zuGespeichertemSpiel()
                }
                .sorted { links, rechts -> links.id.compareTo(rechts.id) }
                .toList()
        }
    }

    private fun aktualisiereUebersichten() {
        uebersichten.value = ladeAlleSynchron().map(GespeichertesSpiel::zuUebersicht)
    }

    private fun dateiFuer(id: Long): Path = verzeichnis.resolve("spiel-$id.json")

    private companion object {
        val sperren = java.util.concurrent.ConcurrentHashMap<Path, Mutex>()
        val SPIEL_DATEI_REGEX = Regex("spiel-[0-9]+\\.json")
    }
}
