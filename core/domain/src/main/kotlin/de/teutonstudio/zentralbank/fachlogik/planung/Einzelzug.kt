package de.teutonstudio.zentralbank.fachlogik.planung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.*

object Einzelzug {
    fun anzahlBereiche(s: SpielZustand, spieler: SpielerId): Int = Verkehrsnetz(s, spieler).bereiche.size

    fun aktivieren(alt: SpielZustand): SpielZustand {
        val karte = alt.karte
        val zug = alt.zugStatus
        return alt.copy(einzelzug = true, dualzugRegelnAktiv = true,
            karte = karte?.copy(belegung = karte.belegung.copy(seewege = karte.belegung.seewege.map {
                it.copy(richtung = FrachtRichtung.BEIDE)
            })),
            zugStatus = zug?.copy(phase = ZugPhase.Zug, prozug = zug.prozug.copy(erfolgreichAbgeschlossen = false)))
    }

    private fun vorbereiten(
        stand: SpielZustand, unversorgt: Set<KartenEcke>, rueckabwicklungen: List<Rueckabwicklungsvertrag>,
        buchung: SpielEreignis.ZugplanGebucht? = null,
    ): SpielZustand {
        val zug = requireNotNull(stand.zugStatus)
        require(zug.phase == ZugPhase.Zug && zug.prozug.begonnen && !zug.prozug.erfolgreichAbgeschlossen) { "Kein offener Zug." }
        val snapshot = zug.prozug
        // Die Originalwerte bleiben für die Standortzeilen und das Wiedereinschalten erhalten.
        val p = if (unversorgt.isEmpty()) snapshot else {
            val standorte = snapshot.verwaltungsVerpflichtungen.filter { it.id !in snapshot.versorgteStandorte }
            require(standorte.map { it.id.ecke }.containsAll(unversorgt)) { "Unbekannter Instandhaltungsstandort." }
            val felder = ZonenAuswertung.ermittle(stand, zug.spieler).filter { it.standort.position in unversorgt }
                .flatMap { it.felder }.mapTo(hashSetOf()) { it.position }
            snapshot.copy(
                verwaltungsVerpflichtungen = snapshot.verwaltungsVerpflichtungen.filterNot { it.id.ecke in unversorgt },
                zonenAbbauertraege = snapshot.zonenAbbauertraege.filterNot { it.standort in unversorgt },
                produktionsBuchungen = snapshot.produktionsBuchungen.filterNot { it.standort.feld in felder },
            )
        }
        val offen = p.verwaltungsVerpflichtungen.filter { it.id !in p.versorgteStandorte }
        val deltas = offen.associateTo(linkedMapOf<KartenEcke?, Map<Rohstoff, Int>>()) {
            it.id.ecke to it.auszahlbarerErtrag.plusMengen(it.bedarf, -1)
        }
        val rechnung = ZugRechnung(zug.spieler, stand.spieler.single { it.id == zug.spieler }.rohstoffe,
            pflichtBasis = stand, bewegungen = deltas, historischeZinszahlung = buchung?.zinsentfall == false,
            historischeGleisnutzung = buchung?.standortpruefung == false, unversorgt = unversorgt,
            historischeHafenpunkte = buchung?.hafenversorgung == false)
        val aufgehoben = rueckabwicklungen.filter { it.fertig }.mapNotNull { it.teilbeleg }
        return rechnung.spiegel(stand.copy(entwurf = rechnung,
            aufgehobeneTeilverkaeufe = stand.aufgehobeneTeilverkaeufe + aufgehoben,
            zugStatus = zug.copy(prozug = p.copy(
            versorgteStandorte = p.versorgteStandorte + offen.map { it.id },
            abbauErtraege = offen.fold(p.abbauErtraege) { summe, v -> summe.plusMengen(v.auszahlbarerErtrag) },
        ))))
    }

    private fun mitQuelle(s: SpielZustand, ort: KartenEcke?): SpielZustand {
        val bisher = requireNotNull(s.entwurf)
        if (ort == bisher.quelle) return s
        val rechnung = bisher.copy(quelle = ort)
        return rechnung.spiegel(s.copy(entwurf = rechnung))
    }

    private fun offeneZahlungen(s: SpielZustand): List<FaelligeVerbindlichkeit> {
        val p = s.zugStatus?.prozug ?: return emptyList()
        return p.verbindlichkeiten.filterNot { it.id in p.beglicheneVerbindlichkeiten }
    }

    /** Die Vorschau reserviert den Betrag, damit eine fällige Anleihe weiter umgeschuldet werden kann. */
    private fun vormerken(s: SpielZustand, zahlungen: List<FaelligeVerbindlichkeit>): SpielZustand {
        val rechnung = requireNotNull(s.entwurf)
        val betrag = zahlungen.fold(Geld.NULL) { summe, v -> summe + v.betrag }
        if (betrag.istNull()) return s
        return FinanzRegelwerk.kontoAendern(s.copy(entwurf = rechnung.copy(vorgemerkt = betrag)),
            KontoId.Spieler(rechnung.spieler), -betrag)
    }

    private fun zahlen(s: SpielZustand): SpielZustand = offeneZahlungen(s).fold(s) { stand, v ->
        ProzugRegelwerk.verbindlichkeitBegleichen(stand, SpielEreignis.VerbindlichkeitBeglichen(v.id.zugId, v.id))
    }

    internal fun buchen(basis: SpielZustand, buchung: SpielEreignis.ZugplanGebucht): SpielZustand {
        require(basis.einzelzug && basis.entwurf == null && basis.zugStatus?.zugId == buchung.zugId)
        var s = vorbereiten(basis, buchung.unversorgt, buchung.rueckabwicklungen, buchung)
        for ((ort, ereignis) in buchung.posten) {
            require(ereignis !is SpielEreignis.ZugplanGebucht && ereignis != SpielEreignis.ZugBeendet &&
                ereignis != SpielEreignis.EinzelzugAktiviert && ereignis != SpielEreignis.SeewegeAktualisiert)
            s = SpielRegelwerk.wendeAn(if (s.entwurf != null) mitQuelle(s, ort) else s, ereignis).getOrThrow()
        }
        if (s.zugStatus?.zugId != buchung.zugId) return s.copy(entwurf = null)
        val spieler = requireNotNull(s.aktiverSpieler)
        return abschliessen(s).mitAutomatik(spieler, buchung.automatik)
    }

    private fun SpielZustand.mitAutomatik(id: SpielerId, betriebe: Set<AutomatikBetrieb>): SpielZustand {
        if (spieler.single { it.id == id }.automatik == betriebe) return this
        return copy(spieler = spieler.map { if (it.id == id) it.copy(automatik = betriebe) else it })
    }

    fun sperren(s: SpielZustand): List<String> = buildList {
        val rechnung = s.entwurf ?: return@buildList
        val spieler = rechnung.spieler
        val netz = Verkehrsnetz(s, spieler)
        val frei = s.frei(spieler)
        if (frei.geld.istNegativ()) add("Reichskonto · Es fehlen ${(-frei.geld).zuMarkString()}.")
        val reserviert = s.reservierteWaren(spieler, netz)
        for (ort in netz.bereiche.keys) {
            val name = ort?.let { "Bereich (${it.x}, ${it.y})" } ?: "Hauptbereich"
            val rest = rechnung.bestand(s, netz, ort).plusMengen(reserviert[ort].orEmpty(), -1)
            val fehlt = rest.filterValues { it < 0 }
            if (fehlt.isNotEmpty()) add("$name · Es fehlen " + fehlt.entries.joinToString { "${-it.value} ${it.key.name.lowercase()}" } + ".")
        }
        for (u in rechnung.ueberschuesse(s)) {
            val name = u.standort?.let { "Bereich (${it.x}, ${it.y})" } ?: "Hauptbereich"
            add("$name · ${u.menge} Einheiten Lagerüberschuss.")
        }
        WaffenstillstandsAuswertung.zugabschlussSperre(s)?.let(::add)
    }

    internal fun abschliessen(s: SpielZustand): SpielZustand {
        val sperren = sperren(s)
        require(sperren.isEmpty()) { sperren.joinToString(" ") }
        val entwurf = requireNotNull(s.entwurf)
        val vorZahlung = if (entwurf.vorgemerkt.istNull()) s else FinanzRegelwerk.kontoAendern(
            s, KontoId.Spieler(entwurf.spieler), entwurf.vorgemerkt)
        val bezahlt = zahlen(vorZahlung)
        val zug = requireNotNull(bezahlt.zugStatus)
        require(offeneZahlungen(bezahlt).isEmpty()) { "Offene Pflichtzahlungen." }
        require(!bezahlt.frei(zug.spieler).geld.istNegativ()) { "Das Reichskonto ist nicht gedeckt." }
        val gebucht = entwurf.verteilen(bezahlt)
        return LagerRegelwerk.abschliessen(gebucht, zug.spieler).copy(
            zugStatus = zug.copy(prozug = zug.prozug.copy(erfolgreichAbgeschlossen = true)))
    }

    private fun quelle(s: SpielZustand, e: PlanEintrag): KartenEcke? {
        val spieler = requireNotNull(s.entwurf).spieler
        val netz = Verkehrsnetz(s, spieler)
        val a = e.aktion
        val ort = when (a) {
            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.firstOrNull {
                it.id == a.angebot && it.anbieter == spieler
            }?.let { return it.bereich }
            is SpielAktion.VerarbeitungAusfuehren -> ZonenAuswertung.verarbeitung(s, spieler)
                .firstOrNull { it.feld == a.feld }?.verwaltungsstandort
            is SpielAktion.SchieneBauen -> listOf(a.kante.anfang, a.kante.ende).firstOrNull(netz::kennt)
            is SpielAktion.EckGebaeudeBauen -> a.seeanschluss?.gegenhafen ?: a.ecke.takeIf(netz::kennt)
            is SpielAktion.EckGebaeudeAufwerten -> a.ecke
            is SpielAktion.FrachtschiffBauen -> a.hafen
            is SpielAktion.SeewegEinrichten -> a.hafenA
            is SpielAktion.LagerAktion.UeberschussBehandeln -> a.standort
            is SpielAktion.LagerAktion.Verlagern -> LagerAuswertung.lager(s, spieler).firstOrNull { it.ort == a.von }?.standort
            is SpielAktion.AnlageErrichten -> LagerAuswertung.baustandort(s, spieler, a.feld, a.anlage)
            else -> null
        }
        val anker = ort ?: e.bereich
        require(anker == null || netz.kennt(anker)) { "Der ausgewählte Bereich existiert nicht mehr." }
        val key = netz.ort(anker)
        if (key != null && (a is SpielAktion.HandelsangebotAnnehmen || a is SpielAktion.RohstoffHandeln)) {
            require(netz.punkte(key, nurVersorgte = false) > 0) {
                "Zum Handel benötigt dieser Bereich einen freien Hafen mit Zugang zum offenen Meer."
            }
        }
        return anker
    }

    fun auswerten(basis: SpielZustand, plan: PhasenPlan, engine: SpielEngine): PlanAuswertung = runCatching auswertung@ {
        val vorher = requireNotNull(basis.zugStatus)
        require(basis.einzelzug && vorher.phase == ZugPhase.Zug && vorher.zugId == plan.zugId &&
            vorher.spieler == plan.spieler && basis.entwurf == null) { "Der Zugplan ist veraltet." }
        val ereignisse = mutableListOf<SpielEreignis>()
        val start = if (vorher.prozug.begonnen) basis else {
            val beginn = SpielEreignis.ProzugBegonnen(plan.zugId)
            ereignisse += beginn
            SpielRegelwerk.wendeAn(basis, beginn).getOrThrow()
        }
        val snapshot = requireNotNull(start.zugStatus).prozug
        val pflichten = snapshot.verwaltungsVerpflichtungen.filter { it.id !in snapshot.versorgteStandorte }
        var s = vorbereiten(start, plan.unversorgt, plan.rueckabwicklungen)
        val versorgt = requireNotNull(s.zugStatus).prozug
        val pos = mutableListOf<Zugposten>()
        val vertraege = mutableListOf<Rueckabwicklungsvertrag>()
        val konflikte = mutableListOf<PlanKonflikt>()
        val bewegungen = mutableListOf<GeplanteBewegung>()
        val deltas = linkedMapOf<String, Pair<KartenEcke?, PlanBestand>>()
        fun konto(stand: SpielZustand) = stand.spieler.single { it.id == plan.spieler }
        for ((index, e) in plan.eintraege.withIndex()) {
            runCatching {
                val a = e.aktion
                // Auch ruhende Zeilen gehören genau einem Bereich an. Sie belegen weder
                // einen Lauf noch einen Handel und brauchen keine ausführbare Aktion.
                if (!e.geplant) {
                    require(!e.fest && e.einigungId == null) { "Ein Vertrag bleibt verbindlich." }
                    val ort = runCatching { quelle(s, e) }.getOrDefault(e.bereich)
                    deltas[e.id] = ort to PlanBestand(Geld.NULL, emptyMap())
                    return@runCatching
                }
                require(s.zugStatus?.zugId == plan.zugId && s.ergebnis == null) { "Der Zug ist bereits beendet." }
                require(a == null || !a.istPhasenSteuerung() && !a.istSofortigeVerhandlung() &&
                    a !is SpielAktion.VerwaltungsstandortVersorgen && a !is SpielAktion.VerbindlichkeitBegleichen) {
                    "Fixkosten werden automatisch eingeplant."
                }
                val ort = quelle(s, e)
                if (a is SpielAktion.VerarbeitungAusfuehren && ort in plan.unversorgt) {
                    deltas[e.id] = ort to PlanBestand(Geld.NULL, emptyMap())
                    return@runCatching
                }
                val vor = mitQuelle(s, ort)
                val folge = if (a != null) engine.anwenden(vor, a).getOrThrow() else {
                    val alt = requireNotNull(e.legacyEreignis)
                    require(alt is SpielEreignis.AnleiheGekauft || alt is SpielEreignis.AnleiheVerkauft)
                    de.teutonstudio.zentralbank.fachlogik.engine.SpielSchrittErgebnis(
                        SpielRegelwerk.wendeAn(vor, alt).getOrThrow(), listOf(alt))
                }
                if (a is SpielAktion.ZahlungsunfaehigkeitFeststellen || a is SpielAktion.SchuldenstrichDurchfuehren) {
                    require(index == plan.eintraege.indexOfLast { it.geplant } && vor.entwurf?.pflichtBasis != null) {
                        "Die Abwicklung erfordert einen Plan ohne freiwillige Ausgaben."
                    }
                    return@auswertung PlanAuswertung(folge.zustand, konflikte,
                        ereignisse + pos.map { it.ereignis } + folge.ereignisse)
                }
                // Nach einer zur Rettung notwendigen Kapitulation ist eine erneute
                // Zahlungsprüfung zulässig. Keine freiwilligen Ausgaben mit übernehmen.
                val pflichtBasis = vor.entwurf?.pflichtBasis?.takeIf { a is SpielAktion.KriegKapitulieren }?.let { basis ->
                    folge.ereignisse.fold(basis) { stand, ereignis ->
                        SpielRegelwerk.wendeAn(stand, ereignis).getOrThrow()
                    }
                }
                val nach = folge.zustand.let { it.copy(entwurf = it.entwurf?.copy(pflichtBasis = pflichtBasis)) }
                if (e.fest) plan.vertrag(e, vor, nach)?.let(vertraege::add)
                val delta = nach.entwurf?.bewegungen?.get(ort).orEmpty().plusMengen(vor.entwurf?.bewegungen?.get(ort).orEmpty(), -1)
                deltas[e.id] = ort to PlanBestand(konto(nach).geldkonto - konto(vor).geldkonto, delta)
                folge.ereignisse.forEach {
                    vor.geplanteBewegung(it)?.let(bewegungen::add)
                    pos += Zugposten(ort, it)
                }
                s = nach
            }.onFailure { fehler ->
                konflikte += PlanKonflikt(e.id, fehler.message ?: "Schritt nicht ausführbar.", position = index + 1)
            }
        }
        val zinsentfall = snapshot.verbindlichkeiten.any {
            it.id.art == VerbindlichkeitArt.UNVERMOEGEN && it.id !in snapshot.beglicheneVerbindlichkeiten &&
                it.id.anleihe in start.anleihen && it.id.anleihe !in s.anleihen
        }
        ereignisse += SpielEreignis.ZugplanGebucht(plan.zugId, pos, zinsentfall, plan.automatik,
            standortpruefung = basis.karte?.gitterringe == true, unversorgt = plan.unversorgt,
            rueckabwicklungen = plan.rueckabwicklungen.filter { it.fertig }, hafenversorgung = true)
        if (s.zugStatus?.zugId != plan.zugId) return@auswertung PlanAuswertung(s.copy(entwurf = null), konflikte, ereignisse)
        s = s.mitAutomatik(plan.spieler, plan.automatik)
        val zahlungen = offeneZahlungen(s)
        val netz = Verkehrsnetz(s, plan.spieler)
        val auswahl = netz.ort(plan.auswahl)
        s = mitQuelle(vormerken(s, zahlungen), auswahl)
        val r = requireNotNull(s.entwurf)
        val grenzen = ZonenAuswertung.verarbeitung(s, plan.spieler).distinctBy { it.feld }.map { ort ->
            val maximum = if (ort.verwaltungsstandort in plan.unversorgt) 0 else ort.maximaleLaeufe
            Laufgrenze(ort.feld, ort.verwaltungsstandort, ort.typ, maximum,
                s.zugStatus!!.prozug.produktionsBuchungen.filter { it.standort.feld == ort.feld }.sumOf { it.laeufe },
                AutomatikBetrieb(ort.feld, ort.typ) in plan.automatik)
        }
        val bereiche = netz.bereiche.map { (ort, orte) ->
            val lokal = pflichten.filter { netz.ort(it.id.ecke) == ort }
            val schritte = deltas.filterValues { netz.ort(it.first) == ort }
            val ertraege = lokal.filterNot { it.id.ecke in plan.unversorgt }.map { it.auszahlbarerErtrag }.summeRohstoffe()
            Bereichsplan(ort, orte, netz.punkte(ort), r.bestand(start, netz, ort, false), lokal,
                if (ort == null) zahlungen else emptyList(), ertraege,
                schritte.mapValues { it.value.second }, PlanBestand(konto(s).geldkonto, r.bestand(s, netz, ort)),
                versorgt.zonenAbbauertraege.filter { it.standort in orte }, versorgt.produktionsBuchungen,
                grenzen.filter { it.ort in orte },
                zonen = schritte.mapNotNull { (id, delta) -> delta.first?.takeIf { it in orte }?.let { id to it } }.toMap())
        }
        val aktiv = bereiche.first { it.ort == auswahl }
        val anfang = PlanBestand(konto(start).geldkonto, aktiv.anfang)
        var stand = PlanBestand(anfang.geld - zahlungen.fold(Geld.NULL) { summe, v -> summe + v.betrag },
            aktiv.anfang.plusMengen(aktiv.ertraege).plusMengen(aktiv.pflichten
                .filterNot { it.id.ecke in plan.unversorgt }.map { it.bedarf }.summeRohstoffe(), -1))
        val nachSchritt = plan.eintraege.associate { e ->
            stand = PlanBestand(stand.geld + (deltas[e.id]?.second?.geld ?: Geld.NULL),
                stand.rohstoffe.plusMengen(aktiv.schritte[e.id]?.rohstoffe.orEmpty()))
            e.id to stand
        }
        val schutz = netz.geschuetzt(plan, Verkehrsnetz(start, plan.spieler))
        PlanAuswertung(s, konflikte, ereignisse, anfang.rohstoffe, PlanVerlauf(anfang, nachSchritt, bewegungen,
            bereiche, sperren(s), schutz, vertraege))
    }.getOrElse { PlanAuswertung(basis, listOf(PlanKonflikt("", it.message ?: "Zugplan kann nicht berechnet werden."))) }
}
