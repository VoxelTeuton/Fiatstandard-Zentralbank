package de.teutonstudio.zentralbank.fachlogik.generierung

import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import kotlinx.serialization.json.Json

/** Gemeinsame, in core/domain liegende Kartenquelle für Android, Server und Simulation. */
object KartenRessourcen {
    val vorlagenDateien: List<String> = KartenKatalog.familien
        .flatMap { familie -> familie.aufloesungen.map { it.dateiname } }

    fun hatVorlage(dateiname: String): Boolean =
        dateiname in vorlagenDateien || dateiname in KartenKatalog.historischeDateien

    fun text(dateiname: String): String {
        require(hatVorlage(dateiname)) { "Unbekannte Kartenvorlage: $dateiname" }
        val pfad = "/karten/vorlagen/$dateiname"
        return requireNotNull(KartenRessourcen::class.java.getResourceAsStream(pfad)) {
            "Kartenvorlage fehlt im gemeinsamen Domain-Ressourcenbestand: $pfad"
        }.bufferedReader().use { it.readText() }
    }

    fun vorlage(dateiname: String): KartenVorlage {
        val geladen = Json.decodeFromString<KartenVorlage>(text(dateiname))
        if (geladen.vorkommen.isNotEmpty()) return geladen
        val seed = stabilerKartenSeed(
            buildString {
                append(geladen.id)
                append('|')
                append(geladen.name)
                geladen.gelaendefelder.forEach(::append)
                geladen.spezialfelder.forEach(::append)
            },
        )
        return KartenGenerator().verteileVorkommenNeu(geladen, seed)
    }
}
