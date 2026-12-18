package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.gitterAbstand
import de.teutonstudio.zentralbank.fachlogik.auswertung.radiusFuer
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.ArrayDeque
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Vergleicht vollständige Aufstellungen, nicht isolierte Gebäude.
 * Deterministische Strahlsuche mit endlichem Kandidatenbudget; kein Optimalitätsversprechen. */
internal class BotStartPlaner {
    private val engine = StandardSpielEngine(false)
    private val standortCache = mutableMapOf<Pair<KartenFeld, BauteilTyp>, Boolean>()
    private data class Plan(
        val stand: SpielZustand,
        val aktionen: List<SpielAktion> = emptyList(),
        val standort: Standort? = null,
    )
    private data class Standort(
        val aktion: SpielAktion.HauptbahnhofPlatzieren,
        val rohstoffwert: Int,
        val kohle: Int,
        val platzwert: Int,
        val abstand: Long?,
    )

    private fun schritt(plan: Plan, a: SpielAktion): Plan? = engine.anwenden(plan.stand, a).getOrNull()
        ?.let { plan.copy(stand = it.zustand, aktionen = plan.aktionen + a) }

    private fun startplaene(s: SpielZustand, p: Spieler, erlaubt: List<SpielAktion>): List<Plan> {
        val hbf = erlaubt.filterIsInstance<SpielAktion.HauptbahnhofPlatzieren>()
        if (hbf.isEmpty()) return listOf(Plan(s)) // Bereits gesetzter Hauptbahnhof beim Fortsetzen.
        val karte = requireNotNull(s.karte)
        val bewerter = BotBauPlaner(s, p)
        val nachbarn = karte.belegung.ecken.filter {
            it.typ == EckGebaeudeTyp.HAUPTBAHNHOF && it.besitzer != null && it.besitzer != p.id
        }.map { it.position }
        val abstaende = if (nachbarn.isEmpty()) emptyMap() else hbf.associate { aktion ->
            aktion.ecke to nachbarn.minOf { it.gitterAbstand(aktion.ecke) }
        }
        val maximum = abstaende.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        // Ein Hexagon mit Radius r enthält 6*r² Felder. Als Richtwert dient der
        // Durchmesser des Landanteils pro Spieler, unabhängig von leerem Meer.
        val ziel = (2 * sqrt(karte.landNachPosition.size / (6.0 * s.spieler.size))).roundToInt().coerceAtLeast(1)
        val radius = karte.radiusFuer(EckGebaeudeTyp.HAUPTBAHNHOF)
        fun platzwert(abstand: Long?): Int {
            if (abstand == null) return 0
            // Besonders enge Nachbarschaft kostet nutzbare Ringe. Bis zum
            // Richtwert zählt Platz stark, danach vor allem die Versorgung.
            val ueberlappung = (minOf(2 * radius, ziel) - abstand).coerceAtLeast(0)
            val flaeche = 1800 * minOf(abstand, ziel.toLong()) / ziel
            // Drei Betriebe für die Nahrung brauchen mehr freie Felder um den eigenen Bahnhof.
            val enge = if (karte.nahrungskette) (minOf(2 * radius - 2, ziel) - abstand).coerceAtLeast(0) else 0
            return (flaeche + 800 * abstand / maximum - 225 * ueberlappung - 900 * enge).toInt()
        }
        val freieWahl = s.rundeNullFreieWirtschaftseinheiten.getOrDefault(p.id, 0) > 0
        val fest = s.rundeNullRestbestand?.get(p.id).orEmpty()
        val industrieStart = s.einzelzug && !freieWahl && karte.gitterringe && karte.nahrungskette &&
            fest.getOrDefault(BauteilTyp.LEHMINE, 0) > 0 && fest.getOrDefault(BauteilTyp.FOERSTER, 0) > 0
        val standorte = hbf.map { aktion ->
            val abstand = abstaende[aktion.ecke]
            val gebiet = KartenAuswertung.felderImEinzugsgebiet(karte, aktion.ecke, radius)
            val kohle = gebiet.count { feld ->
                geeignet(karte, feld, BauteilTyp.KOHLEMINE) ||
                    karte.belegung.felderNachPosition[feld]?.let {
                        it.zustand != AnlagenZustand.ZERSTOERT &&
                            it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)
                    } == true
            }.coerceAtMost(2)
            var rohstoffwert = bewerter.bewerten(aktion)?.first ?: 0
            if (karte.gitterringe && freieWahl) {
                // Der erste Ring erlaubt drei Läufe je Anlage.
                val innen = angrenzendeFelder(aktion.ecke)
                if (innen.any { geeignet(karte, it, BauteilTyp.KOHLEMINE) }) rohstoffwert += 1200
                if (innen.any { geeignet(karte, it, BauteilTyp.VIEHHOF) }) rohstoffwert += 1200
                if (innen.any { geeignet(karte, it, BauteilTyp.ANGLER) }) rohstoffwert += if (karte.nahrungskette) 2200 else 1200
                if (innen.any { geeignet(karte, it, BauteilTyp.FOERSTER) }) rohstoffwert += 350
            }
            // Bei vorgegebenem Holz- und Lehmabbau muss der spätere Ausbau mit
            // wenigen Bauten auskommen. Ein Innenfeld deckt den ganzen Hbf-Bedarf.
            val ausbau = if (industrieStart) {
                val innen = angrenzendeFelder(aktion.ecke)
                1200 * listOf(BauteilTyp.KOHLEMINE, BauteilTyp.VIEHHOF, BauteilTyp.FOERSTER).count { typ ->
                    innen.any { geeignet(karte, it, typ) }
                }
            } else 0
            Standort(aktion, rohstoffwert, kohle, platzwert(abstand) + ausbau, abstand)
        }
        val rangfolge = standorte.sortedWith(compareByDescending<Standort> { it.rohstoffwert + it.platzwert }
            .thenBy { it.aktion.ecke })
        // Für große Partien mehrere Regionen prüfen, auch wenn besonders
        // viele gut bewertete Ecken um dasselbe Vorkommen liegen.
        val regionen = mutableListOf<Standort>()
        if (freieWahl || industrieStart) {
            for (ort in rangfolge) {
                if (regionen.none { it.aktion.ecke.gitterAbstand(ort.aktion.ecke) < radius }) regionen += ort
                if (regionen.size == 6) break
            }
        }
        val auswahl = (regionen + rangfolge.take(10)).distinctBy { it.aktion.ecke }.take(10)
        // Unabhängige Reserve für knappe Kohle und vorgegebene Startanlagen.
        val mitKohle = standorte.filter { it.kohle > 0 }.sortedWith(compareByDescending<Standort> { it.kohle }
            .thenByDescending { it.rohstoffwert }.thenByDescending { it.platzwert }.thenBy { it.aktion.ecke }).take(6)
        return (auswahl + mitKohle).distinctBy { it.aktion.ecke }
            .mapNotNull { schritt(Plan(s, standort = it), it.aktion) }
    }

    fun planen(s: SpielZustand, p: Spieler, erlaubt: List<SpielAktion>): BotEntscheidung? {
        val anfaenge = startplaene(s, p, erlaubt)
        val ohneStartanlagen = s.rundeNullFreieWirtschaftseinheiten.getOrDefault(p.id, 0) == 0 &&
            s.rundeNullRestbestand?.get(p.id).orEmpty().none { (typ, n) -> n > 0 && typ.art == BauteilArt.WIRTSCHAFTSREGION }
        fun gesamtwert(plan: Plan): Int {
            val ertrag = wert(plan.stand, p.id)
            val ort = plan.standort ?: return ertrag
            return ertrag + ort.platzwert + if (ohneStartanlagen) ort.rohstoffwert else 0
        }
        fun suche(nurAngeschlossen: Boolean, mitKueste: Boolean = false): Plan? {
            var bester: Plan? = null
            var bestwert = Int.MIN_VALUE
            for (anfang in anfaenge) {
                val verwaltung = verwaltungsPlaene(anfang, p.id, mitKueste)
                for (netz in verwaltung) {
                    for (wirtschaft in wirtschaftsPlaene(netz, p.id, nurAngeschlossen)) {
                        val fertig = restSchienen(wirtschaft, p.id) ?: continue
                        if (hatRest(fertig.stand, p.id)) continue
                        val wert = gesamtwert(fertig)
                        if (wert > bestwert) { bester = fertig; bestwert = wert }
                    }
                }
            }
            // Zuerst frei verlängerbare Schienen suchen, an Engstellen die Küste einbeziehen.
            return bester ?: if (mitKueste) null else suche(nurAngeschlossen, mitKueste = true)
        }
        // Angeschlossene Anlagen bevorzugen. Ohne direkt erschließbare Kohle
        // auch vollständige neutrale Aufstellungen vergleichen: Ein begrenzter
        // Verlust an Startertrag kann späteren Verwaltungsverbrauch absichern.
        val angeschlossen = suche(nurAngeschlossen = true)
        val plan = if (angeschlossen == null) suche(nurAngeschlossen = false) else {
            val stand = angeschlossen.stand
            if (kohleErreichbar(stand, p.id)) angeschlossen else {
                val alternative = suche(nurAngeschlossen = false)
                if (alternative != null && kohleErreichbar(alternative.stand, p.id) &&
                    gesamtwert(alternative) > gesamtwert(angeschlossen)) alternative else angeschlossen
            }
        } ?: return null
        val erste = plan.aktionen.firstOrNull()?.takeIf { it in erlaubt } ?: return null
        val ertrag = WirtschaftsAuswertung.versorgungsErtrag(plan.stand, p.id)
        val hinweis = plan.standort?.abstand?.let { " Der nächste fremde Hauptbahnhof ist $it Kanten entfernt." }.orEmpty()
        return BotEntscheidung(erste,
            "Startaufstellung mit ${plan.aktionen.size} Schritten und geplantem Ertrag $ertrag.$hinweis",
            plan.aktionen.drop(1))
    }

    private fun kohleErreichbar(s: SpielZustand, id: SpielerId): Boolean {
        val k = requireNotNull(s.karte)
        return KartenAuswertung.abbauErtrag(k, id, s.konflikte).getOrDefault(Rohstoff.KOHLE, 0) > 0 ||
            KartenAuswertung.anschlussStaerkenFuerSpieler(k, id, s.konflikte).keys.any {
                geeignet(k, it, BauteilTyp.KOHLEMINE)
            }
    }

    private fun hatRest(s: SpielZustand, id: SpielerId) =
        s.rundeNullRestbestand?.get(id).orEmpty().values.any { it > 0 } || s.rundeNullFreieWirtschaftseinheiten.getOrDefault(id, 0) > 0

    private fun verwaltungsPlaene(plan: Plan, id: SpielerId, mitKueste: Boolean): List<Plan> {
        val s = plan.stand
        val rest = s.rundeNullRestbestand?.get(id).orEmpty()
        val typ = listOf(BauteilTyp.BAHNHOF, BauteilTyp.HAFEN).firstOrNull { rest.getOrDefault(it, 0) > 0 }
            ?: return listOf(plan)
        val k = requireNotNull(s.karte)
        val budget = minOf(6, rest.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0))
        val alle = k.moeglicheSchienenkanten()
        val graph = alle.flatMap { listOf(it.anfang to it, it.ende to it) }.groupBy({ it.first }, { it.second })
        val bestand = k.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val hbf = k.belegung.ecken.firstOrNull { it.besitzer == id && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF } ?: return emptyList()
        val quellen = mutableSetOf(hbf.position)
        val verbunden = ArrayDeque<KartenEcke>(); verbunden.add(hbf.position)
        while (verbunden.isNotEmpty()) {
            val e = verbunden.removeFirst()
            for (kante in graph[e].orEmpty().filter { it in bestand }) {
                val n = if (kante.anfang == e) kante.ende else kante.anfang
                if (quellen.add(n)) verbunden.add(n)
            }
        }
        data class Route(val ecke: KartenEcke, val kanten: List<KartenKante>)
        val besucht = quellen.toMutableSet()
        val offen = ArrayDeque<Route>(); quellen.sorted().forEach { offen.add(Route(it, emptyList())) }
        val routen = mutableListOf<Route>()
        while (offen.isNotEmpty()) {
            val r = offen.removeFirst(); routen += r
            if (r.kanten.size == budget) continue
            for (kante in graph[r.ecke].orEmpty().sortedWith(compareBy({ it.anfang }, { it.ende }))) {
                if (kante in bestand || !mitKueste && k.istKuestenkante(kante) || !k.kuestenfolgeErlaubt(kante, r.kanten)) continue
                val n = if (kante.anfang == r.ecke) kante.ende else kante.anfang
                if (besucht.add(n)) offen.add(Route(n, r.kanten + kante))
            }
        }
        val hbfFelder = KartenAuswertung.felderImEinzugsgebiet(k, hbf.position, k.radiusFuer(EckGebaeudeTyp.HAUPTBAHNHOF))
        val kandidaten = routen.filter { r -> k.freierVerwaltungsstandort(r.ecke) }
            .map { r ->
                val felder = KartenAuswertung.felderImEinzugsgebiet(k, r.ecke, k.radiusFuer(EckGebaeudeTyp.BAHNHOF))
                // Erweiterungen mit komplementären Standorten für die gesamte Ausstattung bevorzugen.
                fun abdeckung(fs: Set<KartenFeld>) = rest.keys.count { t -> fs.any { geeignet(k, it, t) } }
                r to (abdeckung(felder + hbfFelder) * 1000 + felder.count { it !in hbfFelder } * 10 - r.kanten.size)
            }.sortedWith(compareByDescending<Pair<Route, Int>> { it.second }.thenBy { it.first.ecke })
            .take(6).map { it.first }
        return kandidaten.mapNotNull { r ->
            var probe: Plan? = plan
            for (kante in r.kanten) probe = probe?.let { schritt(it, SpielAktion.SchieneBauen(id, kante)) }
            probe?.let { schritt(it, SpielAktion.EckGebaeudeBauen(id, r.ecke,
                if (typ == BauteilTyp.HAFEN) EckGebaeudeTyp.HAFEN else EckGebaeudeTyp.BAHNHOF)) }
        }.flatMap { verwaltungsPlaene(it, id, mitKueste) }
    }

    private fun wirtschaftsPlaene(plan: Plan, id: SpielerId, nurAngeschlossen: Boolean = true): List<Plan> {
        val rest = plan.stand.rundeNullRestbestand?.get(id).orEmpty()
        val freie = List(plan.stand.rundeNullFreieWirtschaftseinheiten.getOrDefault(id, 0)) {
            BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION && it.produktionsArt != ProduktionsArt.KEINE }
        }
        val typen = freie + rest.filter { it.key.art == BauteilArt.WIRTSCHAFTSREGION }
            .flatMap { (typ, n) -> List(n) { listOf(typ) } }
        if (typen.isEmpty()) return listOf(plan)
        // Feldanlagen verändern weder Schienennetz noch Einzugsgebiete dieser Aufstellung.
        val k = requireNotNull(plan.stand.karte)
        val staerken = KartenAuswertung.anschlussStaerkenFuerSpieler(k, id, plan.stand.konflikte)
        val erreichbar = if (k.gitterringe) staerken.keys else k.belegung.ecken.filter { it.besitzer == id && it.zustand == BauwerkZustand.INTAKT }
            .flatMap { KartenAuswertung.felderImEinzugsgebiet(k, it.position, when (it.typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> 3
                EckGebaeudeTyp.GROSSBAHNHOF, EckGebaeudeTyp.GROSSHAFEN -> 2
                else -> 1
            }) }.toSet()
        val angeschlossen = erreichbar.mapNotNull { feld -> staerken[feld]?.let { feld to it } }
        val standorte = if (nurAngeschlossen) angeschlossen else angeschlossen +
            (k.landNachPosition.keys - angeschlossen.map { it.first }.toSet()).map { it to 0 }
        var strahl = listOf(plan)
        for (auswahl in typen) {
            strahl = strahl.flatMap { kandidat ->
                val k = requireNotNull(kandidat.stand.karte)
                auswahl.flatMap { typ ->
                    standorte.filter { geeignet(k, it.first, typ) }.sortedWith(
                        compareByDescending<Pair<KartenFeld, Int>> { it.second }
                            .thenBy { it.first.zeile }.thenBy { it.first.spalte }.thenBy { it.first.haelfte })
                        .take(3).mapNotNull { (feld, _) -> schritt(kandidat,
                            SpielAktion.AnlageErrichten(id, feld, FeldAnlage.Wirtschaftsregion(typ))) }
                }
            }.map { it to wert(it.stand, id) }.sortedByDescending { it.second }.take(6).map { it.first }
            if (strahl.isEmpty()) return emptyList()
        }
        return strahl
    }

    private fun restSchienen(plan: Plan, id: SpielerId): Plan? {
        var probe = plan
        repeat(probe.stand.rundeNullRestbestand?.get(id)?.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0) ?: 0) {
            val k = requireNotNull(probe.stand.karte)
            // Nur eigene Anschlüsse verlängern. Auf weit verteilten Karten
            // gehören die meisten vorhandenen Gleise zu fremden Netzen.
            val linien = KartenAuswertung.handelslinienKontrolle(k)
            val belegt = linien.keys
            val anschluesse = k.belegung.ecken.filter { it.besitzer == id }.map { it.position } +
                linien.filterValues { id in it.verbundeneSpieler }.keys.flatMap { listOf(it.anfang, it.ende) }
            val ziele = anschluesse.distinct().flatMap { e -> benachbarteEcken(e).map { KartenKante.zwischen(e, it) } }.distinct()
                .filter { it !in belegt }
                .map { e -> e to (angrenzendeFelder(e).count { f -> k.vorkommenAn(f) == VorkommensArt.KOHLE } * 100 +
                    listOf(e.anfang, e.ende).sumOf { end -> angrenzendeFelder(end).count { f -> f in k.landNachPosition } }) }
                .sortedWith(compareBy<Pair<KartenKante, Int>> { k.istKuestenkante(it.first) }
                    .thenByDescending { it.second }
                    .thenBy { it.first.anfang }.thenBy { it.first.ende }).map { it.first }
            probe = ziele.firstNotNullOfOrNull { schritt(probe, SpielAktion.SchieneBauen(id, it)) } ?: return null
        }
        return probe
    }

    private fun wert(s: SpielZustand, id: SpielerId): Int {
        val k = requireNotNull(s.karte)
        val ertrag = KartenAuswertung.abbauErtrag(k, id, s.konflikte)
        val bedarf = KartenAuswertung.verwaltungsStandorte(k, id).flatMap { it.bedarf.entries }
            .groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val verarbeiter = KartenAuswertung.verarbeitungsStandorte(k, id, s.konflikte)
        fun kapazitaet(typ: BauteilTyp) = verarbeiter.filter { it.typ == typ }.sumOf { it.maximaleLaeufe }
        val fisch = minOf(ertrag.getOrDefault(Rohstoff.WOLLE, 0), kapazitaet(BauteilTyp.ANGLER))
        val getreide = ertrag.getOrDefault(Rohstoff.GETREIDE, 0)
        val mehl = minOf(getreide, kapazitaet(BauteilTyp.WINDMUEHLE))
        val metzger = minOf(ertrag.getOrDefault(Rohstoff.FLEISCH, 0) + fisch, kapazitaet(BauteilTyp.METZGER))
        val nahrung = metzger + minOf(mehl, kapazitaet(BauteilTyp.BAECKER))
        val ziel = bedarf.getOrDefault(Rohstoff.NAHRUNG, 0)
        val brotbedarf = (ziel - metzger).coerceAtLeast(0)
        var wert = ertrag.entries.sumOf { (r, q) ->
            // Gemeinsam nutzbare Nachbaranlagen dürfen mit Überschüssen nicht
            // die eigene Versorgung und freie Ausbaufläche verdrängen.
            val nutzbar = when {
                r == Rohstoff.GETREIDE -> minOf(q, brotbedarf)
                k.gitterringe -> minOf(q, maxOf(3, bedarf.getOrDefault(r, 0)))
                else -> q
            }
            nutzbar * when (r) {
                Rohstoff.NAHRUNG, Rohstoff.KOHLE -> 200
                Rohstoff.STAMM -> 180
                else -> 80
            } + (q - nutzbar) * 30
        }
        wert -= bedarf.entries.sumOf { (r, q) ->
            val deckung = ertrag.getOrDefault(r, 0) + if (r == Rohstoff.NAHRUNG) nahrung else 0
            (q - deckung).coerceAtLeast(0) * 700
        }
        // Auch noch unvollständige Ketten müssen in die engere Auswahl gelangen.
        wert += minOf(ziel, ertrag.getOrDefault(Rohstoff.FLEISCH, 0)) * 180 + minOf(ziel, fisch) * 300
        // Mehl ersetzt dieselbe Menge Getreide. Die Mühle erhöht den Wert der Vorstufe von 180 auf 300.
        wert += minOf(brotbedarf, getreide) * 180 + minOf(brotbedarf, mehl) * (300 - 180)
        val kohleBedarf = bedarf.getOrDefault(Rohstoff.KOHLE, 0)
        var deckung = ertrag.getOrDefault(Rohstoff.KOHLE, 0)
        if (deckung < kohleBedarf) {
            for ((feld, staerke) in KartenAuswertung.anschlussStaerkenFuerSpieler(k, id, s.konflikte)) {
                if (geeignet(k, feld, BauteilTyp.KOHLEMINE)) deckung += staerke
                if (deckung >= kohleBedarf) break
            }
        }
        wert += minOf(kohleBedarf, deckung) * 600
        // Vermeidet, dass Verarbeitung ohne erreichbare Einsatzstoffe die Startausstattung verbraucht.
        verarbeiter.filterNot { it.typ == BauteilTyp.ANGLER || it.typ.benoetigtNahrungskette }.forEach { standort ->
            if (standort.einsatzJeLauf.all { (r, q) -> ertrag.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0) >= q }) wert += 500
            else wert -= 500
        }
        return wert
    }

    private fun geeignet(k: Spielkarte, feld: KartenFeld, typ: BauteilTyp): Boolean {
        if (feld in k.belegung.felderNachPosition || typ.art != BauteilArt.WIRTSCHAFTSREGION) return false
        if (typ.benoetigtNahrungskette && !k.nahrungskette) return false
        return standortCache.getOrPut(feld to typ) {
            if (k.istTeichfeld(feld)) typ == BauteilTyp.ANGLER
            else when (typ) {
                BauteilTyp.ANGLER -> k.istFischerstandort(feld)
                BauteilTyp.VIEHHOF, BauteilTyp.ACKERBAU -> k.landNachPosition[feld] == GelaendeTyp.EBENE
                BauteilTyp.FOERSTER -> k.landNachPosition[feld] == GelaendeTyp.WALD
                else -> typ.benoetigtesVorkommen?.let { k.hatVorkommenFuerAbbau(feld, it) } ?: true
            }
        }
    }
}
