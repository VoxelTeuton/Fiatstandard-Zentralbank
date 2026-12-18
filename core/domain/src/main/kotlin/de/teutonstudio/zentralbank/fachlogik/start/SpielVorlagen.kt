package de.teutonstudio.zentralbank.fachlogik.start

import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import kotlinx.serialization.Serializable

@Serializable
data class SpielVorlage(
    val id: String,
    val name: String,
    val beschreibung: String,
    val kartenVorlagenId: String,
    val startGuthaben: Geld = Geld.mark(100),
    val startRohstoffe: Map<Rohstoff, Int> = mapOf(Rohstoff.NAHRUNG to 6, Rohstoff.KOHLE to 6),
    val startBauteile: Map<BauteilTyp, Int> = mapOf(
        BauteilTyp.HAUPTBAHNHOF to 1,
        BauteilTyp.EISENBAHNLINIE to 9,
    ),
    val freieWirtschaftseinheiten: Int = SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN,
    val leitzins: Basispunkte = Basispunkte.prozent(2),
    val warenkorb: Map<Rohstoff, Int> = Rohstoff.entries.associateWith { 1 },
    val ereignismodulAktiv: Boolean = false,
)

object SpielVorlagen {
    const val FREIE_WIRTSCHAFTSEINHEITEN = 5

    val FREIER_AUFBAU = SpielVorlage(
        id = "freier-aufbau",
        name = "Freier Aufbau",
        beschreibung = "Freie Wahl der fünf Wirtschaftseinheiten in Runde 0.",
        kartenVorlagenId = "vorlage-eurasien-afrika-3-mittel",
    )
    val HANDEL_UND_VERSORGUNG = SpielVorlage(
        id = "handel-und-versorgung",
        name = "Handel und Versorgung",
        beschreibung = "Einführung mit kurzen Wegen zwischen Abbau, Verarbeitung und Handel.",
        kartenVorlagenId = "vorlage-eurasien-afrika-2-klein",
    )
    val SCHULDEN_UND_AUSSENHANDEL = SpielVorlage(
        id = "schulden-und-aussenhandel",
        name = "Schulden und Außenhandel",
        beschreibung = "Einführung in Bankfinanzierung, Häfen und Auslandspreise.",
        kartenVorlagenId = "vorlage-eurasien-afrika-4-gross",
    )

    val alle: List<SpielVorlage> = listOf(
        FREIER_AUFBAU,
        HANDEL_UND_VERSORGUNG,
        SCHULDEN_UND_AUSSENHANDEL,
    )

    fun finde(id: String): SpielVorlage? = alle.firstOrNull { it.id == id }
}
