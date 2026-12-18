package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung.abbauErtragJeLauf
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal fun EckGebaeudeTyp.versorgungsbedarf(erhoehterHafenbedarf: Boolean?): Map<Rohstoff, Int> {
    val bedarf = BauteilTyp.valueOf(name).verbrauch
    if (erhoehterHafenbedarf == null) return bedarf
    return when (this) {
        EckGebaeudeTyp.HAFEN -> bedarf - Rohstoff.KOHLE + (Rohstoff.SCHWEROEL to if (erhoehterHafenbedarf) 2 else 1)
        EckGebaeudeTyp.GROSSHAFEN -> bedarf - Rohstoff.KOHLE + (Rohstoff.SCHWEROEL to if (erhoehterHafenbedarf) 5 else 2)
        else -> bedarf
    }
}

internal data class ZonenBetrieb(
    val karte: Spielkarte,
    val standort: EckBelegung,
    val weg: List<TransportAbschnitt>?,
    val wegOhneSperren: List<TransportAbschnitt>?,
    val felder: List<FeldBelegung>,
    val abbau: Map<KartenFeld, Map<Rohstoff, Int>>,
    val faktoren: Map<KartenFeld, Int> = emptyMap(),
) {
    fun faktor(feld: KartenFeld) = faktoren[feld] ?: standort.typ.einzugsRadius
    val bruttoErtrag: Map<Rohstoff, Int> get() = abbau.values.summeRohstoffe()
    val angeschlossen: Boolean get() = weg != null
}

internal fun Iterable<Map<Rohstoff, Int>>.summeRohstoffe(): Map<Rohstoff, Int> = buildMap {
    for (mengen in this@summeRohstoffe) for ((rohstoff, menge) in mengen) {
        put(rohstoff, getOrDefault(rohstoff, 0) + menge)
    }
}.filterValues { it != 0 }

internal object ZonenAuswertung {
    /**
     * Die Stammzone verwendet das normale Netz vor einer temporären Sperre. Nur ihr
     * Betriebszustand folgt dem aktuellen Netz. So wechseln Gebäude bei einer Ölfahrt
     * oder Belagerung nicht stillschweigend in eine andere Zone.
     */
    fun ermittle(zustand: SpielZustand, spieler: SpielerId): List<ZonenBetrieb> {
        val karte = zustand.karte ?: return emptyList()
        val standorte = karte.belegung.ecken.filter {
            it.besitzer == spieler && it.zustand != BauwerkZustand.ZERSTOERT
        }.sortedBy(EckBelegung::position)
        if (standorte.isEmpty()) return emptyList()

        val live = KartenAuswertung.verwaltungswege(requireNotNull(zustand.karteMitHandelswegen()), spieler, zustand.konflikte)
        val ohneSperren = if (!zustand.zonenwirtschaftAktiv) live else {
            val bezugskarte = if (standorte.any { it.zustand == BauwerkZustand.BELAGERT }) {
                karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken.map {
                    if (it.besitzer == spieler && it.zustand == BauwerkZustand.BELAGERT) {
                        it.copy(zustand = BauwerkZustand.INTAKT)
                    } else it
                }))
            } else karte
            KartenAuswertung.verwaltungswege(bezugskarte, spieler, emptySet())
        }

        data class Einzug(val standort: EckBelegung, val entfernung: Int)
        val einzug = mutableMapOf<KartenFeld, MutableList<Einzug>>()
        val belegungen = karte.belegung.felderNachPosition
        standorte.forEach { standort ->
            KartenAuswertung.einzugsEntfernungen(karte, standort.position, karte.radiusFuer(standort.typ))
                .forEach { (feld, entf) ->
                    if (feld in belegungen) einzug.getOrPut(feld, ::mutableListOf).add(Einzug(standort, entf))
                }
        }
        val rang = compareByDescending<Einzug> { karte.faktor(it.standort.typ, it.entfernung) }
        val faktoren = mutableMapOf<KartenFeld, Int>()
        val staerken = if (karte.gitterringe) KartenAuswertung.anschlussStaerkenFuerSpieler(
            requireNotNull(zustand.karteMitHandelswegen()), spieler, zustand.konflikte,
            historischeGleisnutzung = zustand.entwurf?.historischeGleisnutzung == true) else emptyMap()
        val hbf = standorte.firstOrNull { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }
        val nachWeg = rang.thenBy { ohneSperren.getValue(it.standort.position).size }
            .thenBy { it.standort.position }
        val nachEntfernung = rang.thenBy { it.entfernung }.thenBy { it.standort.position }
        val lagerStandorte = zustand.lagerwirtschaft?.gebaeude.orEmpty().associateBy { it.feld }
        val eroberteStandorte = zustand.lagerwirtschaft?.eroberteFeldanlagen.orEmpty().associate { it.feld to it.standort }
        val felderNachZone = karte.belegung.felder.groupBy { belegung ->
            lagerStandorte[belegung.position]?.let { lager ->
                return@groupBy lager.standort.takeIf { lager.besitzer == spieler }
            }
            eroberteStandorte[belegung.position]?.let { ecke ->
                return@groupBy ecke.takeIf { karte.belegung.eckenNachPosition[ecke]?.besitzer == spieler }
            }
            val kandidaten = einzug[belegung.position].orEmpty()
            if (karte.gitterringe) {
                val aktiv = kandidaten.filter { it.standort.position in live }
                    .minWithOrNull(rang.thenBy { live.getValue(it.standort.position).size }.thenBy { it.standort.position })
                if (aktiv == null && belegung.position in staerken &&
                    belegung.anlage != FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)) {
                    faktoren[belegung.position] = 1
                    return@groupBy hbf?.position
                }
                val wahl = aktiv ?: kandidaten.minWithOrNull(nachEntfernung) ?: return@groupBy null
                faktoren[belegung.position] = karte.faktor(wahl.standort.typ, wahl.entfernung)
                return@groupBy wahl.standort.position
            }
            val mitWeg = kandidaten.filter { it.standort.position in ohneSperren }
            (mitWeg.minWithOrNull(nachWeg) ?: kandidaten.minWithOrNull(nachEntfernung))?.standort?.position
        }
        return standorte.map { standort ->
            val felder = felderNachZone[standort.position].orEmpty()
            val abbau = felder.filter { it.zustand != AnlagenZustand.ZERSTOERT }
                .mapNotNull { feld ->
                    val menge = feld.anlage.abbauErtragJeLauf(karte).mapValues { it.value * (faktoren[feld.position] ?: standort.typ.einzugsRadius) }
                    if (menge.isEmpty()) null else feld.position to menge
                }.toMap()
            ZonenBetrieb(karte, standort, live[standort.position], ohneSperren[standort.position], felder, abbau, faktoren)
        }
    }

    /** Vor der Versorgung sind ausschließlich lokal gedeckte Läufe für Fixkosten möglich. */
    fun eigenproduktion(
        zone: ZonenBetrieb,
        mitAbgetrennten: Boolean = false,
        bedarf: Map<Rohstoff, Int> = BauteilTyp.valueOf(zone.standort.typ.name).verbrauch,
    ): Pair<Map<Rohstoff, Int>, List<ProduktionsBuchung>> {
        val brutto = zone.bruttoErtrag
        if (bedarf.all { (art, menge) -> brutto.getOrDefault(art, 0) >= menge }) return brutto to emptyList()

        data class Anlage(val id: ProduktionsStandortId, val rezept: ProduktionsRezept, val maximum: Int)
        val anlagen = zone.felder.filter {
            it.zustand == AnlagenZustand.AKTIV || mitAbgetrennten && it.zustand == AnlagenZustand.VERLASSEN
        }
            .sortedWith(compareBy({ it.position.zeile }, { it.position.spalte }, { it.position.haelfte }))
            .flatMap { feld ->
                val typ = (feld.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return@flatMap emptyList()
                if (zone.karte.rezept(typ).produktionsArt != ProduktionsArt.VERARBEITUNG) return@flatMap emptyList()
                typ.rezepte.map { rezept ->
                    Anlage(ProduktionsStandortId(feld.position), rezept, typ.maximaleLaeufe(zone.faktor(feld.position)))
                }
            }
        if (anlagen.isEmpty()) return brutto to emptyList()

        // Nur vollständige Ketten buchen. Ohne Abnehmer bleiben Getreide und Wolle unangetastet.
        data class Plan(val bestand: Map<Rohstoff, Int>, val buchungen: List<ProduktionsBuchung>)
        fun lauf(plan: Plan, anlage: Anlage): Plan? {
            val bisher = plan.buchungen.count { it.standort == anlage.id }
            if (bisher >= anlage.maximum) return null
            var probe = plan
            for ((art, menge) in anlage.rezept.verbrauch) {
                while (probe.bestand.getOrDefault(art, 0) < menge) {
                    // Zwischenprodukte wie Mehl und Fisch bei Bedarf vor Ort herstellen.
                    probe = anlagen.firstNotNullOfOrNull { quelle ->
                        if (art in quelle.rezept.ertrag) lauf(probe, quelle) else null
                    } ?: return null
                }
                probe = probe.copy(bestand = probe.bestand + (art to probe.bestand.getValue(art) - menge))
            }
            return Plan(listOf(probe.bestand, anlage.rezept.ertrag).summeRohstoffe(),
                probe.buchungen + ProduktionsBuchung(anlage.id, 1, anlage.rezept.zutat))
        }

        var plan = Plan(brutto, emptyList())
        for ((art, menge) in bedarf) {
            while (plan.bestand.getOrDefault(art, 0) < menge) {
                plan = anlagen.firstNotNullOfOrNull { anlage ->
                    if (art !in anlage.rezept.ertrag) return@firstNotNullOfOrNull null
                    lauf(plan, anlage)?.takeIf { folge ->
                        bedarf.all { (r, n) -> folge.bestand.getOrDefault(r, 0) >= minOf(n, plan.bestand.getOrDefault(r, 0)) }
                    }
                } ?: break
            }
        }
        val buchungen = plan.buchungen.groupingBy { it }.eachCount().map { (lauf, anzahl) ->
            lauf.copy(laeufe = anzahl)
        }
        return plan.bestand to buchungen
    }

    fun verarbeitung(zustand: SpielZustand, spieler: SpielerId): List<VerarbeitungsStandort> {
        if (!zustand.zonenwirtschaftAktiv) {
            val karte = zustand.karte ?: return emptyList()
            return KartenAuswertung.verarbeitungsStandorte(karte, spieler, zustand.konflikte)
                .flatMap { it.jeRezept() }
        }
        return ermittle(zustand, spieler).filter { it.standort.zustand == BauwerkZustand.INTAKT }
            .flatMap { zone ->
                zone.felder.mapNotNull { belegung ->
                    if (belegung.zustand == AnlagenZustand.ZERSTOERT) return@mapNotNull null
                    val typ = (belegung.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return@mapNotNull null
                    val rezept = zone.karte.rezept(typ)
                    if (rezept.produktionsArt != ProduktionsArt.VERARBEITUNG) return@mapNotNull null
                    VerarbeitungsStandort(
                        belegung.position, typ, zone.standort.position, typ.maximaleLaeufe(zone.faktor(belegung.position)),
                        rezept.verbrauch, rezept.ertrag,
                    )
                }
            }.flatMap { it.jeRezept() }.sortedWith(compareBy({ it.feld.zeile }, { it.feld.spalte }, { it.feld.haelfte }))
    }
}

internal fun SpielZustand.karteMitHandelswegen(): Spielkarte? {
    val aktuell = karte ?: return null
    val abholungen = zugStatus?.prozug?.oelabholungen.orEmpty()
    if (abholungen.isEmpty()) return aktuell
    val unterwegs = abholungen.mapTo(hashSetOf()) { it.auftrag.schiff }
    if (unterwegs.isEmpty() || aktuell.belegung.seewege.none { it.id in unterwegs }) return aktuell
    return aktuell.copy(belegung = aktuell.belegung.copy(
        seewege = aktuell.belegung.seewege.filterNot { it.id in unterwegs },
    ))
}
