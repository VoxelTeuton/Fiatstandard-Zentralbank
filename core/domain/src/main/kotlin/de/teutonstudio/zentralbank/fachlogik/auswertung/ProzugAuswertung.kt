package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.FaelligeVerbindlichkeit
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsStandortId
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.VerwaltungsVerpflichtung
import de.teutonstudio.zentralbank.fachlogik.modell.VerwaltungsVerpflichtungId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.zonenBestand

data class ProduktionsStandortPlan(
    val standort: ProduktionsStandortId,
    val typ: de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp,
    val verwaltungsstandort: KartenEcke,
    val verwaltungsstandortVersorgt: Boolean,
    val maximaleLaeufe: Int,
    val gebuchteLaeufe: Int,
    val verbleibendeLaeufe: Int,
    val mitBestandMoeglicheLaeufe: Int,
    val einsatzJeLauf: Map<Rohstoff, Int>,
    val ertragJeLauf: Map<Rohstoff, Int>,
    val zutat: Rohstoff? = null,
)

data class ProzugPlan(
    val spieler: SpielerId,
    val zugId: Long,
    val begonnen: Boolean,
    val abbauErtraege: Map<Rohstoff, Int>,
    val produktionsStandorte: List<ProduktionsStandortPlan>,
    val verwaltungsVerpflichtungen: List<VerwaltungsVerpflichtung>,
    val verbindlichkeiten: List<FaelligeVerbindlichkeit>,
    val fehlendeRohstoffe: Map<Rohstoff, Int>,
    val fehlendesGeld: Geld,
    val kannErfolgreichAbschliessen: Boolean,
    val sperrgruende: List<String>,
    val varianten: List<ProzugVariante> = emptyList(),
)

enum class ProzugVariantenArt { VOLLVERSORGUNG, BREITE_VERSORGUNG, ROHSTOFFSCHWERPUNKT }

data class ProzugVariante(
    val art: ProzugVariantenArt,
    val schwerpunkt: Rohstoff? = null,
    val schritte: List<SpielAktion.ProzugVariantenSchritt>,
    val versorgteStandorte: Set<VerwaltungsVerpflichtungId>,
    val ausgaben: Map<Rohstoff, Int>,
    val einnahmen: Map<Rohstoff, Int>,
    val entgangeneErtraege: Map<Rohstoff, Int>,
    val restbestand: Map<Rohstoff, Int>,
    val fehlendeRohstoffe: Map<Rohstoff, Int>,
    val pflichtzahlungen: Geld,
    val fehlendesGeld: Geld,
    val ausfuehrbar: Boolean,
)

object ProzugAuswertung {
    fun plan(zustand: SpielZustand, mitVarianten: Boolean = true): ProzugPlan? {
        val zug = zustand.zugStatus ?: return null
        if (zug.phase != ZugPhase.Prozug) return null
        val spieler = zustand.spieler.firstOrNull { it.id == zug.spieler } ?: return null
        val prozug = zug.prozug
        val offeneVerwaltung = prozug.verwaltungsVerpflichtungen.filter {
            it.id !in prozug.versorgteStandorte && it.id.ecke !in prozug.abgetrennteStandorte
        }
        val offeneVerbindlichkeiten = prozug.verbindlichkeiten.filter {
            it.id !in prozug.beglicheneVerbindlichkeiten
        }
        val gesamtBedarf = offeneVerwaltung
            .flatMap { verpflichtung -> verpflichtung.bedarf.entries }
            .groupBy(Map.Entry<Rohstoff, Int>::key, Map.Entry<Rohstoff, Int>::value)
            .mapValues { (_, mengen) -> mengen.sum() }
        val fehlendeRohstoffe = gesamtBedarf.mapNotNull { (rohstoff, bedarf) ->
            val fehlt = bedarf - spieler.rohstoffe.getOrDefault(rohstoff, 0)
            if (fehlt > 0) rohstoff to fehlt else null
        }.toMap()
        val offenesGeld = offeneVerbindlichkeiten.fold(Geld.NULL) { summe, posten ->
            summe + posten.betrag
        }
        val fehlendesGeld = if (offenesGeld > spieler.geldkonto) {
            offenesGeld - spieler.geldkonto
        } else {
            Geld.NULL
        }
        val produktionsStandorte = ZonenAuswertung.verarbeitung(zustand, zug.spieler)
            .map { standort ->
                val id = ProduktionsStandortId(standort.feld)
                val gebucht = prozug.produktionsBuchungen
                    .filter { it.standort == id }
                    .sumOf { it.laeufe }
                val verbleibend = (standort.maximaleLaeufe - gebucht).coerceAtLeast(0)
                val verwaltungsstandortVersorgt = VerwaltungsVerpflichtungId(
                    zugId = zug.zugId,
                    ecke = standort.verwaltungsstandort,
                ) in prozug.versorgteStandorte
                val mitBestand = if (verwaltungsstandortVersorgt) {
                    val bestand = if (standort.verwaltungsstandort in prozug.abgetrennteStandorte) {
                        zustand.zonenBestand(zug.spieler, standort.verwaltungsstandort)
                    } else spieler.rohstoffe
                    standort.einsatzJeLauf.entries.minOfOrNull { (rohstoff, menge) ->
                        bestand.getOrDefault(rohstoff, 0) / menge
                    } ?: verbleibend
                } else {
                    0
                }
                ProduktionsStandortPlan(
                    standort = id,
                    typ = standort.typ,
                    verwaltungsstandort = standort.verwaltungsstandort,
                    verwaltungsstandortVersorgt = verwaltungsstandortVersorgt,
                    maximaleLaeufe = standort.maximaleLaeufe,
                    gebuchteLaeufe = gebucht,
                    verbleibendeLaeufe = verbleibend,
                    mitBestandMoeglicheLaeufe = minOf(verbleibend, mitBestand),
                    einsatzJeLauf = standort.einsatzJeLauf,
                    ertragJeLauf = standort.ertragJeLauf,
                    zutat = standort.zutat,
                )
            }
        val ueberschuesse = LagerAuswertung.ueberschuesse(zustand, zug.spieler)
        val kannAbschliessen = prozug.begonnen && ueberschuesse.isEmpty() &&
            offeneVerwaltung.isEmpty() && offeneVerbindlichkeiten.isEmpty()
        val sperrgruende = buildList {
            if (ueberschuesse.isNotEmpty()) add("Lagerüberschuss zuordnen oder ein Lager bauen.")
            if (!prozug.begonnen) add("Der Prozug wurde noch nicht begonnen.")
            if (offeneVerwaltung.isNotEmpty()) {
                add("Es sind noch Verwaltungsstandorte unversorgt.")
            }
            if (offeneVerbindlichkeiten.isNotEmpty()) {
                add("${offeneVerbindlichkeiten.size} Verbindlichkeit(en) sind noch offen.")
            }
        }
        return ProzugPlan(
            spieler = zug.spieler,
            zugId = zug.zugId,
            begonnen = prozug.begonnen,
            abbauErtraege = prozug.abbauErtraege,
            produktionsStandorte = produktionsStandorte,
            verwaltungsVerpflichtungen = prozug.verwaltungsVerpflichtungen,
            verbindlichkeiten = prozug.verbindlichkeiten,
            fehlendeRohstoffe = fehlendeRohstoffe,
            fehlendesGeld = fehlendesGeld,
            kannErfolgreichAbschliessen = kannAbschliessen,
            sperrgruende = sperrgruende,
            varianten = if (mitVarianten) {
                varianten(zustand, produktionsStandorte, offeneVerbindlichkeiten)
            } else {
                emptyList()
            },
        )
    }

    private data class SuchZustand(
        val bestand: Map<Rohstoff, Int>,
        val versorgt: Set<VerwaltungsVerpflichtungId>,
        val verarbeitet: Map<ProduktionsStandortId, Int>,
        val schritte: List<SpielAktion.ProzugVariantenSchritt>,
        val ausgaben: Map<Rohstoff, Int>,
        val einnahmen: Map<Rohstoff, Int>,
    )

    private data class VorschauZustand(
        val such: SuchZustand,
        val fehlend: Map<Rohstoff, Int>,
    )

    private fun varianten(
        zustand: SpielZustand,
        produktion: List<ProduktionsStandortPlan>,
        offeneZahlungen: List<FaelligeVerbindlichkeit>,
    ): List<ProzugVariante> {
        val zug = requireNotNull(zustand.zugStatus)
        if (!zug.prozug.begonnen) return emptyList()
        val spieler = zustand.spieler.first { it.id == zug.spieler }
        val reichsverwaltung = zug.prozug.verwaltungsVerpflichtungen.filter {
            it.id.ecke !in zug.prozug.abgetrennteStandorte
        }
        val offen = reichsverwaltung.filter { it.id !in zug.prozug.versorgteStandorte }
            .sortedWith(compareBy({ it.id.ecke.x }, { it.id.ecke.y }))
        val verfuegbareProduktion = produktion.filter { it.verbleibendeLaeufe > 0 && it.verwaltungsstandort !in zug.prozug.abgetrennteStandorte }
            .sortedWith(compareBy({ it.standort.feld.zeile }, { it.standort.feld.spalte }, { it.standort.feld.haelfte.name }))
        val start = SuchZustand(
            bestand = spieler.rohstoffe,
            versorgt = zug.prozug.versorgteStandorte,
            verarbeitet = emptyMap(),
            schritte = emptyList(),
            ausgaben = emptyMap(),
            einnahmen = emptyMap(),
        )
        val enden = mutableListOf<SuchZustand>()
        val gesehen = mutableSetOf<String>()

        fun summe(a: Map<Rohstoff, Int>, b: Map<Rohstoff, Int>) = Rohstoff.entries.associateWith {
            a.getOrDefault(it, 0) + b.getOrDefault(it, 0)
        }.filterValues { it > 0 }
        fun buchen(bestand: Map<Rohstoff, Int>, minus: Map<Rohstoff, Int>, plus: Map<Rohstoff, Int>) =
            Rohstoff.entries.associateWith {
                bestand.getOrDefault(it, 0) - minus.getOrDefault(it, 0) + plus.getOrDefault(it, 0)
            }.filterValues { it > 0 }
        fun deckbar(bestand: Map<Rohstoff, Int>, bedarf: Map<Rohstoff, Int>) =
            bedarf.all { (r, m) -> bestand.getOrDefault(r, 0) >= m }

        fun suche(s: SuchZustand) {
            val schluessel = buildString {
                append(s.versorgt.sortedBy { "${it.ecke.x}:${it.ecke.y}" })
                append('|'); append(s.verarbeitet.entries.sortedBy { it.key.feld.toString() })
                append('|'); append(Rohstoff.entries.joinToString { s.bestand.getOrDefault(it, 0).toString() })
            }
            if (gesehen.size >= 4096 || !gesehen.add(schluessel)) return
            enden += s
            offen.filter { it.id !in s.versorgt && deckbar(s.bestand, it.bedarf) }.forEach { v ->
                suche(s.copy(
                    bestand = buchen(s.bestand, v.bedarf, v.auszahlbarerErtrag),
                    versorgt = s.versorgt + v.id,
                    schritte = s.schritte + SpielAktion.ProzugVariantenSchritt.Versorgen(v.id.ecke),
                    ausgaben = summe(s.ausgaben, v.bedarf),
                    einnahmen = summe(s.einnahmen, v.auszahlbarerErtrag),
                ))
            }
            verfuegbareProduktion.filter {
                s.verarbeitet.getOrDefault(it.standort, 0) < it.verbleibendeLaeufe &&
                    VerwaltungsVerpflichtungId(zug.zugId, it.verwaltungsstandort) in s.versorgt &&
                    deckbar(s.bestand, it.einsatzJeLauf)
            }.forEach { p ->
                suche(s.copy(
                    bestand = buchen(s.bestand, p.einsatzJeLauf, p.ertragJeLauf),
                    verarbeitet = s.verarbeitet + (p.standort to (s.verarbeitet.getOrDefault(p.standort, 0) + 1)),
                    schritte = s.schritte + SpielAktion.ProzugVariantenSchritt.Verarbeiten(p.standort.feld, p.zutat),
                    ausgaben = summe(s.ausgaben, p.einsatzJeLauf),
                    einnahmen = summe(s.einnahmen, p.ertragJeLauf),
                ))
            }
        }
        suche(start)

        val zahlungen = offeneZahlungen.fold(Geld.NULL) { a, v -> a + v.betrag }
        val geldFehlt = if (zahlungen > spieler.geldkonto) zahlungen - spieler.geldkonto else Geld.NULL
        val hauptbahnhofIds = offen.map { it.id }
        fun gueltig(s: SuchZustand) = hauptbahnhofIds.all { it in s.versorgt }
        val kandidaten = enden.filter(::gueltig).ifEmpty { listOf(start) }
        val alleIds = reichsverwaltung.map { it.id }.toSet()
        fun entgangeneErtraege(s: SuchZustand): Map<Rohstoff, Int> =
            reichsverwaltung
                .filter { it.id !in s.versorgt }
                .flatMap { it.auszahlbarerErtrag.entries }
                .groupBy({ it.key }, { it.value })
                .mapValues { it.value.sum() }
                .filterValues { it > 0 }
        val voll = kandidaten.filter { it.versorgt.containsAll(alleIds) }
            .minWithOrNull(compareBy<SuchZustand>({ it.verarbeitet.values.sum() }, { schrittSchluessel(it.schritte) }))
        val breite = kandidaten.maxWithOrNull(compareBy<SuchZustand>({ it.versorgt.size }, { -it.verarbeitet.values.sum() }, { schrittSchluessel(it.schritte) }))
        val ausgewaehlt = buildList<Pair<ProzugVariantenArt, Pair<Rohstoff?, SuchZustand>>> {
            if (voll != null) add(ProzugVariantenArt.VOLLVERSORGUNG to (null to voll))
            if (breite != null) add(ProzugVariantenArt.BREITE_VERSORGUNG to (null to breite))
            Rohstoff.entries.forEach { rohstoff ->
                kandidaten.maxWithOrNull(compareBy<SuchZustand>(
                    { it.bestand.getOrDefault(rohstoff, 0) }, { it.versorgt.size },
                    { -it.verarbeitet.values.sum() }, { schrittSchluessel(it.schritte) },
                ))?.let { add(ProzugVariantenArt.ROHSTOFFSCHWERPUNKT to (rohstoff to it)) }
            }
        }
        val varianten = ausgewaehlt.distinctBy { (_, x) -> x.second.schritte }.map { (art, paar) ->
            val (rohstoff, s) = paar
            ProzugVariante(art, rohstoff, s.schritte, s.versorgt, s.ausgaben, s.einnahmen,
                entgangeneErtraege(s), s.bestand, emptyMap(), zahlungen, geldFehlt,
                gueltig(s) && geldFehlt.istNull())
        }.toMutableList()

        if (voll == null && offen.isNotEmpty()) {
            fun mitZukauf(
                s: VorschauZustand,
                bedarf: Map<Rohstoff, Int>,
                ertrag: Map<Rohstoff, Int>,
            ): Pair<Map<Rohstoff, Int>, Map<Rohstoff, Int>> {
                val neueFehlmenge = Rohstoff.entries.associateWith { r ->
                    s.fehlend.getOrDefault(r, 0) +
                        (bedarf.getOrDefault(r, 0) - s.such.bestand.getOrDefault(r, 0)).coerceAtLeast(0)
                }.filterValues { it > 0 }
                val neuerBestand = Rohstoff.entries.associateWith { r ->
                    (s.such.bestand.getOrDefault(r, 0) - bedarf.getOrDefault(r, 0)).coerceAtLeast(0) +
                        ertrag.getOrDefault(r, 0)
                }.filterValues { it > 0 }
                return neuerBestand to neueFehlmenge
            }
            val vorschauen = mutableListOf<VorschauZustand>()
            val vorschauGesehen = mutableSetOf<String>()
            fun sucheVorschau(v: VorschauZustand) {
                val s = v.such
                val key = "${s.versorgt}|${s.verarbeitet}|${s.bestand}|${v.fehlend}"
                if (vorschauGesehen.size >= 4096 || !vorschauGesehen.add(key)) return
                if (s.versorgt.containsAll(alleIds)) vorschauen += v
                offen.filter { it.id !in s.versorgt }.forEach { pflicht ->
                    val (bestand, fehlt) = mitZukauf(v, pflicht.bedarf, pflicht.auszahlbarerErtrag)
                    sucheVorschau(VorschauZustand(s.copy(
                        bestand = bestand,
                        versorgt = s.versorgt + pflicht.id,
                        schritte = s.schritte + SpielAktion.ProzugVariantenSchritt.Versorgen(pflicht.id.ecke),
                        ausgaben = summe(s.ausgaben, pflicht.bedarf),
                        einnahmen = summe(s.einnahmen, pflicht.auszahlbarerErtrag),
                    ), fehlt))
                }
                verfuegbareProduktion.filter {
                    s.verarbeitet.getOrDefault(it.standort, 0) < it.verbleibendeLaeufe &&
                        VerwaltungsVerpflichtungId(zug.zugId, it.verwaltungsstandort) in s.versorgt
                }.forEach { p ->
                    val (bestand, fehlt) = mitZukauf(v, p.einsatzJeLauf, p.ertragJeLauf)
                    sucheVorschau(VorschauZustand(s.copy(
                        bestand = bestand,
                        verarbeitet = s.verarbeitet + (p.standort to (s.verarbeitet.getOrDefault(p.standort, 0) + 1)),
                        schritte = s.schritte + SpielAktion.ProzugVariantenSchritt.Verarbeiten(p.standort.feld, p.zutat),
                        ausgaben = summe(s.ausgaben, p.einsatzJeLauf),
                        einnahmen = summe(s.einnahmen, p.ertragJeLauf),
                    ), fehlt))
                }
            }
            sucheVorschau(VorschauZustand(start, emptyMap()))
            val vorschau = vorschauen.minWithOrNull(compareBy<VorschauZustand>(
                { it.fehlend.values.sum() }, { it.such.verarbeitet.values.sum() },
                { schrittSchluessel(it.such.schritte) },
            )) ?: VorschauZustand(start, emptyMap())
            varianten.add(0, ProzugVariante(ProzugVariantenArt.VOLLVERSORGUNG, null,
                vorschau.such.schritte, vorschau.such.versorgt, vorschau.such.ausgaben,
                vorschau.such.einnahmen, entgangeneErtraege(vorschau.such),
                vorschau.such.bestand, vorschau.fehlend,
                zahlungen, geldFehlt, false))
        }
        return varianten
    }

    private fun schrittSchluessel(schritte: List<SpielAktion.ProzugVariantenSchritt>) =
        schritte.joinToString("|") { it.toString() }
}
