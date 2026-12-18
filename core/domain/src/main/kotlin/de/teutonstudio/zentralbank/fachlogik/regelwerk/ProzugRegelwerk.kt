package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZonenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.karteMitHandelswegen
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.ZonenAbbauertrag
import de.teutonstudio.zentralbank.fachlogik.modell.ZonenLager
import de.teutonstudio.zentralbank.fachlogik.modell.zonenBestand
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

/** Alte Spielstände berechnen die damaligen Lieferungen beim Nachspielen erneut. */
internal fun Map<Rohstoff, Int>.abbauFuerHolzkette(holzkette: Boolean): Map<Rohstoff, Int> {
    if (holzkette || Rohstoff.STAMM !in this) return this
    return (this - Rohstoff.STAMM) + (Rohstoff.BRETTER to (getOrDefault(Rohstoff.BRETTER, 0) + getValue(Rohstoff.STAMM)))
}

internal object ProzugRegelwerk {
    fun beginnen(
        ausgang: SpielZustand,
        ereignis: SpielEreignis.ProzugBegonnen,
    ): SpielZustand {
        val beginn = pruefeProzug(ausgang, ereignis.zugId, begonnen = false)
        require(ausgang.spielabschnitt == Spielabschnitt.REGULAER) {
            "Prozug und Epizug beginnen erst nach Runde 0."
        }
        val spieler = beginn.spieler
        var zustand = if (ausgang.zonenwirtschaftAktiv) OffshoreRegelwerk.prozugVorbereiten(ausgang, spieler) else ausgang
        val zonen = if (zustand.zonenwirtschaftAktiv) ZonenAuswertung.ermittle(zustand, spieler) else emptyList()
        val intakteZonen = zonen.filter { it.standort.zustand == BauwerkZustand.INTAKT }
        val verbunden = intakteZonen.filter { it.angeschlossen }.mapTo(hashSetOf()) { it.standort.position }
        val getrennt = intakteZonen.mapNotNullTo(linkedSetOf()) {
            it.standort.position.takeUnless(verbunden::contains)
        }
        val zug = requireNotNull(zustand.zugStatus)
        val uebertraege = zustand.zonenLager.filter { it.spieler == spieler && it.standort in verbunden }
        if (uebertraege.isNotEmpty()) {
            zustand = zustand.copy(zonenLager = zustand.zonenLager - uebertraege.toSet())
            zustand = bucheRohstoffe(zustand, spieler, null, rohstoffeSummieren(uebertraege.map { it.bestand }), 1)
        }
        zug.prozug.oelabholungen.forEach { abholung ->
            val hafen = abholung.auftrag.hafen
            zustand = bucheRohstoffe(zustand, spieler, hafen.takeIf(getrennt::contains), mapOf(Rohstoff.ROHOEL to abholung.menge), 1)
        }

        val karte = zustand.karte
        val standorte = karte?.let {
            KartenAuswertung.verwaltungsStandorte(it, spieler, ereignis.erhoehterHafenbedarf.takeUnless { ereignis.hafenkohle })
        }.orEmpty().associateBy { it.ecke }
        val eigenproduktion = if (zustand.lagerwirtschaft == null) emptyMap() else
            intakteZonen.associate { zone ->
                val ort = zone.standort.position
                ort to ZonenAuswertung.eigenproduktion(zone, zustand.einzelzug, standorte.getValue(ort).bedarf)
            }
        val ertraegeNachVerwaltungsstandort = if (zustand.zonenwirtschaftAktiv) {
            intakteZonen.associate { it.standort.position to
                (eigenproduktion[it.standort.position]?.first ?: it.bruttoErtrag) }
        } else karte?.let {
            KartenAuswertung.abbauErtragNachVerwaltungsstandort(it, spieler, zustand.konflikte)
        }.orEmpty()
        val verwaltung = standorte.values.map { standort ->
            versorgungsverpflichtung(
                id = VerwaltungsVerpflichtungId(zug.zugId, standort.ecke),
                typ = standort.typ,
                bedarf = standort.bedarf,
                bruttoErtrag = ertraegeNachVerwaltungsstandort[standort.ecke].orEmpty().abbauFuerHolzkette(ereignis.holzkette),
            )
        }
        val automatischVersorgt = verwaltung.filter { !zustand.einzelzug && it.bedarf.isEmpty() }
        val reichsertrag = rohstoffeSummieren(automatischVersorgt.filterNot { it.id.ecke in getrennt }
            .map(VerwaltungsVerpflichtung::auszahlbarerErtrag))
        automatischVersorgt.filter { it.id.ecke in getrennt }.forEach { pflicht ->
            zustand = bucheRohstoffe(zustand, spieler, pflicht.id.ecke, pflicht.auszahlbarerErtrag, 1)
        }
        val verbindlichkeiten = AnleihenAuswertung.faelligeVerbindlichkeiten(zustand, spieler, zug.zugId)
        val mitSnapshot = zustand.copy(zugStatus = zug.copy(prozug = zug.prozug.copy(
            begonnen = true,
            abbauErtraege = reichsertrag,
            produktionsBuchungen = eigenproduktion.values.flatMap { it.second },
            verwaltungsVerpflichtungen = verwaltung,
            verbindlichkeiten = verbindlichkeiten,
            versorgteStandorte = automatischVersorgt.mapTo(linkedSetOf(), VerwaltungsVerpflichtung::id),
            abgetrennteStandorte = getrennt,
            uebertrageneZonenlager = uebertraege,
            zonenAbbauertraege = intakteZonen.flatMap { zone ->
                zone.abbau.map { (feld, mengen) -> ZonenAbbauertrag(feld, zone.standort.position, mengen.abbauFuerHolzkette(ereignis.holzkette)) }
            },
        )))
        return bucheRohstoffe(mitSnapshot, spieler, null, reichsertrag, 1)
    }

    fun verarbeiten(
        zustand: SpielZustand,
        ereignis: SpielEreignis.VerarbeitungAusgefuehrt,
    ): SpielZustand {
        val epizug = zustand.dualzugRegelnAktiv && zustand.zugStatus?.phase == ZugPhase.Epizug
        val zug = if (epizug) requireNotNull(zustand.zugStatus).also {
            require(it.zugId == ereignis.zugId) { "Die Zugkennung ist veraltet." }
            require(it.spieler == zustand.aktiverSpieler && it.prozug.erfolgreichAbgeschlossen)
        } else pruefeProzug(zustand, ereignis.zugId)
        require(ereignis.laeufe > 0) {
            "Die Zahl der Verarbeitungsläufe muss positiv sein."
        }
        val rezepte = ZonenAuswertung.verarbeitung(zustand, zug.spieler).filter { it.feld == ereignis.feld }
        val standort = rezepte.firstOrNull()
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
        if (epizug) {
            require(bisher == 0 && ereignis.laeufe == 1) {
                "Im Epizug ist an einem bisher ungenutzten Verarbeitungsstandort genau ein Lauf erlaubt."
            }
        } else {
            require(bisher in 0..standort.maximaleLaeufe && ereignis.laeufe <= standort.maximaleLaeufe - bisher) {
                "Das Verarbeitungskontingent dieses Standorts ist ausgeschöpft."
            }
        }
        val getrennt = if (epizug && zustand.zonenwirtschaftAktiv) {
            val karte = requireNotNull(zustand.karteMitHandelswegen())
            standort.verwaltungsstandort !in KartenAuswertung.verwaltungswege(karte, zug.spieler, zustand.konflikte)
        } else standort.verwaltungsstandort in zug.prozug.abgetrennteStandorte
        val lager = standort.verwaltungsstandort.takeIf { getrennt && !zustand.einzelzug }
        val rezept = when {
            ereignis.zutat != null -> rezepte.firstOrNull { it.zutat == ereignis.zutat }
                ?: error("Diese Zutat gehört zu keinem Rezept des Standorts.")
            rezepte.size == 1 -> standort
            else -> {
                val bestand = if (lager == null) zustand.spieler.single { it.id == zug.spieler }.rohstoffe
                    else zustand.zonenBestand(zug.spieler, lager)
                rezepte.firstOrNull { variante ->
                    variante.einsatzJeLauf.all { (art, menge) -> bestand.getOrDefault(art, 0) >= menge * ereignis.laeufe }
                } ?: error("Für die gewählten Läufe fehlt Fleisch oder Fisch.")
            }
        }
        val einsatz = rezept.einsatzJeLauf.mapValues { (_, menge) -> menge * ereignis.laeufe }
        val ertrag = rezept.ertragJeLauf.mapValues { (_, menge) -> menge * ereignis.laeufe }
        val nachEinsatz = bucheRohstoffe(zustand, zug.spieler, lager, einsatz, -1)
        val nachErtrag = if (epizug && lager != null && zustand.lagerwirtschaft != null) {
            LagerRegelwerk.lokalEinlagern(nachEinsatz, zug.spieler, lager, ertrag)
        } else bucheRohstoffe(nachEinsatz, zug.spieler, lager, ertrag, 1)
        return nachErtrag.copy(
            zugStatus = zug.copy(
                prozug = zug.prozug.copy(
                    produktionsBuchungen = zug.prozug.produktionsBuchungen +
                        ProduktionsBuchung(id, ereignis.laeufe, rezept.zutat),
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
        val lager = id.ecke.takeIf { it in zug.prozug.abgetrennteStandorte }
        val nachVerbrauch = bucheRohstoffe(zustand, zug.spieler, lager, verpflichtung.bedarf, -1)
        val nachErtrag = bucheRohstoffe(nachVerbrauch, zug.spieler, lager, verpflichtung.auszahlbarerErtrag, 1)
        return nachErtrag.copy(
            zugStatus = zug.copy(
                prozug = zug.prozug.copy(
                    versorgteStandorte = zug.prozug.versorgteStandorte + id,
                    abbauErtraege = if (lager != null) zug.prozug.abbauErtraege else rohstoffeSummieren(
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
            // Nur ältere Buchungen zahlten auch nach der Ablösung noch den Rundenzins.
            // Beim Wiedergeben dieser Züge darf das alte Papier nicht neu entstehen.
            val papier = nachZahlung.anleihen[verbindlichkeit.id.anleihe]
            if (papier == null) {
                require(nachZahlung.anleiheVertraege.any {
                    it.abgeloest == verbindlichkeit.id.anleihe ||
                        (it.anleihe.id == verbindlichkeit.id.anleihe && it.kaeufer == KontoId.Spieler(it.anleihe.emittent))
                }) { "Die Anleihe zur Zinszahlung fehlt." }
                nachZahlung
            } else nachZahlung.copy(anleihen = nachZahlung.anleihen +
                (papier.id to papier.copy(geleisteteZinszahlungen = papier.geleisteteZinszahlungen + 1)))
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
        val plan = requireNotNull(ProzugAuswertung.plan(zustand, mitVarianten = false))
        require(plan.kannErfolgreichAbschliessen) {
            plan.sperrgruende.joinToString(" ").ifBlank { "Der Prozug ist noch nicht erfüllt." }
        }
        return LagerRegelwerk.abschliessen(zustand, zug.spieler).copy(
            zugStatus = zug.copy(
                phase = ZugPhase.Epizug,
                prozug = zug.prozug.copy(erfolgreichAbgeschlossen = true),
            ),
        )
    }

    private fun bucheRohstoffe(
        zustand: SpielZustand,
        spieler: SpielerId,
        lager: KartenEcke?,
        mengen: Map<Rohstoff, Int>,
        faktor: Int,
    ): SpielZustand {
        if (mengen.isEmpty()) return zustand
        if (lager == null) return RohstoffRegelwerk.rohstoffeBuchen(zustand, spieler, mengen, faktor)
        if (zustand.lagerwirtschaft != null) return LagerRegelwerk.bucheLokal(zustand, spieler, lager, mengen, faktor)
        val bestand = zustand.zonenBestand(spieler, lager).toMutableMap()
        mengen.forEach { (rohstoff, menge) ->
            val wert = Math.addExact(bestand.getOrDefault(rohstoff, 0), menge * faktor)
            require(wert >= 0) { "Im Zonenlager fehlt ${rohstoff.name.lowercase()}." }
            if (wert == 0) bestand.remove(rohstoff) else bestand[rohstoff] = wert
        }
        val andere = zustand.zonenLager.filterNot { it.spieler == spieler && it.standort == lager }
        return zustand.copy(zonenLager = if (bestand.isEmpty()) andere else andere + ZonenLager(spieler, lager, bestand))
    }

    private fun pruefeProzug(
        zustand: SpielZustand,
        zugId: Long,
        begonnen: Boolean = true,
    ) = requireNotNull(zustand.zugStatus) { "Es ist kein Zug aktiv." }.also { zug ->
        require(zug.phase != ZugPhase.Epizug) { "Diese Aktion ist nur im Prozug erlaubt." }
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
