package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.auswertung.summeRohstoffe
import de.teutonstudio.zentralbank.fachlogik.planung.Verkehrsnetz
import de.teutonstudio.zentralbank.fachlogik.planung.ZugRechnung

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

/** Nur für das Urkundenarchiv. Persönliche Belege und offene Verhandlungen bleiben getrennt. */
@Serializable
data class FremdeVertraege(
    val handel: List<Handelsbeleg> = emptyList(),
    val anleihen: List<AnleiheVertrag> = emptyList(),
    val frieden: List<Kriegsurkunde> = emptyList(),
) {
    val anzahl get() = handel.size + anleihen.size + frieden.size
}

fun SpielZustand.fremdeVertraegeFuer(spieler: SpielerId): FremdeVertraege {
    val konto = KontoId.Spieler(spieler)
    return FremdeVertraege(
        handel = handelsbelege.filter { it.leistung.anbieter != spieler && it.kaeuferOderPartner != spieler },
        anleihen = anleiheVertraege.filter {
            it.verkaeufer is KontoId.Spieler && it.kaeufer is KontoId.Spieler &&
                it.verkaeufer != konto && it.kaeufer != konto
        },
        frieden = kriegsurkunden.filter {
            it.stand == Friedensstand.VOLLZOGEN && spieler !in it.vertrag.beteiligteSpieler
        },
    )
}

/** Einzelgeschäft mit dem Ausland zum tatsächlich berechneten Gesamtpreis. */
@Serializable
data class Aussenhandelsbeleg(
    val runde: Int,
    val zug: Long?,
    val spieler: SpielerId,
    val art: AussenhandelsArt,
    val rohstoff: Rohstoff,
    val menge: Int,
    val preis: Geld,
    val geplant: Boolean = false,
)

fun SpielZustand.aussenhandelsbelegeFuer(id: SpielerId): List<Aussenhandelsbeleg> =
    aussenhandelsbelege.mapNotNull { beleg ->
        when {
            beleg.spieler != id -> null
            entwurf != null && beleg.zug == zugStatus?.zugId -> beleg.copy(geplant = true)
            else -> beleg
        }
    }

@Serializable
data class FreierBestand(val geld: Geld, val rohstoffe: Map<Rohstoff, Int>)

/** Bei teilbaren Angeboten genügt die kleinste erlaubte Abnahme. */
fun FreierBestand.deckt(angebot: HandelsAngebot): Boolean {
    val betrag = angebot.mindestabnahme?.let { minimum ->
        angebot.geforderterGeldbetrag.geteiltDurch(angebot.angeboteneRohstoffe.values.single()) * minimum
    } ?: angebot.geforderterGeldbetrag
    return (betrag.istNull() || geld >= betrag) &&
        angebot.geforderteRohstoffe.all { (art, n) -> rohstoffe.getOrDefault(art, 0) >= n }
}

fun SpielZustand.belegeFuer(spieler: SpielerId): List<Handelsbeleg> =
    handelsbelege.filter { it.leistung.anbieter == spieler || it.kaeuferOderPartner == spieler }

internal fun SpielZustand.reservierteWaren(spieler: SpielerId, netz: Verkehrsnetz): Map<KartenEcke?, Map<Rohstoff, Int>> =
    if (!mk3) emptyMap() else handelsAngebote.filter {
        it.anbieter == spieler && it.status == HandelsAngebotStatus.OFFEN
    }.groupBy { netz.ort(it.bereich) }.mapValues { (_, angebote) ->
        angebote.map { it.angeboteneRohstoffe }.summeRohstoffe()
    }

fun SpielZustand.frei(spieler: SpielerId): FreierBestand {
    val konto = this.spieler.single { it.id == spieler }
    var geld = konto.geldkonto
    val frei = konto.rohstoffe.toMutableMap()
    val quelle = entwurf?.takeIf { it.spieler == spieler }?.quelle
    val netz by lazy { Verkehrsnetz(this, spieler) }
    if (mk3) handelsAngebote.filter { it.anbieter == spieler && it.status == HandelsAngebotStatus.OFFEN }.forEach { angebot ->
        geld -= angebot.angebotenerGeldbetrag
        if ((quelle != null || angebot.bereich != null) && netz.ort(quelle) != netz.ort(angebot.bereich)) return@forEach
        angebot.angeboteneRohstoffe.forEach { (art, menge) ->
            frei[art] = Math.subtractExact(frei.getOrDefault(art, 0), menge)
        }
    }
    return FreierBestand(geld, frei)
}

fun SpielZustand.pruefeReservierungen() {
    if (!mk3) return
    handelsAngebote.filter { it.status == HandelsAngebotStatus.OFFEN }.map { it.anbieter }.distinct().forEach { id ->
        if (id == entwurf?.spieler) return@forEach
        val rest = frei(id)
        if (einzelzug && handelsAngebote.any { it.anbieter == id && it.bereich != null && it.status == HandelsAngebotStatus.OFFEN }) {
            val netz = Verkehrsnetz(this, id)
            val rechnung = ZugRechnung(id, spieler.single { it.id == id }.rohstoffe)
            for ((ort, menge) in reservierteWaren(id, netz)) {
                val lager = rechnung.bestand(this, netz, ort)
                require(menge.all { (art, anzahl) -> (lager[art] ?: 0) >= anzahl }) {
                    "Die angebotenen Rohstoffe sind im gewählten Bereich nicht verfügbar."
                }
            }
        }
        require(rest.geld >= Geld.NULL && rest.rohstoffe.values.none { it < 0 }) {
            "Die angebotenen Mittel sind nicht frei verfügbar. Prüfe offene Reservierungen."
        }
    }
}

fun SpielZustand.anleiheVertraegeFuer(spieler: SpielerId): List<AnleiheVertrag> {
    val konto = KontoId.Spieler(spieler)
    return anleiheVertraege.filter { it.kaeufer == konto || it.verkaeufer == konto }
}
