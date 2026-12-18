package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.KartenRegelwerk
import java.util.PriorityQueue
import kotlinx.serialization.Serializable

@Serializable
enum class BewegungsUntergrund(val grundkosten: Int) {
    SCHIENE(KriegsEinheitTyp.PANZER.grundkostenJeKante(intakteSchiene = true)),
    GELAENDE(KriegsEinheitTyp.PANZER.grundkostenJeKante()),
    GEBIRGE(KriegsEinheitTyp.PANZER.grundkostenJeKante(amGebirge = true)),
    SEE(KriegsEinheitTyp.KRIEGSSCHIFF.grundkostenJeKante()),
}

@Serializable
data class KantenKosten(val kante: KartenKante, val untergrund: BewegungsUntergrund, val menge: Int) {
    val rohstoff: Rohstoff get() = if (untergrund == BewegungsUntergrund.SEE) Rohstoff.SCHWEROEL else Rohstoff.DIESEL
}

@Serializable
data class BewegungsKosten(
    val typ: KriegsEinheitTyp,
    val anzahl: Int,
    val abschnitte: List<KantenKosten>,
    val verfuegbar: Int,
    val schweroelVerfuegbar: Int = 0,
) {
    val mengen: Map<Rohstoff, Int> get() = abschnitte.groupingBy { it.rohstoff }
        .fold(0) { summe, k -> Math.addExact(summe, k.menge) }
    val gesamt: Int get() = mengen.getOrDefault(typ.bewegungsRohstoff, 0)
    val fehlend: Map<Rohstoff, Int> get() = mengen.mapValues { (art, menge) ->
        menge - if (art == typ.bewegungsRohstoff) verfuegbar else schweroelVerfuegbar
    }.filterValues { it > 0 }
}

/** Aktion und Netzwerk übertragen das Ziel. Das Ereignis hält den vollständigen Weg für Replays fest. */
object TruppenWege {
    /** Der Start ist bereits belegt. Nur die tatsächlich betretenen Kanten werden berechnet. */
    fun kostenaufstellung(stand: SpielZustand, ereignis: SpielEreignis): BewegungsKosten? {
        val (ids, weg, unterBruecken) = when (ereignis) {
            is SpielEreignis.KriegsEinheitBewegt -> Triple(listOf(ereignis.id), ereignis.weg, ereignis.unterBruecken)
            is SpielEreignis.KriegsEinheitenBewegt -> Triple(ereignis.ids, ereignis.weg, ereignis.unterBruecken)
            else -> return null
        }
        val einheit = requireNotNull(stand.karte).belegung.kriegseinheitenNachId.getValue(ids.first())
        return kostenaufstellung(stand, einheit.besitzer, einheit.typ, ids.size, weg, unterBruecken)
    }

    internal fun kostenaufstellung(
        stand: SpielZustand, spieler: SpielerId, typ: KriegsEinheitTyp, anzahl: Int, weg: List<KartenKante>,
        unterBruecken: Set<Int>?,
    ): BewegungsKosten {
        val karte = requireNotNull(stand.karte)
        // In alten Spielständen konnten Panzer nur per Frachter über Wasser.
        // Eine neue Fahrt über eine Brücke hat eine explizit leere Indexmenge.
        fun unterBruecke(i: Int): Boolean = unterBruecken?.contains(i)
            ?: (i < weg.lastIndex && karte.belegung.seewege.isNotEmpty() && karte.istSchienenbruecke(weg[i]))
        val abschnitte = weg.mapIndexed { i, kante ->
            val aufFrachter = typ == KriegsEinheitTyp.PANZER && (!karte.istBefahrbar(typ, kante) || unterBruecke(i))
            val art = if (aufFrachter) BewegungsUntergrund.SEE else KartenRegelwerk.bewegungsUntergrund(karte, typ, kante)
            KantenKosten(kante, art, gruppenBewegungsKosten(anzahl, art.grundkosten))
        }
        val frei = stand.frei(spieler).rohstoffe
        val transport = typ == KriegsEinheitTyp.PANZER && abschnitte.any { it.untergrund == BewegungsUntergrund.SEE }
        return BewegungsKosten(typ, anzahl, abschnitte, frei.getOrDefault(typ.bewegungsRohstoff, 0),
            if (transport) frei.getOrDefault(Rohstoff.SCHWEROEL, 0) else 0)
    }

    /** Eine Überfahrt verbindet zwei Landkanten. Die Seekanten sind keine Halte- oder Umsteigeplätze. */
    internal class Ueberfahrt(val wasserweg: List<KartenKante>, val ziel: KartenKante)

    internal fun ueberfahrten(stand: SpielZustand, spieler: SpielerId): Map<KartenKante, List<Ueberfahrt>> {
        val karte = stand.karteMitHandelswegen() ?: return emptyMap()
        if (karte.belegung.seewege.isEmpty()) return emptyMap()
        val blockiert = ErreichbarkeitsAuswertung.blockierteHaefen(karte, spieler, stand.konflikte)
        val ufer = mutableMapOf<KartenEcke, List<KartenKante>>()
        fun landkanten(hafen: KartenEcke) = ufer.getOrPut(hafen) {
            benachbarteEcken(hafen).sorted().map { KartenKante.zwischen(hafen, it) }
                .filter { karte.istBefahrbar(KriegsEinheitTyp.PANZER, it) }
        }
        val abfahrten = mutableMapOf<KartenKante, MutableList<Ueberfahrt>>()
        for (fahrt in KartenAuswertung.frachtfahrten(karte, spieler, blockiert)) {
            val ziele = landkanten(fahrt.nach).map { Ueberfahrt(fahrt.wasserweg, it) }
            for (start in landkanten(fahrt.von)) abfahrten.getOrPut(start) { mutableListOf() }.addAll(ziele)
        }
        return abfahrten
    }

    fun zumZiel(
        stand: SpielZustand, spieler: SpielerId, ids: List<String>, ziel: KartenKante,
        nurKostenvorschau: Boolean = false,
    ): List<KartenKante> = bewegung(stand, spieler, ids, ziel, nurKostenvorschau).weg

    fun bewegung(
        stand: SpielZustand, spieler: SpielerId, ids: List<String>, ziel: KartenKante,
        nurKostenvorschau: Boolean = false,
    ): SpielEreignis.KriegsEinheitenBewegt {
        val start = ids.firstOrNull()?.let { stand.karte?.belegung?.kriegseinheitenNachId?.get(it)?.position }
        // Für einzelne Schritte bleiben die detaillierten Fehlermeldungen der Regelprüfung erhalten.
        if (start == null || start == ziel || sindBenachbarteKanten(start, ziel)) {
            return SpielEreignis.KriegsEinheitenBewegt(spieler, ids, listOf(ziel))
        }
        val auswahl = KartenRegelwerk.bereiteTruppenAuswahlVor(stand, spieler, ids)
        // Auch die Vorschau wählt zuerst den tatsächlich bezahlbaren Weg.
        val schritt = suche(auswahl, ziel, ohneLimit = false) {}[ziel]
            ?: if (nurKostenvorschau) suche(auswahl, ziel, ohneLimit = true) {}[ziel] else null
        requireNotNull(schritt) {
            if (nurKostenvorschau) "Kein befahrbarer Weg zu dieser Kante."
            else "Kein befahrbarer Weg mit dem verfügbaren Treibstoff."
        }
        val weg = ArrayList<KartenKante>(schritt.laenge)
        val unterBruecken = mutableSetOf<Int>()
        val schritte = generateSequence(schritt) { it.vorher }.takeWhile { it.vorher != null }
        for (teil in schritte.toList().asReversed()) {
            for (kante in teil.wasserweg) {
                if (auswahl.karte.istSchienenbruecke(kante)) unterBruecken += weg.size
                weg += kante
            }
            weg += teil.kante
        }
        val durchfahrten = unterBruecken.takeIf {
            auswahl.typ == KriegsEinheitTyp.PANZER && weg.any(auswahl.karte::istSchienenbruecke)
        }
        return SpielEreignis.KriegsEinheitenBewegt(spieler, ids, weg, durchfahrten)
    }

    /** Nur für den tatsächlich ausgewählten Stapel berechnen, unabhängig von der Anzahl möglicher Teilgruppen. */
    fun erreichbareZiele(
        stand: SpielZustand, spieler: SpielerId, ids: List<String>, abbruchPruefen: () -> Unit = {},
    ): List<KartenKante> {
        val zug = stand.zugStatus ?: return emptyList()
        if (stand.aktiverSpieler != spieler || zug.spieler != spieler || zug.phase !in listOf(ZugPhase.Epizug, ZugPhase.Zug) ||
            (!stand.einzelzug && !zug.prozug.erfolgreichAbgeschlossen) || spieler in stand.ausgeschiedeneSpieler || stand.ergebnis != null) {
            return emptyList()
        }
        val auswahl = runCatching { KartenRegelwerk.bereiteTruppenAuswahlVor(stand, spieler, ids) }
            .getOrNull() ?: return emptyList()
        return suche(auswahl, null, ohneLimit = false, abbruchPruefen).keys.toList()
    }

    private class Schritt(
        val kante: KartenKante, val verbrauch: Int, val transport: Int,
        val vorher: Schritt? = null, val wasserweg: List<KartenKante> = emptyList(),
    ) {
        val laenge: Int = if (vorher == null) 0 else vorher.laenge + wasserweg.size + 1
    }

    /** Zwei Wege zur gleichen Kante können unterschiedlich viel Diesel und Schweröl übrig lassen.
     * Nur wenn ein Weg in beiden Vorräten mindestens so gut ist, darf der andere entfallen. */
    private fun suche(
        auswahl: KartenRegelwerk.VorbereiteteTruppenAuswahl,
        ziel: KartenKante?,
        ohneLimit: Boolean,
        abbruchPruefen: () -> Unit,
    ): Map<KartenKante, Schritt> {
        val karte = auswahl.karte
        val typ = auswahl.typ
        val spieler = auswahl.spieler
        val stand = auswahl.zustand
        val frei = stand.frei(spieler).rohstoffe
        val budget = if (ohneLimit) Int.MAX_VALUE else frei.getOrDefault(typ.bewegungsRohstoff, 0)
        val schweroel = if (ohneLimit) Int.MAX_VALUE else frei.getOrDefault(Rohstoff.SCHWEROEL, 0)
        val tarif = gruppenBewegungsKosten(auswahl.ids.size, BewegungsUntergrund.SEE.grundkosten)
        val ziele = linkedMapOf<KartenKante, Schritt>()
        val start = Schritt(auswahl.start, 0, 0)
        val wege = hashMapOf(start.kante to mutableListOf(start))
        val offen = PriorityQueue(compareBy<Schritt>({ it.verbrauch.toLong() + it.transport }, { it.transport },
            { it.laenge }, { it.kante.anfang }, { it.kante.ende }))
        offen += start
        val kosten = mutableMapOf<KartenKante, Int>()
        fun eintritt(kante: KartenKante): Int = kosten.getOrPut(kante) {
            if (!karte.istBefahrbar(typ, kante)) return@getOrPut 0
            try {
                KartenRegelwerk.pruefeBewegungsZiel(stand, karte, spieler, typ, kante, auswahl.gewalthaber)
            } catch (_: IllegalArgumentException) {
                return@getOrPut 0
            } catch (_: IllegalStateException) {
                return@getOrPut 0
            }
            gruppenBewegungsKosten(auswahl.ids.size, KartenRegelwerk.bewegungsGrundkosten(karte, typ, kante))
        }
        fun anbieten(von: Schritt, kante: KartenKante, wasserweg: List<KartenKante> = emptyList()) {
            val preis = eintritt(kante)
            if (preis == 0 || preis > budget - von.verbrauch || wasserweg.size > (schweroel - von.transport) / tarif) return
            val verbrauch = von.verbrauch + preis
            val transport = von.transport + wasserweg.size * tarif
            val bisher = wege.getOrPut(kante) { mutableListOf() }
            if (bisher.any { it.verbrauch <= verbrauch && it.transport <= transport }) return
            bisher.removeAll { it.verbrauch >= verbrauch && it.transport >= transport }
            val neu = Schritt(kante, verbrauch, transport, von, wasserweg)
            bisher += neu
            offen += neu
        }
        while (offen.isNotEmpty()) {
            abbruchPruefen()
            val von = offen.remove()
            if (von !in wege.getValue(von.kante)) continue
            if (von !== start) {
                ziele.putIfAbsent(von.kante, von)
                if (von.kante == ziel) break
                // Eine Schlacht muss ausgewertet werden, bevor die Überlebenden weiterziehen.
                if (karte.belegung.kriegseinheitenNachPosition[von.kante].orEmpty().any { it.typ == typ && it.besitzer != spieler }) continue
            }
            if (von.verbrauch >= budget) continue
            for (kante in karte.benachbarteKartenkanten(von.kante)) anbieten(von, kante)
            if (typ == KriegsEinheitTyp.PANZER && von.transport < schweroel) {
                for (fahrt in auswahl.ueberfahrten[von.kante].orEmpty()) anbieten(von, fahrt.ziel, fahrt.wasserweg)
            }
        }
        return ziele
    }
}
