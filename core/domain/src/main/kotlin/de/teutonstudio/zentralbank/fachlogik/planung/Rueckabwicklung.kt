package de.teutonstudio.zentralbank.fachlogik.planung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.Serializable

/** Beide Freigaben beziehen sich auf dieselbe, noch nicht gebuchte Planzeile. */
@Serializable
data class Rueckabwicklungsvertrag(
    val schritt: String,
    val zugId: Long,
    val antragsteller: SpielerId,
    val partner: KontoId,
    val gegenstand: String,
    val unterschrift: String = "",
    val gegenzeichnung: String = "",
    val teilbeleg: String? = null,
) {
    val fertig get() = Unterschrift.gueltig(unterschrift) && Unterschrift.gueltig(gegenzeichnung)
    val gegenpartei get() = (partner as? KontoId.Spieler)?.id
}

/** Beteiligte und Leistung immer aus der geprüften Buchung ableiten, nie vom Client übernehmen. */
internal fun PhasenPlan.vertrag(
    eintrag: PlanEintrag, vor: SpielZustand, nach: SpielZustand,
): Rueckabwicklungsvertrag? {
    val ich = KontoId.Spieler(spieler)
    fun entwurf(a: KontoId, b: KontoId, text: String): Rueckabwicklungsvertrag? {
        if (ich != a && ich != b || a == b) return null
        return Rueckabwicklungsvertrag(eintrag.id, zugId, spieler, if (ich == a) b else a, text)
    }
    if (nach.handelsbelege.size > vor.handelsbelege.size) {
        val beleg = nach.handelsbelege.last()
        val angebot = beleg.leistung
        fun leistung(geld: Geld, waren: Map<Rohstoff, Int>) = buildList {
            if (!geld.istNull()) add(geld.zuMarkString())
            for ((art, menge) in waren) add("$menge ${art.name.lowercase().replaceFirstChar(Char::uppercase)}")
        }.joinToString()
        return entwurf(KontoId.Spieler(angebot.anbieter), KontoId.Spieler(beleg.kaeuferOderPartner),
            "Handelsvertrag ${beleg.nummer}\n${angebot.anbieter.wert} liefert " +
                leistung(angebot.angebotenerGeldbetrag, angebot.angeboteneRohstoffe) +
                "\n${beleg.kaeuferOderPartner.wert} liefert " +
                leistung(angebot.geforderterGeldbetrag, angebot.geforderteRohstoffe))
            ?.copy(teilbeleg = beleg.nummer.takeIf { angebot.mindestabnahme != null })
    }
    if (nach.anleiheVertraege.size > vor.anleiheVertraege.size) {
        val beleg = nach.anleiheVertraege.last()
        return entwurf(beleg.verkaeufer, beleg.kaeufer,
            "Anleihe ${beleg.anleihe.id.wert} · ${beleg.anleihe.emittent.wert}\n" +
                "Nennwert ${beleg.anleihe.nennwert.zuMarkString()} · Kaufpreis ${beleg.preis.zuMarkString()}")
    }
    val frieden = eintrag.aktion as? SpielAktion.FriedensvertragAnnehmen ?: return null
    val partner = vor.friedensvertraege.single { it.id == frieden.vertrag }.beteiligteSpieler - spieler
    return entwurf(ich, KontoId.Spieler(partner.singleOrNull() ?: return null), "Friedensvertrag ${frieden.vertrag.wert}")
}
