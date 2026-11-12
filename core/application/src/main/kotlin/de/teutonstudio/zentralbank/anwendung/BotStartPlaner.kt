package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.ArrayDeque

/** Vergleicht vollständige Aufstellungen, nicht isolierte Gebäude.
 * Deterministische Strahlsuche mit endlichem Kandidatenbudget; kein Optimalitätsversprechen. */
internal class BotStartPlaner {
    private val engine = StandardSpielEngine(false)
    private val standortCache = mutableMapOf<Pair<KartenFeld, BauteilTyp>, Boolean>()
    private data class Plan(val stand: SpielZustand, val aktionen: List<SpielAktion> = emptyList())
    private fun schritt(plan: Plan, a: SpielAktion): Plan? = engine.anwenden(plan.stand, a).getOrNull()
        ?.let { Plan(it.zustand, plan.aktionen + a) }

    fun planen(s: SpielZustand, p: Spieler, erlaubt: List<SpielAktion>): BotEntscheidung? {
        val hbf = erlaubt.filterIsInstance<SpielAktion.HauptbahnhofPlatzieren>()
        val bewerter = BotBauPlaner(s, p)
        val anfaenge = if (hbf.isEmpty()) listOf(Plan(s)) else hbf.map { it to (bewerter.bewerten(it)?.first ?: 0) }.sortedWith(
            compareByDescending<Pair<SpielAktion.HauptbahnhofPlatzieren, Int>> { it.second }
                .thenBy { it.first.ecke }).take(10).mapNotNull { schritt(Plan(s), it.first) }
        var bester: Plan? = null
        var bestwert = Int.MIN_VALUE
        for (anfang in anfaenge) {
            val verwaltung = verwaltungsPlaene(anfang, p.id)
            for (netz in verwaltung) {
                val wp = wirtschaftsPlaene(netz, p.id)
                for (wirtschaft in wp) {
                    val fertig = restSchienen(wirtschaft, p.id) ?: continue
                    if (hatRest(fertig.stand, p.id)) continue
                    val wert = wert(fertig.stand, p.id)
                    if (wert > bestwert) { bester = fertig; bestwert = wert }
                }
            }
        }
        val plan = bester ?: return null
        val erste = plan.aktionen.firstOrNull()?.takeIf { it in erlaubt } ?: return null
        val k = requireNotNull(plan.stand.karte)
        val ertrag = KartenAuswertung.abbauErtrag(k, p.id, plan.stand.konflikte)
        return BotEntscheidung(erste,
            "Gesamte Startaufstellung verglichen: ${plan.aktionen.size} Schritte; geplanter Ertrag $ertrag. Jeder Anlagenstandort ist angeschlossen.",
            plan.aktionen.drop(1))
    }

    private fun hatRest(s: SpielZustand, id: SpielerId) =
        s.rundeNullRestbestand?.get(id).orEmpty().values.any { it > 0 } || s.rundeNullFreieWirtschaftseinheiten.getOrDefault(id, 0) > 0

    private fun verwaltungsPlaene(plan: Plan, id: SpielerId): List<Plan> {
        val s = plan.stand
        val rest = s.rundeNullRestbestand?.get(id).orEmpty()
        val typ = listOf(BauteilTyp.BAHNHOF, BauteilTyp.HAFEN).firstOrNull { rest.getOrDefault(it, 0) > 0 }
            ?: return listOf(plan)
        val k = requireNotNull(s.karte)
        val budget = minOf(6, rest.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0))
        val alle = k.landNachPosition.keys.flatMap { it.kanten() }.distinct().filter {
            angrenzendeFelder(it).all { f -> f in k.landNachPosition } && !k.istSpezialfeldInnenkante(it)
        }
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
                if (kante in bestand) continue
                val n = if (kante.anfang == r.ecke) kante.ende else kante.anfang
                if (besucht.add(n)) offen.add(Route(n, r.kanten + kante))
            }
        }
        val kandidaten = routen.filter { r -> k.belegung.ecken.none { kantenAbstand(it.position, r.ecke, 2) != null } }
            .sortedWith(compareByDescending<Route> { r ->
                val felder = KartenAuswertung.felderImEinzugsgebiet(k, r.ecke, 1)
                // Erweiterungen mit komplementären Standorten für die gesamte Ausstattung bevorzugen.
                val hbfFelder = KartenAuswertung.felderImEinzugsgebiet(k, hbf.position, 3)
                fun abdeckung(fs: Set<KartenFeld>) = rest.keys.count { t -> fs.any { geeignet(k, it, t) } }
                abdeckung(felder + hbfFelder) * 1000 + felder.count { it !in hbfFelder } * 10 - r.kanten.size
            }.thenBy { it.ecke }).take(6)
        return kandidaten.mapNotNull { r ->
            var probe: Plan? = plan
            for (kante in r.kanten) probe = probe?.let { schritt(it, SpielAktion.SchieneBauen(id, kante)) }
            probe?.let { schritt(it, SpielAktion.EckGebaeudeBauen(id, r.ecke,
                if (typ == BauteilTyp.HAFEN) EckGebaeudeTyp.HAFEN else EckGebaeudeTyp.BAHNHOF)) }
        }.flatMap { verwaltungsPlaene(it, id) }
    }

    private fun wirtschaftsPlaene(plan: Plan, id: SpielerId): List<Plan> {
        val rest = plan.stand.rundeNullRestbestand?.get(id).orEmpty()
        val freie = List(plan.stand.rundeNullFreieWirtschaftseinheiten.getOrDefault(id, 0)) {
            BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION && it.produktionsArt != ProduktionsArt.KEINE }
        }
        val typen = freie + rest.filter { it.key.art == BauteilArt.WIRTSCHAFTSREGION }
            .flatMap { (typ, n) -> List(n) { listOf(typ) } }
        if (typen.isEmpty()) return listOf(plan)
        // Feldanlagen verändern weder Schienennetz noch Einzugsgebiete dieser Aufstellung.
        val k = requireNotNull(plan.stand.karte)
        val erreichbar = k.belegung.ecken.filter { it.besitzer == id && it.zustand == BauwerkZustand.INTAKT }
            .flatMap { KartenAuswertung.felderImEinzugsgebiet(k, it.position, when (it.typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> 3
                EckGebaeudeTyp.GROSSBAHNHOF, EckGebaeudeTyp.GROSSHAFEN -> 2
                else -> 1
            }) }.toSet()
        val standorte = erreichbar.mapNotNull { feld ->
            val weg = KartenAuswertung.transportWeg(k, feld, id, plan.stand.konflikte) ?: return@mapNotNull null
            feld to weg.anschlussStaerke
        }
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
            }.sortedByDescending { wert(it.stand, id) }.take(6)
            if (strahl.isEmpty()) return emptyList()
        }
        return strahl
    }

    private fun restSchienen(plan: Plan, id: SpielerId): Plan? {
        var probe = plan
        repeat(probe.stand.rundeNullRestbestand?.get(id)?.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0) ?: 0) {
            val k = requireNotNull(probe.stand.karte)
            val belegt = k.belegung.kanten.map { it.position }.toSet()
            val kanten = k.belegung.ecken.filter { it.besitzer == id }.map { it.position } +
                k.belegung.kanten.flatMap { listOf(it.position.anfang, it.position.ende) }
            val ziele = kanten.flatMap { e -> benachbarteEcken(e).map { KartenKante.zwischen(e, it) } }.distinct()
                .filter { it !in belegt }
                .sortedWith(compareByDescending<KartenKante> { e ->
                    angrenzendeFelder(e).count { f -> k.vorkommenAn(f) == VorkommensArt.KOHLE } * 100 +
                        listOf(e.anfang, e.ende).sumOf { end -> angrenzendeFelder(end).count { f -> f in k.landNachPosition } }
                }.thenBy { it.anfang }.thenBy { it.ende })
            probe = ziele.firstNotNullOfOrNull { schritt(probe, SpielAktion.SchieneBauen(id, it)) } ?: return null
        }
        return probe
    }

    private fun wert(s: SpielZustand, id: SpielerId): Int {
        val k = requireNotNull(s.karte)
        val ertrag = KartenAuswertung.abbauErtrag(k, id, s.konflikte)
        val bedarf = KartenAuswertung.verwaltungsStandorte(k, id).flatMap { it.bedarf.entries }
            .groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        var wert = ertrag.entries.sumOf { (r, q) -> q * when (r) {
            Rohstoff.NAHRUNG, Rohstoff.KOHLE -> 200
            Rohstoff.HOLZ -> 180
            else -> 80
        } }
        wert -= bedarf.entries.sumOf { (r, q) -> (q - ertrag.getOrDefault(r, 0)).coerceAtLeast(0) * 700 }
        val hbf = k.belegung.ecken.firstOrNull { it.besitzer == id && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }
        if (hbf != null) {
            val gebiet = KartenAuswertung.felderImEinzugsgebiet(k, hbf.position, 3)
            if (gebiet.any { geeignet(k, it, BauteilTyp.KOHLEMINE) }) wert += 1800
        }
        // Vermeidet, dass Verarbeitung ohne erreichbare Einsatzstoffe die Startausstattung verbraucht.
        KartenAuswertung.verarbeitungsStandorte(k, id, s.konflikte).forEach { standort ->
            if (standort.einsatzJeLauf.all { (r, q) -> ertrag.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0) >= q }) wert += 500
            else wert -= 500
        }
        return wert
    }

    private fun geeignet(k: Spielkarte, feld: KartenFeld, typ: BauteilTyp): Boolean {
        if (feld in k.belegung.felderNachPosition || typ.art != BauteilArt.WIRTSCHAFTSREGION) return false
        return standortCache.getOrPut(feld to typ) {
            if (k.istTeichfeld(feld)) typ == BauteilTyp.ANGLER
            else when (typ) {
                BauteilTyp.ANGLER -> false
                BauteilTyp.VIEHHOF -> k.landNachPosition[feld] == GelaendeTyp.EBENE
                BauteilTyp.FOERSTER -> k.landNachPosition[feld] == GelaendeTyp.WALD
                BauteilTyp.KOHLEMINE, BauteilTyp.LEHMINE, BauteilTyp.EISENMINE -> k.formatVersion < 4 ||
                    k.landNachPosition[feld] == GelaendeTyp.GEBIRGE && k.vorkommenAn(feld) == when (typ) {
                        BauteilTyp.KOHLEMINE -> VorkommensArt.KOHLE
                        BauteilTyp.LEHMINE -> VorkommensArt.LEHM
                        else -> VorkommensArt.EISENERZ
                    }
                BauteilTyp.BOHRTURM -> k.formatVersion < 4 || k.vorkommenAn(feld) == VorkommensArt.ROHOEL
                else -> true
            }
        }
    }
}
