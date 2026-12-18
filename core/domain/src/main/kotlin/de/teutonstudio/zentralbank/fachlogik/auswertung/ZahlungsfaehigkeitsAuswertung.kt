package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.VerwaltungsVerpflichtung
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase

data class ZahlungsfaehigkeitsPlan(
    val spieler: SpielerId,
    val hauptbahnhof: VerwaltungsVerpflichtung?,
    val direktVersorgbar: Boolean,
    val nachMarkthandelVersorgbar: Boolean,
    val anleiheMoeglich: Boolean,
    val aufstockungMoeglich: Boolean,
    val schuldenstrichMoeglich: Boolean,
    val kapitulationNoetig: Boolean,
    /** Keine reguläre wirtschaftliche oder kriegerische Rettung ist mehr offen. */
    val automatischeAbwicklungNoetig: Boolean,
    val ausscheidenNoetig: Boolean,
)

/** Dieselbe Zahlungsfähigkeitsberechnung wird von Aktionsraum, Watchdog und UI verwendet. */
object ZahlungsfaehigkeitsAuswertung {
    fun plan(zustand: SpielZustand, spielerId: SpielerId): ZahlungsfaehigkeitsPlan {
        val spieler = zustand.spieler.single { it.id == spielerId }
        val zug = zustand.zugStatus
        if (zug?.phase == ZugPhase.Zug && zug.spieler == spielerId && zustand.entwurf != null) {
            val rechnung = zustand.entwurf
            val basis = rechnung.pflichtBasis
            val direkt = spieler.rohstoffe.values.none { it < 0 } && !spieler.geldkonto.istNegativ() &&
                (!rechnung.vorgemerkt.istNull() || zug.prozug.verbindlichkeiten.all { it.id in zug.prozug.beglicheneVerbindlichkeiten })
            // Freiwillige Ausgaben können keinen Schuldenstrich erzwingen. Für den noch
            // unveränderten Pflichtstand alle bisherigen Rettungswege prüfen.
            if (basis != null && !direkt) {
                val status = requireNotNull(basis.zugStatus)
                return plan(basis.copy(einzelzug = false, zugStatus = status.copy(phase = ZugPhase.Prozug)), spielerId)
            }
            return ZahlungsfaehigkeitsPlan(spielerId, null, direkt, direkt, false, false, false, false, false, false)
        }
        val prozugPlan = ProzugAuswertung.plan(zustand, mitVarianten = false)
        val hauptbahnhof = zug?.takeIf { it.spieler == spielerId && it.phase == ZugPhase.Prozug }
            ?.prozug?.verwaltungsVerpflichtungen?.singleOrNull {
                it.typ == EckGebaeudeTyp.HAUPTBAHNHOF &&
                    it.id !in zug.prozug.versorgteStandorte
            }
        val pflichten = zug?.takeIf { it.spieler == spielerId && it.phase == ZugPhase.Prozug }
            ?.prozug?.verwaltungsVerpflichtungen.orEmpty().filter {
                it.id !in zug!!.prozug.versorgteStandorte && it.id.ecke !in zug.prozug.abgetrennteStandorte
            }
        val bedarf = pflichten.flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value })
            .mapValues { it.value.sum() }
        val rohstoffeDirekt = bedarf.all { (r, m) -> spieler.rohstoffe.getOrDefault(r, 0) >= m }
        val offeneVerbindlichkeiten = if (zug?.spieler == spielerId) {
            zug.prozug.verbindlichkeiten.filter { it.id !in zug.prozug.beglicheneVerbindlichkeiten }
        } else emptyList()
        val verbindlichkeitenBetrag = offeneVerbindlichkeiten.fold(Geld.NULL) { a, v -> a + v.betrag }
        val direkt = rohstoffeDirekt && spieler.geldkonto >= verbindlichkeitenBetrag
        val karte = zustand.karte
        val rettung = if (direkt || zug?.spieler != spielerId || zug.phase != ZugPhase.Prozug) {
            Rettung(direkt, false, false)
        } else rettungMitCache(zustand, spielerId)
        val nachMarkt = direkt || rettung.moeglich
        val anleihe = rettung.emission
        val aufstockung = rettung.aufstockung
        val imKrieg = zustand.konflikte.any { spielerId in it.teilnehmer }
        val herabstufbar = karte?.belegung?.ecken?.any {
            it.besitzer == spielerId && it.typ != EckGebaeudeTyp.HAUPTBAHNHOF
        } == true
        val schuldenstrich = !imKrieg && herabstufbar
        val verpflichtungenOffen = pflichten.isNotEmpty() ||
            offeneVerbindlichkeiten.isNotEmpty() ||
            prozugPlan?.kannErfolgreichAbschliessen == false
        val wirtschaftlichRettbar = direkt || rettung.moeglich
        val automatischeAbwicklung = verpflichtungenOffen && !wirtschaftlichRettbar && !imKrieg
        return ZahlungsfaehigkeitsPlan(
            spieler = spielerId,
            hauptbahnhof = hauptbahnhof,
            direktVersorgbar = direkt,
            nachMarkthandelVersorgbar = nachMarkt,
            anleiheMoeglich = anleihe,
            aufstockungMoeglich = aufstockung,
            schuldenstrichMoeglich = schuldenstrich,
            kapitulationNoetig = imKrieg && !wirtschaftlichRettbar,
            automatischeAbwicklungNoetig = automatischeAbwicklung,
            ausscheidenNoetig = automatischeAbwicklung && !schuldenstrich,
        )
    }

    private data class Rettung(val moeglich: Boolean, val emission: Boolean, val aufstockung: Boolean)

    private val rettungsCache = object : LinkedHashMap<Pair<SpielZustand, SpielerId>, Rettung>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<SpielZustand, SpielerId>, Rettung>?) = size > 16
    }
    private fun rettungMitCache(s: SpielZustand, id: SpielerId): Rettung {
        val key = s to id
        synchronized(rettungsCache) { rettungsCache[key]?.let { return it } }
        val ergebnis = sucheRettung(s, id)
        synchronized(rettungsCache) { rettungsCache[key] = ergebnis }
        return ergebnis
    }

    /** Sucht ausschließlich ausführbare Engine-Schritte, keine fiktiven Erlöse.
     * Eine technische Suchgrenze darf niemals einen Spieler für insolvent erklären. */
    private fun sucheRettung(start: SpielZustand, id: SpielerId): Rettung {
        val engine = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(automatischenProzugBeginnen = false)
        val gesehen = mutableSetOf<String>()
        var emission = false
        var aufstockung = false
        var begrenzt = false
        fun suche(s: SpielZustand): Boolean {
            val plan = ProzugAuswertung.plan(s, mitVarianten = false) ?: return true
            if (plan.kannErfolgreichAbschliessen) return true
            val p = s.spieler.single { it.id == id }
            val zug = requireNotNull(s.zugStatus)
            val key = "${p.geldkonto}|${p.rohstoffe}|${zug.prozug}|${s.anleihen}|${s.handelsAngebote}"
            if (!gesehen.add(key)) return false
            if (gesehen.size > 256) { begrenzt = true; return false }
            val kandidaten = mutableListOf<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion>()
            fun add(a: de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion) { kandidaten += a }
            zug.prozug.verwaltungsVerpflichtungen.filter { it.id !in zug.prozug.versorgteStandorte && it.id.ecke !in zug.prozug.abgetrennteStandorte }
                .forEach { add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.VerwaltungsstandortVersorgen(zug.zugId, it.id.ecke)) }
            zug.prozug.verbindlichkeiten.filter { it.id !in zug.prozug.beglicheneVerbindlichkeiten }
                .forEach { add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.VerbindlichkeitBegleichen(zug.zugId, it.id)) }
            plan.produktionsStandorte.filter { it.mitBestandMoeglicheLaeufe > 0 && it.verwaltungsstandort !in zug.prozug.abgetrennteStandorte }.forEach {
                add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.VerarbeitungAusfuehren(zug.zugId, it.standort.feld, zutat = it.zutat))
            }
            s.handelsAngebote.filter { it.status == de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus.OFFEN &&
                it.anbieter != id && (it.empfaenger == null || it.empfaenger == id) }.forEach {
                add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HandelsangebotAnnehmen(id, it.id))
            }
            s.karteMitHandelswegen()?.let { karte ->
                if (KartenAuswertung.kannAussenhandelBetreiben(karte, id, s.konflikte)) {
                    de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.entries.forEach { r ->
                        if (s.marktpreise[r]?.let { it > Geld.NULL } != true) return@forEach
                        val fehlt = maxOf(plan.fehlendeRohstoffe.getOrDefault(r, 0),
                            plan.produktionsStandorte.filter { it.verbleibendeLaeufe > 0 }.maxOfOrNull {
                                (it.einsatzJeLauf.getOrDefault(r, 0) - p.rohstoffe.getOrDefault(r, 0)).coerceAtLeast(0)
                            } ?: 0)
                        val pflicht = zug.prozug.verwaltungsVerpflichtungen.filter { it.id !in zug.prozug.versorgteStandorte && it.id.ecke !in zug.prozug.abgetrennteStandorte }
                            .sumOf { it.bedarf.getOrDefault(r, 0) }
                        val uebrig = (p.rohstoffe.getOrDefault(r, 0) - pflicht).coerceAtLeast(0)
                        listOf(de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.IMPORT to minOf(1, fehlt),
                            de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.IMPORT to fehlt,
                            de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT to uebrig)
                            .filter { it.second > 0 }.forEach { (art, q) ->
                                add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.MitAuslandHandeln(id, r, q,
                                    AussenhandelsAuswertung.gesamtpreis(s, id, r, q, art), art))
                            }
                    }
                }
            }
            // Der größte zulässige Nennwert umfasst auch kleinere Finanzierungen.
            val grenze = MarktAuswertung.spielerMarktwert(s, id).geteiltDurch(10)
            if (grenze > Geld.NULL && AnleihenAuswertung.freieGeschaeftsbankPlaetze(s, id) > 0) {
                add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnleiheEmittieren(id, grenze, s.leitzins.wert, 1))
            }
            s.anleihen.values.filter { it.emittent == id && grenze > Geld.NULL &&
                AnleihenAuswertung.finanziertPflichten(s, it.id, grenze) &&
                AnleihenAuswertung.besitzer(s, it.id) == KontoId.Bank }.forEach {
                add(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnleiheAufstocken(id, it.id, grenze,
                    // Auch nach einem Standortwechsel die kürzeste zulässige Rettung prüfen.
                    maxOf(it.zinsBasispunkte, s.leitzins.wert), 1))
            }
            for (a in kandidaten) {
                val neu = engine.anwenden(s, a.zurAnleihePruefung(s)).getOrNull() ?: continue
                if (a is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnleiheEmittieren) emission = true
                if (a is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnleiheAufstocken) aufstockung = true
                if (suche(neu.zustand)) return true
                if (begrenzt) break
            }
            return false
        }
        val moeglich = suche(start)
        return Rettung(moeglich || begrenzt, emission, aufstockung)
    }

    private fun directOrFinancial(vararg werte: Boolean): Boolean = werte.any { it }
}
