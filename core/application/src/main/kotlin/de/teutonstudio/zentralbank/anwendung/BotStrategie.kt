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
        val abgelehnt=zustand.handelsAngebote.filter { it.anbieter==id && it.status==HandelsAngebotStatus.ABGELEHNT && it.erstelltInZug==zustand.zugStatus?.zugId }
            .map { SpielAktion.HandelsangebotErstellen(it.anbieter,it.empfaenger,it.angeboteneRohstoffe,it.geforderteRohstoffe,it.angebotenerGeldbetrag,it.geforderterGeldbetrag) }.toSet()
        val kandidaten = aktionen.filter { AktionsAuswertung.aktionsSchluessel(it) !in ausgeschlossen && it !in abgelehnt }
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL && zustand.karte != null) {
            return BotStartPlaner().planen(zustand, spieler, kandidaten)
        }
        val bau by lazy(LazyThreadSafetyMode.NONE) { zustand.karte?.let { BotBauPlaner(zustand, spieler) } }
        val hafen by lazy(LazyThreadSafetyMode.NONE) { BotHafenPlaner().planen(zustand,id,kandidaten) }
        // Schienenprojekte weiterhin vor der Einzelbewertung berechnen, wenn
        // Schienenkandidaten vorhanden sind; andere Bereiche brauchen sie nicht.
        val projekt = if (kandidaten.any { it is SpielAktion.SchieneBauen }) {
            val wirtschaft = bau?.schienenProjekt(kandidaten)
            val hafenProjekt = hafen?.takeIf { it.ersteAktion is SpielAktion.SchieneBauen }?.let { plan ->
                plan.ersteAktion to (6800-plan.schienen.size*50 to
                    "Importhafen erschließen; vollständige Baufolge und bezahlbare Bedarfsimporte geprüft.")
            }
            listOfNotNull(wirtschaft,hafenProjekt).maxByOrNull { it.second.first }
        } else null
        val beschaffung by lazy(LazyThreadSafetyMode.NONE) {
            if (projekt==null) BotBauBeschaffung().planen(zustand,id,kandidaten) else null
        }
        val grundReserve = lazy(LazyThreadSafetyMode.NONE) { grundReserve(zustand, id) }
        val rohstoffReserve = lazy(LazyThreadSafetyMode.NONE) { mitProduktionsBedarf(zustand, id, grundReserve.value) }
        val produktionsDeckung = lazy(LazyThreadSafetyMode.NONE) { bevorrateterProduktionsErtrag(zustand,id,grundReserve.value) }
        val prozugPlan = lazy(LazyThreadSafetyMode.NONE) { ProzugAuswertung.plan(zustand, false) }
        val geldReserve = lazy(LazyThreadSafetyMode.NONE) { freiwilligeGeldReserve(zustand,id) }
        val importPuffer = lazy(LazyThreadSafetyMode.NONE) { bauImportGeldPuffer(zustand,id) }
        val holzNachschub = lazy(LazyThreadSafetyMode.NONE) { bau?.sichererHolzNachschub() ?: 0 }
        val militaerSuchen = mutableMapOf<Set<SpielerId>, BotMilitaerPlaner.Suche>()
        val handelsBedarf = mutableMapOf<SpielerId,Map<Rohstoff,Int>>()
        val industrie by lazy(LazyThreadSafetyMode.NONE) { BotIndustrieStartPlaner().planen(zustand,id,kandidaten) }
        val bewertet = kandidaten.mapNotNull { a ->
            val normal=(if (a is SpielAktion.SchieneBauen) projekt?.takeIf { it.first == a }?.second
                else if (a is SpielAktion.AnlageErrichten || a is SpielAktion.EckGebaeudeBauen ||
                    a is SpielAktion.EckGebaeudeAufwerten || a is SpielAktion.VerwaltungsruineReparieren) {
                    if(a is SpielAktion.EckGebaeudeBauen && a.typ==EckGebaeudeTyp.HAFEN && hafen?.ersteAktion==a)
                        6800 to "Neuen Importhafen bauen; Schienen, Importe und zwei eigene Verwaltungsphasen geprüft."
                    else bau?.bewerten(a)
                }
                else {
                    val normal = bewerten(zustand, spieler, a, militaerSuchen, rohstoffReserve, grundReserve, produktionsDeckung, prozugPlan, handelsBedarf, geldReserve,holzNachschub,importPuffer,
                        { kauf -> bau?.holzKaufVorziehen(kauf) })
                    val projektKauf = if (a is SpielAktion.HandelsangebotAnnehmen || a is SpielAktion.HandelsangebotErstellen || a is SpielAktion.MitAuslandHandeln)
                        beschaffung?.takeIf { it.first==a }?.second else null
                    listOfNotNull(normal,projektKauf).maxByOrNull { it.first }
                })
            listOfNotNull(normal,industrie?.takeIf { it.first==a }?.second).maxByOrNull { it.first }
                ?.let { (punkte, grund) -> Triple(a, punkte, grund) }
        }.sortedWith(compareByDescending<Triple<SpielAktion, Int, String>> { it.second }
            .thenBy { AktionsAuswertung.aktionsSchluessel(it.first) })
        for((aktion,_,grund) in bewertet) {
            if(aktion is SpielAktion.HandelsangebotErstellen && !BotHandelsVorschau.wirdAngenommen(zustand,aktion,this)) continue
            // Die Prioritaet bestimmt, ob jetzt beschafft wird. Fuer denselben
            // nachgewiesenen Bau entscheidet danach der reale Geldvorsprung,
            // nicht der Aktionstyp (Annahme, Anfrage oder Auslandsimport).
            if(zustand.aktiverSpieler==id && zustand.zugStatus?.phase==ZugPhase.Epizug &&
                spieler.rohstoffe.getOrDefault(Rohstoff.HOLZ,0)==BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.HOLZ)-1 &&
                (aktion is SpielAktion.HandelsangebotAnnehmen || aktion is SpielAktion.HandelsangebotErstellen ||
                    aktion is SpielAktion.MitAuslandHandeln)) {
                val nachweis=bau?.holzKaufVorziehen(aktion)
                if(nachweis!=null) {
                    val alternative=bewertet.mapNotNull { kandidat ->
                        if(kandidat.first==aktion) return@mapNotNull null
                        val vergleich=bau?.holzKaufVorziehen(kandidat.first) ?: return@mapNotNull null
                        if(vergleich.bau!=nachweis.bau || vergleich.vorteil<=nachweis.vorteil) return@mapNotNull null
                        kandidat to vergleich
                    }.maxByOrNull { it.second.vorteil }
                    if(alternative!=null) return BotEntscheidung(alternative.first.first,alternative.first.third+
                        " Gleicher gepruefter frueher Bau mit hoeherem Geldvorsprung: ${alternative.second.vorteil} (Vorschau).")
                }
            }
            return BotEntscheidung(aktion,grund)
        }
        return null
    }

    fun reserve(s: SpielZustand, id: SpielerId): Map<Rohstoff, Int> = mitProduktionsBedarf(s,id,grundReserve(s,id))

    internal fun grundReserve(s: SpielZustand, id: SpielerId): Map<Rohstoff, Int> {
        val standorte = s.karte?.let { KartenAuswertung.verwaltungsStandorte(it, id) }.orEmpty()
        val eigen = s.karte?.let { KartenAuswertung.abbauErtragNachVerwaltungsstandort(it,id,s.konflikte) }.orEmpty()
        // Die Engine verrechnet nur die Eigenversorgung desselben Standorts sofort.
        // Überschüsse anderer Standorte werden erst nach deren Versorgung frei.
        val naechste = standorte.flatMap { ort -> ort.bedarf.map { (r,q) ->
            r to (q-eigen[ort.ecke].orEmpty().getOrDefault(r,0)).coerceAtLeast(0)
        } }.groupBy({ it.first },{ it.second }).mapValues { it.value.sum() }
        val jetzt = s.zugStatus?.takeIf { it.spieler == id && it.phase == ZugPhase.Prozug }?.prozug
            ?.let { p -> p.verwaltungsVerpflichtungen.filter { it.id !in p.versorgteStandorte } }
            .orEmpty().flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        // Eine aktuell unbezahlbare, wirklich importierbare Versorgung hat
        // Vorrang vor Baustoffen und der Reserve des naechsten Zuges. Die noch
        // offenen aktuellen Pflichten bleiben dabei vollstaendig geschuetzt.
        val spieler=s.spieler.single { it.id==id }
        val importFehlt=jetzt.mapValues { (r,q) -> (q-spieler.rohstoffe.getOrDefault(r,0)).coerceAtLeast(0) }.filterValues { it>0 }
        if(importFehlt.isNotEmpty() && s.karte?.let { KartenAuswertung.kannAussenhandelBetreiben(it,id,s.konflikte) }==true &&
            importFehlt.keys.all { s.marktpreise[it]?.let { preis -> preis>Geld.NULL }==true }) {
            val importGeld=importFehlt.entries.fold(pflichtGeld(s,id)) { summe,(r,q) ->
                summe+AussenhandelsAuswertung.gesamtpreis(s,id,r,q,AussenhandelsArt.IMPORT) }
            if(spieler.geldkonto<importGeld) return jetzt
        }
        // Bekannte Zahlungen zuerst finanzieren. Baustoffe für einen späteren
        // Ausbau dürfen dann verkauft werden; echte Versorgung bleibt geschützt.
        if(s.spieler.single { it.id==id }.geldkonto<freiwilligeGeldReserve(s,id))
            return (naechste.keys+jetzt.keys).associateWith { naechste.getOrDefault(it,0)+jetzt.getOrDefault(it,0) }
        val bau=s.karte?.let { BotBauPlaner(s,s.spieler.single { it.id==id }) }
        val baukosten=mapOf(Rohstoff.HOLZ to 3,Rohstoff.ZIEGEL to 2)
        val einzelAufbau = if (bau?.hatVersorgungsBauplatz()==true || bau?.hatBewertbarenAufbau()==true) baukosten
            // Bestehendes Material bei Versorgungsluecken als Ausbaupuffer
            // behalten. Ohne Bauziel aber keinen neuen Kaufbedarf erzeugen.
            else if(naechste.values.any { it>0 }) baukosten.mapValues { (r,q) -> minOf(q,spieler.rohstoffe.getOrDefault(r,0)) }
            else emptyMap()
        val folgeAufbau = bau?.versorgungsBauReserve().orEmpty()
        val holzAufbau = bau?.holzAufbauReserve().orEmpty()
        val aufbau = (einzelAufbau.keys + folgeAufbau.keys + holzAufbau.keys).associateWith {
            maxOf(einzelAufbau.getOrDefault(it,0),folgeAufbau.getOrDefault(it,0),holzAufbau.getOrDefault(it,0))
        }
        val industrieVorrat=BotIndustrieStartPlaner().versorgungsReserve(s,id)
        return (naechste.keys + jetzt.keys + aufbau.keys + industrieVorrat.keys).associateWith {
            maxOf(industrieVorrat.getOrDefault(it,0),
            naechste.getOrDefault(it, 0) + jetzt.getOrDefault(it, 0) + aufbau.getOrDefault(it, 0)
            )
        }
    }

    private fun bewerten(s: SpielZustand, p: Spieler, a: SpielAktion,
        militaerSuchen: MutableMap<Set<SpielerId>, BotMilitaerPlaner.Suche>,
        rohstoffReserve: Lazy<Map<Rohstoff, Int>>, grundReserve: Lazy<Map<Rohstoff, Int>>, produktionsDeckung: Lazy<Map<Rohstoff,Int>>, prozugPlan: Lazy<ProzugPlan?>,
        handelsBedarf: MutableMap<SpielerId,Map<Rohstoff,Int>>, geldReserve: Lazy<Geld>,holzNachschub: Lazy<Int>,importPuffer: Lazy<Geld>,
        holzKaufVorziehen: (SpielAktion) -> BotHolzZeitwert?): Pair<Int, String>? {
        val zug = s.zugStatus
        val eigen = s.aktiverSpieler == p.id
        val prozug = eigen && zug?.phase == ZugPhase.Prozug
        val reserve by rohstoffReserve
        val plan by prozugPlan
        var zeitwert: BotHolzZeitwert?=null
        fun kaufGrund(grund: String)=grund+(zeitwert?.let { " Gepruefter frueher Abbaubau: ${it.vorteil} Geldvorsprung bei gleichem Endbestand (Vorschau)." } ?: "")
        fun vorrat(r: Rohstoff) = p.rohstoffe.getOrDefault(r, 0)
        fun baustoffKaufBezahlbar(ware: Map<Rohstoff,Int>,kosten: Geld): Boolean {
            if(kosten<=Geld.NULL || ware.isEmpty() || ware.keys.any { it !in setOf(Rohstoff.HOLZ,Rohstoff.ZIEGEL,Rohstoff.STAHL) }) return true
            val puffer=importPuffer.value
            if(puffer==Geld.NULL) return true
            var rest=Geld.NULL
            for(r in listOf(Rohstoff.HOLZ,Rohstoff.ZIEGEL,Rohstoff.STAHL)) {
                val nachschub=produktionsDeckung.value.getOrDefault(r,0)+(if(r==Rohstoff.HOLZ) holzNachschub.value else 0)
                val fehlt=(reserve.getOrDefault(r,0)-vorrat(r)-ware.getOrDefault(r,0)-nachschub).coerceAtLeast(0)
                if(fehlt==0) continue
                if(MarktAuswertung.aktuellerPreis(s,r)==null)
                    return p.geldkonto-kosten>=geldReserve.value+puffer
                rest+=AussenhandelsAuswertung.gesamtpreis(s,p.id,r,1,AussenhandelsArt.IMPORT)*fehlt
            }
            if(p.geldkonto-kosten>=geldReserve.value+puffer+rest) return true
            // Der bereits durchgespielte fruehe Rohstoffbau kann seine eigenen
            // Importkosten senken. Nur diesen nachgewiesenen Bau beruecksichtigen.
            val frueher=holzKaufVorziehen(a) ?: return false
            return p.geldkonto-kosten>=geldReserve.value+frueher.importPufferNachBau
        }
        fun vorgezogenerHolzkauf(ware: Map<Rohstoff,Int>,zahlung: Geld): Boolean {
            val karte=s.karte ?: return false
            if(ware.keys!=setOf(Rohstoff.HOLZ) || zahlung<=Geld.NULL ||
                s.marktpreise[Rohstoff.HOLZ]?.let { it>Geld.NULL }!=true ||
                !KartenAuswertung.kannAussenhandelBetreiben(karte,p.id,s.konflikte)) return false
            val fehlt=(reserve.getOrDefault(Rohstoff.HOLZ,0)-vorrat(Rohstoff.HOLZ)).coerceAtLeast(0)
            val aufschieben=fehlt>0 && holzNachschub.value>=fehlt && zahlung>AussenhandelsAuswertung.gesamtpreis(
                s,p.id,Rohstoff.HOLZ,ware.getValue(Rohstoff.HOLZ),AussenhandelsArt.EXPORT)
            if(aufschieben) zeitwert=holzKaufVorziehen(a)
            return aufschieben && zeitwert==null
        }
        val reinerTausch = when(a) {
            is SpielAktion.HandelsangebotErstellen -> a.angeboteneRohstoffe.isNotEmpty() && a.geforderteRohstoffe.isNotEmpty() &&
                a.angebotenerGeldbetrag==Geld.NULL && a.geforderterGeldbetrag==Geld.NULL
            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.let {
                it.angeboteneRohstoffe.isNotEmpty() && it.geforderteRohstoffe.isNotEmpty() && it.angebotenerGeldbetrag==Geld.NULL && it.geforderterGeldbetrag==Geld.NULL }
            else -> false
        }
        val zahlenderPartner=when(a) {
            is SpielAktion.HandelsangebotErstellen -> a.empfaenger?.takeIf { a.angeboteneRohstoffe.isNotEmpty() &&
                a.geforderteRohstoffe.isEmpty() && a.angebotenerGeldbetrag==Geld.NULL && a.geforderterGeldbetrag>Geld.NULL }
            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.let { angebot ->
                angebot.anbieter.takeIf { angebot.angeboteneRohstoffe.isEmpty() && angebot.geforderteRohstoffe.isNotEmpty() &&
                    angebot.geforderterGeldbetrag==Geld.NULL && angebot.angebotenerGeldbetrag>Geld.NULL } }
            else -> null
        }
        fun preis(r: Rohstoff, q: Int) = if(reinerTausch) BotPreisAuswertung.tauschGesamtwert(s,r,q)
            else BotPreisAuswertung.fairerGesamtpreis(s,p.id,r,q)
                ?: zahlenderPartner?.let { BotPreisAuswertung.fairerGesamtpreis(s,it,r,q) }
        fun sicher(a: SpielAktion, rohstoffTausch: Boolean = false): Boolean {
            val neu = StandardSpielEngine(automatischenProzugBeginnen = false).anwenden(s, a).getOrNull()?.zustand ?: return false
            val nachher = neu.spieler.single { it.id == p.id }
            val geschuetzt = when {
                a is SpielAktion.VerarbeitungAusfuehren -> grundReserve.value
                rohstoffTausch -> mitProduktionsBedarf(neu,p.id,grundReserve.value)
                else -> reserve
            }
            val akut=prozug && a is SpielAktion.HandelsangebotAnnehmen && s.handelsAngebote.single { it.id==a.angebot }
                .angeboteneRohstoffe.keys.any { plan?.fehlendeRohstoffe?.getOrDefault(it,0)?.let { q -> q>0 }==true }
            val mindest=if(nachher.geldkonto<p.geldkonto && !akut) geldReserve.value else minOf(p.geldkonto,pflichtGeld(s,p.id))
            return geschuetzt.all { (r, q) -> nachher.rohstoffe.getOrDefault(r, 0) >= minOf(q, vorrat(r)) } &&
                nachher.geldkonto >= mindest
        }
        when (a) {
            is SpielAktion.ProzugBeginnen -> return 10000 to "Versorgung und fällige Zahlungen feststellen."
            is SpielAktion.VerwaltungsstandortVersorgen -> return 9500 to "Versorgungspflicht dieses Standorts erfüllen."
            is SpielAktion.VerbindlichkeitBegleichen -> return 9400 to "Eine fällige Verbindlichkeit begleichen."
            is SpielAktion.ProzugAbschliessen -> return 7000 to "Alle Pflichten sind erfüllt."
            is SpielAktion.ProzugVarianteAnwenden -> return null // Schrittweise planen und nach jeder Änderung neu prüfen.
            is SpielAktion.VerarbeitungAusfuehren -> {
                val fehlend = plan?.fehlendeRohstoffe.orEmpty()
                val ertragsarten = if (prozug) {
                    plan?.produktionsStandorte?.find { it.standort.feld == a.feld }?.ertragJeLauf.orEmpty().keys
                } else {
                    val anlage = s.karte?.belegung?.felderNachPosition?.get(a.feld)?.anlage as? FeldAnlage.Wirtschaftsregion
                    anlage?.bauteil?.ertrag.orEmpty().keys
                }
                val verwaltung=zug?.prozug?.verwaltungsVerpflichtungen.orEmpty().flatMap { it.bedarf.entries }
                    .groupBy({it.key},{it.value}).mapValues { it.value.sum() }
                val benoetigt=ertragsarten.any { r -> vorrat(r)<produktionsVorratsZiel(r,verwaltung,grundReserve.value) }
                if (benoetigt && sicher(a)) return 8500 to "Verarbeitung für einen begrenzten Vorrat mit verfügbaren Einsatzstoffen ausführen."
                if (ertragsarten.any { it in fehlend }) return 9600 to "Verarbeitung deckt noch offene Versorgung."
                return null
            }
            is SpielAktion.HandelsangebotAnnehmen -> {
                val angebot = s.handelsAngebote.single { it.id == a.angebot }
                if(angebot.geforderteRohstoffe.isEmpty() && vorgezogenerHolzkauf(angebot.angeboteneRohstoffe,
                    angebot.geforderterGeldbetrag-angebot.angebotenerGeldbetrag)) return null
                if (!sicher(a, angebot.angeboteneRohstoffe.isNotEmpty() && angebot.geforderteRohstoffe.isNotEmpty())) return null
                val gekauft = angebot.angeboteneRohstoffe
                val verkauft = angebot.geforderteRohstoffe
                if(!baustoffKaufBezahlbar(gekauft,angebot.geforderterGeldbetrag-angebot.angebotenerGeldbetrag)) return null
                var wert = Geld.NULL
                for ((r, q) in gekauft) {
                    // Ein günstiger Preis ist ohne vorgesehenen Einsatz kein Nutzen.
                    // Überschüsse in einem Paket dürfen mitkommen, rechtfertigen aber
                    // weder Geld noch den Verkauf eigener Rohstoffe.
                    // Für bereits fällige Versorgung bleibt ein nur als Ganzes
                    // verfügbares Paket bis zu seinem bisherigen Preislimit möglich.
                    val akutBenoetigt = prozug && plan?.fehlendeRohstoffe?.getOrDefault(r, 0)?.let { it > 0 } == true
                    val bewertet = if (akutBenoetigt) q else minOf(q, (reserve.getOrDefault(r, 0) - vorrat(r)).coerceAtLeast(0))
                    if (bewertet == 0) continue
                    var limit = preis(r, bewertet) ?: return null
                    val karte = s.karte
                    if (karte != null && KartenAuswertung.kannAussenhandelBetreiben(karte, p.id, s.konflikte) && r in s.marktpreise) {
                        limit = AussenhandelsAuswertung.gesamtpreis(s, p.id, r, bewertet, AussenhandelsArt.IMPORT)
                    }
                    if (eigen && zug?.phase == ZugPhase.Prozug) {
                        plan?.produktionsStandorte.orEmpty().filter {
                            it.ertragJeLauf.getOrDefault(r, 0) * it.mitBestandMoeglicheLaeufe >= bewertet
                        }.forEach { anlage ->
                            val proLauf = anlage.ertragJeLauf.getValue(r)
                            val laeufe = (bewertet + proLauf - 1) / proLauf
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
                val akut=prozug && gekauft.keys.any { plan?.fehlendeRohstoffe?.getOrDefault(it,0)?.let { q -> q>0 }==true }
                val finanzierung=prozug && gekauft.isEmpty() && verkauft.isNotEmpty() &&
                    angebot.angebotenerGeldbetrag>angebot.geforderterGeldbetrag && p.geldkonto<geldReserve.value
                return (if(akut || finanzierung) 9200 else 8200) to kaufGrund("Das Angebot passt zum Bedarf und ist gegenüber verfügbaren Alternativen günstig.")
            }
            is SpielAktion.AnleihenangebotAnnehmen -> {
                val angebot = s.anleihenAngebote.single { it.id == a.angebot }
                val anleihe = s.anleihen[angebot.anleihe] ?: return null
                if (anleihe.emittent in s.ausgeschiedeneSpieler || anleihe.emittent == p.id || angebot.preis > anleihe.nennwert || !sicher(a)) return null
                if (p.geldkonto - angebot.preis < geldReserve.value + Geld.mark(10)) return null
                return 510 to "Eine gedeckte Forderung unter ihrem Nennwert erwerben und Liquidität erhalten."
            }
            is SpielAktion.AnleihenangebotAblehnen -> return 40 to "Die Forderung passt nicht zu meiner Liquiditätsreserve."
            is SpielAktion.WaffenstillstandAnbieten -> {
                if (p.botProfil != BotProfil.AGGRESSIV) return 520 to "Eine friedliche Beendigung des Konflikts anbieten."
                return null
            }
            is SpielAktion.HandelsangebotAblehnen -> return 50 to "Das Angebot erfüllt meine Bedarfs- und Preisbedingungen nicht."
            is SpielAktion.HandelsangebotErstellen -> {
                if(a.angeboteneRohstoffe.isEmpty() && a.geforderterGeldbetrag==Geld.NULL &&
                    vorgezogenerHolzkauf(a.geforderteRohstoffe,a.angebotenerGeldbetrag)) return null
                if (a.angeboteneRohstoffe.any { (r, q) -> vorrat(r) - q < reserve.getOrDefault(r, 0) }) return null
                if (s.handelsAngebote.any { it.anbieter == p.id && it.status == HandelsAngebotStatus.OFFEN &&
                    (it.angeboteneRohstoffe.keys.intersect(a.angeboteneRohstoffe.keys).isNotEmpty() ||
                        it.geforderteRohstoffe.keys.intersect(a.geforderteRohstoffe.keys).isNotEmpty() &&
                            (!reinerTausch || it.angeboteneRohstoffe.isNotEmpty())) }) return null
                if (a.geforderteRohstoffe.isNotEmpty()) {
                    if(!baustoffKaufBezahlbar(a.geforderteRohstoffe,a.angebotenerGeldbetrag-a.geforderterGeldbetrag)) return null
                    val akut=prozug && a.geforderteRohstoffe.keys.any { plan?.fehlendeRohstoffe?.getOrDefault(it,0)?.let { q -> q>0 }==true }
                    if (a.angebotenerGeldbetrag>Geld.NULL && a.angebotenerGeldbetrag > p.geldkonto -
                        (if(akut) pflichtGeld(s,p.id) else geldReserve.value)) return null
                    if (a.geforderteRohstoffe.any { (r, _) -> vorrat(r) >= reserve.getOrDefault(r, 0) }) return null
                    if(reinerTausch) {
                        if(a.geforderteRohstoffe.any { (r,q) -> q>reserve.getOrDefault(r,0)-vorrat(r) }) return null
                        var abgabe=Geld.NULL; var nutzen=Geld.NULL
                        for((r,q) in a.angeboteneRohstoffe) abgabe+=preis(r,q) ?: return null
                        for((r,q) in a.geforderteRohstoffe) nutzen+=preis(r,q) ?: return null
                        if(abgabe>nutzen) return null
                        val akut=prozug && a.geforderteRohstoffe.keys.any { plan?.fehlendeRohstoffe?.getOrDefault(it,0)?.let { q -> q>0 }==true }
                        return (if(akut) 9050 else 5900+minOf(50,a.geforderteRohstoffe.values.sum())) to
                            "Eigenen Überschuss ohne Geld gegen tatsächlich benötigte Rohstoffe tauschen."
                    }
                    val akuterGeldkauf=akut && a.angeboteneRohstoffe.isEmpty() && a.angebotenerGeldbetrag>Geld.NULL &&
                        a.geforderterGeldbetrag==Geld.NULL && a.geforderteRohstoffe.all { (r,q) -> q<=(plan?.fehlendeRohstoffe?.getOrDefault(r,0) ?: 0) }
                    if(akuterGeldkauf) return 9050+minOf(20,a.geforderteRohstoffe.values.sum()) to
                        "Aktuell fehlende Versorgung gegen Geld anfragen, bevor Insolvenz festgestellt wird."
                    val paket=if(s.spieler.any { it.id==a.empfaenger && it.steuerung==SpielerSteuerung.BOT } &&
                        a.geforderteRohstoffe.all { (r,q) -> q<=reserve.getOrDefault(r,0)-vorrat(r) })
                        a.geforderteRohstoffe.values.sum().takeIf { it>1 }?.coerceAtMost(50) ?: 0 else 0
                    return 5800+paket to kaufGrund("Bedarf zu einem berechneten Preis ausschreiben.")
                }
                val empfaenger = s.spieler.filter { it.id != p.id && it.id !in s.ausgeschiedeneSpieler &&
                    (a.empfaenger == null || it.id == a.empfaenger) }
                if (a.angeboteneRohstoffe.isNotEmpty() && empfaenger.none { ziel ->
                    ziel.steuerung != SpielerSteuerung.BOT || a.angeboteneRohstoffe.keys.any { r ->
                        handelsBedarf.getOrPut(ziel.id) {
                            val grund = grundReserve(s,ziel.id)
                            val zielReserve = mitProduktionsBedarf(s,ziel.id,grund)
                            val deckung = bevorrateterProduktionsErtrag(s,ziel.id,grund)
                            zielReserve.mapValues { (ware,q) -> (q-ziel.rohstoffe.getOrDefault(ware,0)-deckung.getOrDefault(ware,0)).coerceAtLeast(0) }
                        }.getOrDefault(r,0)>0
                    }
                }) return null
                val paket=empfaenger.singleOrNull()?.takeIf { it.steuerung==SpielerSteuerung.BOT && a.empfaenger!=null }?.let { ziel ->
                    val zielBedarf=handelsBedarf[ziel.id].orEmpty()
                    if(a.angeboteneRohstoffe.all { (r,q) -> q<=zielBedarf.getOrDefault(r,0) })
                        a.angeboteneRohstoffe.values.sum().takeIf { it>1 }?.coerceAtMost(50) ?: 0 else 0
                } ?: 0
                val finanzierung=a.angeboteneRohstoffe.isNotEmpty() && a.geforderterGeldbetrag>a.angebotenerGeldbetrag && p.geldkonto<geldReserve.value
                if(finanzierung) return 9100+paket to "Waren zur Finanzierung bekannter Zahlungen anbieten, bevor Insolvenz festgestellt wird."
                return (if (prozug) 6000+paket else 500+paket) to "Überschuss zum berechneten Preis anbieten."
            }
            is SpielAktion.MitAuslandHandeln -> {
                val fehlt = plan?.takeIf { it.spieler == p.id }?.fehlendeRohstoffe.orEmpty()
                if (a.art == AussenhandelsArt.IMPORT && fehlt.getOrDefault(a.rohstoff, 0) > 0 && p.geldkonto - a.preis >= pflichtGeld(s, p.id))
                    return 8100 to "Fehlenden Versorgungsrohstoff über einen freien Hafen einkaufen."
                if (a.art == AussenhandelsArt.IMPORT) {
                    if(!baustoffKaufBezahlbar(mapOf(a.rohstoff to a.menge),a.preis)) return null
                    val benoetigt = (reserve.getOrDefault(a.rohstoff,0)-vorrat(a.rohstoff)).coerceAtLeast(0)
                    // Eine freiwillige Baureserve nicht mit teurem Importholz
                    // fuellen, wenn der naechste echte eigene Prozug sie deckt.
                    if(a.rohstoff==Rohstoff.HOLZ && benoetigt>0 && s.karte!=null &&
                        holzNachschub.value>=benoetigt) {
                        zeitwert=holzKaufVorziehen(a)
                        if(zeitwert==null) return null
                    }
                    if (benoetigt>0 && a.menge <= benoetigt-produktionsDeckung.value.getOrDefault(a.rohstoff,0) && sicher(a))
                        return 8050 to kaufGrund("Berechnete Rohstoffreserve über einen freien Hafen ergänzen.")
                }
                if (a.art == AussenhandelsArt.EXPORT && vorrat(a.rohstoff) - a.menge >= reserve.getOrDefault(a.rohstoff, 0) &&
                    (pflichtGeld(s, p.id) > p.geldkonto || fehlt.isNotEmpty())) return 8000 to "Überschuss zur Finanzierung der Pflichten exportieren."
                return null
            }
            is SpielAktion.AnleiheEmittieren, is SpielAktion.AnleiheAufstocken -> {
                if (prozug && plan?.kannErfolgreichAbschliessen == false)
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
                val weg = militaerSuchen.getOrPut(gegner) { BotMilitaerPlaner.Suche(s, p.id, gegner) }.zielWeg(bewegt)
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

    /** Geld fuer fehlende Verwaltungsimporte zweier eigener Folgezyklen bei
     * heutigen Preisen. Kein Verkaufserloes und keine kuenftigen Bauten angenommen. */
    internal fun bauImportGeldPuffer(s: SpielZustand,id: SpielerId): Geld {
        val k=s.karte ?: return Geld.NULL
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || id in s.ausgeschiedeneSpieler ||
            !KartenAuswertung.kannAussenhandelBetreiben(k,id,s.konflikte)) return Geld.NULL
        val bedarf=KartenAuswertung.verwaltungsStandorte(k,id).flatMap { it.bedarf.entries }
            .groupBy({it.key},{it.value}).mapValues { it.value.sum().toLong() }
        val abbau=KartenAuswertung.abbauErtrag(k,id,s.konflikte)
        val jetzt=s.zugStatus?.takeIf { it.spieler==id && it.phase==ZugPhase.Prozug }?.prozug?.let { zug ->
            zug.verwaltungsVerpflichtungen.filter { it.id !in zug.versorgteStandorte }.flatMap { it.bedarf.entries }
                .groupBy({it.key},{it.value}).mapValues { it.value.sum().toLong() }
        }.orEmpty()
        val bestand=s.spieler.single { it.id==id }.rohstoffe
        var geld=Geld.NULL
        for(r in bedarf.keys+jetzt.keys) {
            val q=(2L*(bedarf.getOrDefault(r,0)-abbau.getOrDefault(r,0)).coerceAtLeast(0)+
                jetzt.getOrDefault(r,0)-bestand.getOrDefault(r,0)).coerceIn(0,Int.MAX_VALUE.toLong()).toInt()
            if(q==0) continue
            if(MarktAuswertung.aktuellerPreis(s,r)==null) return Geld.NULL
            // Die normale Policy kauft auch einzeln. Jede Einheit wird dabei
            // auf Cent aufgerundet; ein Sammelpreis kann zu niedrig sein.
            geld+=AussenhandelsAuswertung.gesamtpreis(s,id,r,1,AussenhandelsArt.IMPORT)*q
        }
        return geld
    }

    /** Laufende offene Zahlungen plus bekannte Fälligkeit beim nächsten eigenen Zug. */
    internal fun freiwilligeGeldReserve(s: SpielZustand,id: SpielerId): Geld {
        val aktuell=pflichtGeld(s,id)
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || s.anleihen.values.none { it.emittent==id } || s.rundenzähler==Int.MAX_VALUE) return aktuell
        val aktiv=s.spieler.indexOfFirst { it.id==s.aktiverSpieler }
        val eigen=s.spieler.indexOfFirst { it.id==id }
        if(aktiv<0 || eigen<0 || id in s.ausgeschiedeneSpieler) return aktuell
        val runde=if(eigen>aktiv) s.rundenzähler else s.rundenzähler+1
        val naechste=AnleihenAuswertung.faelligeVerbindlichkeiten(s.copy(rundenzähler=runde),id,0L)
            .fold(Geld.NULL) { summe,pflicht -> summe+pflicht.betrag }
        return aktuell+naechste
    }

    internal fun pflichtGeld(s: SpielZustand, id: SpielerId): Geld = s.zugStatus?.takeIf { it.spieler == id }?.prozug?.let { p ->
        p.verbindlichkeiten.filter { it.id !in p.beglicheneVerbindlichkeiten }.fold(Geld.NULL) { a, v -> a + v.betrag }
    } ?: Geld.NULL
}
