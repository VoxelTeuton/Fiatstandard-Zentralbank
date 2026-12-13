package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable

@Serializable
data class Handelsbeleg(
    val nummer: String,
    val runde: Int,
    val zug: Long,
    val phase: ZugPhase,
    val leistung: HandelsAngebot,
    val kaeuferOderPartner: SpielerId,
    val gegenzeichnung: String,
)

@Serializable
data class FreierBestand(val geld: Geld, val rohstoffe: Map<Rohstoff, Int>)

fun SpielZustand.belegeFuer(spieler: SpielerId): List<Handelsbeleg> =
    handelsbelege.filter { it.leistung.anbieter == spieler || it.kaeuferOderPartner == spieler }

fun SpielZustand.frei(spieler: SpielerId): FreierBestand {
    val konto = this.spieler.single { it.id == spieler }
    var geld = konto.geldkonto
    val frei = konto.rohstoffe.toMutableMap()
    if (mk3) handelsAngebote.filter { it.anbieter == spieler && it.status == HandelsAngebotStatus.OFFEN }.forEach { angebot ->
        geld -= angebot.angebotenerGeldbetrag
        angebot.angeboteneRohstoffe.forEach { (art, menge) ->
            frei[art] = Math.subtractExact(frei.getOrDefault(art, 0), menge)
        }
    }
    return FreierBestand(geld, frei)
}

fun SpielZustand.pruefeReservierungen() {
    if (!mk3) return
    handelsAngebote.filter { it.status == HandelsAngebotStatus.OFFEN }.map { it.anbieter }.distinct().forEach { id ->
        val rest = frei(id)
        require(rest.geld >= Geld.NULL && rest.rohstoffe.values.none { it < 0 }) {
            "Die angebotenen Mittel sind nicht frei verfügbar. Prüfe offene Reservierungen."
        }
    }
}
