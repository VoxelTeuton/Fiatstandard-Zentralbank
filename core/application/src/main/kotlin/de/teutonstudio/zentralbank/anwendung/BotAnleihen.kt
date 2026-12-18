package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk

/** Unverbindlich und stets auf den aktuellen Zugplan bezogen. */
sealed interface BotAnleiheGebot {
    val kaeufer: SpielerId
    val zeichen: String
    val preis: Geld

    data class Ausgabe(
        override val kaeufer: SpielerId, override val zeichen: String,
        val entwurf: SpielAktion.AnleiheEmittieren,
        val zins: BotAnleihezins,
    ) : BotAnleiheGebot {
        override val preis get() = entwurf.erloes
    }

    data class Weiterverkauf(
        override val kaeufer: SpielerId, override val zeichen: String,
        override val preis: Geld, val papier: Anleihe,
    ) : BotAnleiheGebot {
        fun vertrag(von: SpielerId, kuerzel: String) = SpielEreignis.AnleiheVerkauft(
            papier.id, von, KontoId.Spieler(kaeufer), preis,
            unterschriften = AnleiheUnterschriften(kuerzel, zeichen))
    }
}

/** Dieselbe Liquiditätsreserve gilt bei einer direkten Anfrage und am offenen Markt. */
internal fun BotStrategie.anleiheBudget(s: SpielZustand, bot: Spieler): Geld =
    s.frei(bot.id).geld - freiwilligeGeldReserve(s, bot.id) - Geld.mark(10)

private fun SpielZustand.verkaeufer(ich: SpielerId): Spieler? {
    if (!mk3 || ergebnis != null || spielabschnitt != Spielabschnitt.REGULAER ||
        aktiverSpieler != ich || ich in ausgeschiedeneSpieler || zugStatus?.spieler != ich) return null
    return spieler.find { it.id == ich && it.steuerung == SpielerSteuerung.MENSCH }
}

private fun SpielZustand.kaufrahmen(bot: Spieler): Geld {
    if (bot.steuerung != SpielerSteuerung.BOT || bot.botStrategieVersion != 1 ||
        bot.id in ausgeschiedeneSpieler) return Geld.NULL
    return BotStrategie().anleiheBudget(this, bot)
}

private fun SpielZustand.ausgabe(
    ich: SpielerId, bot: Spieler, budget: Geld, wunsch: Geld?, laufzeit: Int, bonitaet: EmittentenBonitaet,
): BotAnleiheGebot.Ausgabe? {
    val nominal = minOf(wunsch ?: budget, budget)
    if (nominal <= Geld.NULL || laufzeit <= 0 || laufzeit >= Int.MAX_VALUE - rundenzähler) return null
    val konditionen = bonitaet.zins(leitzins, bot.botProfil, nominal, budget, laufzeit)
    val punkte = konditionen.gesamt.takeIf { it <= Int.MAX_VALUE }?.toInt() ?: return null
    val zins = AnleihenAuswertung.zinsAufCent(nominal, punkte)
    val entwurf = SpielAktion.AnleiheEmittieren(ich, nominal, punkte, laufzeit, zins, KontoId.Spieler(bot.id))
    if (AnleihenAuswertung.pruefeEntwurf(this, entwurf).isFailure) return null
    return BotAnleiheGebot.Ausgabe(bot.id, bot.botZeichen(), entwurf, konditionen)
}

private fun SpielZustand.weiterverkauf(
    ich: SpielerId, bot: Spieler, budget: Geld, papier: Anleihe,
): BotAnleiheGebot.Weiterverkauf? {
    if (budget <= Geld.NULL || papier.nennwert <= Geld.NULL || papier.emittent == bot.id ||
        papier.emittent in ausgeschiedeneSpieler || papier.faelligkeitsRunde <= rundenzähler) return null
    val gebot = BotAnleiheGebot.Weiterverkauf(bot.id, bot.botZeichen(), minOf(papier.nennwert, budget), papier)
    return gebot.takeIf { SpielRegelwerk.wendeAn(this, it.vertrag(ich, "Vorschau")).isSuccess }
}

/** Pro Käufer eine individuell verzinste Neuemission und jedes handelbare Papier im Besitz.
 * Die gewünschte Auszahlung und Laufzeit betreffen ausschließlich die Neuemission. */
fun SpielZustand.botAnleihenEinholen(
    ich: SpielerId, wunsch: Geld? = null, laufzeit: Int = 1,
): List<BotAnleiheGebot> {
    val besitz = verkaeufer(ich)?.anleihen ?: return emptyList()
    val bonitaet by lazy { EmittentenBonitaet(this, ich) }
    return buildList {
        for (bot in spieler) {
            val budget = kaufrahmen(bot)
            if (budget <= Geld.NULL) continue
            ausgabe(ich, bot, budget, wunsch, laufzeit, bonitaet)?.let(::add)
            for (id in besitz) {
                val papier = anleihen[id] ?: continue
                weiterverkauf(ich, bot, budget, papier)?.let(::add)
            }
        }
    }.sortedWith(compareByDescending<BotAnleiheGebot> { it.preis }
        .thenBy { (it as? BotAnleiheGebot.Ausgabe)?.entwurf?.zinsBasispunkte })
}

internal fun SpielZustand.pruefeBotKauf(aktion: SpielAktion.AnleiheEmittieren) {
    val id = (aktion.erwerber as? KontoId.Spieler)?.id ?: return
    val bot = spieler.find { it.id == id && it.steuerung == SpielerSteuerung.BOT } ?: return
    val ich = verkaeufer(aktion.spieler)
    val zusage = ich?.let {
        ausgabe(it.id, bot, kaufrahmen(bot), aktion.nennwert, aktion.laufzeitRunden, EmittentenBonitaet(this, it.id))
    }
    require(zusage != null && aktion.copy(zeichnung = null) == zusage.entwurf &&
        aktion.zeichnung?.vertrag?.kaeufer == zusage.zeichen) {
        "Der Bot stimmt diesen Anleihekonditionen nicht zu. Bitte erneut Angebote einholen."
    }
}

internal fun SpielZustand.pruefeBotKauf(verkauf: SpielEreignis.AnleiheVerkauft) {
    val id = (verkauf.kaeufer as? KontoId.Spieler)?.id ?: return
    val bot = spieler.find { it.id == id && it.steuerung == SpielerSteuerung.BOT } ?: return
    val ich = verkaeufer(verkauf.verkaeufer)
    val papier = anleihen[verkauf.anleihe]
    val zusage = if (ich != null && papier != null && papier.id in ich.anleihen)
        weiterverkauf(ich.id, bot, kaufrahmen(bot), papier) else null
    require(zusage != null && verkauf.preis == zusage.preis && verkauf.unterschriften?.kaeufer == zusage.zeichen &&
        !verkauf.mitStandortbonus) {
        "Der Bot stimmt diesem Anleihekauf nicht zu. Bitte erneut Angebote einholen."
    }
}
