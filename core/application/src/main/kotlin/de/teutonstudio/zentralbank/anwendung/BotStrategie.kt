package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt

/** Gemeinsame offline Policy für Android und Headless-Partien. */
data class BotEntscheidung(val aktion: SpielAktion, val begruendung: String, val folgePlan: List<SpielAktion> = emptyList())

class BotStrategie {
    fun entscheiden(zustand: SpielZustand, id: SpielerId, aktionen: List<SpielAktion>,
        ausgeschlossen: Set<String> = emptySet()): BotEntscheidung? {
        val spieler = zustand.spieler.single { it.id == id }
        if (spieler.botStrategieVersion != 1) return null
        val kandidaten = aktionen.filter { AktionsAuswertung.aktionsSchluessel(it) !in ausgeschlossen }
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL && zustand.karte != null) {
            return BotStartPlaner().planen(zustand, spieler, kandidaten)
        }
        val bau = zustand.karte?.let { BotBauPlaner(zustand, spieler) }
        val projekt = bau?.schienenProjekt(kandidaten)
        val militaerWege = mutableMapOf<Pair<Set<SpielerId>, Set<String>>, BotMilitaerPlaner.ZielWeg?>()
        val bewertet = kandidaten.mapNotNull { a ->
            (if (a is SpielAktion.SchieneBauen) projekt?.takeIf { it.first == a }?.second
                else if (a is SpielAktion.AnlageErrichten || a is SpielAktion.EckGebaeudeBauen ||
                    a is SpielAktion.EckGebaeudeAufwerten || a is SpielAktion.VerwaltungsruineReparieren) bau?.bewerten(a)
                else bewerten(zustand, spieler, a, militaerWege))?.let { (punkte, grund) -> Triple(a, punkte, grund) }
        }.sortedWith(compareByDescending<Triple<SpielAktion, Int, String>> { it.second }
            .thenBy { AktionsAuswertung.aktionsSchluessel(it.first) })
        return bewertet.firstOrNull()?.let { BotEntscheidung(it.first, it.third) }
    }

    fun reserve(s: SpielZustand, id: SpielerId): Map<Rohstoff, Int> {
        val naechste = s.karte?.let { KartenAuswertung.verwaltungsStandorte(it, id) }.orEmpty()
            .flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val jetzt = s.zugStatus?.takeIf { it.spieler == id && it.phase == ZugPhase.Prozug }?.prozug
            ?.let { p -> p.verwaltungsVerpflichtungen.filter { it.id !in p.versorgteStandorte } }
            .orEmpty().flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val ertrag = s.karte?.let { KartenAuswertung.abbauErtrag(it, id, s.konflikte) }.orEmpty()
        val aufbau = if (naechste.any { (r, q) -> ertrag.getOrDefault(r, 0) < q })
            mapOf(Rohstoff.HOLZ to 3, Rohstoff.ZIEGEL to 2) else emptyMap()
        return (naechste.keys + jetzt.keys + aufbau.keys).associateWith {
            naechste.getOrDefault(it, 0) + jetzt.getOrDefault(it, 0) + aufbau.getOrDefault(it, 0)
        }
    }

    private fun bewerten(s: SpielZustand, p: Spieler, a: SpielAktion,
        militaerWege: MutableMap<Pair<Set<SpielerId>, Set<String>>, BotMilitaerPlaner.ZielWeg?>): Pair<Int, String>? {
        val zug = s.zugStatus
        val eigen = s.aktiverSpieler == p.id
        val prozug = eigen && zug?.phase == ZugPhase.Prozug
        val reserve = reserve(s, p.id)
        fun vorrat(r: Rohstoff) = p.rohstoffe.getOrDefault(r, 0)
        fun preis(r: Rohstoff, q: Int) = BotPreisAuswertung.fairerGesamtpreis(s, p.id, r, q)
        fun sicher(a: SpielAktion): Boolean {
            val neu = StandardSpielEngine(automatischenProzugBeginnen = false).anwenden(s, a).getOrNull()?.zustand ?: return false
            val nachher = neu.spieler.single { it.id == p.id }
            return reserve.all { (r, q) -> nachher.rohstoffe.getOrDefault(r, 0) >= minOf(q, vorrat(r)) } &&
                nachher.geldkonto >= pflichtGeld(s, p.id)
        }
        when (a) {
            is SpielAktion.ProzugBeginnen -> return 10000 to "Versorgung und fällige Zahlungen feststellen."
            is SpielAktion.VerwaltungsstandortVersorgen -> return 9500 to "Versorgungspflicht dieses Standorts erfüllen."
            is SpielAktion.VerbindlichkeitBegleichen -> return 9400 to "Eine fällige Verbindlichkeit begleichen."
            is SpielAktion.ProzugAbschliessen -> return 7000 to "Alle Pflichten sind erfüllt."
            is SpielAktion.ProzugVarianteAnwenden -> return null // Schrittweise planen und nach jeder Änderung neu prüfen.
            is SpielAktion.VerarbeitungAusfuehren -> {
                if (sicher(a)) return 8500 to "Verarbeitung mit verfügbaren Einsatzstoffen ausführen."
                val fehlend = ProzugAuswertung.plan(s, false)?.fehlendeRohstoffe.orEmpty()
                val produkt = ProzugAuswertung.plan(s, false)?.produktionsStandorte?.find { it.standort.feld == a.feld }
                if (produkt?.ertragJeLauf?.keys?.any { it in fehlend } == true) return 9600 to "Verarbeitung deckt noch offene Versorgung."
                return null
            }
            is SpielAktion.HandelsangebotAnnehmen -> {
                val angebot = s.handelsAngebote.single { it.id == a.angebot }
                if (!sicher(a)) return null
                val gekauft = angebot.angeboteneRohstoffe
                val verkauft = angebot.geforderteRohstoffe
                if (verkauft.any { (r, q) -> vorrat(r) - q < reserve.getOrDefault(r, 0) }) return null
                var wert = Geld.NULL
                for ((r, q) in gekauft) {
                    if (vorrat(r) >= reserve.getOrDefault(r, 0) && p.botProfil == BotProfil.VORSICHTIG) return null
                    var limit = preis(r, q) ?: return null
                    val karte = s.karte
                    if (karte != null && KartenAuswertung.kannAussenhandelBetreiben(karte, p.id, s.konflikte) && r in s.marktpreise) {
                        limit = AussenhandelsAuswertung.gesamtpreis(s, p.id, r, q, AussenhandelsArt.IMPORT)
                    }
                    if (eigen && zug?.phase == ZugPhase.Prozug) {
                        ProzugAuswertung.plan(s, false)?.produktionsStandorte.orEmpty().filter {
                            it.ertragJeLauf.getOrDefault(r, 0) * it.mitBestandMoeglicheLaeufe >= q
                        }.forEach { anlage ->
                            val proLauf = anlage.ertragJeLauf.getValue(r)
                            val laeufe = (q + proLauf - 1) / proLauf
                            if (anlage.einsatzJeLauf.all { (input, m) -> vorrat(input) - m * laeufe >= reserve.getOrDefault(input, 0) }) {
                                var kosten = Geld.NULL
                                var bekannt = true
                                anlage.einsatzJeLauf.forEach { (input, m) ->
                                    val wert = preis(input, m * laeufe)
                                    if (wert == null) bekannt = false else kosten += wert
                                }
                                if (bekannt) limit = minOf(limit, kosten)
                            }
                        }
                    }
                    s.handelsAngebote.filter { it.id != angebot.id && it.status == HandelsAngebotStatus.OFFEN &&
                        (it.empfaenger == null || it.empfaenger == p.id) && it.angeboteneRohstoffe == mapOf(r to q) &&
                        it.geforderteRohstoffe.isEmpty() && it.angebotenerGeldbetrag == Geld.NULL }
                        .filter { StandardSpielEngine().pruefe(s, SpielAktion.HandelsangebotAnnehmen(p.id, it.id)).isSuccess }
                        .forEach { limit = minOf(limit, it.geforderterGeldbetrag) }
                    wert += limit
                }
                var abgabe = angebot.geforderterGeldbetrag - angebot.angebotenerGeldbetrag
                for ((r, q) in verkauft) abgabe += preis(r, q) ?: return null
                if (abgabe > wert) return null
                return 8200 to "Das Angebot passt zum Bedarf und ist gegenüber verfügbaren Alternativen günstig."
            }
            is SpielAktion.AnleihenangebotAnnehmen -> {
                val angebot = s.anleihenAngebote.single { it.id == a.angebot }
                val anleihe = s.anleihen[angebot.anleihe] ?: return null
                if (anleihe.emittent in s.ausgeschiedeneSpieler || anleihe.emittent == p.id || angebot.preis > anleihe.nennwert || !sicher(a)) return null
                if (p.geldkonto - angebot.preis < pflichtGeld(s, p.id) + Geld.mark(10)) return null
                return 510 to "Eine gedeckte Forderung unter ihrem Nennwert erwerben und Liquidität erhalten."
            }
            is SpielAktion.AnleihenangebotAblehnen -> return 40 to "Die Forderung passt nicht zu meiner Liquiditätsreserve."
            is SpielAktion.WaffenstillstandAnbieten -> {
                if (p.botProfil != BotProfil.AGGRESSIV) return 520 to "Eine friedliche Beendigung des Konflikts anbieten."
                return null
            }
            is SpielAktion.HandelsangebotAblehnen -> return 50 to "Das Angebot erfüllt meine Bedarfs- und Preisbedingungen nicht."
            is SpielAktion.HandelsangebotErstellen -> {
                if (a.angeboteneRohstoffe.any { (r, q) -> vorrat(r) - q < reserve.getOrDefault(r, 0) }) return null
                if (s.handelsAngebote.any { it.anbieter == p.id && it.status == HandelsAngebotStatus.OFFEN &&
                    (it.angeboteneRohstoffe.keys.intersect(a.angeboteneRohstoffe.keys).isNotEmpty() ||
                        it.geforderteRohstoffe.keys.intersect(a.geforderteRohstoffe.keys).isNotEmpty()) }) return null
                if (a.geforderteRohstoffe.isNotEmpty()) {
                    if (a.angebotenerGeldbetrag > p.geldkonto - pflichtGeld(s, p.id)) return null
                    if (a.geforderteRohstoffe.any { (r, _) -> vorrat(r) >= reserve.getOrDefault(r, 0) }) return null
                    return 5800 to "Bedarf zu einem berechneten Preis ausschreiben."
                }
                return (if (prozug) 6000 else 500) to "Überschuss zum berechneten Preis anbieten."
            }
            is SpielAktion.MitAuslandHandeln -> {
                val fehlt = ProzugAuswertung.plan(s, false)?.takeIf { it.spieler == p.id }?.fehlendeRohstoffe.orEmpty()
                if (a.art == AussenhandelsArt.IMPORT && fehlt.getOrDefault(a.rohstoff, 0) > 0 && p.geldkonto - a.preis >= pflichtGeld(s, p.id))
                    return 8100 to "Fehlenden Versorgungsrohstoff über einen freien Hafen einkaufen."
                if (a.art == AussenhandelsArt.EXPORT && vorrat(a.rohstoff) - a.menge >= reserve.getOrDefault(a.rohstoff, 0) &&
                    (pflichtGeld(s, p.id) > p.geldkonto || fehlt.isNotEmpty())) return 8000 to "Überschuss zur Finanzierung der Pflichten exportieren."
                return null
            }
            is SpielAktion.AnleiheEmittieren, is SpielAktion.AnleiheAufstocken -> {
                if (prozug && ProzugAuswertung.plan(s, false)?.kannErfolgreichAbschliessen == false)
                    return 6500 to "Zulässige Bankfinanzierung für offene Pflichten beschaffen."
                return null
            }
            is SpielAktion.ZahlungsunfaehigkeitFeststellen -> return 9000 to "Keine ausführbare wirtschaftliche Rettung verbleibt."
            is SpielAktion.SchuldenstrichDurchfuehren -> return null // zentrale Insolvenzaktion verwenden
            is SpielAktion.KriegKapitulieren -> {
                if (prozug && ZahlungsfaehigkeitsAuswertung.plan(s, p.id).kapitulationNoetig)
                    return 9100 to "Vor einer Sanierung die Kriegsbeteiligung durch Kapitulation beenden."
                return null
            }
            is SpielAktion.WaffenstillstandAnnehmen -> {
                if (p.botProfil == BotProfil.AGGRESSIV && versorgungGesichert(s, p) && BotMilitaerPlaner.zielKosten(s, p.id,
                    s.konflikte.flatMap { it.teilnehmer }.filter { it != p.id }.toSet()) != null) return null
                return 550 to "Waffenstillstand schützt die Versorgung und beendet weitere Verluste."
            }
            is SpielAktion.FriedensvertragAnnehmen -> {
                val v = s.friedensvertraege.find { it.id == a.vertrag } ?: return null
                if (p.id in v.verlierer && p.botProfil == BotProfil.AGGRESSIV) return null
                return 550 to "Den angebotenen Friedensvertrag zur Stabilisierung annehmen."
            }
            SpielAktion.ZugBeenden -> return 100 to "Keine höher bewertete sinnvolle Handlung verbleibt."
            is SpielAktion.KriegsEinheitBauen -> {
                if (p.botProfil != BotProfil.AGGRESSIV || !sicher(a) || !versorgungGesichert(s, p)) return null
                val neu = StandardSpielEngine(false).anwenden(s, a).getOrNull()?.zustand ?: return null
                val feinde = s.konflikte.filter { it.status != KriegsStatus.BEENDET && p.id in it.teilnehmer }
                    .flatMap { it.teilnehmer }.filter { it != p.id }.toSet()
                if (BotMilitaerPlaner.zielKosten(neu, p.id, feinde) != null)
                    return 600 to "Finanzierbare Verstärkung für ein erreichbares Kriegsziel."
                for (gegner in s.spieler.filter { it.id != p.id && it.id !in s.ausgeschiedeneSpieler }) {
                    if (s.konflikte.any { it.betrifft(p.id, gegner.id) }) continue
                    val einheiten = requireNotNull(neu.karte).belegung.kriegseinheiten
                    if (einheiten.count { it.besitzer == p.id } <= einheiten.count { it.besitzer == gegner.id }) continue
                    val krieg = StandardSpielEngine(false).anwenden(neu, SpielAktion.KriegErklaeren(p.id, gegner.id))
                        .getOrNull()?.zustand ?: continue
                    if (BotMilitaerPlaner.zielKosten(krieg, p.id, setOf(gegner.id)) != null)
                        return 600 to "Versorgte Streitmacht samt bezahlbarem Weg zu einem erreichbaren Ziel vorbereiten."
                }
            }
            is SpielAktion.KriegErklaeren -> {
                if (p.botProfil != BotProfil.AGGRESSIV || !versorgungGesichert(s, p) || !sicher(a)) return null
                if (s.konflikte.any { it.betrifft(p.id, a.verteidiger) &&
                    (it.hatWaffenstillstand(p.id, a.verteidiger) || it.status != KriegsStatus.BEENDET) }) return null
                val k = s.karte ?: return null
                if (k.belegung.kriegseinheiten.count { it.besitzer == p.id } <=
                    k.belegung.kriegseinheiten.count { it.besitzer == a.verteidiger }) return null
                val neu = StandardSpielEngine(false).anwenden(s, a).getOrNull()?.zustand ?: return null
                if (BotMilitaerPlaner.zielKosten(neu, p.id, setOf(a.verteidiger)) != null)
                    return 400 to "Überlegenes, versorgtes Heer kann ein gegnerisches Verwaltungsziel tatsächlich erreichen."
            }
            is SpielAktion.KriegsEinheitBewegen, is SpielAktion.KriegsEinheitenBewegen -> {
                if (!sicher(a)) return null
                val gegner = s.konflikte.flatMap { konflikt -> konflikt.teilnehmer.filter {
                    konflikt.betrifft(p.id, it) && konflikt.status != KriegsStatus.BEENDET && !konflikt.hatWaffenstillstand(p.id, it)
                } }.toSet()
                val bewegt = when(a) {
                    is SpielAktion.KriegsEinheitBewegen -> setOf(a.id)
                    is SpielAktion.KriegsEinheitenBewegen -> a.ids.toSet()
                    else -> emptySet()
                }
                val key = gegner to bewegt
                val weg = if (militaerWege.containsKey(key)) militaerWege[key] else
                    BotMilitaerPlaner.zielWeg(s, p.id, gegner, bewegt).also { militaerWege[key] = it }
                val ziel = when (a) {
                    is SpielAktion.KriegsEinheitBewegen -> a.naechsteKante
                    is SpielAktion.KriegsEinheitenBewegen -> a.naechsteKante
                    else -> null
                }
                if (weg?.ersteKante != null && ziel == weg.ersteKante)
                    return (750 + weg.kosten) to "Ersten Schritt eines vollständig bezahlbaren Weges zum gegnerischen Verwaltungsziel ausführen."

            }
            else -> Unit
        }
        return null
    }

    private fun versorgungGesichert(s: SpielZustand, p: Spieler): Boolean {
        val bedarf = s.karte?.let { KartenAuswertung.verwaltungsStandorte(it, p.id) }.orEmpty()
            .flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        return bedarf.all { (r, q) -> p.rohstoffe.getOrDefault(r, 0) >= q * 2 } &&
            p.geldkonto >= pflichtGeld(s, p.id)
    }

    private fun pflichtGeld(s: SpielZustand, id: SpielerId): Geld = s.zugStatus?.takeIf { it.spieler == id }?.prozug?.let { p ->
        p.verbindlichkeiten.filter { it.id !in p.beglicheneVerbindlichkeiten }.fold(Geld.NULL) { a, v -> a + v.betrag }
    } ?: Geld.NULL
}
