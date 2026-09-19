package de.teutonstudio.zentralbank.fachlogik.start

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import kotlinx.serialization.Serializable

/** Digitale Kartenangabe; Werte werden aus dem Regelmodell abgeleitet und nicht dupliziert. */
@Serializable
data class VorlagenKarte(
    val id: String,
    val titel: String,
    val art: BauteilArt,
    val kosten: Map<Rohstoff, Int>,
    val verbrauch: Map<Rohstoff, Int>,
    val ertrag: Map<Rohstoff, Int>,
    val produktionsArt: ProduktionsArt,
    val einzugRadius: Int? = null,
    val produktionsFaktor: Int? = null,
    val maximaleRezeptlaeufe: Int? = null,
    val hinweis: String,
)

object VorlagenKarten {
    val alle: List<VorlagenKarte> = BauteilTyp.entries.map { typ ->
        val (radius, faktor) = when (typ) {
            BauteilTyp.BAHNHOF, BauteilTyp.HAFEN -> 1 to 1
            BauteilTyp.GROSSBAHNHOF, BauteilTyp.GROSSHAFEN -> 2 to 2
            BauteilTyp.HAUPTBAHNHOF -> 3 to 3
            else -> null to null
        }
        VorlagenKarte(
            id = typ.name.lowercase().replace('_', '-'),
            titel = typ.anzeigename(),
            art = typ.art,
            kosten = typ.kosten,
            verbrauch = typ.verbrauch,
            ertrag = typ.ertrag,
            produktionsArt = typ.produktionsArt,
            einzugRadius = radius,
            produktionsFaktor = faktor,
            maximaleRezeptlaeufe = faktor,
            hinweis = typ.hinweis(),
        )
    }

    fun fuer(typ: BauteilTyp): VorlagenKarte = alle.single { it.id == typ.name.lowercase().replace('_', '-') }

    private fun BauteilTyp.anzeigename(): String = name.lowercase()
        .split('_')
        .joinToString(" ") { wort -> wort.replaceFirstChar(Char::uppercase) }

    private fun BauteilTyp.hinweis(): String = when (this) {
        BauteilTyp.HAUPTBAHNHOF -> "Kostenloser Startbau; Kern jedes Transportnetzes."
        BauteilTyp.BAHNHOF, BauteilTyp.GROSSBAHNHOF ->
            "Ertrag nur über einen intakten Weg zum eigenen Hauptbahnhof."
        BauteilTyp.HAFEN, BauteilTyp.GROSSHAFEN ->
            "Ertrag und Außenhandel nur über einen intakten Weg zum eigenen Hauptbahnhof."
        BauteilTyp.GESCHAEFTSBANK ->
            "Gewährt jedem angeschlossenen Spieler einen Platz für eine Bankanleihe."
        else -> when (produktionsArt) {
            ProduktionsArt.ABBAU -> "Automatischer Ertrag je wirksamem Produktionsfaktor."
            ProduktionsArt.VERARBEITUNG -> "Freiwillig; jedes Rezept wird vollständig ausgeführt."
            ProduktionsArt.KEINE -> "Baukosten und Wirkung werden von der gemeinsamen Engine geprüft."
        }
    }
}
