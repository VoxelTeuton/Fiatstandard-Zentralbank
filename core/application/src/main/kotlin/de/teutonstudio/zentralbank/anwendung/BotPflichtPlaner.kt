package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug

/** Einzelzug: Die laufende Versorgung ist im freien Bestand bereits abgezogen.
 * Erst den aktuellen Fehlbetrag schließen, dann freiwillige Reserven bilden. */
internal object BotPflichtPlaner {
    fun naechsterSchritt(basis: SpielZustand, s: SpielZustand, id: SpielerId,
                         aktionen: List<SpielAktion>, erledigt: Set<String>,
                         reservierbar: (SpielAktion) -> Boolean): BotEntscheidung? {
        val frei = s.frei(id)
        val fehlt = frei.rohstoffe.filterValues { it < 0 }.mapValues { -it.value }
        if (fehlt.isEmpty() && !frei.geld.istNegativ()) return null
        val engine = StandardSpielEngine(false)
        val strategie = BotStrategie()
        val p = s.spieler.single { it.id == id }
        fun moeglich(a: SpielAktion) = AktionsAuswertung.aktionsSchluessel(a) !in erledigt
        fun probe(a: SpielAktion) = engine.anwenden(s, a).getOrNull()?.zustand
        fun besser(neu: SpielZustand): Boolean {
            val danach = neu.frei(id)
            return danach.geld >= minOf(Geld.NULL, frei.geld) &&
                danach.rohstoffe.all { (r, q) -> q >= minOf(0, frei.rohstoffe.getOrDefault(r, 0)) } &&
                (fehlt.any { (r, q) -> danach.rohstoffe.getOrDefault(r, 0) > -q } ||
                    frei.geld.istNegativ() && danach.geld > frei.geld)
        }
        for (a in aktionen.filterIsInstance<SpielAktion.VerarbeitungAusfuehren>())
            if (probe(a)?.let(::besser) == true) return BotEntscheidung(a, "Fehlende Güter selbst herstellen.")
        for (a in aktionen.filterIsInstance<SpielAktion.SeewegEinrichten>())
            if (moeglich(a) && probe(a)?.let { Einzelzug.anzahlBereiche(it, id) < Einzelzug.anzahlBereiche(s, id) } == true)
                return BotEntscheidung(a, "Getrenntes Lager an die eigene Versorgung anschließen.")
        val importe = mutableListOf<SpielAktion.MitAuslandHandeln>()
        for ((ware, menge) in fehlt.entries.sortedBy { it.key.ordinal }) {
            val import = if (MarktAuswertung.aktuellerPreis(s, ware) != null && AussenhandelsAuswertung.hafenpunkte(s, id) > 0) {
                val preis = AussenhandelsAuswertung.gesamtpreis(s, id, ware, menge, AussenhandelsArt.IMPORT)
                SpielAktion.MitAuslandHandeln(id, ware, menge, preis, AussenhandelsArt.IMPORT).also { importe += it }
            } else null
            val limit = import?.preis ?: BotPreisAuswertung.fairerGesamtpreis(s, id, ware, menge)
            for (a in aktionen.filterIsInstance<SpielAktion.HandelsangebotAnnehmen>().filter(::moeglich)) {
                val angebot = s.handelsAngebote.single { it.id == a.angebot }
                if (angebot.angeboteneRohstoffe.keys != setOf(ware) || angebot.geforderteRohstoffe.isNotEmpty()) continue
                val q = a.teilmenge ?: angebot.angeboteneRohstoffe.getValue(ware)
                val preis = angebot.geforderterGeldbetrag.geteiltDurch(angebot.angeboteneRohstoffe.getValue(ware)) * q
                if (limit != null && preis <= limit && probe(a)?.let(::besser) == true)
                    return BotEntscheidung(a, "Offenes Angebot zur Versorgung annehmen.")
            }
            val partner = basis.spieler.filter { it.id != id && it.id !in s.ausgeschiedeneSpieler &&
                basis.frei(it.id).rohstoffe.getOrDefault(ware, 0) > 0 }.sortedBy { it.id.wert }
            for (ziel in partner) {
                if (basis.handelsAngebote.any { it.anbieter == id && it.empfaenger == ziel.id &&
                        it.erstelltInZug == s.zugStatus?.zugId && ware in it.geforderteRohstoffe }) continue
                val q = minOf(menge, basis.frei(ziel.id).rohstoffe.getValue(ware))
                val posten = mapOf(ware to q)
                fun anbietbar(a: SpielAktion.HandelsangebotErstellen) = moeglich(a) && reservierbar(a) &&
                    engine.pruefe(basis, a.copy(bereich = s.entwurf?.quelle)).isSuccess &&
                    BotHandelsVorschau.wirdAngenommen(basis, a.copy(bereich = s.entwurf?.quelle), strategie)
                val preis = BotPreisAuswertung.fairerGesamtpreis(basis, ziel.id, ware, q)
                    ?: BotPreisAuswertung.fairerGesamtpreis(basis, id, ware, q)
                if (preis != null && preis <= frei.geld && (import == null || preis * menge <= import.preis * q)) {
                    val kauf = SpielAktion.HandelsangebotErstellen(id, ziel.id, geforderteRohstoffe = posten,
                        angebotenerGeldbetrag = preis)
                    if (anbietbar(kauf)) return BotEntscheidung(kauf, "Fällige Versorgung direkt beim Lieferanten anfragen.")
                }
                val tauschwert = BotPreisAuswertung.tauschGesamtwert(s, ware, q) ?: continue
                val reserve = strategie.reserve(s, id)
                for ((r, vorrat) in frei.rohstoffe.entries.sortedBy { it.key.ordinal }) {
                    val uebrig = vorrat - reserve.getOrDefault(r, 0)
                    if (uebrig <= 0 || r == ware) continue
                    val betrag = BotPreisAuswertung.tauschGesamtwert(s, r, 1) ?: continue
                    val n = (1..minOf(uebrig, 6)).firstOrNull { betrag * it >= tauschwert } ?: continue
                    val tausch = SpielAktion.HandelsangebotErstellen(id, ziel.id, mapOf(r to n), posten)
                    if (anbietbar(tausch)) return BotEntscheidung(tausch, "Freie Vorräte gegen fehlende Versorgung tauschen.")
                }
            }
            if (import != null && frei.geld >= import.preis && probe(import)?.let(::besser) == true)
                return BotEntscheidung(import, "Fehlende Versorgung im Bereich einkaufen.")
        }
        val kosten = importe.fold(Geld.NULL) { summe, a -> summe + a.preis }
        if (kosten > frei.geld) {
            val reserve = strategie.reserve(s, id)
            // Der Stückerlös sinkt mit der Menge. Die kleinste ausreichende
            // Teilmenge zum kumulierten Hafentarif suchen und jeden Verkauf prüfen.
            val luecke = kosten - frei.geld
            fun finanzierenderExport(reserve: Map<Rohstoff, Int>): SpielAktion.MitAuslandHandeln? {
                val verkaeufe = aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>()
                    .filter { it.art == AussenhandelsArt.EXPORT }.mapNotNull { a ->
                        var oben = frei.rohstoffe.getOrDefault(a.rohstoff, 0) - reserve.getOrDefault(a.rohstoff, 0)
                        if (oben <= 0) return@mapNotNull null
                        fun erloes(n: Int) = AussenhandelsAuswertung.gesamtpreis(s, id, a.rohstoff, n, a.art)
                        var unten = 1
                        while (unten < oben) {
                            val mitte = unten + (oben - unten) / 2
                            if (erloes(mitte) >= luecke) oben = mitte else unten = mitte + 1
                        }
                        val verkauf = a.copy(menge = oben, preis = erloes(oben))
                        verkauf.takeIf { it.preis > Geld.NULL && probe(it) != null }
                    }
                return verkaeufe.filter { it.preis >= luecke }.minByOrNull { it.preis }
                    ?: verkaeufe.maxByOrNull { it.preis }?.takeIf {
                        verkaeufe.fold(Geld.NULL) { summe, a -> summe + a.preis } >= luecke
                    }
            }
            val verkauf = finanzierenderExport(reserve)
            if (verkauf != null) return BotEntscheidung(verkauf, "Überschuss für fällige Leistungen verkaufen.")
            val finanzierung = aktionen.filter(::moeglich).mapNotNull { a ->
                val gezeichnet = when (a) {
                    is SpielAktion.AnleiheEmittieren -> if (a.erwerber == KontoId.Bank)
                        a.copy(zeichnung = p.bankZeichnung()) else null
                    is SpielAktion.AnleiheAufstocken -> if (a.alteAnleihe in s.bankAnleihen)
                        a.copy(zeichnung = p.bankZeichnung()) else null
                    else -> null
                } ?: return@mapNotNull null
                var stand = probe(gezeichnet) ?: return@mapNotNull null
                val geld = stand.frei(id).geld
                if (geld < kosten) return@mapNotNull null
                for (import in importe)
                    stand = engine.anwenden(stand, import).getOrNull()?.zustand ?: return@mapNotNull null
                if (!besser(stand)) return@mapNotNull null
                a to geld
            }.minByOrNull { it.second }
            if (finanzierung != null) return BotEntscheidung(finanzierung.first, "Geprüfte Bankfinanzierung für fällige Leistungen.")
            // Erst im Notfall Baumaterial freigeben. Die laufende Versorgung
            // ist im Einzelzug bereits vom freien Bestand abgezogen.
            finanzierenderExport(reserve - BauteilTyp.BAHNHOF.kosten.keys)?.let {
                return BotEntscheidung(it, "Baustoffe für die fällige Versorgung verkaufen und den Ausbau verschieben.")
            }
            // Einen späteren Puffer erst dann angreifen, wenn die laufende
            // Pflicht sonst ausfiele. Eine Einheit je Reserveart behalten.
            finanzierenderExport(reserve.mapValues { minOf(1, it.value) })?.let {
                return BotEntscheidung(it, "Einen Teil des Vorrats für die aktuelle Versorgung verkaufen.")
            }
        }
        val plan = ZahlungsfaehigkeitsAuswertung.plan(s, id)
        if (plan.kapitulationNoetig) aktionen.filterIsInstance<SpielAktion.KriegKapitulieren>().firstOrNull()
            ?.let { return BotEntscheidung(it, "Kriegsbeteiligung vor der Insolvenz beenden.") }
        if (plan.automatischeAbwicklungNoetig) aktionen.filterIsInstance<SpielAktion.ZahlungsunfaehigkeitFeststellen>()
            .firstOrNull()?.let { return BotEntscheidung(it, "Keine wirtschaftliche Rettung verbleibt.") }
        return null
    }
}

/** Beim Räumen des Hauptlagers zuerst große freie Bestände abbauen.
 * Ein gerade beschaffter Pflichtrohstoff darf nicht gleich wieder verschwinden. */
internal fun lagerueberschuss(s: SpielZustand, a: SpielAktion.LagerAktion.UeberschussBehandeln): SpielAktion {
    if (s.entwurf == null || a.standort != null) return a
    val u = LagerAuswertung.ueberschuesse(s, a.spieler).firstOrNull { it.standort == null } ?: return a
    val reserve = BotStrategie().reserve(s, a.spieler)
    val frei = s.frei(a.spieler).rohstoffe
    val mengen = u.bestand.mapValues { (r, q) ->
        minOf(q, frei.getOrDefault(r, 0)) - reserve.getOrDefault(r, 0)
    }.filterValues { it > 0 }
    val export = mutableMapOf<Rohstoff, Int>()
    val entsorgen = mutableMapOf<Rohstoff, Int>()
    var rest = u.menge
    for ((r, q) in mengen.entries.sortedWith(compareByDescending<Map.Entry<Rohstoff, Int>> { it.value }.thenBy { it.key })) {
        val n = minOf(q, rest)
        val ziel = if (LagerAuswertung.moeglicherExport(s, a.spieler, r, n) != null) export else entsorgen
        ziel[r] = n
        rest -= n
        if (rest == 0) break
    }
    if (rest != 0) return a
    val neu = a.copy(exportieren = export, entsorgen = entsorgen)
    return if (StandardSpielEngine(false).pruefe(s, neu).isSuccess) neu else a
}
