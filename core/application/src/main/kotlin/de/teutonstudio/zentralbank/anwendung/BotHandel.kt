package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BotPreisAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*

sealed interface BotHandelsergebnis {
    data class Vereinbart(val beleg: Handelsbeleg) : BotHandelsergebnis
    data class Abgelehnt(val grund: String) : BotHandelsergebnis
    data class Gegenangebot(val id: HandelsAngebotId, val unveraendert: Boolean = false) : BotHandelsergebnis
}

internal fun Spieler.botZeichen() = "Bot · ${id.wert}".take(24)

/** Der Bot gibt das Papier zum Nennwert oder darüber frei. Eine Anfrage bucht noch nichts. */
fun SpielZustand.botRueckkaufZeichen(id: AnleiheId, preis: Geld): String? {
    val papier = anleihen[id] ?: return null
    val bot = spieler.singleOrNull { id in it.anleihen && it.steuerung == SpielerSteuerung.BOT } ?: return null
    if (bot.botStrategieVersion != 1 || bot.id in ausgeschiedeneSpieler || papier.emittent != aktiverSpieler ||
        rundenzähler >= papier.faelligkeitsRunde || preis < papier.nennwert) return null
    return bot.botZeichen()
}

private fun SpielZustand.offen(id: HandelsAngebotId) = handelsAngebote.singleOrNull {
    it.id == id && it.status == HandelsAngebotStatus.OFFEN
} ?: error("Das Angebot ist nicht mehr offen.")

/** Nur der laufende Zug darf gebunden werden. Alle Verhandlungsschritte werden vorab
 * in einer eigenen Sitzung einschließlich bereits fester Planeinträge geprüft. */
fun SpielSitzung.botHandel(aktion: SpielAktion, erwartet: Long = revision): Result<BotHandelsergebnis> =
    synchronized(this) {
        runCatching {
            require(revision == erwartet && zustand.mk3 && zustand.ergebnis == null) { "Die Partie hat sich geändert." }
            val blatt = botFortschritt.handelsblatt
            if (blatt != null) {
                val bezug = when (aktion) {
                    is SpielAktion.HandelsangebotErstellen -> aktion.gegenangebotZu
                    is SpielAktion.HandelsangebotAnnehmen -> aktion.angebot
                    is SpielAktion.HandelsangebotAblehnen -> aktion.angebot
                    else -> null
                }
                require(bezug == blatt) { "Bitte zuerst das offene Vertragsblatt beantworten." }
            }
            val probe = SpielSitzung(zustand, planungen = planungen, einigungen = einigungen)
            val schritte = mutableListOf<SpielAktion>()
            fun schritt(a: SpielAktion) {
                probe.planungsAktionAnwenden(a).getOrThrow()
                schritte += a
            }
            val mensch = when (aktion) {
                is SpielAktion.HandelsangebotErstellen -> aktion.spieler
                is SpielAktion.HandelsangebotAnnehmen -> aktion.spieler
                is SpielAktion.HandelsangebotAblehnen -> aktion.spieler
                else -> error("Keine Handelsantwort.")
            }
            require(zustand.spieler.single { it.id == mensch }.steuerung == SpielerSteuerung.MENSCH &&
                mensch !in zustand.ausgeschiedeneSpieler)
            fun partner(id: HandelsAngebotId): HandelsAngebot {
                val a = vorschauZustand.offen(id)
                require(a.empfaenger == mensch || a.empfaenger == null && mensch == zustand.aktiverSpieler)
                require(zustand.spieler.single { it.id == a.anbieter }.steuerung == SpielerSteuerung.BOT)
                require(zustand.aktiverSpieler == mensch || zustand.aktiverSpieler == a.anbieter)
                return a
            }
            val ergebnis = when (aktion) {
                is SpielAktion.HandelsangebotErstellen -> {
                    require(aktion.kuerzel.isEmpty()) { "Der Bot muss zuerst unterschreiben." }
                    val bot = zustand.spieler.single { it.id == aktion.empfaenger }
                    require(bot.steuerung == SpielerSteuerung.BOT && bot.id !in zustand.ausgeschiedeneSpieler &&
                        bot.botStrategieVersion == 1)
                    if (aktion.gegenangebotZu != null) {
                        val alt = partner(requireNotNull(aktion.gegenangebotZu))
                        require(alt.anbieter == bot.id && alt.empfaenger == mensch)
                    } else require(zustand.aktiverSpieler == mensch)
                    val id = HandelsAngebotId(zustand.naechsteAngebotsNummer)
                    schritt(aktion)
                    // Der Bot sieht nur veröffentlichte Erklärungen und ggf. seinen eigenen Plan.
                    val stand = if (bot.id == zustand.aktiverSpieler) probe.vorschauZustand else probe.zustand
                    val strategie = BotStrategie()
                    val annahme = SpielAktion.HandelsangebotAnnehmen(bot.id, id, kuerzel = bot.botZeichen())
                    val ablehnung = SpielAktion.HandelsangebotAblehnen(bot.id, id)
                    val entscheidung = strategie.entscheiden(stand, bot.id, listOf(annahme, ablehnung))
                    // Auch eine Zusage ist zunächst nur ein vom Bot gezeichnetes Angebot.
                    // Die Gegenzeichnung des Menschen ist der einzige verbindliche Schritt.
                    val zusage = entscheidung?.aktion == annahme
                    val gegen = if (zusage) SpielAktion.HandelsangebotErstellen(
                        bot.id, mensch, aktion.geforderteRohstoffe, aktion.angeboteneRohstoffe,
                        aktion.geforderterGeldbetrag, aktion.angebotenerGeldbetrag,
                        gegenangebotZu = id, kuerzel = bot.botZeichen(),
                    ) else strategie.gegenangebot(stand, bot, stand.offen(id))
                    val neueId = HandelsAngebotId(probe.zustand.naechsteAngebotsNummer)
                    if (gegen != null && probe.planungsAktionAnwenden(gegen).isSuccess) {
                        schritte += gegen
                        if (probe.zustand.handelsAngebote.last().status == HandelsAngebotStatus.OFFEN)
                            BotHandelsergebnis.Gegenangebot(neueId, zusage)
                        else BotHandelsergebnis.Abgelehnt("Das Gegenangebot ist nicht durch freie Mittel gedeckt.")
                    } else {
                        schritt(ablehnung)
                        val frei = stand.frei(bot.id)
                        val grund = when {
                            aktion.geforderteRohstoffe.any { (ware, n) -> frei.rohstoffe.getOrDefault(ware, 0) < n } ->
                                "Die gewünschte Menge ist nicht verfügbar."
                            aktion.geforderterGeldbetrag > frei.geld -> "Der Gesamtpreis übersteigt den verfügbaren Betrag."
                            else -> "Zu diesen Bedingungen kann der Bot seinen Bedarf und seine Reserven nicht sichern."
                        }
                        BotHandelsergebnis.Abgelehnt("${bot.name} lehnt ab. $grund")
                    }
                }
                is SpielAktion.HandelsangebotAnnehmen -> {
                    require(Vertragszeichen.gueltig(partner(aktion.angebot).kuerzel)) { "Die Unterschrift des Bots fehlt." }
                    require(Vertragszeichen.gueltig(aktion.kuerzel)) { "Die Gegenzeichnung fehlt." }
                    schritt(aktion)
                    BotHandelsergebnis.Vereinbart(probe.vorschauZustand.handelsbelege.last())
                }
                is SpielAktion.HandelsangebotAblehnen -> {
                    require(partner(aktion.angebot).empfaenger != null)
                    schritt(aktion)
                    BotHandelsergebnis.Abgelehnt("Angebot abgelehnt.")
                }
                else -> error("Keine Handelsantwort.")
            }
            schritte.forEach { planungsAktionAnwenden(it).getOrThrow() }
            val gegen = (ergebnis as? BotHandelsergebnis.Gegenangebot)?.id
            botFortschritt = botFortschritt.copy(handelsblatt = gegen, wartetAufMenschen = gegen != null,
                letzteChance = false)
            ergebnis
        }
    }

private fun BotStrategie.gegenangebot(
    stand: SpielZustand, bot: Spieler, angebot: HandelsAngebot,
): SpielAktion.HandelsangebotErstellen? {
    val kauf = angebot.angeboteneRohstoffe.isNotEmpty()
    val waren = if (kauf) angebot.angeboteneRohstoffe else angebot.geforderteRohstoffe
    val (ware, menge) = waren.entries.singleOrNull() ?: return null
    if (kauf && (angebot.geforderteRohstoffe.isNotEmpty() || !angebot.angebotenerGeldbetrag.istNull()) ||
        !kauf && !angebot.geforderterGeldbetrag.istNull()) return null
    val frei = stand.frei(bot.id)
    val bestand = frei.rohstoffe.getOrDefault(ware, 0)
    val reserve = reserve(stand, bot.id).getOrDefault(ware, 0)
    val grenze = if (kauf) reserve - bestand else bestand - reserve
    val maximum = minOf(menge, grenze)
    if (maximum < 1) return null
    // Kein Durchlaufen beliebig großer Mengen. Den fairen Preis zur größten
    // geeigneten Menge, dann kleinere Pakete und die Mindestmenge prüfen.
    val minimum = angebot.mindestabnahme ?: 1
    val engine = StandardSpielEngine(false)
    for (n in listOf(maximum, maximum / 2, minimum).distinct().filter { it in minimum..maximum }) {
        val preis = BotPreisAuswertung.fairerGesamtpreis(stand, bot.id, ware, n) ?: continue
        if (preis <= Geld.NULL || kauf && preis > frei.geld - freiwilligeGeldReserve(stand, bot.id)) continue
        val alt = if (kauf) angebot.geforderterGeldbetrag else angebot.angebotenerGeldbetrag
        val betrag = if (kauf) minOf(preis, (alt * n).geteiltDurch(menge)) else maxOf(preis, (alt * n).geteiltDurch(menge))
        if (betrag <= Geld.NULL || n == menge && alt == betrag) continue
        val paket = mapOf(ware to n)
        val neu = SpielAktion.HandelsangebotErstellen(bot.id, angebot.anbieter,
            if (kauf) emptyMap() else paket, if (kauf) paket else emptyMap(),
            if (kauf) betrag else Geld.NULL, if (kauf) Geld.NULL else betrag,
            gegenangebotZu = angebot.id, kuerzel = bot.botZeichen())
        // Den geänderten Preis auch gegen Ersatzbeschaffung und Pflichtreserven prüfen.
        val alternativ = angebot.copy(angeboteneRohstoffe = neu.geforderteRohstoffe,
            geforderteRohstoffe = neu.angeboteneRohstoffe, angebotenerGeldbetrag = neu.geforderterGeldbetrag,
            geforderterGeldbetrag = neu.angebotenerGeldbetrag, mindestabnahme = null)
        val probe = stand.copy(handelsAngebote = stand.handelsAngebote.map { if (it.id == angebot.id) alternativ else it })
        val annahme = SpielAktion.HandelsangebotAnnehmen(bot.id, angebot.id)
        if (entscheiden(probe, bot.id, listOf(annahme))?.aktion == annahme &&
            engine.pruefe(stand, neu).isSuccess) return neu
    }
    return null
}

/** Unverbindliche Anfragen in unabhängigen Kopien. Die echte Sitzung erhält weder
 * Unterschriften noch Reservierungen oder bereits abgelehnte Anfragen. */
fun SpielSitzung.botAngeboteEinholen(
    ich: SpielerId, ware: Rohstoff, menge: Int, kauf: Boolean,
): List<SpielAktion.HandelsangebotErstellen> {
    val basis = synchronized(this) {
        if (menge <= 0 || !zustand.mk3 || zustand.aktiverSpieler != ich || botFortschritt.handelsblatt != null)
            return emptyList()
        SpielSitzung(zustand, planungen = planungen, einigungen = einigungen)
    }
    val stand = basis.zustand
    val frei = basis.vorschauZustand.frei(ich)
    val ergebnisse = mutableListOf<SpielAktion.HandelsangebotErstellen>()
    for (bot in stand.spieler) {
        if (bot.steuerung != SpielerSteuerung.BOT || bot.id in stand.ausgeschiedeneSpieler || bot.id == ich) continue
        val gegen = stand.frei(bot.id)
        val bestand = (if (kauf) gegen else frei).rohstoffe.getOrDefault(ware, 0)
        val budget = (if (kauf) frei else gegen).geld
        if (bestand <= 0 || budget <= Geld.NULL) continue
        val preis = BotPreisAuswertung.fairerGesamtpreis(stand, bot.id, ware, 1) ?: continue
        val grenze = (budget.centWert / preis.centWert).min(bestand.toBigInteger()).toInt()
        fun entwurf(n: Int) = if (kauf) SpielAktion.HandelsangebotErstellen(ich, bot.id,
            geforderteRohstoffe = mapOf(ware to n), angebotenerGeldbetrag = preis * n)
        else SpielAktion.HandelsangebotErstellen(ich, bot.id,
            angeboteneRohstoffe = mapOf(ware to n), geforderterGeldbetrag = preis * n)
        val geprueft = mutableMapOf<Int, Boolean>()
        fun passt(n: Int) = n in 1..grenze && geprueft.getOrPut(n) { basis.stimmtZu(entwurf(n)) }
        // Die Wunschmenge ist keine Obergrenze. Auch bei einer zu großen Anfrage
        // bleiben kleinere Pakete und einzelne Einheiten auswählbar.
        val maximum = groessteHandelsmenge(grenze, ::passt)
        ergebnisse += listOf(menge, maximum, 1).distinct().filter(::passt).map(::entwurf)
    }
    fun anzahl(a: SpielAktion.HandelsangebotErstellen) =
        (if (kauf) a.geforderteRohstoffe else a.angeboteneRohstoffe).getValue(ware)
    return ergebnisse.sortedWith(compareBy({ anzahl(it) != menge },
        { (if (kauf) it.angebotenerGeldbetrag else -it.geforderterGeldbetrag).geteiltDurch(anzahl(it)) },
        { -anzahl(it) }, { it.empfaenger?.wert }))
}

// Auch bei großen Beständen nur logarithmisch viele Sitzungen prüfen.
private inline fun groessteHandelsmenge(grenze: Int, passt: (Int) -> Boolean): Int {
    var unten = 0
    var oben = grenze
    var n = oben
    while (unten < oben) {
        if (passt(n)) unten = n else oben = n - 1
        n = oben - (oben - unten) / 2
    }
    return unten
}

private fun SpielSitzung.stimmtZu(entwurf: SpielAktion.HandelsangebotErstellen): Boolean {
    val probe = SpielSitzung(zustand, planungen = planungen, einigungen = einigungen)
    val antwort = probe.botHandel(entwurf).getOrNull()
    return antwort is BotHandelsergebnis.Gegenangebot && antwort.unveraendert
}

/** Eine unverbindliche Preisanfrage je Ware und Anbieter. Der Stückpreis gilt von
 * einer Einheit bis zur größten lieferbaren und bezahlbaren Teilmenge. */
fun SpielSitzung.bauangeboteEinholen(
    ich: SpielerId, fehlende: Map<Rohstoff, Int>,
): List<SpielAktion.HandelsangebotErstellen> {
    val basis = synchronized(this) {
        if (!zustand.mk3 || zustand.aktiverSpieler != ich || botFortschritt.handelsblatt != null)
            return emptyList()
        SpielSitzung(zustand, planungen = planungen, einigungen = einigungen)
    }
    val stand = basis.zustand
    val budget = basis.vorschauZustand.frei(ich).geld
    if (budget <= Geld.NULL) return emptyList()
    val ergebnisse = mutableListOf<SpielAktion.HandelsangebotErstellen>()
    for (bot in stand.spieler) {
        if (bot.steuerung != SpielerSteuerung.BOT || bot.id in stand.ausgeschiedeneSpieler || bot.id == ich) continue
        val frei = stand.frei(bot.id)
        val reserve by lazy { BotStrategie().reserve(stand, bot.id) }
        for ((ware, bedarf) in fehlende) {
            val bestand = frei.rohstoffe.getOrDefault(ware, 0)
            if (bedarf <= 0 || bestand <= 0) continue
            val preis = BotPreisAuswertung.fairerGesamtpreis(stand, bot.id, ware, 1) ?: continue
            val bezahlbar = (budget.centWert / preis.centWert).min(bedarf.toBigInteger()).toInt()
            val oben = minOf(bezahlbar, bestand - reserve.getOrDefault(ware, 0))
            if (oben <= 0) continue
            fun anfrage(n: Int) = SpielAktion.HandelsangebotErstellen(ich, bot.id,
                geforderteRohstoffe = mapOf(ware to n), angebotenerGeldbetrag = preis * n)
            // Frühere Verträge und Reservierungen können die tatsächliche Menge weiter begrenzen.
            val menge = groessteHandelsmenge(oben) { basis.stimmtZu(anfrage(it)) }
            if (menge > 0) ergebnisse += anfrage(menge)
        }
    }
    return ergebnisse.sortedWith(compareBy({ it.geforderteRohstoffe.keys.single() },
        { it.angebotenerGeldbetrag.geteiltDurch(it.geforderteRohstoffe.values.single()) },
        { it.empfaenger?.wert }))
}
