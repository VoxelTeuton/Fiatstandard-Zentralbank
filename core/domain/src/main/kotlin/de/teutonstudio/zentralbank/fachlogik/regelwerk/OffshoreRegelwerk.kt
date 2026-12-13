package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal object OffshoreRegelwerk {
    private const val FRACHT_KAPAZITAET = 5

    fun ausfuehren(zustand: SpielZustand, aktion: SpielAktion.Offshore): SpielZustand {
        require(zustand.zonenwirtschaftAktiv) { "Diese Partie unterstützt keine Bohrinseln." }
        val karte = requireNotNull(zustand.karte)
        val insel = zustand.bohrinseln.firstOrNull { it.feld == aktion.feld }
        return when (aktion) {
            is SpielAktion.Offshore.BohrinselBauen -> {
                require(karte.vorkommenAn(aktion.feld) == VorkommensArt.WASSEROEL) {
                    "Eine Bohrinsel braucht ein Wasserölvorkommen."
                }
                require(insel == null) { "Das Wasserölvorkommen ist bereits bebaut." }
                val inseln = zustand.bohrinseln + Bohrinsel(aktion.feld, aktion.spieler)
                if (zustand.bankUndOffshoreRegelnAktiv) {
                    val gruppe = inseln.bohrinselgruppen().getValue(aktion.feld)
                    require(zustand.oelauftraege.count { it.insel in gruppe } <= 1) {
                        "Entferne vor dem Bau die überzähligen Ölaufträge der verbundenen Gruppen."
                    }
                }
                RohstoffRegelwerk.rohstoffeBuchen(zustand, aktion.spieler, BauteilTyp.BOHRTURM.kosten, -1)
                    .copy(bohrinseln = inseln)
            }
            is SpielAktion.Offshore.OelauftragSetzen -> {
                require(insel?.besitzer == aktion.spieler) { "Der Ölauftrag braucht eine eigene Bohrinsel." }
                require(karte.intakterHafen(aktion.hafen, aktion.spieler)) { "Wähle einen eigenen intakten Zielhafen." }
                val gruppe = gruppe(zustand, aktion.feld)
                require(gruppe.any { wasserweg(karte, aktion.hafen, it) != null }) {
                    "Zwischen Hafen und Insel gibt es keinen Wasserweg."
                }
                val auftraege = zustand.oelauftraege.filter { it.insel in gruppe }
                require(auftraege.size <= 1) { "Entferne zuerst die überzähligen Ölaufträge der Bohrinselgruppe." }
                val bisher = auftraege.singleOrNull()
                val vorhanden = aktion.vorhandenerFrachter
                val eigenerFrachter = zustand.mk3 || vorhanden == null
                val schiff = vorhanden ?: bisher?.takeIf(Oelauftrag::eigenerFrachter)?.schiff
                    ?: "seeweg-${zustand.naechsteSeewegNummer}"
                require(zustand.zugStatus?.prozug?.oelabholungen.orEmpty().none {
                    it.auftrag.schiff == schiff || it.auftrag.insel in gruppe
                }) { "Der Frachter ist bis Zugende auf Ölauftrag." }
                if (zustand.mk3) {
                    require(vorhanden != null && de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
                        .freieFrachter(zustand, aktion.spieler).any { it.id == schiff && it.heimathafen == aktion.hafen }) {
                        "Ein Ölauftrag benötigt einen freien Frachter am Zielhafen."
                    }
                } else if (vorhanden != null) {
                    require(karte.belegung.seewege.any {
                        it.id == schiff && it.besitzer == aktion.spieler &&
                            aktion.hafen in listOf(it.hafenA, it.hafenB)
                    }) { "Der Frachter muss zum Zielhafen gehören." }
                    require(zustand.oelauftraege.none { it.schiff == schiff && it != bisher }) {
                        "Der Frachter hat bereits einen Ölauftrag."
                    }
                }
                val auftrag = Oelauftrag(schiff, aktion.spieler, bisher?.insel ?: aktion.feld, aktion.hafen, eigenerFrachter)
                val neu = !zustand.mk3 && eigenerFrachter && bisher?.eigenerFrachter != true
                val stand = if (neu) {
                    RohstoffRegelwerk.rohstoffeBuchen(zustand, aktion.spieler, BauteilTyp.FRACHTSCHIFF.kosten, -1)
                        .copy(naechsteSeewegNummer = zustand.naechsteSeewegNummer + 1)
                } else zustand
                stand.copy(oelauftraege = stand.oelauftraege.filterNot { it == bisher } + auftrag)
                    .also(::pruefeLiegeplaetze)
            }
            is SpielAktion.Offshore.OelauftragEntfernen -> {
                val auftraege = zustand.oelauftraege.filter { it.insel in gruppe(zustand, aktion.feld) }
                val auftrag = auftraege.singleOrNull() ?: auftraege.firstOrNull { it.insel == aktion.feld }
                require(insel?.besitzer == aktion.spieler && auftrag != null) {
                    "Für diese Bohrinselgruppe gibt es hier keinen eigenen Ölauftrag."
                }
                require(zustand.zugStatus?.prozug?.oelabholungen.orEmpty().none { it.auftrag.schiff == auftrag.schiff }) {
                    "Der Frachter ist bis Zugende auf Ölauftrag."
                }
                zustand.copy(oelauftraege = zustand.oelauftraege - auftrag)
            }
            is SpielAktion.Offshore.BohrinselUeberfallen -> {
                require(insel != null && insel.rohoel > 0) { "Auf der Insel lagert kein Rohöl." }
                require(zustand.konflikte.any { it.betrifft(aktion.spieler, insel.besitzer) }) {
                    "Ein Überfall ist nur gegen einen Kriegsgegner zulässig."
                }
                val schiff = karte.belegung.kriegseinheitenNachId[aktion.kriegsschiff]
                require(schiff?.besitzer == aktion.spieler && schiff.typ == KriegsEinheitTyp.KRIEGSSCHIFF &&
                    schiff.position in insel.feld.kanten()) { "Das Kriegsschiff muss an der Bohrinsel stehen." }
                RohstoffRegelwerk.rohstoffeBuchen(zustand, aktion.spieler, mapOf(Rohstoff.ROHOEL to insel.rohoel), 1)
                    .copy(bohrinseln = zustand.bohrinseln.map { if (it == insel) it.copy(rohoel = 0) else it })
            }
        }
    }

    /** Öl und Frachterbelegung werden vor der Auswertung des Handelsnetzes festgeschrieben. */
    fun prozugVorbereiten(zustand: SpielZustand, spieler: SpielerId): SpielZustand {
        if (zustand.bohrinseln.none { it.besitzer == spieler }) return zustand
        val zug = requireNotNull(zustand.zugStatus)
        val inseln = zustand.bohrinseln.map { insel ->
            if (insel.besitzer == spieler) {
                insel.copy(rohoel = Math.addExact(insel.rohoel, Bohrinsel.ROHOEL_JE_PROZUG))
            } else insel
        }
        val nachFeld = inseln.associateBy(Bohrinsel::feld)
        val gruppen = if (zustand.bankUndOffshoreRegelnAktiv) inseln.bohrinselgruppen() else emptyMap()
        val auftraege = zustand.oelauftraege.filter { it.spieler == spieler }
        val beauftragteFelder = auftraege.mapTo(hashSetOf(), Oelauftrag::insel)
        val abholungen = auftraege.flatMap { auftrag ->
            val gruppe = gruppen[auftrag.insel] ?: listOf(auftrag.insel)
            if (gruppe.count(beauftragteFelder::contains) > 1) return@flatMap emptyList()
            var freieKapazitaet = FRACHT_KAPAZITAET
            buildList {
                for (feld in gruppe) {
                    if (freieKapazitaet == 0) break
                    val menge = minOf(nachFeld[feld]?.rohoel ?: 0, freieKapazitaet)
                    if (menge == 0) continue
                    val teilauftrag = auftrag.copy(insel = feld)
                    val weg = befahrbarerWeg(zustand, teilauftrag) ?: continue
                    add(Oelabholung(teilauftrag, menge, weg))
                    freieKapazitaet -= menge
                }
            }
        }
        val geliefert = abholungen.associate { it.auftrag.insel to it.menge }
        return zustand.copy(
            bohrinseln = inseln.map { it.copy(rohoel = it.rohoel - geliefert.getOrDefault(it.feld, 0)) },
            zugStatus = zug.copy(prozug = zug.prozug.copy(
                oelabholungen = abholungen,
                abgebautesOel = inseln.filter { it.besitzer == spieler }.mapTo(linkedSetOf(), Bohrinsel::feld),
            )),
        )
    }

    private fun gruppe(zustand: SpielZustand, feld: KartenFeld): List<KartenFeld> =
        if (zustand.bankUndOffshoreRegelnAktiv) zustand.bohrinseln.bohrinselgruppen()[feld] ?: listOf(feld)
        else listOf(feld)

    fun bohrinselBausperren(
        karte: Spielkarte,
        spieler: SpielerId,
        inseln: List<Bohrinsel>,
        gruppen: Map<KartenFeld, List<KartenFeld>>,
        auftraege: List<Oelauftrag>,
    ): Set<KartenFeld> {
        val auftragsfelder = auftraege.filter { it.spieler == spieler }.mapTo(hashSetOf(), Oelauftrag::insel)
        if (gruppen.isEmpty() || auftragsfelder.size < 2) return emptySet()
        val nachKante = buildMap<KartenKante, MutableSet<KartenFeld>> {
            inseln.filter { it.besitzer == spieler }.forEach { insel ->
                val auftraegeDerGruppe = gruppen.getValue(insel.feld).filter(auftragsfelder::contains)
                insel.feld.kanten().forEach { kante ->
                    getOrPut(kante) { mutableSetOf() }.addAll(auftraegeDerGruppe)
                }
            }
        }
        return karte.vorkommen.asSequence()
            .filter { it.art == VorkommensArt.WASSEROEL && it.position !in gruppen }
            .map { it.position }
            .filter { feld -> feld.kanten().flatMap { nachKante[it].orEmpty() }.distinct().size > 1 }
            .toSet()
    }

    fun wasserweg(karte: Spielkarte, hafen: KartenEcke, insel: KartenFeld): List<KartenKante>? =
        insel.ecken().sorted().mapNotNull { karte.kuerzesterWasserweg(hafen, it) }.minByOrNull { it.size }

    fun befahrbarerWeg(zustand: SpielZustand, auftrag: Oelauftrag): List<KartenKante>? {
        val karte = zustand.karte ?: return null
        if (!karte.intakterHafen(auftrag.hafen, auftrag.spieler)) return null
        if (!auftrag.eigenerFrachter && karte.belegung.seewege.none {
            it.id == auftrag.schiff && it.besitzer == auftrag.spieler && auftrag.hafen in listOf(it.hafenA, it.hafenB)
        }) return null
        val weg = wasserweg(karte, auftrag.hafen, auftrag.insel) ?: return null
        val inselKanten = auftrag.insel.kanten()
        val blockiert = karte.belegung.kriegseinheiten.any { einheit ->
            einheit.typ == KriegsEinheitTyp.KRIEGSSCHIFF &&
                zustand.konflikte.any { it.betrifft(auftrag.spieler, einheit.besitzer) } &&
                (einheit.position in weg || einheit.position in inselKanten ||
                    auftrag.hafen in listOf(einheit.position.anfang, einheit.position.ende))
        }
        return weg.takeUnless { blockiert }
    }

    fun pruefeLiegeplaetze(zustand: SpielZustand) {
        val karte = zustand.karte ?: return
        if (zustand.oelauftraege.none(Oelauftrag::eigenerFrachter)) return
        karte.belegung.ecken.filter { it.typ in hafenTypen && it.besitzer != null }.forEach { hafen ->
            val regulaer = karte.belegung.seewege.count {
                it.besitzer == hafen.besitzer && hafen.position in listOf(it.hafenA, it.hafenB)
            }
            val oel = zustand.oelauftraege.count {
                it.eigenerFrachter && it.spieler == hafen.besitzer && it.hafen == hafen.position
            }
            val kapazitaet = hafen.typ.frachterLiegeplaetze
            require(regulaer + oel <= kapazitaet) { "Der Hafen hat keinen freien Frachterliegeplatz." }
        }
    }

    private val hafenTypen = setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)

    private fun Spielkarte.intakterHafen(ecke: KartenEcke, spieler: SpielerId): Boolean =
        belegung.eckenNachPosition[ecke]?.let {
            it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT && it.typ in hafenTypen
        } == true
}
