package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsBuchung
import de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsStandortId
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitArt
import de.teutonstudio.zentralbank.fachlogik.modell.VerwaltungsVerpflichtung
import de.teutonstudio.zentralbank.fachlogik.modell.VerwaltungsVerpflichtungId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase

internal object ProzugRegelwerk {
    fun beginnen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.ProzugBegonnen,
    ): SpielZustand {
        val zug = pruefeProzug(zustand, ereignis.zugId, begonnen = false)
        require(zustand.spielabschnitt == Spielabschnitt.REGULAER) {
            "Prozug und Epizug beginnen erst nach Runde 0."
        }
        val karte = zustand.karte
        val ertraegeNachVerwaltungsstandort = karte?.let {
            KartenAuswertung.abbauErtragNachVerwaltungsstandort(
                it,
                zug.spieler,
                zustand.konflikte,
            )
        }.orEmpty()
        val verwaltung = karte?.let {
            KartenAuswertung.verwaltungsStandorte(it, zug.spieler)
        }.orEmpty().map { standort ->
            versorgungsverpflichtung(
                id = VerwaltungsVerpflichtungId(zug.zugId, standort.ecke),
                typ = standort.typ,
                bedarf = standort.bedarf,
                bruttoErtrag = ertraegeNachVerwaltungsstandort[standort.ecke].orEmpty(),
            )
        }
        val automatischVersorgt = verwaltung
            .filter { verpflichtung -> verpflichtung.bedarf.isEmpty() }
            .mapTo(mutableSetOf(), VerwaltungsVerpflichtung::id)
        val automatischeErtraege = rohstoffeSummieren(
            verwaltung
                .filter { verpflichtung -> verpflichtung.id in automatischVersorgt }
                .map(VerwaltungsVerpflichtung::auszahlbarerErtrag),
        )
        val verbindlichkeiten = AnleihenAuswertung.faelligeVerbindlichkeiten(
            zustand = zustand,
            schuldner = zug.spieler,
            zugId = zug.zugId,
        )
        val mitSnapshot = zustand.copy(
            zugStatus = zug.copy(
                prozug = zug.prozug.copy(
                    begonnen = true,
                    abbauErtraege = automatischeErtraege,
                    verwaltungsVerpflichtungen = verwaltung,
                    verbindlichkeiten = verbindlichkeiten,
                    versorgteStandorte = automatischVersorgt,
                ),
            ),
        )
        return if (automatischeErtraege.isEmpty()) {
            mitSnapshot
        } else {
            RohstoffRegelwerk.rohstoffeBuchen(
                zustand = mitSnapshot,
                spieler = zug.spieler,
                mengen = automatischeErtraege,
                faktor = 1,
            )
        }
    }

    fun verarbeiten(
        zustand: SpielZustand,
        ereignis: SpielEreignis.VerarbeitungAusgefuehrt,
    ): SpielZustand {
        val zug = pruefeProzug(zustand, ereignis.zugId)
        require(ereignis.laeufe > 0) {
            "Die Zahl der Verarbeitungsläufe muss positiv sein."
        }
        val karte = requireNotNull(zustand.karte) { "Der Spielstand besitzt keine Spielkarte." }
        val standort = KartenAuswertung.verarbeitungsStandorte(
            karte,
            zug.spieler,
            zustand.konflikte,
        )
            .firstOrNull { it.feld == ereignis.feld }
            ?: error("Der Verarbeitungsstandort ist für den aktiven Spieler nicht nutzbar.")
        val verwaltungsstandort = VerwaltungsVerpflichtungId(
            zugId = zug.zugId,
            ecke = standort.verwaltungsstandort,
        )
        require(verwaltungsstandort in zug.prozug.versorgteStandorte) {
            "Der zugehörige Verwaltungsstandort ist noch nicht versorgt."
        }
        val id = ProduktionsStandortId(ereignis.feld)
        val bisher = zug.prozug.produktionsBuchungen
            .filter { it.standort == id }
            .sumOf { it.laeufe }
        require(bisher in 0..standort.maximaleLaeufe && ereignis.laeufe <= standort.maximaleLaeufe - bisher) {
            "Das Verarbeitungskontingent dieses Standorts ist ausgeschöpft."
        }
        val einsatz = standort.einsatzJeLauf.mapValues { (_, menge) -> menge * ereignis.laeufe }
        val ertrag = standort.ertragJeLauf.mapValues { (_, menge) -> menge * ereignis.laeufe }
        val nachEinsatz = RohstoffRegelwerk.rohstoffeBuchen(
            zustand = zustand,
            spieler = zug.spieler,
            mengen = einsatz,
            faktor = -1,
        )
        val nachErtrag = RohstoffRegelwerk.rohstoffeBuchen(
            zustand = nachEinsatz,
            spieler = zug.spieler,
            mengen = ertrag,
            faktor = 1,
        )
        return nachErtrag.copy(
            zugStatus = zug.copy(
                prozug = zug.prozug.copy(
                    produktionsBuchungen = zug.prozug.produktionsBuchungen +
                        ProduktionsBuchung(id, ereignis.laeufe),
                ),
            ),
        )
    }

    fun verwaltungsstandortVersorgen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.VerwaltungsstandortVersorgt,
    ): SpielZustand {
        val zug = pruefeProzug(zustand, ereignis.zugId)
        val id = VerwaltungsVerpflichtungId(zug.zugId, ereignis.ecke)
        val verpflichtung = zug.prozug.verwaltungsVerpflichtungen.firstOrNull { it.id == id }
            ?: error("Für diesen Zug besteht an der Ecke keine Verwaltungsverpflichtung.")
        require(id !in zug.prozug.versorgteStandorte) {
            "Der Verwaltungsstandort wurde bereits versorgt."
        }
        val nachVerbrauch = if (verpflichtung.bedarf.isEmpty()) {
            zustand
        } else {
            RohstoffRegelwerk.rohstoffeBuchen(
                zustand = zustand,
                spieler = zug.spieler,
                mengen = verpflichtung.bedarf,
                faktor = -1,
            )
        }
        val nachErtrag = if (verpflichtung.auszahlbarerErtrag.isEmpty()) {
            nachVerbrauch
        } else {
            RohstoffRegelwerk.rohstoffeBuchen(
                zustand = nachVerbrauch,
                spieler = zug.spieler,
                mengen = verpflichtung.auszahlbarerErtrag,
                faktor = 1,
            )
        }
        return nachErtrag.copy(
            zugStatus = zug.copy(
                prozug = zug.prozug.copy(
                    versorgteStandorte = zug.prozug.versorgteStandorte + id,
                    abbauErtraege = rohstoffeSummieren(
                        listOf(zug.prozug.abbauErtraege, verpflichtung.auszahlbarerErtrag),
                    ),
                ),
            ),
        )
    }

    fun verbindlichkeitBegleichen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.VerbindlichkeitBeglichen,
    ): SpielZustand {
        val zug = pruefeProzug(zustand, ereignis.zugId)
        val verbindlichkeit = zug.prozug.verbindlichkeiten
            .firstOrNull { it.id == ereignis.verbindlichkeit }
            ?: error("Die Verbindlichkeit gehört nicht zu diesem Prozug.")
        require(verbindlichkeit.id !in zug.prozug.beglicheneVerbindlichkeiten) {
            "Die Verbindlichkeit wurde bereits beglichen."
        }
        val nachZahlung = FinanzRegelwerk.geldUebertragen(
            zustand = zustand,
            von = KontoId.Spieler(zug.spieler),
            an = verbindlichkeit.empfaenger,
            betrag = verbindlichkeit.betrag,
        )
        val nachEinloesung = if (verbindlichkeit.id.art == VerbindlichkeitArt.RUECKKAUF) {
            AnleihenRegelwerk.anleiheAusloesen(nachZahlung, verbindlichkeit.id.anleihe)
        } else {
            nachZahlung.copy(
                anleihen = nachZahlung.anleihen + (
                    verbindlichkeit.id.anleihe to
                        requireNotNull(nachZahlung.anleihen[verbindlichkeit.id.anleihe]).let {
                            it.copy(geleisteteZinszahlungen = it.geleisteteZinszahlungen + 1)
                        }
                    ),
            )
        }
        return nachEinloesung.copy(
            zugStatus = zug.copy(
                prozug = zug.prozug.copy(
                    beglicheneVerbindlichkeiten =
                        zug.prozug.beglicheneVerbindlichkeiten + verbindlichkeit.id,
                ),
            ),
        )
    }

    fun erfolgreichAbschliessen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.ProzugErfolgreichAbgeschlossen,
    ): SpielZustand {
        val zug = pruefeProzug(zustand, ereignis.zugId)
        val plan = requireNotNull(ProzugAuswertung.plan(zustand))
        require(plan.kannErfolgreichAbschliessen) {
            plan.sperrgruende.joinToString(" ").ifBlank { "Der Prozug ist noch nicht erfüllt." }
        }
        return zustand.copy(
            zugStatus = zug.copy(
                phase = ZugPhase.Epizug,
                prozug = zug.prozug.copy(erfolgreichAbgeschlossen = true),
            ),
        )
    }

    private fun pruefeProzug(
        zustand: SpielZustand,
        zugId: Long,
        begonnen: Boolean = true,
    ) = requireNotNull(zustand.zugStatus) { "Es ist kein Zug aktiv." }.also { zug ->
        require(zug.phase == ZugPhase.Prozug) { "Diese Aktion ist nur im Prozug erlaubt." }
        require(zug.zugId == zugId) { "Die Zugkennung ist veraltet." }
        require(zug.spieler == zustand.aktiverSpieler) { "Der aktive Spieler stimmt nicht überein." }
        require(zug.prozug.begonnen == begonnen) {
            if (begonnen) "Der Prozug wurde noch nicht begonnen." else "Der Prozug wurde bereits begonnen."
        }
    }

    private fun versorgungsverpflichtung(
        id: VerwaltungsVerpflichtungId,
        typ: EckGebaeudeTyp,
        bedarf: Map<Rohstoff, Int>,
        bruttoErtrag: Map<Rohstoff, Int>,
    ): VerwaltungsVerpflichtung {
        val eigenversorgung = bedarf.mapNotNull { (rohstoff, menge) ->
            minOf(menge, bruttoErtrag.getOrDefault(rohstoff, 0))
                .takeIf { gedeckt -> gedeckt > 0 }
                ?.let { gedeckt -> rohstoff to gedeckt }
        }.toMap()
        val restbedarf = bedarf.mapNotNull { (rohstoff, menge) ->
            (menge - eigenversorgung.getOrDefault(rohstoff, 0))
                .takeIf { rest -> rest > 0 }
                ?.let { rest -> rohstoff to rest }
        }.toMap()
        val auszahlbarerErtrag = bruttoErtrag.mapNotNull { (rohstoff, menge) ->
            (menge - eigenversorgung.getOrDefault(rohstoff, 0))
                .takeIf { rest -> rest > 0 }
                ?.let { rest -> rohstoff to rest }
        }.toMap()
        return VerwaltungsVerpflichtung(
            id = id,
            typ = typ,
            bedarf = restbedarf,
            eigenversorgung = eigenversorgung,
            auszahlbarerErtrag = auszahlbarerErtrag,
        )
    }

    private fun rohstoffeSummieren(
        posten: Iterable<Map<Rohstoff, Int>>,
    ): Map<Rohstoff, Int> = posten
        .flatMap { mengen -> mengen.entries }
        .groupBy(Map.Entry<Rohstoff, Int>::key, Map.Entry<Rohstoff, Int>::value)
        .mapValues { (_, mengen) -> mengen.sum() }
        .filterValues { menge -> menge > 0 }
}
