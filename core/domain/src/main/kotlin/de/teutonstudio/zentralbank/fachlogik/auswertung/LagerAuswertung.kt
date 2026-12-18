package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.math.BigInteger
import de.teutonstudio.zentralbank.fachlogik.planung.Verkehrsnetz
import kotlinx.serialization.Serializable

@Serializable
data class LagerOrtBestand(
    val ort: KartenOrt,
    val standort: KartenEcke,
    val kapazitaet: Int,
    val bestand: Map<Rohstoff, Int>,
    val angeschlossen: Boolean,
) {
    val frei: Int get() = (kapazitaet - bestand.values.sumOf { it.toLong() }).coerceAtLeast(0).toInt()
}

@Serializable
data class LagerVerlagerungsbericht(
    val weg: List<TransportAbschnitt>,
    val marktpreise: Map<Rohstoff, Geld>,
    val mengen: Map<Rohstoff, Int>,
    val warenwert: Geld,
    val schienen: Int,
    val frachter: Int,
    val gebuehr: Geld,
    val zielFrei: Int,
)

@Serializable
data class LagerUeberschuss(
    val standort: KartenEcke?,
    val menge: Int,
    val bestand: Map<Rohstoff, Int>,
)

@Serializable
data class LagerBeobachtung(
    val eigeneLager: List<LagerOrtBestand>,
    val ueberschuesse: List<LagerUeberschuss>,
    val exportMindestmengen: Map<Rohstoff, Int>,
    val rohstoffeMitPreis: Set<Rohstoff>,
    val pluenderbareLager: List<LagerOrtBestand>,
    val offeneBeute: List<Belagerungsbeute>,
    val beuteVerluste: List<Belagerungsbeute>,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val lagerNachPlan: List<LagerOrtBestand>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val fehlendeFolgerunde: Map<Rohstoff, Int>? = null,
)

object LagerAuswertung {
    fun beobachtung(zustand: SpielZustand, spieler: SpielerId, mitLagerplan: Boolean = false): LagerBeobachtung? {
        val lagerwirtschaft = zustand.lagerwirtschaft ?: return null
        val ueberschuesse = ueberschuesse(zustand, spieler)
        val mindestmengen = if (ueberschuesse.none { it.standort == null }) emptyMap() else
            Rohstoff.entries.mapNotNull { art ->
                (1..2).firstOrNull { menge -> moeglicherExport(zustand, spieler, art, menge) != null }
                    ?.let { art to it }
            }.toMap()
        val aktuell = lager(zustand, spieler)
        val geplant = zustand.entwurf?.takeIf { mitLagerplan && it.spieler == spieler }?.lagerVorschau(zustand)
        return LagerBeobachtung(
            aktuell, ueberschuesse, mindestmengen,
            zustand.marktpreise.filterValues { it > Geld.NULL }.keys,
            if (zustand.zugStatus?.let { it.phase in listOf(ZugPhase.Epizug, ZugPhase.Zug) && it.spieler == spieler } == true)
                pluenderziele(zustand, spieler) else emptyList(),
            lagerwirtschaft.offeneBeute.filter { it.spieler == spieler },
            lagerwirtschaft.beuteVerluste.filter { it.spieler == spieler }.takeLast(5),
            geplant,
            if (zustand.zonenwirtschaftAktiv) fehlbedarf(zustand, spieler, geplant ?: aktuell) else null,
        )
    }

    /** Überschüsse dürfen nur innerhalb desselben Verkehrsnetzes ausgleichen. */
    internal fun fehlbedarf(s: SpielZustand, spieler: SpielerId, lager: List<LagerOrtBestand>): Map<Rohstoff, Int> {
        val netz = if (s.einzelzug) Verkehrsnetz(s, spieler) else null
        fun bereich(ort: KartenEcke, verbunden: Boolean) =
            if (netz != null) netz.ort(ort) else ort.takeUnless { verbunden }
        val saldo = mutableMapOf<KartenEcke?, MutableMap<Rohstoff, Int>>()
        fun buchen(ort: KartenEcke?, mengen: Map<Rohstoff, Int>, faktor: Int) {
            val bestand = saldo.getOrPut(ort) { mutableMapOf() }
            for ((art, n) in mengen) bestand[art] = bestand.getOrDefault(art, 0) + faktor * n
        }
        for (l in lager) buchen(bereich(l.standort, l.angeschlossen), l.bestand, 1)
        for (zone in ZonenAuswertung.ermittle(s, spieler)) {
            if (zone.standort.zustand != BauwerkZustand.INTAKT) continue
            val ort = bereich(zone.standort.position, zone.angeschlossen)
            buchen(ort, ZonenAuswertung.eigenproduktion(zone, s.einzelzug).first, 1)
            buchen(ort, BauteilTyp.valueOf(zone.standort.typ.name).verbrauch, -1)
        }
        return saldo.values.map { werte -> werte.filterValues { it < 0 }.mapValues { -it.value } }.summeRohstoffe()
    }

    private fun pluenderziele(zustand: SpielZustand, spieler: SpielerId): List<LagerOrtBestand> =
        zustand.belagerungen.filter {
            it.fuehrenderBelagerer == spieler && it.letztePluenderungsrunde != zustand.rundenzähler
        }.flatMap { belagerung ->
            lager(zustand, belagerung.verteidiger).filter {
                it.standort == belagerung.standort && it.bestand.isNotEmpty()
            }
        }

    fun lager(zustand: SpielZustand, spieler: SpielerId): List<LagerOrtBestand> {
        val lager = zustand.lagerwirtschaft ?: return emptyList()
        val karte = zustand.karte ?: return emptyList()
        val haupt = karte.belegung.ecken.firstOrNull {
            it.besitzer == spieler && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF &&
                it.zustand != BauwerkZustand.ZERSTOERT
        }
        val depots = lager.gebaeude.filter {
            it.besitzer == spieler && (karte.belegung.felderNachPosition[it.feld]?.zustand == AnlagenZustand.AKTIV ||
                zustand.einzelzug && karte.belegung.felderNachPosition[it.feld]?.zustand == AnlagenZustand.VERLASSEN) &&
                karte.belegung.eckenNachPosition[it.standort]?.besitzer == spieler
        }
        val erreichbar = if (depots.isEmpty() || haupt?.zustand != BauwerkZustand.INTAKT) emptyMap()
            else KartenAuswertung.verwaltungswege(requireNotNull(zustand.karteMitHandelswegen()), spieler, zustand.konflikte)
        return buildList {
            haupt?.let {
                add(LagerOrtBestand(KartenOrt.Ecke(it.position), it.position, HAUPTLAGER_KAPAZITAET,
                    lager.hauptbestaende[spieler] ?: zustand.spieler.first { s -> s.id == spieler }.rohstoffe,
                    it.zustand == BauwerkZustand.INTAKT))
            }
            depots.sortedWith(compareBy({ it.standort }, { it.feld.zeile }, { it.feld.spalte }, { it.feld.haelfte }))
                .forEach { add(LagerOrtBestand(KartenOrt.Feld(it.feld), it.standort, LAGER_KAPAZITAET,
                    it.bestand, it.standort in erreichbar)) }
        }
    }

    fun reichsUeberlauf(zustand: SpielZustand, spieler: SpielerId): Int {
        if (zustand.lagerwirtschaft == null) return 0
        val haupt = zustand.lagerwirtschaft.hauptbestaende[spieler]
            ?: zustand.spieler.first { it.id == spieler }.rohstoffe
        val physisch = lager(zustand, spieler)
        if (physisch.any { it.ort is KartenOrt.Ecke && !it.angeschlossen }) return 0
        val lager = physisch.filter { it.angeschlossen }
        val frei = lager.filter { it.ort is KartenOrt.Feld }.sumOf { it.frei }
        val hauptKapazitaet = lager.firstOrNull { it.ort is KartenOrt.Ecke }?.kapazitaet ?: 0
        return (haupt.values.sumOf { it.toLong() } - hauptKapazitaet - frei).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }

    fun ueberschuesse(zustand: SpielZustand, spieler: SpielerId): List<LagerUeberschuss> {
        if (zustand.lagerwirtschaft == null) return emptyList()
        if (zustand.entwurf?.spieler == spieler) return zustand.entwurf.ueberschuesse(zustand)
        val lager = lager(zustand, spieler)
        return buildList {
            val reichsrest = reichsUeberlauf(zustand, spieler)
            if (reichsrest > 0) add(LagerUeberschuss(null, reichsrest,
                zustand.spieler.first { it.id == spieler }.rohstoffe))
            zustand.zonenLager.filter { it.spieler == spieler }.forEach { puffer ->
                val frei = lager.filter { it.standort == puffer.standort && !it.angeschlossen }.sumOf { it.frei }
                val rest = puffer.bestand.values.sumOf { it.toLong() } - frei
                if (rest > 0) add(LagerUeberschuss(puffer.standort, rest.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    zustand.zonenBestand(spieler, puffer.standort)))
            }
        }
    }

    fun moeglicherExport(zustand: SpielZustand, spieler: SpielerId, art: Rohstoff, menge: Int): Geld? =
        runCatching { AussenhandelsAuswertung.gesamtpreis(zustand, spieler, art, menge,
            de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT) }
            .getOrNull()?.takeIf { it > Geld.NULL }

    fun baustandort(zustand: SpielZustand, spieler: SpielerId, feld: KartenFeld,
        anlage: FeldAnlage = FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)): KartenEcke? {
        val karte = zustand.karte ?: return null
        val nachBau = karte.copy(belegung = karte.belegung.copy(felder = karte.belegung.felder +
            FeldBelegung(feld, anlage)))
        return ZonenAuswertung.ermittle(zustand.copy(karte = nachBau), spieler).firstOrNull {
            (zustand.einzelzug || it.angeschlossen) && it.felder.any { belegung -> belegung.position == feld }
        }?.standort?.position
    }

    fun verlagerung(
        zustand: SpielZustand, spieler: SpielerId, von: KartenOrt, nach: KartenOrt, mengen: Map<Rohstoff, Int>,
    ): Result<LagerVerlagerungsbericht> = runCatching {
        require(von != nach && mengen.isNotEmpty() && mengen.values.all { it > 0 }) {
            "Wähle verschiedene Lager und positive Mengen."
        }
        val lager = lager(zustand, spieler)
        val quelle = lager.firstOrNull { it.ort == von } ?: error("Das Quelllager ist nicht verfügbar.")
        val ziel = lager.firstOrNull { it.ort == nach } ?: error("Das Ziellager ist nicht verfügbar.")
        require(mengen.all { (art, menge) -> quelle.bestand.getOrDefault(art, 0) >= menge }) {
            "Das Quelllager hat nicht genug Vorräte."
        }
        require(mengen.values.sumOf { it.toLong() } <= ziel.frei) { "Im Ziellager ist nicht genug Platz." }
        val karte = requireNotNull(zustand.karteMitHandelswegen())
        val weg = KartenAuswertung.lagerTransportweg(karte, spieler, zustand.konflikte,
            quelle.standort, ziel.standort) ?: error("Zwischen den Lagern gibt es keinen freien Handelsweg.")
        val preise = mengen.keys.associateWith {
            MarktAuswertung.aktuellerPreis(zustand, it) ?: error("Für ${it.name} fehlt ein Marktpreis.")
        }
        val warenwert = mengen.entries.fold(BigInteger.ZERO) { summe, (art, menge) ->
            summe + preise.getValue(art).centWert * BigInteger.valueOf(menge.toLong())
        }
        val schienen = weg.count { it is TransportAbschnitt.Handelslinie }
        val frachter = weg.size - schienen
        val gebuehr = (warenwert * BigInteger.valueOf(schienen + 10L * frachter) + BigInteger.valueOf(999)) /
            BigInteger.valueOf(1000)
        LagerVerlagerungsbericht(weg, preise, mengen, Geld.cent(warenwert), schienen, frachter, Geld.cent(gebuehr), ziel.frei)
    }
}
