package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung.abbauErtragJeLauf
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal data class ZonenBetrieb(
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
            requireNotNull(zustand.karteMitHandelswegen()), spieler, zustand.konflikte) else emptyMap()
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
                    val menge = feld.anlage.abbauErtragJeLauf().mapValues { it.value * (faktoren[feld.position] ?: standort.typ.einzugsRadius) }
                    if (menge.isEmpty()) null else feld.position to menge
                }.toMap()
            ZonenBetrieb(standort, live[standort.position], ohneSperren[standort.position], felder, abbau, faktoren)
        }
    }

    /** Vor der Versorgung sind ausschließlich lokal gedeckte Läufe für Fixkosten möglich. */
    fun eigenproduktion(zone: ZonenBetrieb): Pair<Map<Rohstoff, Int>, List<ProduktionsBuchung>> {
        val bedarf = BauteilTyp.valueOf(zone.standort.typ.name).verbrauch
        var bestand = zone.bruttoErtrag
        if (bedarf.all { (art, menge) -> bestand.getOrDefault(art, 0) >= menge }) return bestand to emptyList()
        val laeufe = mutableMapOf<ProduktionsStandortId, Int>()
        val anlagen = zone.felder.filter { it.zustand == AnlagenZustand.AKTIV }
            .sortedWith(compareBy({ it.position.zeile }, { it.position.spalte }, { it.position.haelfte }))
        fun fehlmenge(vorrat: Map<Rohstoff, Int>) = bedarf.mapValues { (art, menge) ->
            (menge - vorrat.getOrDefault(art, 0)).coerceAtLeast(0)
        }

        while (true) {
            val fehlt = fehlmenge(bestand)
            val kandidat = anlagen.firstNotNullOfOrNull { anlage ->
                val typ = (anlage.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return@firstNotNullOfOrNull null
                val id = ProduktionsStandortId(anlage.position)
                if (typ.produktionsArt != ProduktionsArt.VERARBEITUNG ||
                    laeufe.getOrDefault(id, 0) >= zone.faktor(anlage.position) ||
                    typ.ertrag.keys.none { fehlt.getOrDefault(it, 0) > 0 } ||
                    typ.verbrauch.any { (art, menge) -> bestand.getOrDefault(art, 0) < menge }
                ) return@firstNotNullOfOrNull null
                val folge = listOf(bestand, typ.ertrag, typ.verbrauch.mapValues { -it.value }).summeRohstoffe()
                val offen = fehlmenge(folge)
                if (offen.values.sum() < fehlt.values.sum() && offen.all { (art, menge) -> menge <= fehlt.getValue(art) })
                    id to folge else null
            } ?: break
            laeufe[kandidat.first] = laeufe.getOrDefault(kandidat.first, 0) + 1
            bestand = kandidat.second
        }
        return bestand to laeufe.map { (id, anzahl) -> ProduktionsBuchung(id, anzahl) }
    }

    fun verarbeitung(zustand: SpielZustand, spieler: SpielerId): List<VerarbeitungsStandort> {
        if (!zustand.zonenwirtschaftAktiv) {
            val karte = zustand.karte ?: return emptyList()
            return KartenAuswertung.verarbeitungsStandorte(karte, spieler, zustand.konflikte)
        }
        return ermittle(zustand, spieler).filter { it.standort.zustand == BauwerkZustand.INTAKT }
            .flatMap { zone ->
                zone.felder.mapNotNull { belegung ->
                    if (belegung.zustand == AnlagenZustand.ZERSTOERT) return@mapNotNull null
                    val typ = (belegung.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return@mapNotNull null
                    if (typ.produktionsArt != ProduktionsArt.VERARBEITUNG) return@mapNotNull null
                    VerarbeitungsStandort(
                        belegung.position, typ, zone.standort.position, zone.faktor(belegung.position),
                        typ.verbrauch, typ.ertrag,
                    )
                }
            }.sortedWith(compareBy({ it.feld.zeile }, { it.feld.spalte }, { it.feld.haelfte }))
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
