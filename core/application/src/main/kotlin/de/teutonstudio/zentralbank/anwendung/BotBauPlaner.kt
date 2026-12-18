package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.auswertung.radiusFuer
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.ArrayDeque

/** Begrenzte Zielplanung. Nur der erste Schritt wird ausgeführt, danach wird neu geplant.
 * Alle Baufolgen werden auf Kopien mit der gemeinsamen Engine geprüft. */
internal class BotBauPlaner(private val s: SpielZustand, private val p: Spieler) {
    private val k = requireNotNull(s.karte)
    private val BauteilTyp.rezept get() = k.rezept(this)
    private val engine = StandardSpielEngine(false)
    private val start = s.spielabschnitt == Spielabschnitt.RUNDE_NULL
    private val ertrag = WirtschaftsAuswertung.versorgungsErtrag(s, p.id)
    private val bedarf = bedarf(k)
    private val versorgungFehlt = bedarf.any { (r, q) -> ertrag.getOrDefault(r, 0) < q }
    private val anschluss by lazy(LazyThreadSafetyMode.NONE) {
        KartenAuswertung.anschlussStaerkenFuerSpieler(k, p.id, s.konflikte)
    }
    private val rest = s.rundeNullRestbestand?.get(p.id).orEmpty()
    private val angeschlosseneVerarbeitung by lazy(LazyThreadSafetyMode.NONE) {
        k.belegung.felder.mapNotNull { belegung ->
            val typ = (belegung.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
            typ?.takeIf { belegung.zustand == AnlagenZustand.AKTIV &&
                it.rezept.produktionsArt == ProduktionsArt.VERARBEITUNG && staerke(belegung.position) > 0 }
        }.flatMap { it.rezept.ertrag.keys }.toSet()
    }
    private fun bedarf(karte: Spielkarte) = KartenAuswertung.verwaltungsStandorte(karte, p.id)
        .flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
    private fun staerke(f: KartenFeld) = anschluss.getOrDefault(f, 0)
    private fun nachschub(r: Rohstoff): Int {
        val typ = when (r) {
            Rohstoff.BRETTER -> BauteilTyp.SCHREINER
            Rohstoff.FISCH -> BauteilTyp.ANGLER
            Rohstoff.MEHL -> BauteilTyp.WINDMUEHLE
            else -> return ertrag.getOrDefault(r, 0)
        }
        val kapazitaet = vorhandeneVerarbeitungsStandorte.filter { it.typ == typ }.sumOf { it.maximaleLaeufe }
        val zutat = typ.verbrauch.keys.single()
        return minOf(ertrag.getOrDefault(zutat, 0), kapazitaet) * typ.ertrag.getValue(r)
    }
    private val vorhandeneVerarbeitungsStandorte by lazy(LazyThreadSafetyMode.NONE) {
        KartenAuswertung.verarbeitungsStandorte(k,p.id,s.konflikte)
    }
    private val produktVorratAusEinsaetzen by lazy(LazyThreadSafetyMode.NONE) {
        val ziele=bedarf+vorhandeneVerarbeitungsStandorte.flatMap { it.ertragJeLauf.keys }
            .associateWith { produktionsVorratsZiel(it,bedarf) }
        bevorrateterProduktionsErtrag(s,p.id,ziele,verwaltungDurchAbbauDecken=true)
    }
    private val holzAufbau by lazy(LazyThreadSafetyMode.NONE) { holzAufbauPlan() }
    private val absatz by lazy(LazyThreadSafetyMode.NONE) {
        BotAbsatzPlaner(s,p.id) { stand,id -> eigenerEpizugFuerAufbau(stand,naechster=true,spielerId=id) }
    }
    private val nahrungEigenVersorgt by lazy(LazyThreadSafetyMode.NONE) {
        ertrag.getOrDefault(Rohstoff.NAHRUNG,0)>=bedarf.getOrDefault(Rohstoff.NAHRUNG,0) && zukunftVersorgt(s)
    }
    private val holzZeitwert by lazy(LazyThreadSafetyMode.NONE) {
        BotHolzZeitwertPlaner(s,p.id,{ stand -> eigenerEpizugFuerAufbau(stand,naechster=true) },{ stand ->
            val planer=BotBauPlaner(stand,stand.spieler.single { it.id==p.id })
            val typen=BauteilTyp.entries.filter { it.art==BauteilArt.WIRTSCHAFTSREGION && it.rezept.ertrag.isNotEmpty() }
            planer.einsatzFelder.asSequence().filter { planer.staerke(it)>0 }.take(12).flatMap { feld ->
                typen.asSequence().map { typ -> SpielAktion.AnlageErrichten(p.id,feld,FeldAnlage.Wirtschaftsregion(typ)) }
            }.mapNotNull { a -> planer.bewerten(a)?.let { a to it.first } }
                .sortedWith(compareByDescending<Pair<SpielAktion.AnlageErrichten,Int>> { it.second }
                    .thenBy { de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung.aktionsSchluessel(it.first) })
                .firstOrNull()?.first
        })
    }
    fun holzKaufVorziehen(kauf: SpielAktion): BotHolzZeitwert? = holzZeitwert.pruefen(kauf)
    private val verarbeitungsEinsatzWert by lazy(LazyThreadSafetyMode.NONE) {
        val werte=mutableMapOf<Rohstoff,Int>()
        for(ort in vorhandeneVerarbeitungsStandorte) {
            val fehlt=ort.ertragJeLauf.any { (r,_) ->
                val ziel=if(p.botProfil==BotProfil.WIRTSCHAFTSORIENTIERT) 6 else 3
                p.rohstoffe.getOrDefault(r,0)<maxOf(ziel,bedarf.getOrDefault(r,0))
            }
            if(!fehlt) continue
            for((einsatz,q) in ort.einsatzJeLauf.filterKeys { it==Rohstoff.LEHM || it==Rohstoff.EISEN }) {
                if(p.rohstoffe.getOrDefault(einsatz,0)>=ort.maximaleLaeufe*q) continue
                if(ort.einsatzJeLauf.any { (r,n) -> r!=einsatz &&
                    maxOf(p.rohstoffe.getOrDefault(r,0)-bedarf.getOrDefault(r,0),
                        ertrag.getOrDefault(r,0)-bedarf.getOrDefault(r,0))<n }) continue
                val ausgabe=ort.ertragJeLauf.entries.sumOf { (r,n) -> basisGewicht(r)*n }
                val andere=ort.einsatzJeLauf.filterKeys { it!=einsatz }.entries.sumOf { (r,n) -> basisGewicht(r)*n }
                werte[einsatz]=maxOf(werte.getOrDefault(einsatz,0),(ausgabe-andere).coerceAtLeast(0)/q)
            }
        }
        werte
    }
    private fun gewicht(r: Rohstoff): Int {
        val basis=basisGewicht(r)
        if(start || basis==0 || r!=Rohstoff.LEHM && r!=Rohstoff.EISEN) return basis
        return maxOf(basis,verarbeitungsEinsatzWert.getOrDefault(r,0))
    }
    private fun basisGewicht(r: Rohstoff): Int {
        val menge = if (r == Rohstoff.BRETTER) maxOf(nachschub(r), produktVorratAusEinsaetzen.getOrDefault(r, 0))
            else ertrag.getOrDefault(r, 0)
        val mangel = bedarf.getOrDefault(r, 0) - menge
        val ziel = when(r) {
            Rohstoff.NAHRUNG, Rohstoff.KOHLE, Rohstoff.SCHWEROEL -> bedarf.getOrDefault(r, 0) + 1
            Rohstoff.STAMM, Rohstoff.BRETTER, Rohstoff.STAHL, Rohstoff.ZIEGEL -> if (p.botProfil == BotProfil.WIRTSCHAFTSORIENTIERT) 6 else 3
            else -> 3
        }
        // Auch bei laufender Produktion haben die letzten Bretter im Lager einen Bauwert.
        if (r == Rohstoff.BRETTER && menge > 0 && p.rohstoffe.getOrDefault(r, 0) < ziel) return 60
        if (menge >= ziel) return 0
        // Bei teilweise gedeckter Versorgung unterscheiden die Vorräte die
        // verbleibenden Ertragslücken. Die erste Produktionskette behält ihre
        // bisherige Bewertung, damit vorgelagerter Baurohstoffaufbau möglich bleibt.
        val versorgungsDruck = if (menge > 0 &&
            (r == Rohstoff.NAHRUNG || r == Rohstoff.KOHLE || r == Rohstoff.SCHWEROEL))
            (bedarf.getOrDefault(r, 0) * 3 - p.rohstoffe.getOrDefault(r, 0)).coerceAtLeast(0) else 0
        return when {
            mangel > 0 -> 500 + 50 * mangel + 25 * versorgungsDruck
            r == Rohstoff.STAMM || r == Rohstoff.BRETTER -> if (menge == 0) 220 else 60
            r == Rohstoff.STAHL || r == Rohstoff.ZIEGEL -> 160
            r == Rohstoff.LEHM || r == Rohstoff.EISEN -> 90
            else -> 40
        }
    }
    private fun geeignet(f: KartenFeld, typ: BauteilTyp): Boolean {
        if (f in k.belegung.felderNachPosition || typ.benoetigtNahrungskette && !k.nahrungskette) return false
        if (k.istTeichfeld(f)) return typ == BauteilTyp.ANGLER
        return when (typ) {
            BauteilTyp.VIEHHOF, BauteilTyp.ACKERBAU -> k.landNachPosition[f] == GelaendeTyp.EBENE
            BauteilTyp.FOERSTER -> k.landNachPosition[f] == GelaendeTyp.WALD
            BauteilTyp.ANGLER -> k.istFischerstandort(f)
            else -> typ.benoetigtesVorkommen?.let { k.hatVorkommenFuerAbbau(f, it) } ?: true
        }
    }
    private val abbauTypen = BauteilTyp.entries.filter { it.rezept.produktionsArt == ProduktionsArt.ABBAU }
    private val einsatzFelder by lazy(LazyThreadSafetyMode.NONE) {
        k.baufelder(p.id, s.konflikte)
            .filter { it in k.landNachPosition && it !in k.belegung.felderNachPosition }
    }
    private val abbauPlaetze=mutableMapOf<Rohstoff,List<KartenFeld>>()
    private val nahrungsFelder by lazy(LazyThreadSafetyMode.NONE) {
        einsatzFelder.filter { k.landNachPosition[it]==GelaendeTyp.EBENE && !k.istTeichfeld(it) && staerke(it)>0 }
    }
    private fun nahrungsAbsatzFlaeche(feld: KartenFeld): Boolean {
        if(k.nahrungskette || s.aktiverSpieler!=p.id || s.zugStatus?.phase==ZugPhase.Prozug || feld !in nahrungsFelder) return false
        val ziel=absatz.nahrungsFlaechenZiel
        if(ziel<=bedarf.getOrDefault(Rohstoff.NAHRUNG,0)) return false
        val moeglich=ertrag.getOrDefault(Rohstoff.NAHRUNG,0).toLong()+nahrungsFelder.sumOf { staerke(it).toLong() }
        return moeglich>=ziel && moeglich-staerke(feld)<ziel
    }
    private fun letzteEinsatzQuelle(feld: KartenFeld,typ: BauteilTyp,faktor: Int): Boolean = typ.verbrauch.any { (r,q) ->
        if(ertrag.getOrDefault(r,0).toLong()>=bedarf.getOrDefault(r,0).toLong()+q.toLong()*faktor) false else {
            val felder=abbauPlaetze.getOrPut(r) {
                val typen=abbauTypen.filter { it.rezept.ertrag.getOrDefault(r,0)>0 }
                einsatzFelder.asSequence().filter { f -> typen.any { geeignet(f,it) } && staerke(f)>0 }.take(2).toList()
            }
            felder.singleOrNull()==feld
        }
    }
    private val letzteVersorgungsFelder by lazy(LazyThreadSafetyMode.NONE) {
        val felder=mutableMapOf<KartenFeld,MutableSet<Rohstoff>>()
        // Eine bereits offene Importverbindung kann eine bewusste Alternative
        // sein: bekannte Preise und Geld fuer zwei Versorgungszyklen voraussetzen.
        if(AussenhandelsAuswertung.hafenpunkte(s,p.id) > 0) {
            val luecken=bedarf.mapValues { (r,q) -> (q-ertrag.getOrDefault(r,0)).coerceAtLeast(0) }.filterValues { it>0 }
            if(luecken.keys.all { s.marktpreise[it]?.let { preis -> preis>Geld.NULL }==true }) {
                val kosten=luecken.entries.fold(Geld.NULL) { summe,(r,q) -> summe+
                    AussenhandelsAuswertung.gesamtpreis(s,p.id,r,q*2,AussenhandelsArt.IMPORT) }
                if(p.geldkonto>=BotStrategie().freiwilligeGeldReserve(s,p.id)+kosten) return@lazy felder
            }
        }
        for((r,q) in bedarf) {
            if(ertrag.getOrDefault(r,0)>=q) continue
            val typen=abbauTypen.filter { it.rezept.ertrag.getOrDefault(r,0)>0 }
            if(typen.isEmpty()) continue
            val frei=k.landNachPosition.keys.asSequence().filter { it !in k.belegung.felderNachPosition &&
                typen.any { typ -> geeignet(it,typ) } && staerke(it)>0 }.take(2).toList()
            if(frei.size==1) felder.getOrPut(frei.single()) { mutableSetOf() }.add(r)
        }
        felder
    }

    /** Auswahl verschiedener Flächen verhindert, dass ein einziger Standort mehrfach verplant wird. */
    private fun potential(felder: Set<KartenFeld>, nurStart: Boolean = false): Int {
        val frei = felder.filter { it !in k.belegung.felderNachPosition }.toMutableSet()
        val typen = if (nurStart && s.rundeNullFreieWirtschaftseinheiten.getOrDefault(p.id, 0) == 0)
            rest.filter { it.key.rezept.produktionsArt == ProduktionsArt.ABBAU }.flatMap { (t, n) -> List(n) { t } }
        else abbauTypen
        var wert = 0
        for (typ in typen.sortedByDescending { t -> t.rezept.ertrag.entries.sumOf { (r, q) -> gewicht(r) * q } }) {
            val feld = frei.firstOrNull { geeignet(it, typ) } ?: continue
            frei.remove(feld)
            wert += typ.rezept.ertrag.entries.sumOf { (r, q) -> gewicht(r) * q }
        }
        return wert
    }

    fun bewerten(a: SpielAktion): Pair<Int, String>? = when (a) {
        is SpielAktion.HauptbahnhofPlatzieren -> {
            val gebiet = KartenAuswertung.felderImEinzugsgebiet(k, a.ecke, k.radiusFuer(EckGebaeudeTyp.HAUPTBAHNHOF))
            val grund = potential(gebiet, nurStart = true)
            val quellen = if (k.nahrungskette) listOf(BauteilTyp.VIEHHOF, BauteilTyp.ANGLER, BauteilTyp.KOHLEMINE)
                else listOf(BauteilTyp.VIEHHOF, BauteilTyp.KOHLEMINE)
            val versorgung = quellen.sumOf { typ ->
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
            if (neu == null || !ausbauTragbar(neu)) null else {
                val nk = requireNotNull(neu.karte)
                var delta = netzNutzen(nk)
                if (!start && delta <= 0) delta = maxOf(delta, folgeNutzen(neu) - 200)
                if (delta > 0 && zukunftVersorgt(neu)) (700 + delta) to
                    "Verwaltung erschließt zusätzlichen Ertrag nach Abzug ihrer Versorgung."
                else if (start && a is SpielAktion.EckGebaeudeBauen) {
                    val gebiet = KartenAuswertung.felderImEinzugsgebiet(nk, a.ecke, nk.radiusFuer(a.typ))
                    (800 + potential(gebiet, nurStart = true)) to "Vorgegebenen Startbahnhof an nutzbare Flächen anschließen."
                } else null
            }
        }
        else -> null
    }

    private fun anlage(a: SpielAktion.AnlageErrichten,nurReserve: Boolean=false): Pair<Int, String>? {
        val faktor = staerke(a.feld)
        if (faktor == 0) return null
        val typ = (a.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
        val ausgabe = typ?.rezept?.ertrag ?: (a.anlage as? FeldAnlage.Abbaueinheit)?.let { mapOf(it.rohstoff to 1) }.orEmpty()
        if (ausgabe.isEmpty()) return null
        // Einen einmaligen Vorrat nicht mit einer dauerhaft verlorenen eigenen
        // Versorgungsquelle verwechseln. Alternative Bauplätze bleiben bewertbar.
        val letzte=if(start) emptySet() else letzteVersorgungsFelder[a.feld].orEmpty()
        if(letzte.isNotEmpty() && letzte.none { it in ausgabe }) return null
        val verarbeitet = typ?.rezept?.produktionsArt == ProduktionsArt.VERARBEITUNG
        if(!start && verarbeitet && ausgabe.keys.all { r ->
            (p.rohstoffe.getOrDefault(r,0)-typ!!.kosten.getOrDefault(r,0)).coerceAtLeast(0)>=produktionsVorratsZiel(r,bedarf)
        }) return null
        // Nur quellenschonende Alternativen erneut bewerten: Sie loesen selbst
        // keine weitere Platzsuche aus und muessen alle bisherigen Bauchecks bestehen.
        if(!start && verarbeitet && letzteEinsatzQuelle(a.feld,typ!!,faktor) && einsatzFelder.any { feld ->
            feld!=a.feld && geeignet(feld,typ) && staerke(feld)>=faktor &&
                !letzteEinsatzQuelle(feld,typ,staerke(feld)) &&
                anlage(a.copy(feld=feld),nurReserve)!=null
        }) return null
        val marktQuelle=if(!start && verarbeitet) nahrungsAbsatzFlaeche(a.feld) ||
            (k.landNachPosition[a.feld]==GelaendeTyp.WALD || k.vorkommenAn(a.feld)!=null) &&
                nahrungsFelder.any(::nahrungsAbsatzFlaeche) else false
        if(marktQuelle && einsatzFelder.any { feld ->
            feld !in nahrungsFelder && k.landNachPosition[feld]!=GelaendeTyp.WALD && k.vorkommenAn(feld)==null &&
                geeignet(feld,typ!!) && staerke(feld)>=faktor &&
                !letzteEinsatzQuelle(feld,typ,staerke(feld)) && anlage(a.copy(feld=feld),nurReserve)!=null
        }) return null
        // Erst bereits bezahlte Einsaetze nutzen. Die Mine darf ihren eigenen
        // Bedarf nicht erst durch den Verbrauch der vorhandenen Bauprodukte erzeugen.
        if(!start && typ?.rezept?.produktionsArt==ProduktionsArt.ABBAU && ausgabe.keys.all { r ->
            val verbraucher=vorhandeneVerarbeitungsStandorte.filter { r in it.einsatzJeLauf }
            (r==Rohstoff.LEHM || r==Rohstoff.EISEN) && bedarf.getOrDefault(r,0)==0 &&
                verbraucher.isNotEmpty() && verbraucher.all { ort -> ort.ertragJeLauf.keys.all { produkt ->
                    p.rohstoffe.getOrDefault(produkt,0).toLong()+produktVorratAusEinsaetzen.getOrDefault(produkt,0)>=
                        produktionsVorratsZiel(produkt,bedarf)
                } }
        }) return null
        // Volle Lager rechtfertigen ohne nutzbaren Verbraucher keinen weiteren
        // Abbau. Verwaltung und erneuerbare Bauholzversorgung bleiben vorrangig.
        if(!start && typ?.rezept?.produktionsArt==ProduktionsArt.ABBAU && ausgabe.keys.all { r ->
            r!=Rohstoff.STAMM && bedarf.getOrDefault(r,0)==0 &&
                (p.rohstoffe.getOrDefault(r,0)-typ.kosten.getOrDefault(r,0)).coerceAtLeast(0)>=produktionsVorratsZiel(r,bedarf) &&
                vorhandeneVerarbeitungsStandorte.none { ort ->
                    r in ort.einsatzJeLauf && ort.ertragJeLauf.keys.any { aus ->
                        p.rohstoffe.getOrDefault(aus,0)<produktionsVorratsZiel(aus,bedarf) } &&
                        ort.einsatzJeLauf.all { (anderer,q) -> anderer==r ||
                            maxOf(p.rohstoffe.getOrDefault(anderer,0)-bedarf.getOrDefault(anderer,0),
                                ertrag.getOrDefault(anderer,0)-bedarf.getOrDefault(anderer,0))>=q }
                }
        }) return null
        var laeufe = if (verarbeitet) minOf(typ!!.maximaleLaeufe(faktor), typ.rezepte.sumOf { rezept ->
            rezept.verbrauch.minOf { (r, q) ->
                val vorrat = (p.rohstoffe.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0)).coerceAtLeast(0)
                val nachschub = (nachschub(r) - bedarf.getOrDefault(r, 0)).coerceAtLeast(0)
                maxOf(vorrat, nachschub) / q
            }
        }) else faktor
        if(!start && verarbeitet) {
            val vorhanden=vorhandeneVerarbeitungsStandorte.filter { it.typ==typ }
            if(vorhanden.isNotEmpty()) {
                val kapazitaet=vorhanden.sumOf { it.maximaleLaeufe }
                // Vorhandener Vorrat verteilt auf drei Bewertungszyklen plus
                // tatsächlich bestehender Nachschub; keine erwarteten Käufe.
                val einsatzLaeufe = typ!!.rezepte.sumOf { rezept ->
                    rezept.verbrauch.minOf { (r, q) ->
                        val vorrat = p.rohstoffe.getOrDefault(r, 0).toLong()
                        val netto = nachschub(r).toLong() - bedarf.getOrDefault(r, 0)
                        (vorrat + netto * 3).coerceAtLeast(0) / (3L * q)
                    }
                }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                val bestehend=minOf(kapazitaet,einsatzLaeufe)
                val benoetigt=ausgabe.maxOf { (r,q) ->
                    val ziel=when(r) {
                        Rohstoff.NAHRUNG,Rohstoff.KOHLE,Rohstoff.SCHWEROEL -> bedarf.getOrDefault(r,0)+1
                        Rohstoff.BRETTER,Rohstoff.STAHL,Rohstoff.ZIEGEL -> if(p.botProfil==BotProfil.WIRTSCHAFTSORIENTIERT) 6 else 3
                        else -> 3
                    }
                    val nachBau=(p.rohstoffe.getOrDefault(r,0).toLong()-typ.kosten.getOrDefault(r,0)).coerceAtLeast(0)
                    val fehlt=(ziel.toLong()-nachBau-bestehend.toLong()*q).coerceAtLeast(0)
                    ((fehlt+q-1)/q).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                }
                laeufe=minOf(laeufe,(einsatzLaeufe-kapazitaet).coerceAtLeast(0),benoetigt)
            }
        }
        if (laeufe == 0) return null
        var wert = ausgabe.entries.sumOf { (r, q) -> gewicht(r) * q * laeufe }
        if (verarbeitet) wert -= typ!!.verbrauch.entries.sumOf { (r, q) -> gewicht(r) * q * laeufe }
        if (k.nahrungskette && !nahrungEigenVersorgt) {
            // Auch Vorstufen bewerten, bevor der letzte Betrieb Nahrung liefern kann.
            val fehlen = (bedarf.getOrDefault(Rohstoff.NAHRUNG, 0) - ertrag.getOrDefault(Rohstoff.NAHRUNG, 0)).coerceAtLeast(0)
            val zusaetzlich = when (typ) {
                BauteilTyp.VIEHHOF -> fehlen - ertrag.getOrDefault(Rohstoff.FLEISCH, 0)
                BauteilTyp.ANGLER -> fehlen - nachschub(Rohstoff.FISCH)
                BauteilTyp.ACKERBAU -> fehlen - ertrag.getOrDefault(Rohstoff.GETREIDE, 0)
                BauteilTyp.WINDMUEHLE -> fehlen - nachschub(Rohstoff.MEHL)
                else -> 0
            }
            wert += minOf(laeufe, zusaetzlich.coerceAtLeast(0)) * 400
        }
        val absatzNutzen=if(!start && !k.nahrungskette && !verarbeitet && typ in setOf(BauteilTyp.VIEHHOF,BauteilTyp.ANGLER)) absatz.bewerten(a) else null
        // Eine bereits real gedeckte eigene Versorgung braucht ohne belegten
        // Absatz keine weitere Farm. Freigehaltene Flaechen sind kein Bauauftrag.
        if(!start && typ in setOf(BauteilTyp.VIEHHOF, BauteilTyp.ANGLER, BauteilTyp.ACKERBAU, BauteilTyp.WINDMUEHLE) && nahrungEigenVersorgt && absatzNutzen==null) return null
        wert+=absatzNutzen?.punkte ?: 0
        // Die letzten Baurohstoffe nicht in Mehrertrag binden, wenn damit eine
        // versorgte eigene Nachproduktion dieser Baurohstoffe aufgebaut werden kann.
        // Ein bereits angeschlossener Verarbeiter oder akute Versorgung verhindert
        // diesen Vorrang; die normale Kosten-/Engine-Prüfung gilt weiterhin.
        val aufbauSichern = !start && verarbeitet && ausgabe.keys.any { r ->
            r in setOf(Rohstoff.BRETTER, Rohstoff.ZIEGEL, Rohstoff.STAHL) && r !in angeschlosseneVerarbeitung &&
                p.rohstoffe.getOrDefault(r, 0) <= BauteilTyp.BAHNHOF.kosten.getOrDefault(r, 0)
        } && bedarf.all { (r, q) -> p.rohstoffe.getOrDefault(r, 0) >= q * 2 }
        if (aufbauSichern) wert += 2000
        // Mit den letzten Ziegeln zuerst den Brenner bauen, wenn der Förster
        // für einen vorhandenen Schreiner danach noch bezahlt werden kann.
        if (!start && !versorgungFehlt && typ == BauteilTyp.ZIEGELBRENNER &&
            Rohstoff.ZIEGEL !in angeschlosseneVerarbeitung && Rohstoff.BRETTER in angeschlosseneVerarbeitung &&
            ertrag.getOrDefault(Rohstoff.STAMM, 0) == 0 &&
            p.rohstoffe.getOrDefault(Rohstoff.BRETTER, 0) >= 2 * typ.kosten.getValue(Rohstoff.BRETTER) &&
            p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL, 0) < 2 * typ.kosten.getValue(Rohstoff.ZIEGEL) &&
            minOf(laeufe, p.rohstoffe.getOrDefault(Rohstoff.LEHM, 0)) >= typ.kosten.getValue(Rohstoff.ZIEGEL)) wert += 2000
        // Im Epizug ist nur ein sofortiger Lauf sicher. Bei einer Versorgungslücke
        // muss deshalb noch Material für den nächsten Betrieb übrig bleiben.
        if (!start && typ == BauteilTyp.SCHREINER && Rohstoff.BRETTER !in angeschlosseneVerarbeitung &&
            p.rohstoffe.getOrDefault(Rohstoff.BRETTER, 0) <= 2 * typ.kosten.getValue(Rohstoff.BRETTER) &&
            (s.einzelzug || !versorgungFehlt || typ.kosten.all { (r, q) -> p.rohstoffe.getOrDefault(r, 0) >= 2 * q }) &&
            minOf(laeufe, s.frei(p.id).rohstoffe.getOrDefault(Rohstoff.STAMM, 0)) * typ.ertrag.getValue(Rohstoff.BRETTER) >=
                typ.kosten.getValue(Rohstoff.BRETTER)) wert += 2000
        if (!start && s.einzelzug && versorgungFehlt) {
            // Ein Brenner kann die letzten beiden Ziegel noch im selben Zug ersetzen.
            // Danach haben die Versorgung und ihre Vorstufen Vorrang vor Stahl.
            if (typ == BauteilTyp.ZIEGELBRENNER && vorhandeneVerarbeitungsStandorte.none { it.typ == typ } &&
                p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL, 0) < 2 * typ.kosten.getValue(Rohstoff.ZIEGEL) &&
                minOf(laeufe, s.frei(p.id).rohstoffe.getOrDefault(Rohstoff.LEHM, 0)) >= typ.kosten.getValue(Rohstoff.ZIEGEL) &&
                ertrag.getOrDefault(Rohstoff.LEHM, 0) > 0) {
                wert += 4000
            }
            if (ausgabe.keys.any { r -> ertrag.getOrDefault(r, 0) < bedarf.getOrDefault(r, 0) }) wert += 2200
            val nahrungsLuecke = bedarf.getOrDefault(Rohstoff.NAHRUNG, 0) - ertrag.getOrDefault(Rohstoff.NAHRUNG, 0)
            if (typ == BauteilTyp.VIEHHOF && nahrungsLuecke > 0 && ertrag.getOrDefault(Rohstoff.FLEISCH, 0) == 0) {
                // Der Viehhof liefert erst im nächsten Zug Fleisch für den Metzger.
                // Vor dem letzten gedeckten Zug muss die Kette bereits anlaufen.
                wert += if (p.rohstoffe.getOrDefault(Rohstoff.NAHRUNG, 0) < 2 * nahrungsLuecke) 3600 else 1200
            }
            // Einen besonders ergiebigen Standort für die Mine oder den Viehhof freihalten.
            if (verarbeitet && (geeignet(a.feld, BauteilTyp.KOHLEMINE) ||
                    geeignet(a.feld, BauteilTyp.VIEHHOF) && ertrag.getOrDefault(Rohstoff.FLEISCH, 0) == 0)) {
                wert -= faktor * 100
            }
        }
        // Neutrale Anlagen können gleichzeitig Konkurrenten versorgen.
        val fremd = s.spieler.filter { it.id != p.id && it.id !in s.ausgeschiedeneSpieler }.sumOf {
            KartenAuswertung.transportWeg(k, a.feld, it.id, s.konflikte)?.anschlussStaerke ?: 0
        }
        wert -= ausgabe.values.sum() * fremd * 60
        // Bei gleicher Leistung Wald und Lagerstätten für den Abbau freihalten.
        if (verarbeitet && k.vorkommenAn(a.feld) != null) wert--
        if (verarbeitet && k.landNachPosition[a.feld] == GelaendeTyp.WALD) {
            wert -= if (Rohstoff.BRETTER in angeschlosseneVerarbeitung || typ == BauteilTyp.SCHREINER) 2 else 1
        }
        if (!start && typ != null) {
            val kosten = typ.kosten.entries.sumOf { (r, q) -> gewicht(r) * q }
            if (wert * 3 <= kosten) return null
            wert -= kosten / 3
        }
        if (wert <= 0) return null
        // Nur ein Beschaffungsziel: keine fehlenden Baustoffe in einen Spielstand einsetzen.
        if(nurReserve) return 600+wert to "Baustoffbedarf für einen bewertbaren Ausbau."
        val neu = engine.anwenden(s, a).getOrNull()?.zustand ?: return null
        val versorgungsFolge = !start && !zukunftVersorgt(neu)
        if (versorgungsFolge && (verarbeitet || versorgendeFolgeanlage(neu) == null)) return null
        val holzSichern = !start && (typ==BauteilTyp.FOERSTER || typ==BauteilTyp.SCHREINER) &&
            p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)<=BauteilTyp.FOERSTER.kosten.getValue(Rohstoff.BRETTER)*2 && holzAufbau?.first==a
        return (if (start) 6000 + wert else 600 + wert + if(holzSichern) 3000 else 0) to
            "Angeschlossene ${typ?.name ?: "Abbaueinheit"}: ${if (verarbeitet) "$laeufe bewertbare Verarbeitungsläufe" else "eigener Ertrag ×$faktor"}; Einsatzstoffe und Versorgung berücksichtigt." +
            (if (aufbauSichern) " Nachproduktion knapper Baurohstoffe sichern." else "") +
            (if (holzSichern) " Letzte Baustoffe für erneuerbaren Holzaufbau nutzen." else "") +
            (if(absatzNutzen!=null) " ${absatzNutzen.lieferZyklen} finanzierte Lieferzyklen mit ${s.spieler.single { it.id==absatzNutzen.kunde }.name}: ${absatzNutzen.zusatzErloes} Mehrerloes bei ${absatzNutzen.baukosten} Baukosten." else "") +
            (if (versorgungsFolge) " Bezahlbare zweite Abbauanlage sichert die nächste Verwaltung." else "")
    }

    /** Nur eine weitere Anlage, höchstens zwölf Kandidaten; keine geliehenen Baurohstoffe. */
    private fun versorgendeFolgeanlage(stand: SpielZustand,dauerhafteDeckung: Boolean=false): SpielAktion.AnlageErrichten? {
        val karte = requireNotNull(stand.karte)
        val frei = stand.entwurf?.let { stand.frei(p.id) }
        val bestand = frei?.rohstoffe ?: stand.spieler.single { it.id == p.id }.rohstoffe
        val ertrag = WirtschaftsAuswertung.versorgungsErtrag(stand, p.id)
        val pflichten=bedarf(karte)
        val fehlend = pflichten.filter { (r,q) ->
            (if(dauerhafteDeckung) 0L else bestand.getOrDefault(r,0).toLong()) + ertrag.getOrDefault(r,0) < q }
        if (fehlend.isEmpty()) return null
        val bezahlbar = if (frei == null) abbauTypen else abbauTypen.filter { frei.decktBau(it) }
        if (bezahlbar.isEmpty()) return null
        val kandidaten = k.landNachPosition.keys.filter { it !in karte.belegung.felderNachPosition && staerke(it)>0 }
            .flatMap { feld -> bezahlbar.filter { typ -> geeignet(feld,typ) && typ.rezept.ertrag.keys.any { it in fehlend } }
                .map { typ -> SpielAktion.AnlageErrichten(p.id,feld,FeldAnlage.Wirtschaftsregion(typ)) } }
            .map { a -> a to (a.anlage as FeldAnlage.Wirtschaftsregion).bauteil.rezept.ertrag.entries
                .sumOf { (r,q) -> gewicht(r)*q*staerke(a.feld) } }
            .sortedWith(compareByDescending<Pair<SpielAktion.AnlageErrichten,Int>> { it.second }
                .thenBy { it.first.feld.zeile }.thenBy { it.first.feld.spalte }.thenBy { it.first.feld.haelfte })
            .take(12).map { it.first }
        return kandidaten.firstOrNull { a -> engine.anwenden(stand,a).getOrNull()?.zustand?.let { neu ->
            (!dauerhafteDeckung || WirtschaftsAuswertung.versorgungsErtrag(neu, p.id).let { erzeugt ->
                pflichten.all { (r,q) -> erzeugt.getOrDefault(r,0)>=q }
            }) && zukunftVersorgt(neu)
        }==true }
    }

    /** Ohne erreichbaren passenden Platz ist eine Versorgungsluecke kein Bauprojekt.
     * Material und Zukunftsversorgung werden hier noch nicht vorausgesetzt. */
    fun hatVersorgungsBauplatz(): Boolean {
        if(start || p.id in s.ausgeschiedeneSpieler) return false
        val typen=BauteilTyp.entries.filter { it.art==BauteilArt.WIRTSCHAFTSREGION &&
            it.rezept.ertrag.any { (r,q) -> q>0 && ertrag.getOrDefault(r,0)<bedarf.getOrDefault(r,0) } }
        return typen.isNotEmpty() && einsatzFelder.any { feld ->
            staerke(feld)>0 && typen.any { geeignet(feld,it) }
        }
    }

    /** Höchstens zwölf freie angeschlossene Felder; Bedarf, keine Bauzusage ohne Material.
     * Eine noch offene Versorgung darf einen spaeteren Ausbau nach deren
     * Beschaffung nicht schon aus der Materialreserve entfernen. */
    fun hatBewertbarenAufbau(): Boolean {
        if(start || p.id in s.ausgeschiedeneSpieler ||
            k.belegung.ecken.none { it.besitzer==p.id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF && it.zustand==BauwerkZustand.INTAKT }) return false
        var felder=0
        val typen=BauteilTyp.entries.filter { it.art==BauteilArt.WIRTSCHAFTSREGION }
        for(feld in k.landNachPosition.keys) {
            if(feld in k.belegung.felderNachPosition || staerke(feld)==0) continue
            if(felder++>=12) break
            for(typ in typen) if(geeignet(feld,typ) &&
                anlage(SpielAktion.AnlageErrichten(p.id,feld,FeldAnlage.Wirtschaftsregion(typ)),nurReserve=true)!=null) return true
        }
        return false
    }

    fun holzAufbauReserve(): Map<Rohstoff,Int> = holzAufbau?.second ?: begonnenerVersorgungsAufbau()

    /** Nach Beginn der Bretterproduktion die noch nötigen Versorgungsschritte samt Brennerbedarf weiter schützen. */
    private fun begonnenerVersorgungsAufbau(): Map<Rohstoff,Int> {
        if(start || p.id in s.ausgeschiedeneSpieler || nachschub(Rohstoff.BRETTER)<=0 && produktVorratAusEinsaetzen.getOrDefault(Rohstoff.BRETTER,0)<=0 ||
            bedarf.all { (r,q) -> ertrag.getOrDefault(r,0)>=q } ||
            vorhandeneVerarbeitungsStandorte.any { it.typ==BauteilTyp.ZIEGELBRENNER }) return emptyMap()
        val epi=eigenerEpizugFuerAufbau() ?: return emptyMap()
        var versuche=0
        fun suche(stand: SpielZustand,rest: Int,warten: Boolean): Map<Rohstoff,Int>? {
            val karte=stand.karte!!
            val erzeugt=WirtschaftsAuswertung.versorgungsErtrag(stand, p.id)
            val fehlt=bedarf.filter { (r,q) -> erzeugt.getOrDefault(r,0)<q }
            if(fehlt.isEmpty()) {
                if(!zukunftVersorgt(stand)) return null
                val bestand=stand.spieler.single { it.id==p.id }.rohstoffe
                val verbraucht=listOf(Rohstoff.BRETTER,Rohstoff.ZIEGEL).associateWith { r ->
                    (p.rohstoffe.getOrDefault(r,0)-bestand.getOrDefault(r,0)).coerceAtLeast(0) }
                return ziegelAnlaufReserve(stand,verbraucht)
            }
            if(rest==0 || versuche>=144) return null
            val kandidaten=karte.landNachPosition.keys.asSequence()
                .filter { it !in karte.belegung.felderNachPosition && staerke(it)>0 }
                .flatMap { feld -> abbauTypen.asSequence().filter { typ -> geeignet(feld,typ) && typ.rezept.ertrag.keys.any { it in fehlt } }
                    .map { SpielAktion.AnlageErrichten(p.id,feld,FeldAnlage.Wirtschaftsregion(it)) } }.take(12)
            for(a in kandidaten) {
                if(versuche++>=144) break
                val neu=engine.anwenden(stand,a).getOrNull()?.zustand ?: continue
                suche(neu,rest-1,true)?.let { return it }
            }
            if(warten) eigenerEpizugFuerAufbau(stand,naechster=true)?.let { folge ->
                suche(folge,rest,false)?.let { return it }
            }
            return null
        }
        return suche(epi,2,true).orEmpty()
    }

    /** Die fehlende Stufe der Holzkette und die Versorgung mit realen Produktionsläufen prüfen. */
    private fun holzAufbauPlan(): Pair<SpielAktion.AnlageErrichten,Map<Rohstoff,Int>>? {
        if(start || p.id in s.ausgeschiedeneSpieler ||
            bedarf.none { (r,q) -> ertrag.getOrDefault(r,0)<q } ||
            BauteilTyp.FOERSTER.kosten.any { (r,q) -> p.rohstoffe.getOrDefault(r,0)<q }) return null
        val foerderung = ertrag.getOrDefault(Rohstoff.STAMM, 0) > 0
        val werkstatt = Rohstoff.BRETTER in angeschlosseneVerarbeitung
        val ersterTyp = when {
            werkstatt && !foerderung -> BauteilTyp.FOERSTER
            !werkstatt && (foerderung || p.rohstoffe.getOrDefault(Rohstoff.STAMM, 0) > 0) -> BauteilTyp.SCHREINER
            else -> return null
        }
        val epi=eigenerEpizugFuerAufbau() ?: return null
        val frei=k.landNachPosition.keys.filter { it !in k.belegung.felderNachPosition && staerke(it)>0 }
        val plaetze = frei.filter { geeignet(it, ersterTyp) }.sortedBy {
            k.landNachPosition[it] == GelaendeTyp.WALD || k.vorkommenAn(it) != null
        }
        for(feld in plaetze.take(12)) {
            val erste=SpielAktion.AnlageErrichten(p.id,feld,FeldAnlage.Wirtschaftsregion(ersterTyp))
            val neu=engine.anwenden(epi,erste).getOrNull()?.zustand ?: continue
            for(ziel in frei.filter { it!=feld }.take(12)) for(typ in abbauTypen) {
                if(!geeignet(ziel,typ) || typ.rezept.ertrag.none { (r,_) -> ertrag.getOrDefault(r,0)<bedarf.getOrDefault(r,0) }) continue
                val zweite=SpielAktion.AnlageErrichten(p.id,ziel,FeldAnlage.Wirtschaftsregion(typ))
                val ende=engine.anwenden(neu,zweite).getOrNull()?.zustand ?: continue
                if(!zukunftVersorgt(ende)) continue
                val kosten=listOf(ersterTyp,typ).flatMap { it.kosten.entries }
                    .groupBy({it.key},{it.value}).mapValues { it.value.sum() }
                val erzeugt=WirtschaftsAuswertung.versorgungsErtrag(ende, p.id)
                if(bedarf.all { (r,q) -> erzeugt.getOrDefault(r,0)>=q }) return erste to ziegelAnlaufReserve(ende,kosten)
                val folge=eigenerEpizugFuerAufbau(ende,naechster=true) ?: continue
                val dritte=versorgendeFolgeanlage(folge) ?: continue
                val fertig=engine.anwenden(folge,dritte).getOrNull()?.zustand ?: continue
                val ertragDanach=WirtschaftsAuswertung.versorgungsErtrag(fertig, p.id)
                if(bedarf.any { (r,q) -> ertragDanach.getOrDefault(r,0)<q }) continue
                val zusatz=(dritte.anlage as FeldAnlage.Wirtschaftsregion).bauteil.kosten
                val vorher=ende.spieler.single { it.id==p.id }.rohstoffe
                val nachher=folge.spieler.single { it.id==p.id }.rohstoffe
                val reserve=(kosten.keys+zusatz.keys).associateWith { r ->
                    kosten.getOrDefault(r,0)+(zusatz.getOrDefault(r,0)-
                        (nachher.getOrDefault(r,0)-vorher.getOrDefault(r,0))).coerceAtLeast(0)
                }
                return erste to ziegelAnlaufReserve(fertig,reserve)
            }
        }
        return null
    }

    /** Zusätzlicher Beschaffungsbedarf, keine Bauzusage: ein erster Brenner nach dem Versorgungsaufbau. */
    private fun ziegelAnlaufReserve(versorgt: SpielZustand,reserve: Map<Rohstoff,Int>): Map<Rohstoff,Int> {
        if(KartenAuswertung.verarbeitungsStandorte(versorgt.karte!!,p.id,versorgt.konflikte)
                .any { it.typ==BauteilTyp.ZIEGELBRENNER }) return reserve
        val folge=eigenerEpizugFuerAufbau(versorgt,naechster=true) ?: return reserve
        val bestand=folge.spieler.single { it.id==p.id }.rohstoffe
        val typ=BauteilTyp.ZIEGELBRENNER
        if(typ.kosten.any { (r,q) -> r!=Rohstoff.ZIEGEL && bestand.getOrDefault(r,0)<q }) return reserve
        val planer=BotBauPlaner(folge,folge.spieler.single { it.id==p.id })
        val karte=folge.karte!!
        val feld=karte.landNachPosition.keys.asSequence()
            .filter { it !in karte.belegung.felderNachPosition && planer.staerke(it)>0 }.take(12)
            .firstOrNull { planer.geeignet(it,typ) && planer.anlage(
                SpielAktion.AnlageErrichten(p.id,it,FeldAnlage.Wirtschaftsregion(typ)),nurReserve=true)!=null } ?: return reserve
        val vorher=versorgt.spieler.single { it.id==p.id }.rohstoffe
        val baustoff=(reserve.keys+typ.kosten.keys).associateWith { r -> reserve.getOrDefault(r,0)+
            (typ.kosten.getOrDefault(r,0)-(bestand.getOrDefault(r,0)-vorher.getOrDefault(r,0))).coerceAtLeast(0) }
        val laeufe=minOf(planer.staerke(feld),typ.verbrauch.minOf { (r,q) -> bestand.getOrDefault(r,0)/q })
        return (baustoff.keys+typ.verbrauch.keys).associateWith { r -> maxOf(baustoff.getOrDefault(r,0),
            minOf(p.rohstoffe.getOrDefault(r,0),typ.verbrauch.getOrDefault(r,0)*laeufe)) }
    }

    /** Bretter aus einem vollstaendig abgewickelten naechsten eigenen Prozug, ohne weitere Kaeufe. */
    fun sichererHolzNachschub(): Int {
        if(start || s.aktiverSpieler!=p.id || s.zugStatus?.phase==ZugPhase.Prozug || nachschub(Rohstoff.BRETTER)==0) return 0
        val folge=eigenerEpizugFuerAufbau(s,naechster=true,nurNeueStaemme=true) ?: return 0
        return (folge.spieler.single { it.id==p.id }.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)-p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)).coerceAtLeast(0)
    }

    /** Nur Vorschau: vor fremden Zügen den eigenen Prozug mit echten Vorräten abwickeln. */
    private fun eigenerEpizugFuerAufbau(stand: SpielZustand=s,naechster: Boolean=false,spielerId: SpielerId=p.id,
        nurNeueStaemme: Boolean=false): SpielZustand? {
        val zug=stand.zugStatus ?: return null
        if(stand.aktiverSpieler==spielerId && !naechster) return when(zug.phase) {
            ZugPhase.Zug, ZugPhase.Epizug -> stand
            ZugPhase.Prozug -> engine.anwenden(stand,SpielAktion.ProzugAbschliessen(zug.zugId)).getOrNull()?.zustand
        }
        if(zug.zugId==Long.MAX_VALUE || stand.rundenzähler==Int.MAX_VALUE) return null
        val runde=if(stand.spieler.indexOfFirst { it.id==spielerId }>stand.spieler.indexOfFirst { it.id==stand.aktiverSpieler }) stand.rundenzähler else stand.rundenzähler+1
        val id=zug.zugId+1
        val probe=stand.copy(aktiverSpieler=spielerId,rundenzähler=runde,zugHandel=emptyMap(),zugStatus=ZugStatus(id,spielerId,ZugPhase.Prozug))
        val begonnen=engine.anwenden(probe,SpielAktion.ProzugBeginnen(id)).getOrNull()?.zustand ?: return null
        val offen=ArrayDeque<SpielZustand>(); offen.add(begonnen)
        val besucht=mutableSetOf(begonnen.zugStatus!!.prozug.versorgteStandorte)
        repeat(256) {
            if(offen.isEmpty()) return null
            var stand=offen.removeFirst()
            val prozug=stand.zugStatus!!.prozug
            val rest=prozug.verwaltungsVerpflichtungen.filter { it.id !in prozug.versorgteStandorte }
            if(rest.isEmpty()) {
                for(pflicht in prozug.verbindlichkeiten.filter { it.id !in prozug.beglicheneVerbindlichkeiten })
                    stand=engine.anwenden(stand,SpielAktion.VerbindlichkeitBegleichen(id,pflicht.id)).getOrNull()?.zustand ?: return null
                val limit = if (nurNeueStaemme) prozug.abbauErtraege.getOrDefault(Rohstoff.STAMM, 0) else Int.MAX_VALUE
                stand = engine.bretterVorschau(stand, limit)
                return engine.anwenden(stand,SpielAktion.ProzugAbschliessen(id)).getOrNull()?.zustand
            }
            for(pflicht in rest) {
                val neu=engine.anwenden(stand,SpielAktion.VerwaltungsstandortVersorgen(id,pflicht.id.ecke)).getOrNull()?.zustand ?: continue
                if(besucht.add(neu.zugStatus!!.prozug.versorgteStandorte)) offen.add(neu)
            }
        }
        return null
    }

    /** Material nur für eine tatsächlich bezahlbare Zweibaufolge schützen.
     * Keine geplanten Importe oder erfundenen Flächen; dieselbe begrenzte Folgesuche wie beim Bau. */
    fun versorgungsBauReserve(): Map<Rohstoff, Int> {
        if (start) return emptyMap()
        if(s.aktiverSpieler!=p.id) {
            // Vor fremden Handelsantworten den eigenen bevorstehenden Prozug
            // wirklich abwickeln. Nur schon finanzierbare Zweibaufolgen schützen.
            if(p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)<BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.ZIEGEL)*2 ||
                p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0).toLong()+nachschub(Rohstoff.BRETTER)<
                    BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.BRETTER)*2L) return emptyMap()
            val epi=eigenerEpizugFuerAufbau() ?: return emptyMap()
            val nachher=epi.spieler.single { it.id==p.id }
            val kosten=BotBauPlaner(epi,nachher).versorgungsBauReserve()
            return kosten.mapValues { (r,q) -> (q-(nachher.rohstoffe.getOrDefault(r,0)-p.rohstoffe.getOrDefault(r,0)).coerceAtLeast(0)).coerceAtLeast(0) }
        }
        val zug = s.zugStatus ?: return emptyMap()
        if (zug.phase == ZugPhase.Prozug) {
            val epizug = engine.anwenden(s,SpielAktion.ProzugAbschliessen(zug.zugId)).getOrNull()?.zustand ?: return emptyMap()
            return BotBauPlaner(epizug,epizug.spieler.single { it.id == p.id }).versorgungsBauReserve()
        }
        if (zug.phase == ZugPhase.Prozug) return emptyMap()
        val naechsterZugVersorgt=zukunftVersorgt(s)
        // Ein vorhandener Verwaltungszyklus ist noch keine eigene Versorgung.
        // Auch dann ein voll bezahlbares Paar schuetzen, das den gesamten
        // Verwaltungsabbau deckt; ohne diesen Nachweis bleibt nur die Einzelreserve.
        if(naechsterZugVersorgt && (p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)<BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.BRETTER)*2 ||
            p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)<BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.ZIEGEL)*2)) return emptyMap()
        val fehlend = bedarf.filter { (r,q) ->
            (if(naechsterZugVersorgt) 0L else p.rohstoffe.getOrDefault(r,0).toLong()) + ertrag.getOrDefault(r,0) < q }
        val kandidaten = k.landNachPosition.keys.filter { staerke(it)>0 }
            .flatMap { feld -> abbauTypen.filter { typ -> geeignet(feld,typ) && typ.rezept.ertrag.keys.any { it in fehlend } }
                .map { typ -> SpielAktion.AnlageErrichten(p.id,feld,FeldAnlage.Wirtschaftsregion(typ)) } }
            .sortedWith(compareByDescending<SpielAktion.AnlageErrichten> { a ->
                (a.anlage as FeldAnlage.Wirtschaftsregion).bauteil.rezept.ertrag.entries.sumOf { (r,q) -> gewicht(r)*q*staerke(a.feld) }
            }.thenBy { it.feld.zeile }.thenBy { it.feld.spalte }.thenBy { it.feld.haelfte }).take(12)
        for (erste in kandidaten) {
            val neu = engine.anwenden(s,erste).getOrNull()?.zustand ?: continue
            if (!naechsterZugVersorgt && zukunftVersorgt(neu)) continue
            val zweite = versorgendeFolgeanlage(neu,dauerhafteDeckung=naechsterZugVersorgt) ?: continue
            val kosten = listOf(erste,zweite).map { (it.anlage as FeldAnlage.Wirtschaftsregion).bauteil.kosten }
            return kosten.flatMap { it.entries }.groupBy({ it.key },{ it.value }).mapValues { it.value.sum() }
        }
        return emptyMap()
    }

    private fun netzNutzen(nk: Spielkarte): Int {
        val neuerErtrag = WirtschaftsAuswertung.versorgungsErtrag(s.copy(karte = nk), p.id)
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
                // Ein Zugentwurf erlaubt vorübergehend negative Bestände. Solche
                // Folgeanlagen sind kein finanzierter Ertrag eines neuen Bahnhofs.
                val frei = stand.entwurf?.let { stand.frei(p.id) }
                val bezahlbar = if (frei == null) abbauTypen else abbauTypen.filter { frei.decktBau(it) }
                if (bezahlbar.isEmpty()) return@flatMap emptyList()
                val nk = requireNotNull(stand.karte)
                val felder = nk.baufelder(p.id, stand.konflikte)
                felder.filter { feld -> feld !in nk.belegung.felderNachPosition &&
                    (KartenAuswertung.transportWeg(nk, feld, p.id, stand.konflikte)?.anschlussStaerke ?: 0) > staerke(feld)
                }.flatMap { feld -> bezahlbar.filter { typ -> geeignet(feld, typ) && typ.rezept.ertrag.keys.any { gewicht(it) > 0 } }
                    .map { typ -> SpielAktion.AnlageErrichten(p.id, feld, FeldAnlage.Wirtschaftsregion(typ)) } }
                    .sortedWith(compareByDescending<SpielAktion.AnlageErrichten> {
                        (it.anlage as FeldAnlage.Wirtschaftsregion).bauteil.rezept.ertrag.entries.sumOf { (r, q) -> gewicht(r) * q }
                    }.thenBy { it.feld.zeile }.thenBy { it.feld.spalte }.thenBy { it.feld.haelfte })
                    .take(12).mapNotNull { engine.anwenden(stand, it).getOrNull()?.zustand }
            }.filter { zukunftVersorgt(it) }.sortedByDescending { netzNutzen(requireNotNull(it.karte)) }.take(4)
            kandidaten.forEach { best = maxOf(best, netzNutzen(requireNotNull(it.karte))) }
            strahl = kandidaten
        }
        return best
    }

    private fun FreierBestand.decktBau(typ: BauteilTyp) =
        typ.kosten.all { (r, q) -> rohstoffe.getOrDefault(r, 0) >= q }

    /** Ein Ausbau darf die knappen Vorräte des Hauptbahnhofs nicht verplanen. */
    private fun ausbauTragbar(neu: SpielZustand): Boolean {
        if (start || !s.einzelzug) return true
        val frei = neu.frei(p.id).rohstoffe
        if (frei.values.any { it < 0 }) return false
        val produktion = WirtschaftsAuswertung.versorgungsErtrag(neu, p.id)
        return bedarf(requireNotNull(neu.karte)).all { (r, q) ->
            val luecke = q - produktion.getOrDefault(r, 0)
            luecke <= 0 || !versorgungFehlt && frei.getOrDefault(r, 0) >= 3 * luecke
        }
    }

    private fun zukunftVersorgt(neu: SpielZustand): Boolean {
        val nk = requireNotNull(neu.karte)
        // Ein neuer Belagerungszustand senkt den rechnerischen Bedarf, weil der
        // Standort ausfällt. Das ist keine gesicherte Versorgung durch den Bau.
        if (nk.belegung.ecken.any { standort ->
                standort.besitzer == p.id && standort.zustand == BauwerkZustand.BELAGERT &&
                    k.belegung.eckenNachPosition[standort.position]?.zustand != BauwerkZustand.BELAGERT
            }) return false
        val pflichten = bedarf(nk)
        val vorrat = if (neu.einzelzug) neu.frei(p.id).rohstoffe else neu.spieler.single { it.id == p.id }.rohstoffe
        if (pflichten.all { (r, q) -> vorrat.getOrDefault(r, 0) >= q }) return true
        if (neu.einzelzug && !start) {
            val produktion = WirtschaftsAuswertung.versorgungsErtrag(neu, p.id)
            return pflichten.all { (r, q) -> vorrat.getOrDefault(r, 0).toLong() + produktion.getOrDefault(r, 0) >= q }
        }
        if (start) {
            val produktion = WirtschaftsAuswertung.versorgungsErtrag(neu, p.id)
            return pflichten.all { (r,q) -> vorrat.getOrDefault(r,0) >= q || produktion.getOrDefault(r,0) >= q }
        }
        // Eigenversorgung wird beim Beginn verrechnet; Überschüsse werden erst
        // nach Versorgung des zuständigen Standorts ausgezahlt. Eine globale
        // Summe kann diese Reihenfolge nicht beweisen.
        val vorherigerZug = neu.zugStatus?.zugId ?: 0L
        if (vorherigerZug == Long.MAX_VALUE || neu.rundenzähler == Int.MAX_VALUE) return false
        val zugId = vorherigerZug + 1
        val zukunft = neu.copy(rundenzähler=neu.rundenzähler+1,aktiverSpieler=p.id,
            zugStatus=ZugStatus(zugId,p.id,ZugPhase.Prozug))
        val begonnen = engine.anwenden(zukunft,SpielAktion.ProzugBeginnen(zugId)).getOrNull()?.zustand ?: return false
        val offen = ArrayDeque<SpielZustand>(); offen.add(begonnen)
        val besucht = mutableSetOf(requireNotNull(begonnen.zugStatus).prozug.versorgteStandorte)
        repeat(256) {
            if (offen.isEmpty()) return false
            val stand = offen.removeFirst()
            val prozug = requireNotNull(stand.zugStatus).prozug
            val rest = prozug.verwaltungsVerpflichtungen.filter { it.id !in prozug.versorgteStandorte }
            if (rest.isEmpty()) return true
            for (pflicht in rest) {
                val nachher = engine.anwenden(stand,SpielAktion.VerwaltungsstandortVersorgen(zugId,pflicht.id.ecke))
                    .getOrNull()?.zustand ?: continue
                if (besucht.add(requireNotNull(nachher.zugStatus).prozug.versorgteStandorte)) offen.add(nachher)
            }
        }
        // Eine erschöpfte Suche lehnt nur dieses Bauprojekt ab; sie beweist keine Insolvenz.
        return false
    }

    /** Bestehende Verwaltung braucht keine erneuten Bahnhof-Baukosten.
     * Null-/Eins-Suche zählt gemeinsame intakte Gleise kostenlos mit. */
    private fun bestehendenStandortAnschliessen(schienen: List<SpielAktion.SchieneBauen>): Pair<SpielAktion,Pair<Int,String>>? {
        val hbf=k.belegung.ecken.firstOrNull { it.besitzer==p.id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF && it.zustand==BauwerkZustand.INTAKT } ?: return null
        val budget=minOf(6,p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0),p.rohstoffe.getOrDefault(Rohstoff.STAHL,0))
        if(budget==0) return null
        val bestand=k.belegung.kanten.filter { it.zustand==BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val graph=k.moeglicheSchienenkanten().sortedWith(compareBy({it.anfang},{it.ende})).flatMap { listOf(it.anfang to it,it.ende to it) }.groupBy({it.first},{it.second})
        val offen=ArrayDeque<Route>(); offen.add(Route(hbf.position,emptyList()))
        val wege=mutableMapOf(hbf.position to emptyList<KartenKante>())
        while(offen.isNotEmpty()) {
            val route=offen.removeFirst()
            if(wege.getValue(route.ziel).size!=route.kanten.size) continue
            for(kante in graph[route.ziel].orEmpty()) {
                val ziel=if(kante.anfang==route.ziel) kante.ende else kante.anfang
                if (kante !in bestand && !k.kuestenfolgeErlaubt(kante, route.kanten)) continue
                val neu=if(kante in bestand) route.kanten else route.kanten+kante
                if(neu.size>budget || neu.size>=(wege[ziel]?.size ?: Int.MAX_VALUE)) continue
                wege[ziel]=neu
                if(kante in bestand) offen.addFirst(Route(ziel,neu)) else offen.addLast(Route(ziel,neu))
            }
        }
        val kandidaten=k.belegung.ecken.filter { it.besitzer==p.id && it.zustand==BauwerkZustand.INTAKT && it.position!=hbf.position }
            .mapNotNull { ort -> wege[ort.position]?.takeIf { it.isNotEmpty() }?.let { Route(ort.position,it) } }
            .sortedWith(compareBy<Route> { it.kanten.size }.thenBy { it.ziel }).take(12)
        return kandidaten.mapNotNull { route ->
            val aktionen=route.kanten.map { SpielAktion.SchieneBauen(p.id,it) }
            if(aktionen.first() !in schienen) return@mapNotNull null
            var probe=s
            for(a in aktionen) probe=engine.anwenden(probe,a).getOrNull()?.zustand ?: return@mapNotNull null
            val wert=netzNutzen(requireNotNull(probe.karte))
            // Drei Runden Mehrertrag statt eines erneuten Verwaltungsneubaus bewerten.
            if(wert<=0 || wert.toLong()*3<=route.kanten.size*180L || !zukunftVersorgt(probe)) return@mapNotNull null
            aktionen.first() to (800+wert-route.kanten.size*100 to
                "Bestehenden Verwaltungsstandort über ${route.kanten.size} neue Schienen anschließen; gesamte Strecke, Mehrertrag und nächste Versorgung geprüft.")
        }.maxByOrNull { it.second.first }
    }

    private data class Route(val ziel: KartenEcke, val kanten: List<KartenKante>)

    /** Kürzeste Schienenverbindungen, anschließend vollständige Engine-Prüfung der besten Ziele.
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
        if (!start) bestehendenStandortAnschliessen(schienen)?.let { return it }
        if (!start && s.einzelzug && (versorgungFehlt || !s.frei(p.id).decktBau(BauteilTyp.BAHNHOF))) return null
        val hbf = k.belegung.ecken.firstOrNull { it.besitzer == p.id && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF } ?: return null
        val stationTyp = if (start) listOf(BauteilTyp.BAHNHOF, BauteilTyp.HAFEN).firstOrNull { rest.getOrDefault(it, 0) > 0 }
            else BauteilTyp.BAHNHOF
        val budget = if (start) minOf(6, rest.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0))
            else minOf(6, p.rohstoffe.getOrDefault(Rohstoff.BRETTER, 0) - 2,
                p.rohstoffe.getOrDefault(Rohstoff.STAHL, 0) - 1).coerceAtLeast(0)
        if (budget == 0) return null
        val bestand = k.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val alle = k.moeglicheSchienenkanten()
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
                if (kante in bestand || !k.kuestenfolgeErlaubt(kante, route.kanten)) continue
                val n = if (kante.anfang == route.ziel) kante.ende else kante.anfang
                if (!besucht.add(n)) continue
                val neu = Route(n, route.kanten + kante)
                routen += neu; offen.add(neu)
            }
        }
        val kandidaten = routen.filter { route ->
            k.freierVerwaltungsstandort(route.ziel)
        }.map { route ->
            val gebiet = KartenAuswertung.felderImEinzugsgebiet(k, route.ziel, k.radiusFuer(EckGebaeudeTyp.BAHNHOF))
            val vorhandene = gebiet.filter { staerke(it) == 0 }.sumOf { feld ->
                val typ = (k.belegung.felderNachPosition[feld]?.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
                typ?.rezept?.ertrag?.entries?.sumOf { (r, n) -> gewicht(r) * n } ?: 0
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
                if (!ausbauTragbar(gebaut)) continue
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
