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
        val vorgelegt = if (zustand.einzelzug) zustand.handelsAngebote.filter { angebot ->
            angebot.anbieter == id && angebot.erstelltInZug == zustand.zugStatus?.zugId &&
                zustand.spieler.any { it.id == angebot.empfaenger && it.steuerung == SpielerSteuerung.MENSCH }
        } else emptyList()
        val geldReserve = lazy(LazyThreadSafetyMode.NONE) { freiwilligeGeldReserve(zustand,id) }
        // Nach der ersten Direktanfrage weitere unbepreiste Waren ohne Dialog anbieten.
        val oeffentlich = if (zustand.mk3 && zustand.aktiverSpieler == id &&
            vorgelegt.any { it.angeboteneRohstoffe.isNotEmpty() && it.geforderteRohstoffe.isEmpty() }) {
            val engine = StandardSpielEngine(false)
            aktionen.filterIsInstance<SpielAktion.HandelsangebotErstellen>().mapNotNull { a ->
                val r = a.angeboteneRohstoffe.keys.singleOrNull() ?: return@mapNotNull null
                if (a.angeboteneRohstoffe[r] != 1 || a.geforderteRohstoffe.isNotEmpty() ||
                    a.geforderterGeldbetrag <= Geld.NULL || !zustand.ohnePreis(r) ||
                    vorgelegt.none { it.empfaenger == a.empfaenger } ||
                    zustand.handelsAngebote.any { it.anbieter == id && it.erstelltInRunde == zustand.rundenzähler &&
                        r in it.angeboteneRohstoffe }) return@mapNotNull null
                a.copy(empfaenger = null)
            }.distinct().filter { engine.pruefe(zustand, it).isSuccess }
        } else emptyList()
        val kandidaten = (aktionen + oeffentlich).filter { a ->
            AktionsAuswertung.aktionsSchluessel(a) !in ausgeschlossen && a !in abgelehnt &&
                (a !is SpielAktion.HandelsangebotErstellen || a.gegenangebotZu != null || vorgelegt.none {
                    it.empfaenger == a.empfaenger && (
                        // Keine Mengen- oder Preisvarianten im selben Zug nachschieben.
                        it.angeboteneRohstoffe.keys == a.angeboteneRohstoffe.keys &&
                            it.geforderteRohstoffe.keys == a.geforderteRohstoffe.keys ||
                        // Nur für fällige Zahlungen weitere Verkäufe anstoßen.
                        a.geforderteRohstoffe.isEmpty() && it.geforderteRohstoffe.isEmpty() &&
                            spieler.geldkonto >= geldReserve.value)
                })
        }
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
        val expansion by lazy(LazyThreadSafetyMode.NONE) { expansionsziel(zustand, spieler) }
        val grundReserve = lazy(LazyThreadSafetyMode.NONE) { planReserve(zustand, id, expansion) }
        val rohstoffReserve = lazy(LazyThreadSafetyMode.NONE) { mitProduktionsBedarf(zustand, id, grundReserve.value) }
        val produktionsDeckung = lazy(LazyThreadSafetyMode.NONE) { bevorrateterProduktionsErtrag(zustand,id,grundReserve.value) }
        val prozugPlan = lazy(LazyThreadSafetyMode.NONE) { ProzugAuswertung.plan(zustand, false) }
        val importPuffer = lazy(LazyThreadSafetyMode.NONE) { bauImportGeldPuffer(zustand,id) }
        val holzNachschub = lazy(LazyThreadSafetyMode.NONE) { bau?.sichererHolzNachschub() ?: 0 }
        val militaerSuchen = mutableMapOf<Set<SpielerId>, BotMilitaerPlaner.Suche>()
        val handelsBedarf = mutableMapOf<SpielerId,Map<Rohstoff,Int>>()
        // Die mehrphasige Vorschau des Industrieplaners benötigt separate Prozüge.
        val industrie by lazy(LazyThreadSafetyMode.NONE) {
            BotIndustrieStartPlaner().planen(zustand,id,kandidaten)
        }
        val ziel = if (zustand.aktiverSpieler == id && SpielAktion.ZugBeenden in kandidaten) expansion else null
        val frei = zustand.frei(id)
        val baureif = ziel != null && ziel.reserve.all { (r, q) -> frei.rohstoffe.getOrDefault(r, 0) >= q }
        val kredit = if (!baureif && kandidaten.any { it is SpielAktion.AnleiheEmittieren })
            ziel?.kredit(zustand, spieler, kandidaten, geldReserve.value + importPuffer.value, rohstoffReserve.value) else null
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
            val ausbau = when {
                baureif && a == ziel.ersteAktion -> 6950 to "Weiteren Standort gegen Belagerung sichern. Strecke, Baustoffe und Versorgung sind gedeckt."
                a == kredit -> 6900 to "Ausbauimporte finanzieren. Die Inflation liegt deutlich über dem Kreditzins."
                else -> null
            }
            listOfNotNull(normal,ausbau,industrie?.takeIf { it.first==a }?.second).maxByOrNull { it.first }
                ?.let { (punkte, grund) -> Triple(a, punkte, grund) }
        }.sortedWith(compareByDescending<Triple<SpielAktion, Int, String>> { it.second }
            .thenBy { AktionsAuswertung.aktionsSchluessel(it.first) })
        // Eine abgelehnte Direktanfrage darf einmal auf dem offenen Markt erscheinen.
        // Andere passende direkte Partner haben weiterhin Vorrang.
        val markt = if (zustand.mk3 && zustand.aktiverSpieler == id && abgelehnt.isNotEmpty())
            abgelehnt.asSequence().filter { it.empfaenger != null }
                .map { it.copy(empfaenger = null) }.distinct()
                .filter { a -> !a.angebotenerGeldbetrag.istNull() || !a.geforderterGeldbetrag.istNull() }
                .filter { a -> zustand.handelsAngebote.none {
                    it.anbieter == id && it.erstelltInRunde == zustand.rundenzähler &&
                        (it.empfaenger == null || it.status == HandelsAngebotStatus.ANGENOMMEN ||
                            it.status == HandelsAngebotStatus.OFFEN) &&
                        it.angeboteneRohstoffe == a.angeboteneRohstoffe && it.geforderteRohstoffe == a.geforderteRohstoffe
                } }
                .firstOrNull { a -> StandardSpielEngine(false).pruefe(zustand, a).isSuccess &&
                    (a.angebotenerGeldbetrag.istNull() || zustand.frei(id).geld - a.angebotenerGeldbetrag >= geldReserve.value) &&
                    a.angeboteneRohstoffe.all { (r, q) ->
                        zustand.frei(id).rohstoffe.getOrDefault(r, 0) - q >= rohstoffReserve.value.getOrDefault(r, 0) } &&
                    a.geforderteRohstoffe.all { (r, q) ->
                        val fehlt = rohstoffReserve.value.getOrDefault(r, 0) - zustand.frei(id).rohstoffe.getOrDefault(r, 0)
                        fehlt > 0 && (!zustand.einzelzug || q <= fehlt)
                    }
                } else null
        for((aktion,_,grund) in bewertet) {
            if (aktion == SpielAktion.ZugBeenden && markt != null)
                return BotEntscheidung(markt, "Nach der Direktanfrage am Marktplatz anbieten.")
            // Freie Entwürfe erlauben ungedeckte Zwischenschritte. Einen zu teuren Bau
            // überspringen, damit ein bezahlbarer Kauf oder ein anderer Bau zum Zug kommt.
            if (zustand.entwurf?.spieler == id && (aktion is SpielAktion.AnlageErrichten ||
                aktion is SpielAktion.SchieneBauen || aktion is SpielAktion.EckGebaeudeBauen ||
                aktion is SpielAktion.EckGebaeudeAufwerten)) {
                val danach = StandardSpielEngine(false).anwenden(zustand, aktion).getOrNull()?.zustand?.frei(id) ?: continue
                if (danach.geld.istNegativ() || danach.rohstoffe.values.any { it < 0 }) continue
            }
            if(aktion is SpielAktion.HandelsangebotErstellen && !BotHandelsVorschau.wirdAngenommen(zustand,aktion,this)) continue
            // Die Prioritaet bestimmt, ob jetzt beschafft wird. Fuer denselben
            // nachgewiesenen Bau entscheidet danach der reale Geldvorsprung,
            // nicht der Aktionstyp (Annahme, Anfrage oder Auslandsimport).
            if(zustand.aktiverSpieler==id && zustand.zugStatus?.phase!=ZugPhase.Prozug &&
                spieler.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)==BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.BRETTER)-1 &&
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

    fun reserve(s: SpielZustand, id: SpielerId): Map<Rohstoff, Int> = mitProduktionsBedarf(s,id,planReserve(s,id))

    internal fun grundReserve(s: SpielZustand, id: SpielerId) = planReserve(s, id, null)

    internal fun planReserve(s: SpielZustand, id: SpielerId,
        ziel: BotExpansion? = expansionsziel(s, s.spieler.single { it.id == id })): Map<Rohstoff, Int> {
        val standorte = s.karte?.let { KartenAuswertung.verwaltungsStandorte(it, id) }.orEmpty()
        val eigen = if (s.einzelzug) WirtschaftsAuswertung.versorgungsErtragNachStandort(s, id)
            else s.karte?.let { KartenAuswertung.abbauErtragNachVerwaltungsstandort(it,id,s.konflikte) }.orEmpty()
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
        if(importFehlt.isNotEmpty() && AussenhandelsAuswertung.hafenpunkte(s,id) > 0 &&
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
        val baukosten=BauteilTyp.VIEHHOF.kosten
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
        // Im Einzelzug sind die laufenden Fixkosten schon in der Vorschau gebucht.
        // Bis zu drei weitere ungedeckte Zyklen vor Verkauf und Verbrauch schützen.
        // Nur vorhandene Vorräte binden, keinen spekulativen Kaufbedarf erzeugen.
        val industrieVorrat = if (s.einzelzug) naechste.mapValues { (r, q) ->
            minOf(spieler.rohstoffe.getOrDefault(r, 0).coerceAtLeast(0), 3 * q)
        } else BotIndustrieStartPlaner().versorgungsReserve(s,id)
        val ausbau = ziel?.reserve.orEmpty()
        return (naechste.keys + jetzt.keys + aufbau.keys + industrieVorrat.keys + ausbau.keys).associateWith {
            maxOf(ausbau.getOrDefault(it, 0), industrieVorrat.getOrDefault(it,0),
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
            if(kosten<=Geld.NULL || ware.isEmpty() || ware.keys.any { it !in setOf(Rohstoff.BRETTER,Rohstoff.ZIEGEL,Rohstoff.STAHL) }) return true
            val puffer=importPuffer.value
            if(puffer==Geld.NULL) return true
            var rest=Geld.NULL
            for(r in listOf(Rohstoff.BRETTER,Rohstoff.ZIEGEL,Rohstoff.STAHL)) {
                val nachschub=produktionsDeckung.value.getOrDefault(r,0)+(if(r==Rohstoff.BRETTER) holzNachschub.value else 0)
                val fehlt=(reserve.getOrDefault(r,0)-vorrat(r)-ware.getOrDefault(r,0)-nachschub).coerceAtLeast(0)
                if(fehlt==0) continue
                if(MarktAuswertung.aktuellerPreis(s,r)==null)
                    return p.geldkonto-kosten>=geldReserve.value+puffer
                // Der gerade bewertete Import erhöht bereits den Preis des Restbedarfs.
                val kauf = (a as? SpielAktion.MitAuslandHandeln)?.takeIf {
                    it.art == AussenhandelsArt.IMPORT && it.rohstoff == r
                }
                rest += AussenhandelsAuswertung.gesamtpreis(s, p.id, r,
                    Math.addExact(fehlt, kauf?.menge ?: 0), AussenhandelsArt.IMPORT) - (kauf?.preis ?: Geld.NULL)
            }
            if(p.geldkonto-kosten>=geldReserve.value+puffer+rest) return true
            // Der bereits durchgespielte fruehe Rohstoffbau kann seine eigenen
            // Importkosten senken. Nur diesen nachgewiesenen Bau beruecksichtigen.
            val frueher=holzKaufVorziehen(a) ?: return false
            return p.geldkonto-kosten>=geldReserve.value+frueher.importPufferNachBau
        }
        fun vorgezogenerBretterkauf(ware: Map<Rohstoff,Int>,zahlung: Geld): Boolean {
            if(ware.keys!=setOf(Rohstoff.BRETTER) || zahlung<=Geld.NULL ||
                s.marktpreise[Rohstoff.BRETTER]?.let { it>Geld.NULL }!=true ||
                AussenhandelsAuswertung.hafenpunkte(s,p.id) == 0) return false
            val fehlt=(reserve.getOrDefault(Rohstoff.BRETTER,0)-vorrat(Rohstoff.BRETTER)).coerceAtLeast(0)
            val aufschieben=fehlt>0 && holzNachschub.value>=fehlt && zahlung>AussenhandelsAuswertung.gesamtpreis(
                s,p.id,Rohstoff.BRETTER,ware.getValue(Rohstoff.BRETTER),AussenhandelsArt.EXPORT)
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
            if (s.entwurf?.spieler == p.id && (a is SpielAktion.MitAuslandHandeln ||
                    a is SpielAktion.VerarbeitungAusfuehren) && LagerAuswertung.ueberschuesse(neu, p.id).isNotEmpty())
                return false
            val nachher = neu.spieler.single { it.id == p.id }
            val geschuetzt = when {
                a is SpielAktion.VerarbeitungAusfuehren -> grundReserve.value
                rohstoffTausch -> mitProduktionsBedarf(neu,p.id,grundReserve.value)
                else -> reserve
            }
            val akut=prozug && a is SpielAktion.HandelsangebotAnnehmen && s.handelsAngebote.single { it.id==a.angebot }
                .angeboteneRohstoffe.keys.any { plan?.fehlendeRohstoffe?.getOrDefault(it,0)?.let { q -> q>0 }==true }
            val mindest=if(nachher.geldkonto<p.geldkonto && !akut) geldReserve.value else minOf(p.geldkonto,pflichtGeld(s,p.id))
            val frei = if (s.einzelzug) neu.frei(p.id).rohstoffe else nachher.rohstoffe
            return geschuetzt.all { (r, q) -> frei.getOrDefault(r, 0) >= minOf(q, vorrat(r)) } &&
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
                // Das eigene, gerade ersetzte Angebot ist eine verbindliche Preisreferenz.
                // Eine private Neuschätzung darf eine reine Verbesserung nicht entwerten.
                val alt = angebot.gegenangebotZu?.let { bezug -> s.handelsAngebote.find { it.id == bezug } }
                if (alt != null && alt.anbieter == p.id && alt.empfaenger == angebot.anbieter &&
                    alt.erstelltInZug == angebot.erstelltInZug && alt.status == HandelsAngebotStatus.ABGELEHNT &&
                    alt.angeboteneRohstoffe == angebot.geforderteRohstoffe &&
                    alt.geforderteRohstoffe == angebot.angeboteneRohstoffe &&
                    angebot.angebotenerGeldbetrag >= alt.geforderterGeldbetrag &&
                    angebot.geforderterGeldbetrag <= alt.angebotenerGeldbetrag && sicher(a))
                    return 8300 to "Gleiche Waren zu mindestens den eigenen Konditionen."
                if(angebot.geforderteRohstoffe.isEmpty() && vorgezogenerBretterkauf(angebot.angeboteneRohstoffe,
                    angebot.geforderterGeldbetrag-angebot.angebotenerGeldbetrag)) return null
                if (!sicher(a, angebot.angeboteneRohstoffe.isNotEmpty() && angebot.geforderteRohstoffe.isNotEmpty())) return null
                val gekauft = angebot.angeboteneRohstoffe
                val verkauft = angebot.geforderteRohstoffe
                if(!baustoffKaufBezahlbar(gekauft,angebot.geforderterGeldbetrag-angebot.angebotenerGeldbetrag)) return null
                val probeWare = gekauft.keys.singleOrNull()
                if (probeWare != null && gekauft[probeWare] == 1 && verkauft.isEmpty() &&
                    angebot.angebotenerGeldbetrag.istNull() && angebot.geforderterGeldbetrag > Geld.NULL &&
                    s.spieler.any { it.id == angebot.anbieter && it.steuerung == SpielerSteuerung.BOT } &&
                    s.ohnePreis(probeWare) && vorrat(probeWare) == 0 &&
                    angebot.geforderterGeldbetrag <= (s.frei(p.id).geld - geldReserve.value - importPuffer.value).geteiltDurch(20) &&
                    preis(probeWare, 1)?.let { angebot.geforderterGeldbetrag * 10 <= it * 11 } == true)
                    return 750 to "Eine günstige Einheit als Vorrat kaufen und den ersten Marktpreis ermöglichen."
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
                if (s.mk3 && !Vertragszeichen.gueltig(angebot.verkaeuferZeichen)) return null
                val annahme = if (angebot.verkaeuferZeichen.isBlank()) a else a.copy(kaeuferZeichen = p.botZeichen())
                if (anleihe.emittent in s.ausgeschiedeneSpieler || anleihe.emittent == p.id ||
                    angebot.preis > anleihe.nennwert || !sicher(annahme)) return null
                if (angebot.preis > anleiheBudget(s, p)) return null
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
                    vorgezogenerBretterkauf(a.geforderteRohstoffe,a.angebotenerGeldbetrag)) return null
                if (a.angeboteneRohstoffe.any { (r, q) ->
                        s.frei(p.id).rohstoffe.getOrDefault(r, 0) - q < reserve.getOrDefault(r, 0)
                    }) return null
                if (s.handelsAngebote.any { it.anbieter == p.id && it.status == HandelsAngebotStatus.OFFEN &&
                    (it.angeboteneRohstoffe.keys.intersect(a.angeboteneRohstoffe.keys).isNotEmpty() ||
                        it.geforderteRohstoffe.keys.intersect(a.geforderteRohstoffe.keys).isNotEmpty() &&
                            (!reinerTausch || it.angeboteneRohstoffe.isNotEmpty())) }) return null
                if (a.geforderteRohstoffe.isNotEmpty()) {
                    if(!baustoffKaufBezahlbar(a.geforderteRohstoffe,a.angebotenerGeldbetrag-a.geforderterGeldbetrag)) return null
                    val akut=prozug && a.geforderteRohstoffe.keys.any { plan?.fehlendeRohstoffe?.getOrDefault(it,0)?.let { q -> q>0 }==true }
                    if (a.angebotenerGeldbetrag>Geld.NULL && a.angebotenerGeldbetrag > p.geldkonto -
                        (if(akut) pflichtGeld(s,p.id) else geldReserve.value)) return null
                    if (a.geforderteRohstoffe.any { (r, q) ->
                        val fehlt = reserve.getOrDefault(r, 0) - vorrat(r)
                        fehlt <= 0 || (s.einzelzug || reinerTausch) && q > fehlt
                    }) return null
                    if(reinerTausch) {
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
                val ersteWare = a.angeboteneRohstoffe.keys.singleOrNull()
                if (ersteWare != null && a.angeboteneRohstoffe[ersteWare] == 1 &&
                    a.geforderterGeldbetrag > Geld.NULL && s.ohnePreis(ersteWare) &&
                    p.geldkonto >= geldReserve.value && empfaenger.isNotEmpty()) {
                    if (empfaenger.any { it.steuerung == SpielerSteuerung.BOT && it.rohstoffe.getOrDefault(ersteWare, 0) == 0 })
                        return 780 to "Überschuss für einen ersten Marktpreis anbieten."
                    if (empfaenger.any { it.steuerung == SpielerSteuerung.MENSCH })
                        return 740 to "Eine Einheit ohne Marktpreis zum geschätzten Stückpreis anbieten."
                }
                if (a.angeboteneRohstoffe.isNotEmpty() && empfaenger.none { ziel ->
                    ziel.steuerung != SpielerSteuerung.BOT || a.angeboteneRohstoffe.keys.any { r ->
                        handelsBedarf.getOrPut(ziel.id) {
                            val grund = planReserve(s,ziel.id)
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
                // Bei nur einem freiwilligen Verkauf zuerst die größte freie Menge anbieten.
                val ueberschuss = if (s.einzelzug && empfaenger.singleOrNull()?.steuerung == SpielerSteuerung.MENSCH)
                    a.angeboteneRohstoffe.keys.minOfOrNull { vorrat(it) - reserve.getOrDefault(it, 0) }?.coerceIn(0, 50) ?: 0
                else 0
                return (if (prozug) 6000+paket else 500+paket+ueberschuss) to "Überschuss zum berechneten Preis anbieten."
            }
            is SpielAktion.SeewegEinrichten -> {
                if (!eigen || s.entwurf == null) return null
                val nachher = StandardSpielEngine(false).anwenden(s, a).getOrNull()?.zustand ?: return null
                if (de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.anzahlBereiche(nachher, p.id) <
                    de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.anzahlBereiche(s, p.id))
                    return 6800 to "Getrennte Versorgungsbereiche mit freiem Frachter verbinden."
                return null
            }
            is SpielAktion.MitAuslandHandeln -> {
                val fehlt = plan?.takeIf { it.spieler == p.id }?.fehlendeRohstoffe.orEmpty()
                if (a.art == AussenhandelsArt.IMPORT && fehlt.getOrDefault(a.rohstoff, 0) > 0 && p.geldkonto - a.preis >= pflichtGeld(s, p.id))
                    return 8100 to "Fehlenden Versorgungsrohstoff über einen freien Hafen einkaufen."
                if (a.art == AussenhandelsArt.IMPORT) {
                    if(!baustoffKaufBezahlbar(mapOf(a.rohstoff to a.menge),a.preis)) return null
                    val benoetigt = (reserve.getOrDefault(a.rohstoff,0)-vorrat(a.rohstoff)).coerceAtLeast(0)
                    // Eine freiwillige Baureserve nicht mit teuren importierten Brettern
                    // fuellen, wenn der naechste echte eigene Prozug sie deckt.
                    if(a.rohstoff==Rohstoff.BRETTER && benoetigt>0 && s.karte!=null &&
                        holzNachschub.value>=benoetigt) {
                        zeitwert=holzKaufVorziehen(a)
                        if(zeitwert==null) return null
                    }
                    if (benoetigt>0 && a.menge <= benoetigt-produktionsDeckung.value.getOrDefault(a.rohstoff,0) && sicher(a))
                        return 8050 to kaufGrund("Berechnete Rohstoffreserve über einen freien Hafen ergänzen.")
                }
                if (a.art == AussenhandelsArt.EXPORT && vorrat(a.rohstoff) - a.menge >= reserve.getOrDefault(a.rohstoff, 0) &&
                    a.preis > Geld.NULL && (geldReserve.value > s.frei(p.id).geld || fehlt.isNotEmpty()))
                    return 8000 to "Überschuss für laufende oder nächste fällige Zahlungen exportieren."
                return null
            }
            is SpielAktion.AnleiheEmittieren, is SpielAktion.AnleiheAufstocken -> {
                if (a is SpielAktion.AnleiheAufstocken &&
                    !AnleihenAuswertung.finanziertPflichten(s, a.alteAnleihe, a.neuerNennwert)) return null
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
            AussenhandelsAuswertung.hafenpunkte(s,id) == 0) return Geld.NULL
        val bedarf=KartenAuswertung.verwaltungsStandorte(k,id).flatMap { it.bedarf.entries }
            .groupBy({it.key},{it.value}).mapValues { it.value.sum().toLong() }
        val abbau=WirtschaftsAuswertung.versorgungsErtrag(s, id)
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
            // Kumulierte Hafenpreise berücksichtigen auch bereits geplante Teilkäufe.
            geld+=AussenhandelsAuswertung.gesamtpreis(s,id,r,q,AussenhandelsArt.IMPORT)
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

private fun SpielZustand.ohnePreis(ware: Rohstoff) =
    mk3 && MarktAuswertung.aktuellerPreis(this, ware) == null && handelsumsaetze?.containsKey(ware) != true
