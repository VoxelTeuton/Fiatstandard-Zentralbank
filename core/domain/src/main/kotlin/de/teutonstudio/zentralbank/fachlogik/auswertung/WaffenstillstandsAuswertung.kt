package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Konflikt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegId
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsStatus
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.WaffenstillstandsAngebot
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase

data class OffenesWaffenstillstandsangebot(
    val krieg: KriegId,
    val von: SpielerId,
    val an: SpielerId,
) {
    fun annehmen() = SpielAktion.WaffenstillstandAnnehmen(an, krieg, von)
    fun ablehnen() = SpielAktion.WaffenstillstandAblehnen(an, krieg, von)
    fun zurueckziehen() = SpielAktion.WaffenstillstandZurueckziehen(von, krieg, an)
}

object WaffenstillstandsAuswertung {
    private fun angebote(
        konflikte: Collection<Konflikt>,
        auswahl: (Konflikt, WaffenstillstandsAngebot) -> Boolean,
    ): List<OffenesWaffenstillstandsangebot> = konflikte.sortedBy { it.id.wert }.flatMap { krieg ->
        krieg.waffenstillstandsAngebote.filter { auswahl(krieg, it) }.map {
            OffenesWaffenstillstandsangebot(krieg.id, it.von, it.an)
        }
    }

    private fun istGueltig(krieg: Konflikt, angebot: WaffenstillstandsAngebot, ausgeschieden: Set<SpielerId>): Boolean =
        krieg.status != KriegsStatus.BEENDET && krieg.betrifft(angebot.von, angebot.an) &&
            !krieg.hatWaffenstillstand(angebot.von, angebot.an) &&
            angebot.von !in ausgeschieden && angebot.an !in ausgeschieden

    fun offeneAngebote(zustand: SpielZustand): List<OffenesWaffenstillstandsangebot> =
        offeneAngebote(zustand.aktiverSpieler, zustand.konflikte, zustand.ausgeschiedeneSpieler)

    fun offeneAngebote(beobachtung: SpielBeobachtung): List<OffenesWaffenstillstandsangebot> =
        offeneAngebote(beobachtung.zug?.aktiverSpieler, beobachtung.kriege,
            beobachtung.spieler.filter { it.ausgeschieden }.mapTo(mutableSetOf()) { it.id })

    private fun offeneAngebote(
        aktiv: SpielerId?,
        konflikte: Collection<Konflikt>,
        ausgeschieden: Set<SpielerId>,
    ): List<OffenesWaffenstillstandsangebot> = angebote(konflikte) { krieg, angebot ->
        (aktiv == angebot.von || aktiv == angebot.an) && istGueltig(krieg, angebot, ausgeschieden)
    }

    fun ungueltigeAngebote(zustand: SpielZustand): List<SpielEreignis.WaffenstillstandsangebotAufgehoben> =
        angebote(zustand.konflikte) { krieg, angebot ->
            (zustand.aktiverSpieler != angebot.von && zustand.aktiverSpieler != angebot.an) ||
                !istGueltig(krieg, angebot, zustand.ausgeschiedeneSpieler)
        }.map { SpielEreignis.WaffenstillstandsangebotAufgehoben(it.krieg, it.von, it.an) }

    fun antworten(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> =
        offeneAngebote(zustand).flatMap { angebot ->
            when (spieler) {
                angebot.an -> if (zustand.zugStatus?.phase in listOf(ZugPhase.Epizug, ZugPhase.Zug)) {
                    listOf(angebot.annehmen(), angebot.ablehnen())
                } else listOf(angebot.ablehnen())
                angebot.von -> listOf(angebot.zurueckziehen())
                else -> emptyList()
            }
        }

    fun zugabschlussSperre(zustand: SpielZustand): String? {
        val offene = offeneAngebote(zustand)
        if (offene.isEmpty()) return null
        val namen = zustand.spieler.associate { it.id to it.name }
        val beteiligte = offene.joinToString(", ") { "${namen[it.von]} an ${namen[it.an]}" }
        return "Vor dem Zugende müssen offene Waffenstillstandsangebote beantwortet oder zurückgezogen werden ($beteiligte)."
    }
}
