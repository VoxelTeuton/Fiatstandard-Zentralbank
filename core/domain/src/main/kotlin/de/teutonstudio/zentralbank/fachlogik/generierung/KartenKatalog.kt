package de.teutonstudio.zentralbank.fachlogik.generierung

/** Katalogmetadaten gehören zur Vorlage, nicht zu den eingebetteten Karten alter Partien. */
data class KartenAufloesung(
    val dateiname: String,
    val titel: String,
    val empfohleneSpieler: IntRange,
) {
    val vorlagenId: String get() = "vorlage-${dateiname.removeSuffix(".json")}"
    val empfehlung: String get() = "Empfohlen: ${empfohleneSpieler.first}–${empfohleneSpieler.last} Spieler"
}

data class KartenFamilie(
    val id: String,
    val titel: String,
    val beschreibung: String,
    val aufloesungen: List<KartenAufloesung>,
    val quelle: String,
)

object KartenKatalog {
    private val stufen = listOf("kompakt", "klein", "mittel", "gross", "kontinental")
    private val titel = listOf("Kompakt", "Klein", "Mittel", "Groß", "Kontinental")
    private val spieler = listOf(3..4, 3..5, 4..6, 5..7, 6..7)

    private fun aufloesungen(praefix: String) = stufen.mapIndexed { index, stufe ->
        KartenAufloesung("$praefix-${index + 1}-$stufe.json", titel[index], spieler[index])
    }

    val familien = listOf(
        KartenFamilie(
            "eurasien", "Europa / Eurasien",
            "Europa, ganz Russland bis zum Pazifik, Kaukasus, Asien und der historische Mittelmeerraum. " +
                "Kleine Auflösungen vereinfachen Küsten und Inseln deutlich.",
            // Bestehende Ressourcen-IDs bleiben für Verweise erhalten; gespeicherte Karten werden nicht ersetzt.
            aufloesungen("europa"),
            "Küsten: Natural Earth 5.1.2, Public Domain · naturalearthdata.com. Gelände spielerisch vereinfacht.",
        ),
        KartenFamilie(
            "westeros", "Westeros",
            "Von den Landen jenseits der Mauer bis Dorne, einschließlich der vorgelagerten Inseln. " +
                "Fan-Karte; der äußerste Norden ist spekulativ.",
            aufloesungen("westeros"),
            "Geometrie: Tear, theMountainGoat und cadaei, via mapbox/GOT-Inspired-Map. " +
                "Welt © George R. R. Martin. Bearbeitung: Dreiecksraster und Spielgelände. " +
                "CC BY-NC-SA 3.0 · https://creativecommons.org/licenses/by-nc-sa/3.0/",
        ),
        KartenFamilie(
            "inselreich", "Inselreich", "Eine Inselwelt mit kurzen Seewegen.",
            listOf(KartenAufloesung("inselreich.json", "Standard", 3..7)),
            "Eigene Spielkartenvorlage.",
        ),
    )

    fun familie(vorlagenId: String): KartenFamilie? = familien.firstOrNull { familie ->
        familie.aufloesungen.any { it.vorlagenId == vorlagenId }
    }

    fun aufloesung(vorlagenId: String): KartenAufloesung? = familien
        .flatMap { it.aufloesungen }.firstOrNull { it.vorlagenId == vorlagenId }
}
