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
    private const val erdkartenQuelle = "Küsten: Natural Earth (Public Domain). " +
        "Gelände und Rohstoffregionen sind für das Spiel vereinfacht."

    private fun aufloesungen(praefix: String) = stufen.mapIndexed { index, stufe ->
        KartenAufloesung("$praefix-${index + 1}-$stufe.json", titel[index], spieler[index])
    }

    internal val historischeDateien = aufloesungen("europa").map { it.dateiname } + "inselreich.json"

    val familien = listOf(
        KartenFamilie(
            "globus", "Globus",
            "Polarkarte mit dem Nordpol in der Brettmitte. Die Kontinente reichen bis Feuerland und Ozeanien. " +
                "Die Karte endet bei 60° Süd und enthält keine Antarktis.",
            aufloesungen("globus"),
            erdkartenQuelle,
        ),
        KartenFamilie(
            "amerika", "Amerikanischer Doppelkontinent",
            "Nord- und Südamerika mit Mittelamerika, der Karibik und Grönland. Norden liegt oben.",
            aufloesungen("amerika"),
            erdkartenQuelle,
        ),
        KartenFamilie(
            "eurasien-afrika", "Eurasisch-afrikanischer Doppelkontinent",
            "Europa, Asien und ganz Afrika, einschließlich Madagaskar und der südostasiatischen Inseln. " +
                "Norden liegt oben.",
            aufloesungen("eurasien-afrika"),
            erdkartenQuelle,
        ),
        KartenFamilie(
            "westeros", "Westeros",
            "Von den Gebieten jenseits der Mauer bis nach Dorne. Vor der Küste liegen die Bäreninsel, " +
                "die Eiseninseln und Drachenstein. Norden liegt oben.",
            aufloesungen("westeros"),
            "Fan-Karte zu Game of Thrones. Welt und Orte © George R. R. Martin. " +
                "Küsten von Tear und theMountainGoat, aufbereitet von cadaei für mapbox/GOT-Inspired-Map. " +
                "Für das Spiel gerastert und um Gelände und Rohstoffe ergänzt. " +
                "Kartendaten unter CC BY-NC-SA 3.0 (https://creativecommons.org/licenses/by-nc-sa/3.0/).",
        ),
    )

    fun familie(vorlagenId: String): KartenFamilie? = familien.firstOrNull { familie ->
        familie.aufloesungen.any { it.vorlagenId == vorlagenId }
    }

    fun aufloesung(vorlagenId: String): KartenAufloesung? = familien
        .flatMap { it.aufloesungen }.firstOrNull { it.vorlagenId == vorlagenId }
}
