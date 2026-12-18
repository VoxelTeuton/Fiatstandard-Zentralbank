package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.OffshoreRegelwerk
import de.teutonstudio.zentralbank.fachlogik.regelwerk.ProzugRegelwerk

object WirtschaftsAuswertung {
    /** Ertrag der angeschlossenen Zonen nach den automatischen Läufen, vor dem Verwaltungsverbrauch. */
    fun versorgungsErtrag(zustand: SpielZustand, spieler: SpielerId): Map<Rohstoff, Int> {
        val karte = zustand.karte ?: return emptyMap()
        if (!zustand.zonenwirtschaftAktiv || zustand.lagerwirtschaft == null || !karte.nahrungskette) {
            return KartenAuswertung.abbauErtrag(karte, spieler, zustand.konflikte)
        }
        return versorgungsErtragNachStandort(zustand, spieler).values.summeRohstoffe()
    }

    /** Nur angeschlossene Standorte liefern Erträge für die gemeinsame Versorgung. */
    fun versorgungsErtragNachStandort(zustand: SpielZustand, spieler: SpielerId): Map<KartenEcke, Map<Rohstoff, Int>> {
        val karte = zustand.karte ?: return emptyMap()
        if (!zustand.zonenwirtschaftAktiv || zustand.lagerwirtschaft == null || !karte.nahrungskette) {
            return KartenAuswertung.abbauErtragNachVerwaltungsstandort(karte, spieler, zustand.konflikte)
        }
        return ZonenAuswertung.ermittle(zustand, spieler)
            .filter { it.angeschlossen && it.standort.zustand == BauwerkZustand.INTAKT }
            .associate { it.standort.position to ZonenAuswertung.eigenproduktion(it, zustand.einzelzug).first }
    }

    /**
     * Der optionale bestätigte Stand unterscheidet Buchungen von Schritten, die
     * nur in der Vorschau des Phasenplans ausgeführt wurden.
     */
    fun fuerSpieler(
        zustand: SpielZustand,
        spieler: SpielerId,
        bestaetigt: ProzugStatus? = null,
        handelslinien: List<KantenBelegung> = zustand.karte?.belegung?.kanten.orEmpty(),
    ): WirtschaftsBeobachtung? {
        val karte = zustand.karte ?: return null
        if (zustand.spielabschnitt != Spielabschnitt.REGULAER) return null
        val zug = zustand.zugStatus?.takeIf { it.spieler == spieler }
        val naechster = if (zug != null && zug.phase in listOf(ZugPhase.Epizug, ZugPhase.Zug) && zustand.ergebnis == null) {
            val naechsteId = zug.zugId + 1
            val folge = zustand.copy(entwurf = null, zugStatus = ZugStatus(naechsteId, spieler, if (zustand.einzelzug) ZugPhase.Zug else ZugPhase.Prozug))
            stand(ProzugRegelwerk.beginnen(folge, SpielEreignis.ProzugBegonnen(naechsteId)), spieler, null, true)
        } else null
        val abholungen = zustand.zugStatus?.prozug?.oelabholungen.orEmpty().groupBy { it.auftrag.schiff }
        val eigeneHaefen = karte.belegung.eckenNachPosition
        val regulaer = karte.belegung.seewege.filter { it.besitzer == spieler }.map { route ->
            val start = if (route.richtung != FrachtRichtung.B_NACH_A) route.hafenA else route.hafenB
            val ziel = if (route.richtung != FrachtRichtung.B_NACH_A) route.hafenB else route.hafenA
            val hin = karte.kuerzesterWasserweg(route.hafenA, route.hafenB).orEmpty()
            val weg = if (route.richtung == FrachtRichtung.B_NACH_A) hin.asReversed() else hin
            val status = when {
                route.id in abholungen -> HandelswegZustand.OELABHOLUNG
                listOf(start, ziel).any { eigeneHaefen[it]?.let { h -> h.besitzer == spieler && h.zustand == BauwerkZustand.INTAKT } != true } ->
                    HandelswegZustand.UNTERBROCHEN
                karte.belegung.kriegseinheiten.any {
                    it.typ == KriegsEinheitTyp.KRIEGSSCHIFF &&
                        zustand.konflikte.any { konflikt -> konflikt.betrifft(spieler, it.besitzer) } &&
                        (start in listOf(it.position.anfang, it.position.ende) || ziel in listOf(it.position.anfang, it.position.ende))
                } -> HandelswegZustand.BLOCKIERT
                else -> HandelswegZustand.OFFEN
            }
            WirtschaftsHandelsweg(route.id, KartenOrt.Ecke(start), KartenOrt.Ecke(ziel), weg, status)
        }
        val gruppen = if (zustand.bankUndOffshoreRegelnAktiv) zustand.bohrinseln.bohrinselgruppen() else emptyMap()
        val auftraege = zustand.oelauftraege.filter { it.spieler == spieler }
        val beauftragteFelder = auftraege.mapTo(hashSetOf(), Oelauftrag::insel)
        val oel = auftraege.map { auftrag ->
            val fahrt = abholungen[auftrag.schiff]?.firstOrNull()
            val gruppe = gruppen[auftrag.insel] ?: listOf(auftrag.insel)
            val verfuegbar = gruppe.firstNotNullOfOrNull { feld ->
                OffshoreRegelwerk.befahrbarerWeg(zustand, auftrag.copy(insel = feld))?.let { feld to it }
            }
            val wasserweg = gruppe.firstNotNullOfOrNull { feld ->
                OffshoreRegelwerk.wasserweg(karte, auftrag.hafen, feld)?.let { feld to it }
            }
            val route = fahrt?.let { it.auftrag.insel to it.wasserweg } ?: verfuegbar ?: wasserweg
            val hafen = eigeneHaefen[auftrag.hafen]
            val status = when {
                fahrt != null -> HandelswegZustand.OELABHOLUNG
                gruppe.count(beauftragteFelder::contains) > 1 -> HandelswegZustand.UNTERBROCHEN
                wasserweg == null || hafen?.besitzer != spieler || hafen.zustand != BauwerkZustand.INTAKT ->
                    HandelswegZustand.UNTERBROCHEN
                verfuegbar == null -> HandelswegZustand.BLOCKIERT
                else -> HandelswegZustand.OFFEN
            }
            WirtschaftsHandelsweg("öl:${auftrag.schiff}", KartenOrt.Feld(route?.first ?: auftrag.insel),
                KartenOrt.Ecke(auftrag.hafen), route?.second.orEmpty().asReversed(), status)
        }
        val gesperrteSchienen = karte.belegung.kriegseinheiten.filter {
            it.typ == KriegsEinheitTyp.PANZER && zustand.konflikte.any { konflikt -> konflikt.betrifft(spieler, it.besitzer) }
        }.mapTo(hashSetOf()) { it.position }
        val schienen = handelslinien.map { linie ->
            val status = when {
                linie.zustand != BauwerkZustand.INTAKT -> HandelswegZustand.UNTERBROCHEN
                linie.position in gesperrteSchienen -> HandelswegZustand.BLOCKIERT
                else -> HandelswegZustand.OFFEN
            }
            WirtschaftsHandelsweg("Schiene:${linie.position}", KartenOrt.Ecke(linie.position.anfang),
                KartenOrt.Ecke(linie.position.ende), listOf(linie.position), status, schienenweg = true)
        }
        val bausperren = if (zustand.aktiverSpieler == spieler && zug != null &&
            (zug.phase in listOf(ZugPhase.Epizug, ZugPhase.Zug) || zustand.dualzugRegelnAktiv && zug.prozug.begonnen)
        ) {
            OffshoreRegelwerk.bohrinselBausperren(karte, spieler, zustand.bohrinseln, gruppen, auftraege)
        } else emptySet()
        return WirtschaftsBeobachtung(stand(zustand, spieler, bestaetigt, false), naechster,
            zustand.bohrinseln, regulaer + oel + schienen, bausperren)
    }

    private fun stand(
        zustand: SpielZustand,
        spieler: SpielerId,
        bestaetigt: ProzugStatus?,
        vorschau: Boolean,
    ): WirtschaftsStand {
        val zug = zustand.zugStatus?.takeIf { it.spieler == spieler && it.prozug.begonnen }
        val prozug = zug?.prozug
        val kontostand = zustand.spieler.single { it.id == spieler }.rohstoffe
        val pflichten = prozug?.verwaltungsVerpflichtungen.orEmpty().associateBy { it.id.ecke }
        val hatAbbauSnapshot = zustand.zonenwirtschaftAktiv && prozug != null
        val abbauNachFeld = prozug?.zonenAbbauertraege.orEmpty().associateBy { it.feld }
        val abbauNachZone = prozug?.zonenAbbauertraege.orEmpty().groupBy { it.standort }
        val buchungen = prozug?.produktionsBuchungen.orEmpty().groupBy { it.standort.feld }
        val laeufe = buchungen.mapValues { (_, liste) -> liste.sumOf { it.laeufe } }
        val bestaetigteLaeufe = bestaetigt?.produktionsBuchungen?.groupingBy { it.standort.feld }?.fold(0) { n, b -> n + b.laeufe }
        val zonen = ZonenAuswertung.ermittle(zustand, spieler).map { zone ->
            val ecke = zone.standort.position
            val typ = zone.standort.typ
            val lager = zustand.zonenBestand(spieler, ecke)
            val pflicht = pflichten[ecke]
            val istBelagert = zone.standort.zustand == BauwerkZustand.BELAGERT
            val ruht = zug != null && ecke in zustand.entwurf?.unversorgt.orEmpty()
            val zoneWarGetrennt = if (prozug != null) ecke in prozug.abgetrennteStandorte else !zone.angeschlossen
            val betrieb = !ruht && !istBelagert && (zone.angeschlossen || zustand.zonenwirtschaftAktiv)
            val aktiverVerwaltungssaldo = !ruht && !istBelagert && (betrieb || !zustand.zonenwirtschaftAktiv)
            val status = when {
                istBelagert -> ZonenVerbindung.BELAGERT
                zone.angeschlossen -> ZonenVerbindung.ANGESCHLOSSEN
                else -> ZonenVerbindung.ABGETRENNT
            }
            val belagerung = zustand.belagerungen.firstOrNull { it.standort == ecke }
            // Bei einem bereits eröffneten Zug gilt noch der damals festgestellte Bedarf.
            val bedarf = when {
                ruht -> emptyMap()
                pflicht?.typ == typ -> listOf(pflicht.bedarf, pflicht.eigenversorgung).summeRohstoffe()
                else -> BauteilTyp.valueOf(typ.name).verbrauch
            }
            val abbau = when {
                hatAbbauSnapshot -> abbauNachZone[ecke].orEmpty().map { it.mengen }.summeRohstoffe()
                betrieb -> zone.bruttoErtrag
                else -> emptyMap()
            }
            val lokalerErtrag = if (zustand.lagerwirtschaft == null) zone.bruttoErtrag
                else ZonenAuswertung.eigenproduktion(zone, zustand.einzelzug, bedarf).first
            val lokalerFehlbedarf = bedarf.mapValues { (art, menge) ->
                (menge - lokalerErtrag.getOrDefault(art, 0)).coerceAtLeast(0)
            }.filterValues { it > 0 }
            val rest = pflicht?.bedarf ?: if (zustand.lagerwirtschaft != null) lokalerFehlbedarf else
                bedarf.mapValues { (r, n) -> (n - abbau.getOrDefault(r, 0)).coerceAtLeast(0) }.filterValues { it > 0 }
            val istVersorgt = pflicht?.id in prozug?.versorgteStandorte.orEmpty()
            val wirdBestaetigt = bestaetigt == null || pflicht?.id in bestaetigt.versorgteStandorte
            val fehlend = if (istVersorgt) emptyMap() else rest.mapValues { (r, m) ->
                (m - (if (!zoneWarGetrennt || !zustand.zonenwirtschaftAktiv) kontostand else lager).getOrDefault(r, 0))
                    .coerceAtLeast(0)
            }.filterValues { it > 0 }
            val versorgung = when {
                !aktiverVerwaltungssaldo -> ZonenVersorgung.GESPERRT
                rest.isEmpty() -> ZonenVersorgung.SELBSTVERSORGER
                istVersorgt -> ZonenVersorgung.VERSORGT
                fehlend.isEmpty() -> ZonenVersorgung.DECKBAR
                else -> ZonenVersorgung.UNTERVERSORGT
            }
            val grund = when {
                ruht -> "Instandhaltung ausgesetzt"
                istBelagert -> "Belagert"
                zone.angeschlossen && zustand.zonenLager.any { it.spieler == spieler && it.standort == ecke } ->
                    if (zustand.einzelzug) "Anschluss wiederhergestellt · Gemeinsamer Bestand"
                    else "Anschluss wiederhergestellt · Übertrag im nächsten Prozug"
                zone.angeschlossen -> null
                zone.wegOhneSperren?.any {
                    it is TransportAbschnitt.Frachtschiff && prozug?.oelabholungen.orEmpty().any { a ->
                        a.auftrag.schiff == it.seewegId
                    }
                } == true -> "Frachter holt Rohöl"
                zone.wegOhneSperren != null -> "Handelsweg blockiert"
                else -> "Kein befahrbarer Weg zum Hauptbahnhof"
            }
            val buchung = when {
                !aktiverVerwaltungssaldo || (zoneWarGetrennt && zustand.zonenwirtschaftAktiv && fehlend.isNotEmpty()) ->
                    WirtschaftsBuchung.RUHT
                vorschau -> WirtschaftsBuchung.VORSCHAU
                istVersorgt && wirdBestaetigt -> WirtschaftsBuchung.GEBUCHT
                else -> WirtschaftsBuchung.GEPLANT
            }
            val verwaltung = GebaeudeWirtschaft(KartenOrt.Ecke(ecke), typ.name, emptyMap(), bedarf, buchung)
            val gebaeude = zone.felder.map { feld ->
                val typFeld = (feld.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
                val rezept = typFeld?.let(zone.karte::rezept)
                val anzahl = laeufe.getOrDefault(feld.position, 0)
                val abgebaut = if (hatAbbauSnapshot) abbauNachFeld[feld.position]?.takeIf { it.standort == ecke }
                    ?.mengen.orEmpty() else zone.abbau[feld.position].orEmpty()
                val aktiv = betrieb && feld.zustand != AnlagenZustand.ZERSTOERT
                val zustandFeld = when {
                    !aktiv || buchung == WirtschaftsBuchung.RUHT -> WirtschaftsBuchung.RUHT
                    abgebaut.isNotEmpty() -> buchung
                    anzahl > 0 && (bestaetigteLaeufe == null || bestaetigteLaeufe.getOrDefault(feld.position, 0) >= anzahl) ->
                        WirtschaftsBuchung.GEBUCHT
                    anzahl > 0 -> WirtschaftsBuchung.GEPLANT
                    else -> WirtschaftsBuchung.MOEGLICH
                }
                val name = typFeld?.name ?: when (val anlage = feld.anlage) {
                    is FeldAnlage.Abbaueinheit -> "${anlage.rohstoff.name} · Abbau"
                    else -> "Geschäftsbank"
                }
                val einsatz = when {
                    !aktiv -> emptyMap()
                    anzahl > 0 && typFeld != null && typFeld.rezepte.size > 1 ->
                        buchungen.getValue(feld.position).map { lauf ->
                            val variante = typFeld.rezepte.first { it.zutat == lauf.zutat }
                            variante.verbrauch.mapValues { it.value * lauf.laeufe }
                        }.summeRohstoffe()
                    else -> rezept?.verbrauch.orEmpty().mapValues { it.value * anzahl.coerceAtLeast(1) }
                }
                GebaeudeWirtschaft(
                    KartenOrt.Feld(feld.position), name,
                    if (!aktiv) emptyMap() else abgebaut.ifEmpty {
                        if (rezept?.produktionsArt != ProduktionsArt.VERARBEITUNG) emptyMap()
                        else rezept.ertrag.mapValues { it.value * anzahl.coerceAtLeast(1) }
                    },
                    einsatz,
                    zustandFeld,
                )
            }
            val lieferungen = prozug?.oelabholungen.orEmpty().filter { it.auftrag.hafen == ecke }.sumOf { it.menge }
            val uebertrag = prozug?.uebertrageneZonenlager.orEmpty().firstOrNull { it.standort == ecke }?.bestand.orEmpty()
            val wirtschaftsBauten = listOf(verwaltung) + gebaeude
            val fertigung = gebaeude.filter {
                val feld = (it.ort as? KartenOrt.Feld)?.position
                feld != null && laeufe.getOrDefault(feld, 0) > 0
            }.flatMap { listOf(it.plus, it.minus.mapValues { (_, menge) -> -menge }) }
            val verwaltungssaldo = if (buchung == WirtschaftsBuchung.RUHT) emptyList()
                else listOf(abbau, bedarf.mapValues { -it.value })
            val saldo = (verwaltungssaldo + fertigung + listOf(mapOf(Rohstoff.ROHOEL to lieferungen), uebertrag))
                .summeRohstoffe()
            ZonenBeobachtung(ecke, typ, status, versorgung, grund, saldo, lager, fehlend, wirtschaftsBauten,
                belagerung?.fuehrenderBelagerer, belagerung?.gespeicherterErtrag.orEmpty(),
                (zone.weg ?: zone.wegOhneSperren).orEmpty().flatMap {
                    when (it) {
                        is TransportAbschnitt.Handelslinie -> listOf(it.kante)
                        is TransportAbschnitt.Frachtschiff -> it.wasserweg
                    }
                },
                versorgungOptional = !istBelagert && zoneWarGetrennt && zustand.zonenwirtschaftAktiv,
                laufenderFehlbedarf = lokalerFehlbedarf,
                eigenversorgung = !ruht && lokalerFehlbedarf.isEmpty(),
                lagerdecktFehlbedarf = lokalerFehlbedarf.isNotEmpty() &&
                    lokalerFehlbedarf.all { (art, menge) -> lager.getOrDefault(art, 0) >= menge },
            )
        }
        val inseln = zustand.bohrinseln.filter { it.besitzer == spieler || !vorschau }.map { insel ->
            val verladen = prozug?.oelabholungen.orEmpty().firstOrNull { it.auftrag.insel == insel.feld }?.menge ?: 0
            val gebucht = insel.feld in prozug?.abgebautesOel.orEmpty()
            val status = when {
                vorschau -> WirtschaftsBuchung.VORSCHAU
                gebucht && (bestaetigt == null || insel.feld in bestaetigt.abgebautesOel) -> WirtschaftsBuchung.GEBUCHT
                else -> WirtschaftsBuchung.GEPLANT
            }
            GebaeudeWirtschaft(KartenOrt.Feld(insel.feld), "Bohrinsel", mapOf(Rohstoff.ROHOEL to 1),
                if (verladen > 0) mapOf(Rohstoff.ROHOEL to verladen) else emptyMap(), status)
        }
        val reich = zonen.filter { zone ->
            if (prozug != null && zustand.zonenwirtschaftAktiv) {
                zone.standort in pflichten && zone.standort !in prozug.abgetrennteStandorte
            } else zone.zustand == ZonenVerbindung.ANGESCHLOSSEN ||
                (!zustand.zonenwirtschaftAktiv && zone.zustand == ZonenVerbindung.ABGETRENNT)
        }
        return WirtschaftsStand(zonen, reich.map(ZonenBeobachtung::saldo).summeRohstoffe(), inseln)
    }
}
