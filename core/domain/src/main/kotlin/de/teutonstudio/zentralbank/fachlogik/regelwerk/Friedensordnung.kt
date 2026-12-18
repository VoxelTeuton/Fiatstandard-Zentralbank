package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Eine Entscheidung pro Krieg und Wechsel. Beute wird bereits am Standort verbucht. */
internal object Friedensordnung {
    private fun SpielZustand.krieg(id: KriegId) = konflikte.single { it.id == id }
    private fun Konflikt.seite(id: SpielerId) = if (id in aggressoren) aggressoren else verteidiger

    fun entscheiden(start: SpielZustand, id: KriegId): SpielZustand {
        val siege = start.offeneSiege.filter { it.krieg == id }
        require(siege.isNotEmpty())
        val krieg = start.krieg(id)
        val haupt = siege.filter { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }
        val besiegt = haupt.map { it.verteidiger }.distinct()
        val parteien = besiegt.filterNot(krieg::istAlliierter)
        var s = start.copy(offeneSiege = start.offeneSiege - siege.toSet()).ersetzeAngebot(id)
        for (spieler in besiegt.filter(krieg::istAlliierter)) {
            s = austreten(s, id, spieler, haupt.filter { it.verteidiger == spieler })
        }
        val rest = s.konflikte.singleOrNull { it.id == id } ?: return s
        val normale = siege.filter { it.typ != EckGebaeudeTyp.HAUPTBAHNHOF }
        val beteiligte = rest.teilnehmer
        val neu = FriedensvertragId("frieden-" + s.naechsteFriedensvertragNummer)
        if (parteien.isNotEmpty()) {
            val verlierer = parteien.toSet()
            val sieger = if (verlierer.size == 1) beteiligte - rest.seite(verlierer.single()) else emptySet()
            val remis = sieger.isEmpty()
            val vertrag = Friedensvertrag(neu, id, beteiligte, gewinner = sieger,
                verlierer = if (remis) emptySet() else verlierer,
                unentschiedeneTeilnehmer = if (remis) beteiligte else beteiligte - sieger - verlierer,
                ausscheidendeTeilnehmer = beteiligte)
            val art = if (remis) Friedensart.UNENTSCHIEDEN else Friedensart.MILITAERSIEG
            return vollziehen(s, Kriegsurkunde(s.rundenzähler, art,
                siege.filterNot { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF && krieg.istAlliierter(it.verteidiger) }, vertrag))
        }
        if (normale.isEmpty()) return s
        val fuehrer = normale.firstOrNull { it.sieger in beteiligte && it.verteidiger in beteiligte }?.sieger
        val sieger = if (fuehrer == null) emptySet() else rest.seite(fuehrer)
        val vertrag = Friedensvertrag(neu, id, beteiligte, gewinner = sieger,
            verlierer = beteiligte - sieger, ausscheidendeTeilnehmer = beteiligte)
        val urkunde = Kriegsurkunde(s.rundenzähler, Friedensart.ANGEBOT,
            normale.sortedBy { it.sieger != fuehrer }, vertrag,
            stand = if (fuehrer == null) Friedensstand.GEGENSTANDSLOS else Friedensstand.ENTWURF)
        return s.copy(kriegsurkunden = s.kriegsurkunden + konditionen(s, urkunde),
            naechsteFriedensvertragNummer = s.naechsteFriedensvertragNummer + 1)
    }

    private fun SpielZustand.ersetzeAngebot(id: KriegId): SpielZustand {
        val krieg = krieg(id)
        return copy(
            konflikte = konflikte - krieg + krieg.copy(status = KriegsStatus.AKTIV),
            friedensvertraege = friedensvertraege.filterNot { it.krieg == id && it.abgeschlossenInRunde == null },
            kriegsurkunden = kriegsurkunden.map {
                if (it.vertrag.krieg == id && it.offen) it.copy(stand = Friedensstand.GEGENSTANDSLOS) else it
            })
    }

    fun austreten(start: SpielZustand, id: KriegId, spieler: SpielerId,
                  siege: List<Belagerungssieg> = emptyList()): SpielZustand {
        val s = start.ersetzeAngebot(id)
        val krieg = s.krieg(id)
        require(krieg.istAlliierter(spieler))
        val seite = requireNotNull(krieg.seiteVon(spieler))
        val sperre = Beitrittssperre(spieler, seite, Math.addExact(s.rundenzähler, 15))
        val neu = krieg.copy(sperren = krieg.sperren.filter { it.freiAb > s.rundenzähler } + sperre,
            kapitulationen = if (siege.isEmpty()) krieg.kapitulationen + spieler else krieg.kapitulationen)
        val v = Friedensvertrag(FriedensvertragId("frieden-" + s.naechsteFriedensvertragNummer), id,
            krieg.teilnehmer, verlierer = setOf(spieler), unentschiedeneTeilnehmer = krieg.teilnehmer - spieler,
            ausscheidendeTeilnehmer = setOf(spieler), kapitulationen = if (siege.isEmpty()) setOf(spieler) else emptySet())
        return vollziehen(s.copy(konflikte = s.konflikte - krieg + neu),
            Kriegsurkunde(s.rundenzähler, Friedensart.AUSTRITT, siege, v))
    }

    private fun forderungen(s: SpielZustand, v: Friedensvertrag) = v.entstehendeAnleihen.map { id ->
        Friedensforderung(s.anleihen.getValue(id), requireNotNull(AnleihenAuswertung.besitzer(s, id)))
    }

    private fun konditionen(s: SpielZustand, u: Kriegsurkunde): Kriegsurkunde {
        val v = u.vertrag
        val anteile = KonfliktRegelwerk.schuldUebertragungen(s, v.gewinner, v.verlierer)
        val neu = v.copy(schuldUebertragungen = anteile)
        val (probe, vollzug) = KonfliktRegelwerk.schuldenUmschichten(s, neu)
        return u.copy(vertrag = neu, forderungen = forderungen(probe, vollzug))
    }

    /** Ändert sich die zu unterschreibende Leistung, verfallen alle bisherigen Freigaben. */
    fun abgleichen(s: SpielZustand): SpielZustand {
        if (s.entwurf != null || s.kriegsurkunden.none { it.offen }) return s
        val urkunden = s.kriegsurkunden.map { u ->
            if (!u.offen) return@map u
            val k = s.konflikte.find { it.id == u.vertrag.krieg }
            if (k == null || k.teilnehmer != u.vertrag.beteiligteSpieler || s.ergebnis != null)
                return@map u.copy(stand = Friedensstand.GEGENSTANDSLOS)
            val neu = konditionen(s, u)
            if (neu.forderungen == u.forderungen &&
                neu.vertrag.schuldUebertragungen.map { it.betrag } == u.vertrag.schuldUebertragungen.map { it.betrag }) neu
            else neu.copy(stand = Friedensstand.ENTWURF, unterschriften = emptyMap(), fassung = u.fassung + 1)
        }
        if (urkunden == s.kriegsurkunden) return s
        val zurueckgesetzt = s.kriegsurkunden.filter { it.stand == Friedensstand.ANGEBOTEN }
            .map { it.vertrag.krieg }.toSet() - urkunden.filter { it.stand == Friedensstand.ANGEBOTEN }
            .map { it.vertrag.krieg }.toSet()
        return s.copy(kriegsurkunden = urkunden, konflikte = s.konflikte.mapTo(linkedSetOf()) {
            if (it.id in zurueckgesetzt) it.copy(status = KriegsStatus.AKTIV) else it
        })
    }

    fun antwort(s: SpielZustand, e: SpielEreignis.KriegsurkundeBeantwortet): SpielZustand {
        val u = s.kriegsurkunden.single { it.vertrag.id == e.vertrag }
        require(e.spieler !in s.ausgeschiedeneSpieler && u.darfZeichnen(e.spieler)) { "Keine offene Unterschrift." }
        require(e.fassung == u.fassung) { "Die Bedingungen haben sich geändert. Bitte erneut prüfen." }
        if (e.ablehnen) {
            require(u.offen && e.zeichen.isEmpty()) { "Ein militärischer Sieg ist verbindlich." }
            return s.ersetzen(u.copy(stand = Friedensstand.ABGELEHNT, abgelehntVon = e.spieler))
        }
        require(Unterschrift.gueltig(e.zeichen)) { "Die Unterschrift fehlt oder ist ungültig." }
        val neu = u.copy(unterschriften = u.unterschriften + (e.spieler to e.zeichen.trim()))
        if (!u.offen) return s.ersetzen(neu)
        if (neu.unterschriften.keys != u.vertrag.beteiligteSpieler)
            return s.ersetzen(neu.copy(stand = Friedensstand.ANGEBOTEN))
        return vollziehen(s, neu.copy(vertrag = u.vertrag.copy(angenommenVon = neu.unterschriften.keys)))
    }

    private fun SpielZustand.ersetzen(u: Kriegsurkunde): SpielZustand {
        val status = when (u.stand) {
            Friedensstand.ANGEBOTEN -> KriegsStatus.FRIEDEN_ANGEBOTEN
            Friedensstand.ABGELEHNT -> KriegsStatus.AKTIV
            else -> null
        }
        val vorhanden = kriegsurkunden.any { it.vertrag.id == u.vertrag.id }
        return copy(
            konflikte = if (status == null) konflikte else konflikte.mapTo(linkedSetOf()) {
                if (it.id == u.vertrag.krieg) it.copy(status = status) else it
            },
            kriegsurkunden = if (vorhanden) kriegsurkunden.map { if (it.vertrag.id == u.vertrag.id) u else it }
                else kriegsurkunden + u,
        )
    }

    private fun vollziehen(s: SpielZustand, u: Kriegsurkunde): SpielZustand {
        val nachher = KonfliktRegelwerk.friedenAbschliessen(s,
            u.vertrag.copy(abgeschlossenInRunde = s.rundenzähler), militaerisch = u.art != Friedensart.ANGEBOT)
        val v = nachher.friedensvertraege.single { it.id == u.vertrag.id }
        val zug = nachher.zugStatus
        val getilgt = s.anleihen.keys - nachher.anleihen.keys
        val neu = if (zug == null || getilgt.isEmpty()) nachher else nachher.copy(zugStatus = zug.copy(
            prozug = zug.prozug.copy(verbindlichkeiten = zug.prozug.verbindlichkeiten.filterNot { it.id.anleihe in getilgt },
                beglicheneVerbindlichkeiten = zug.prozug.beglicheneVerbindlichkeiten.filterNot { it.anleihe in getilgt }.toSet())))
        return neu.ersetzen(u.copy(stand = Friedensstand.VOLLZOGEN, vertrag = v, forderungen = forderungen(neu, v)))
    }
}
