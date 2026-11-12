package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.ArrayDeque

/** Begrenzte Zielplanung. Nur der erste Schritt wird ausgeführt, danach wird neu geplant.
 * Alle Baufolgen werden auf Kopien mit der gemeinsamen Engine geprüft. */
internal class BotBauPlaner(private val s: SpielZustand, private val p: Spieler) {
    private val k = requireNotNull(s.karte)
    private val engine = StandardSpielEngine(false)
    private val start = s.spielabschnitt == Spielabschnitt.RUNDE_NULL
    private val ertrag = KartenAuswertung.abbauErtrag(k, p.id, s.konflikte)
    private val bedarf = bedarf(k)
    private val anschluss = mutableMapOf<KartenFeld, Int>()
    private val rest = s.rundeNullRestbestand?.get(p.id).orEmpty()
    private fun bedarf(karte: Spielkarte) = KartenAuswertung.verwaltungsStandorte(karte, p.id)
        .flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
    private fun staerke(f: KartenFeld) = anschluss.getOrPut(f) {
        KartenAuswertung.transportWeg(k, f, p.id, s.konflikte)?.anschlussStaerke ?: 0
    }
    private fun gewicht(r: Rohstoff): Int {
        val menge = ertrag.getOrDefault(r, 0)
        val mangel = bedarf.getOrDefault(r, 0) - menge
        val ziel = when(r) {
            Rohstoff.NAHRUNG, Rohstoff.KOHLE, Rohstoff.SCHWEROEL -> bedarf.getOrDefault(r, 0) + 1
            Rohstoff.HOLZ, Rohstoff.STAHL, Rohstoff.ZIEGEL -> if (p.botProfil == BotProfil.WIRTSCHAFTSORIENTIERT) 6 else 3
            else -> 3
        }
        if (menge >= ziel) return 0
        return when {
            mangel > 0 -> 500 + 50 * mangel
            r == Rohstoff.HOLZ -> if (ertrag.getOrDefault(r, 0) == 0) 220 else 60
            r == Rohstoff.STAHL || r == Rohstoff.ZIEGEL -> 160
            r == Rohstoff.LEHM || r == Rohstoff.EISEN -> 90
            else -> 40
        }
    }
    private fun geeignet(f: KartenFeld, typ: BauteilTyp): Boolean {
        if (f in k.belegung.felderNachPosition) return false
        if (k.istTeichfeld(f)) return typ == BauteilTyp.ANGLER
        return when (typ) {
            BauteilTyp.VIEHHOF -> k.landNachPosition[f] == GelaendeTyp.EBENE
            BauteilTyp.FOERSTER -> k.landNachPosition[f] == GelaendeTyp.WALD
            BauteilTyp.KOHLEMINE, BauteilTyp.EISENMINE, BauteilTyp.LEHMINE -> k.formatVersion < 4 ||
                k.landNachPosition[f] == GelaendeTyp.GEBIRGE && k.vorkommenAn(f) == when (typ) {
                    BauteilTyp.KOHLEMINE -> VorkommensArt.KOHLE
                    BauteilTyp.EISENMINE -> VorkommensArt.EISENERZ
                    else -> VorkommensArt.LEHM
                }
            BauteilTyp.BOHRTURM -> k.formatVersion < 4 || k.vorkommenAn(f) == VorkommensArt.ROHOEL
            BauteilTyp.ANGLER -> false
            else -> true
        }
    }
    private val abbauTypen = BauteilTyp.entries.filter { it.produktionsArt == ProduktionsArt.ABBAU }

    /** Auswahl verschiedener Flächen verhindert, dass ein einziger Standort mehrfach verplant wird. */
    private fun potential(felder: Set<KartenFeld>, nurStart: Boolean = false): Int {
        val frei = felder.filter { it !in k.belegung.felderNachPosition }.toMutableSet()
        val typen = if (nurStart && s.rundeNullFreieWirtschaftseinheiten.getOrDefault(p.id, 0) == 0)
            rest.filter { it.key.produktionsArt == ProduktionsArt.ABBAU }.flatMap { (t, n) -> List(n) { t } }
        else abbauTypen
        var wert = 0
        for (typ in typen.sortedByDescending { t -> t.ertrag.entries.sumOf { (r, q) -> gewicht(r) * q } }) {
            val feld = frei.firstOrNull { geeignet(it, typ) } ?: continue
            frei.remove(feld)
            wert += typ.ertrag.entries.sumOf { (r, q) -> gewicht(r) * q }
        }
        return wert
    }

    fun bewerten(a: SpielAktion): Pair<Int, String>? = when (a) {
        is SpielAktion.HauptbahnhofPlatzieren -> {
            val gebiet = KartenAuswertung.felderImEinzugsgebiet(k, a.ecke, 3)
            val grund = potential(gebiet, nurStart = true)
            val versorgung = listOf(BauteilTyp.VIEHHOF, BauteilTyp.KOHLEMINE).sumOf { typ ->
                if (gebiet.any { geeignet(it, typ) }) 2500 else 0
            }
            val pflichtAbdeckung = rest.keys.count { typ -> typ.art == BauteilArt.WIRTSCHAFTSREGION && gebiet.any { geeignet(it, typ) } }
            val fehlendeWege = rest.keys.filter { typ -> typ.art == BauteilArt.WIRTSCHAFTSREGION && gebiet.none { geeignet(it, typ) } }
                .sumOf { typ -> k.landNachPosition.keys.filter { geeignet(it, typ) }.minOfOrNull { feld ->
                    feld.ecken().minOf { e -> kotlin.math.abs(e.x - a.ecke.x) + kotlin.math.abs(e.y - a.ecke.y) }
                } ?: 1000 }
            (50000 + pflichtAbdeckung * 20000 + grund * 3 + versorgung - fehlendeWege * 1000) to "Hauptbahnhof zuerst: erreichbare Startproduktion sowie Nahrung und Kohle bewerten."
        }
        is SpielAktion.AnlageErrichten -> anlage(a)
        is SpielAktion.EckGebaeudeBauen, is SpielAktion.EckGebaeudeAufwerten,
        is SpielAktion.VerwaltungsruineReparieren -> {
            val neu = engine.anwenden(s, a).getOrNull()?.zustand
            if (neu == null) null else {
                val nk = requireNotNull(neu.karte)
                var delta = netzNutzen(nk)
                if (!start && delta <= 0) delta = maxOf(delta, folgeNutzen(neu) - 200)
                if (delta > 0 && zukunftVersorgt(neu)) (700 + delta) to
                    "Verwaltung erschließt zusätzlichen Ertrag nach Abzug ihrer Versorgung."
                else if (start && a is SpielAktion.EckGebaeudeBauen) {
                    val gebiet = KartenAuswertung.felderImEinzugsgebiet(nk, a.ecke, 1)
                    (800 + potential(gebiet, nurStart = true)) to "Vorgegebenen Startbahnhof an nutzbare Flächen anschließen."
                } else null
            }
        }
        else -> null
    }

    private fun anlage(a: SpielAktion.AnlageErrichten): Pair<Int, String>? {
        val faktor = staerke(a.feld)
        if (faktor == 0) return null
        val typ = (a.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
        val ausgabe = typ?.ertrag ?: (a.anlage as? FeldAnlage.Abbaueinheit)?.let { mapOf(it.rohstoff to 1) }.orEmpty()
        if (ausgabe.isEmpty()) return null
        val verarbeitet = typ?.produktionsArt == ProduktionsArt.VERARBEITUNG
        val laeufe = if (verarbeitet) minOf(faktor, typ!!.verbrauch.minOf { (r, q) ->
            val vorrat = (p.rohstoffe.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0)).coerceAtLeast(0)
            val nachschub = (ertrag.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0)).coerceAtLeast(0)
            maxOf(vorrat, nachschub) / q
        }) else faktor
        if (laeufe == 0) return null
        var wert = ausgabe.entries.sumOf { (r, q) -> gewicht(r) * q * laeufe }
        if (verarbeitet) wert -= typ!!.verbrauch.entries.sumOf { (r, q) -> gewicht(r) * q * laeufe }
        // Neutrale Anlagen können gleichzeitig Konkurrenten versorgen.
        val fremd = s.spieler.filter { it.id != p.id && it.id !in s.ausgeschiedeneSpieler }.sumOf {
            KartenAuswertung.transportWeg(k, a.feld, it.id, s.konflikte)?.anschlussStaerke ?: 0
        }
        wert -= ausgabe.values.sum() * fremd * 60
        if (!start && typ != null) {
            val kosten = typ.kosten.entries.sumOf { (r, q) -> gewicht(r) * q }
            if (wert * 3 <= kosten) return null
            wert -= kosten / 3
        }
        if (wert <= 0) return null
        val neu = engine.anwenden(s, a).getOrNull()?.zustand ?: return null
        if (!start && !zukunftVersorgt(neu)) return null
        return (if (start) 6000 + wert else 600 + wert) to
            "Angeschlossene ${typ?.name ?: "Abbaueinheit"}: ${if (verarbeitet) "$laeufe bewertbare Verarbeitungsläufe" else "eigener Ertrag ×$faktor"}; Einsatzstoffe und Versorgung berücksichtigt."
    }

    private fun netzNutzen(nk: Spielkarte): Int {
        val neuerErtrag = KartenAuswertung.abbauErtrag(nk, p.id, s.konflikte)
        val neuerBedarf = bedarf(nk)
        return Rohstoff.entries.sumOf { r -> gewicht(r) * (
            neuerErtrag.getOrDefault(r, 0) - ertrag.getOrDefault(r, 0) -
                (neuerBedarf.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0))) }
    }

    /** Bis zu drei bezahlbare Folgeanlagen; zusätzliche Versorgung ist bereits abgezogen.
     * Bereits vorher angeschlossene Felder begründen keinen neuen Verwaltungsstandort. */
    private fun folgeNutzen(neu: SpielZustand): Int {
        var best = netzNutzen(requireNotNull(neu.karte))
        var strahl = listOf(neu)
        repeat(3) {
            val kandidaten = strahl.flatMap { stand ->
                val nk = requireNotNull(stand.karte)
                val felder = nk.belegung.ecken.filter { it.besitzer == p.id && it.zustand == BauwerkZustand.INTAKT }
                    .flatMap { KartenAuswertung.felderImEinzugsgebiet(nk, it.position, 3) }.toSet()
                felder.filter { feld -> feld !in nk.belegung.felderNachPosition &&
                    (KartenAuswertung.transportWeg(nk, feld, p.id, stand.konflikte)?.anschlussStaerke ?: 0) > staerke(feld)
                }.flatMap { feld -> abbauTypen.filter { typ -> geeignet(feld, typ) && typ.ertrag.keys.any { gewicht(it) > 0 } }
                    .map { typ -> SpielAktion.AnlageErrichten(p.id, feld, FeldAnlage.Wirtschaftsregion(typ)) } }
                    .sortedWith(compareByDescending<SpielAktion.AnlageErrichten> {
                        (it.anlage as FeldAnlage.Wirtschaftsregion).bauteil.ertrag.entries.sumOf { (r, q) -> gewicht(r) * q }
                    }.thenBy { it.feld.zeile }.thenBy { it.feld.spalte }.thenBy { it.feld.haelfte })
                    .take(12).mapNotNull { engine.anwenden(stand, it).getOrNull()?.zustand }
            }.filter { zukunftVersorgt(it) }.sortedByDescending { netzNutzen(requireNotNull(it.karte)) }.take(4)
            kandidaten.forEach { best = maxOf(best, netzNutzen(requireNotNull(it.karte))) }
            strahl = kandidaten
        }
        return best
    }

    private fun zukunftVersorgt(neu: SpielZustand): Boolean {
        val nk = requireNotNull(neu.karte)
        val produktion = KartenAuswertung.abbauErtrag(nk, p.id, neu.konflikte)
        val np = neu.spieler.single { it.id == p.id }
        return bedarf(nk).all { (r, q) ->
            np.rohstoffe.getOrDefault(r, 0) >= q || produktion.getOrDefault(r, 0) >= q
        }
    }

    private data class Route(val ziel: KartenEcke, val kanten: List<KartenKante>)

    /** Kürzeste Landverbindungen, anschließend vollständige Engine-Prüfung der besten Ziele.
     * Begrenzung: sechs neue Schienen und zwölf Zielkandidaten pro Entscheidung. */
    fun schienenProjekt(aktionen: List<SpielAktion>): Pair<SpielAktion, Pair<Int, String>>? {
        val schienen = aktionen.filterIsInstance<SpielAktion.SchieneBauen>()
        if (schienen.isEmpty()) return null
        if (!start) {
            val direkt = schienen.mapNotNull { a ->
                val neu = engine.anwenden(s, a).getOrNull()?.zustand ?: return@mapNotNull null
                val wert = netzNutzen(requireNotNull(neu.karte))
                if (wert > 0 && zukunftVersorgt(neu)) a to wert else null
            }.maxByOrNull { it.second }
            if (direkt != null) return direkt.first to (800 + direkt.second to "Schienenlücke schließt einen tatsächlich ertragreichen Standort an.")
        }
        val hbf = k.belegung.ecken.firstOrNull { it.besitzer == p.id && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF } ?: return null
        val stationTyp = if (start) listOf(BauteilTyp.BAHNHOF, BauteilTyp.HAFEN).firstOrNull { rest.getOrDefault(it, 0) > 0 }
            else BauteilTyp.BAHNHOF
        val budget = if (start) minOf(6, rest.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0))
            else minOf(6, p.rohstoffe.getOrDefault(Rohstoff.HOLZ, 0) - 2,
                p.rohstoffe.getOrDefault(Rohstoff.STAHL, 0) - 1).coerceAtLeast(0)
        if (budget == 0) return null
        val bestand = k.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val land = k.landNachPosition.keys
        val alle = land.flatMap { it.kanten() }.distinct().filter { edge ->
            angrenzendeFelder(edge).all { it in land } && !k.istSpezialfeldInnenkante(edge)
        }
        val graph = alle.flatMap { listOf(it.anfang to it, it.ende to it) }.groupBy({ it.first }, { it.second })
        val quellen = mutableSetOf(hbf.position)
        val q = ArrayDeque<KartenEcke>(); q.add(hbf.position)
        while (q.isNotEmpty()) {
            val e = q.removeFirst()
            for (kante in graph[e].orEmpty().filter { it in bestand }) {
                val n = if (kante.anfang == e) kante.ende else kante.anfang
                if (quellen.add(n)) q.add(n)
            }
        }
        val besucht = quellen.toMutableSet()
        val offen = ArrayDeque<Route>(); quellen.sorted().forEach { offen.add(Route(it, emptyList())) }
        val routen = mutableListOf<Route>()
        while (offen.isNotEmpty()) {
            val route = offen.removeFirst()
            if (route.kanten.size >= budget) continue
            for (kante in graph[route.ziel].orEmpty().sortedWith(compareBy({ it.anfang }, { it.ende }))) {
                if (kante in bestand) continue
                val n = if (kante.anfang == route.ziel) kante.ende else kante.anfang
                if (!besucht.add(n)) continue
                val neu = Route(n, route.kanten + kante)
                routen += neu; offen.add(neu)
            }
        }
        val kandidaten = routen.filter { route ->
            k.belegung.ecken.none { kantenAbstand(it.position, route.ziel, 2) != null }
        }.map { route ->
            val gebiet = KartenAuswertung.felderImEinzugsgebiet(k, route.ziel, 1)
            val vorhandene = gebiet.filter { staerke(it) == 0 }.sumOf { feld ->
                val typ = (k.belegung.felderNachPosition[feld]?.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
                typ?.ertrag?.entries?.sumOf { (r, n) -> gewicht(r) * n } ?: 0
            }
            route to (vorhandene * 3 + potential(gebiet.filterTo(mutableSetOf()) { staerke(it) == 0 }, nurStart = start) - route.kanten.size * 100)
        }.sortedWith(compareByDescending<Pair<Route, Int>> { it.second }.thenBy { it.first.ziel }).take(12)
        for ((route, _) in kandidaten) {
            val erste = SpielAktion.SchieneBauen(p.id, route.kanten.first())
            if (erste !in schienen) continue
            var probe = s
            var gueltig = true
            for (kante in route.kanten) {
                val n = engine.anwenden(probe, SpielAktion.SchieneBauen(p.id, kante)).getOrNull()?.zustand
                if (n == null) { gueltig = false; break }; probe = n
            }
            if (!gueltig) continue
            if (stationTyp != null) {
                val bau = SpielAktion.EckGebaeudeBauen(p.id, route.ziel,
                    if (stationTyp == BauteilTyp.HAFEN) EckGebaeudeTyp.HAFEN else EckGebaeudeTyp.BAHNHOF)
                val gebaut = engine.anwenden(probe, bau).getOrNull()?.zustand ?: continue
                if (start) return erste to (4500 - route.kanten.size * 50 to
                    "Startnetz: ${route.kanten.size} Schienen bis zum erreichbaren ${bau.typ} bei ${route.ziel}.")
                // Ein neuer Standort allein reicht nicht: das ganze Projekt muss sich tragen.
                val best = folgeNutzen(gebaut)
                if (best > route.kanten.size * 180 && zukunftVersorgt(probe)) return erste to
                    (550 + best - route.kanten.size * 100 to "Baufolge Schiene → Bahnhof → Ertrag geprüft; Versorgung und Gesamtkosten gedeckt.")
            } else if (start) {
                return erste to (200 to "Verbleibende Startschienen zu künftig nutzbaren Verwaltungsflächen führen.")
            }
        }
        // Die Startausstattung muss vollständig platziert werden. Keine solche Pflicht in regulären Zügen.
        return if (start) schienen.first() to (110 to "Verbleibende vorgeschriebene Startschiene regelgerecht anschließen.") else null
    }
}
