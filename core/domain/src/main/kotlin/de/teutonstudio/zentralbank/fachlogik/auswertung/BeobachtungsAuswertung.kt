package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*

object BeobachtungsAuswertung {
    fun fuerSpieler(
        zustand: SpielZustand,
        spieler: SpielerId,
        bestaetigterProzug: ProzugStatus? = null,
    ): SpielBeobachtung {
        require(zustand.spieler.any { it.id == spieler }) { "Unbekannter Spieler: ${spieler.wert}." }
        val karte = zustand.karte
        val netzKarte = zustand.karteMitHandelswegen()
        val handelslinien = karte?.belegung?.kanten.orEmpty().sortedWith(compareBy({ it.position.anfang }, { it.position.ende }))
        val wirtschaft = WirtschaftsAuswertung.fuerSpieler(zustand, spieler, bestaetigterProzug, handelslinien)
        val erreichbarkeit = netzKarte?.let { kartenErreichbarkeit(zustand, it) }
        val anlagen = netzKarte?.let { KartenAuswertung.feldAnlagenAuswertung(it, zustand.konflikte) }.orEmpty()
        val spielerBeobachtungen = zustand.spieler.mapIndexed { index, eintrag ->
            spielerBeobachtung(zustand, eintrag, index, erreichbarkeit, anlagen)
        }
        return SpielBeobachtung(
            betrachtenderSpieler = spieler,
            regelVersion = zustand.regelVersion,
            handelsbelege = zustand.belegeFuer(spieler),
            freieFrachter = FlottenAuswertung.freieFrachter(zustand, spieler),
            freiVerfuegbar = if (zustand.mk3) zustand.frei(spieler) else null,
            zahlungskalender = zustand.anleihen.values.mapNotNull { papier ->
                val inhaber = AnleihenAuswertung.besitzer(zustand, papier.id) ?: return@mapNotNull null
                if (papier.emittent == spieler || inhaber == KontoId.Spieler(spieler))
                    Zahlungsreihe(papier, inhaber, AnleihenAuswertung.offeneForderung(papier)) else null
            }.sortedBy { it.anleihe.faelligkeitsRunde },
            runde = zustand.rundenzähler,
            zug = zustand.zugStatus?.let { zug ->
                ZugBeobachtung(
                    zugId = zug.zugId,
                    aktiverSpieler = zug.spieler,
                    phase = zug.phase,
                    prozugBegonnen = zug.prozug.begonnen,
                    prozugAbgeschlossen = zug.prozug.erfolgreichAbgeschlossen,
                )
            },
            spieler = spielerBeobachtungen,
            markt = MarktBeobachtung(
                preise = Rohstoff.entries.map { rohstoff ->
                    RohstoffPreisBeobachtung(rohstoff, zustand.marktpreise[rohstoff] ?: Geld.NULL)
                },
                leitzinsBasispunkte = zustand.leitzins.wert,
                bankkonto = zustand.bankkonto,
                auslandskonto = zustand.auslandskonto,
                inflationsWarenkorb = zustand.inflationsWarenkorb,
                vergleichsWarenkorb = zustand.warenkorb,
                preisinflation = zustand.rundenwerte.lastOrNull()?.preisinflation,
            ),
            preisHistorie = zustand.preisHistorie.map { snapshot ->
                PreisSnapshotBeobachtung(
                    zeitpunkt = snapshot.zeitpunkt,
                    preise = Rohstoff.entries.map { rohstoff ->
                        RohstoffPreisBeobachtung(rohstoff, snapshot.marktpreise[rohstoff] ?: Geld.NULL)
                    },
                )
            },
            aussenhandelsHistorie = zustand.aussenhandelsHistorie.map { bilanz ->
                AussenhandelsBilanzBeobachtung(
                    runde = bilanz.runde,
                    werte = Rohstoff.entries.map { rohstoff ->
                        RohstoffBilanzBeobachtung(
                            rohstoff = rohstoff,
                            geld = bilanz.geldNachRohstoff.getOrDefault(rohstoff, Geld.NULL),
                            menge = bilanz.mengeNachRohstoff.getOrDefault(rohstoff, 0),
                        )
                    },
                )
            },
            inflationsHistorie = zustand.rundenwerte.mapNotNull { werte ->
                werte.preisinflation?.let { inflation ->
                    InflationswertBeobachtung(werte.runde, inflation)
                }
            },
            karte = karte?.let { kartenBeobachtung(zustand, it, requireNotNull(erreichbarkeit), spieler, wirtschaft, handelslinien) },
            angebote = alleAngebote(zustand),
            kriege = zustand.konflikte.sortedBy { it.id.wert },
            friedensvertraege = zustand.friedensvertraege.sortedBy { it.id.wert },
            belagerungen = zustand.belagerungen.sortedBy { it.standort },
            schuldenstriche = zustand.schuldenstriche,
            zentralbankGeldschoepfungen = zustand.zentralbankGeldschoepfungen,
            ergebnis = zustand.ergebnis,
            wirtschaft = wirtschaft,
            lager = LagerAuswertung.beobachtung(zustand, spieler),
            startaufstellung = if (karte != null && zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL &&
                zustand.aktiverSpieler == spieler
            ) StartaufstellungBeobachtung(
                zustand.rundeNullRestbestand, zustand.rundeNullFreieWirtschaftseinheiten, karte.formatVersion,
            ) else null,
        )
    }

    private fun spielerBeobachtung(
        zustand: SpielZustand,
        spieler: Spieler,
        sitz: Int,
        erreichbarkeit: KartenErreichbarkeit?,
        anlagen: Map<KartenFeld, FeldAnlagenAuswertung>,
    ): SpielerBeobachtung {
        val karte = zustand.karte
        val verwaltung = karte?.belegung?.ecken.orEmpty()
            .filter { it.besitzer == spieler.id && it.zustand != BauwerkZustand.ZERSTOERT }
            .sortedBy { it.position }
        val erreichbar = erreichbarkeit?.felder?.get(spieler.id).orEmpty().sortedMitKartenfeldern()
        val bewertung = MarktAuswertung.spielerBewertung(zustand, spieler.id, anlagen)
        val ertrag = karte?.let { KartenAuswertung.anlagenErtrag(it, spieler.id, anlagen) }
        val abbauErtrag = ertrag?.abbau.orEmpty()
        val produktionsErtrag = ertrag?.verarbeitung.orEmpty()
        val gesamtErtrag = (abbauErtrag.keys + produktionsErtrag.keys).associateWith { rohstoff ->
            abbauErtrag.getOrDefault(rohstoff, 0) + produktionsErtrag.getOrDefault(rohstoff, 0)
        }
        val versorgung = karte?.let {
            KartenAuswertung.verwaltungsStandorte(it, spieler.id)
                .flatMap { standort -> standort.bedarf.entries }
                .groupBy(Map.Entry<Rohstoff, Int>::key, Map.Entry<Rohstoff, Int>::value)
                .mapValues { it.value.sum() }
        }.orEmpty()
        val einheiten = karte?.belegung?.kriegseinheiten.orEmpty()
            .filter { it.besitzer == spieler.id }
            .sortedBy { it.id }
            .map { KriegsEinheitBeobachtung(it.id, it.typ, it.besitzer, it.ort) }
        val kriege = zustand.konflikte.filter { spieler.id in it.teilnehmer }.sortedBy { it.id.wert }
        val offeneAnleihen = zustand.anleihen.values.filter { it.emittent == spieler.id }
            .sortedBy { it.id.wert }
            .map { anleihe ->
                AnleiheBeobachtung(
                    id = anleihe.id,
                    emittent = anleihe.emittent,
                    glaeubiger = requireNotNull(AnleihenAuswertung.besitzer(zustand, anleihe.id)),
                    nennwert = anleihe.nennwert,
                    rueckkaufsbetrag = anleihe.nennwert,
                    zinsBasispunkte = anleihe.zinsBasispunkte,
                    laufzeitRunden = anleihe.laufzeitRunden,
                    emissionsRunde = anleihe.emissionsRunde,
                    faelligkeitsRunde = anleihe.faelligkeitsRunde,
                    geleisteteZinszahlungen = anleihe.geleisteteZinszahlungen,
                    bankstandort = zustand.anleiheBankstandorte[anleihe.id],
                    zinsbetrag = anleihe.zinsbetrag?.takeUnless {
                        it == AnleihenAuswertung.zinszahlung(anleihe.nennwert, anleihe.zinsBasispunkte)
                    },
                )
            }
        val handel = buildList {
            zustand.handelsAngebote.filter {
                it.status != HandelsAngebotStatus.OFFEN &&
                    (it.anbieter == spieler.id || it.empfaenger == spieler.id)
            }.forEach {
                add(AbgeschlossenesHandelsgeschaeftBeobachtung(
                    "handel-${it.id.wert}",
                    "ROHSTOFF",
                    if (it.anbieter == spieler.id) it.empfaenger else it.anbieter,
                    it.status.name,
                ))
            }
            zustand.anleihenAngebote.filter {
                it.status != HandelsAngebotStatus.OFFEN &&
                    (it.anbieter == spieler.id || it.empfaenger == spieler.id)
            }.forEach {
                add(AbgeschlossenesHandelsgeschaeftBeobachtung(
                    "anleihe-${it.id.wert}",
                    "ANLEIHE",
                    if (it.anbieter == spieler.id) it.empfaenger else it.anbieter,
                    it.status.name,
                ))
            }
        }.sortedBy { it.id }
        return SpielerBeobachtung(
            sitzPosition = sitz,
            id = spieler.id,
            name = spieler.name,
            spielstil = spieler.spielstil,
            aktiv = spieler.id !in zustand.ausgeschiedeneSpieler,
            ausgeschieden = spieler.id in zustand.ausgeschiedeneSpieler,
            amZug = zustand.aktiverSpieler == spieler.id,
            marktwert = bewertung.bekannterWert,
            marktwertFehlendePreise = bewertung.fehlendePreise,
            rohstoffe = Rohstoff.entries.map {
                RohstoffBestandBeobachtung(it, spieler.rohstoffe.getOrDefault(it, 0))
            },
            geld = spieler.geldkonto,
            anleihenImBesitz = spieler.anleihen.sortedBy { it.wert },
            offeneEigeneAnleihen = offeneAnleihen,
            bauteile = BauteilTyp.entries.map {
                BauteilBestandBeobachtung(it, spieler.bauteile.getOrDefault(it, 0))
            },
            gesamtertragJeRunde = rohstoffListe(gesamtErtrag),
            produktionsmengenJeRohstoff = rohstoffListe(produktionsErtrag),
            gesamteVersorgungskosten = rohstoffListe(versorgung),
            abgeschlosseneHandelsgeschaefte = handel,
            kontrollierteVerwaltungsstandorte = verwaltung.map { it.position },
            erreichbareWirtschaftsstandorte = erreichbar,
            einheiten = einheiten,
            kriege = kriege.map { it.id },
            allianzen = kriege.filter { krieg ->
                krieg.aggressoren.size > 1 && spieler.id in krieg.aggressoren ||
                    krieg.verteidiger.size > 1 && spieler.id in krieg.verteidiger
            }.map { it.id },
            waffenstillstaende = kriege.flatMap { it.waffenstillstaende }
                .filter { it.enthaelt(spieler.id) }
                .distinct()
                .sortedWith(compareBy({ it.erster.wert }, { it.zweiter.wert })),
            kapitulationen = zustand.friedensvertraege.filter {
                spieler.id in it.kapitulationen
            }.sortedBy { it.id.wert }.map { it.id },
            friedensvertraege = zustand.friedensvertraege.filter {
                spieler.id in it.beteiligteSpieler
            }.sortedBy { it.id.wert }.map { it.id },
        )
    }

    private data class KartenErreichbarkeit(
        val ecken: Map<SpielerId, Set<KartenEcke>>,
        val felder: Map<SpielerId, Set<KartenFeld>>,
    )

    private fun kartenErreichbarkeit(zustand: SpielZustand, karte: Spielkarte): KartenErreichbarkeit {
        // Auch ausgeschiedene Spieler bleiben in der öffentlichen Spielerübersicht
        // enthalten. Nur die Karten-Kontrolle blendet sie später wie bisher aus.
        val ecken = zustand.spieler.associate { spieler ->
            spieler.id to ErreichbarkeitsAuswertung.erreichbareEcken(karte, spieler.id, zustand.konflikte)
        }
        val felder = ecken.mapValues { (_, erreicht) ->
            karte.belegung.felder.asSequence()
                .filter { feld -> feld.position.ecken().any { it in erreicht } }
                .mapTo(linkedSetOf()) { it.position }
        }
        return KartenErreichbarkeit(ecken, felder)
    }

    private data class HafenBetrieb(
        val eigeneIntakteHaefen: Set<KartenEcke>,
        val blockierteHaefen: Set<KartenEcke>,
    )

    private fun kartenBeobachtung(
        zustand: SpielZustand,
        karte: Spielkarte,
        erreichbarkeit: KartenErreichbarkeit,
        betrachtenderSpieler: SpielerId,
        wirtschaft: WirtschaftsBeobachtung?,
        handelslinien: List<KantenBelegung>,
    ): KartenBeobachtung {
        val aktiveSpieler = zustand.spieler.map { it.id }.filterNot { it in zustand.ausgeschiedeneSpieler }
        val alleFelder = karte.hexagon.felder()
        val alleKnoten = alleFelder.flatMap { it.ecken() }.distinct().sorted()
        val alleKanten = alleFelder.flatMap { it.kanten() }.distinct().sortedWith(
            compareBy({ it.anfang }, { it.ende }),
        )
        val lokaleFelder = if (zustand.zonenwirtschaftAktiv) wirtschaft?.aktuell?.zonen.orEmpty()
            .filter { it.zustand == ZonenVerbindung.ABGETRENNT }
            .flatMap { it.gebaeude }.mapNotNullTo(hashSetOf()) { (it.ort as? KartenOrt.Feld)?.position }
            else emptySet()
        val kontrollen = karte.belegung.felder.associate { feld ->
            feld.position to aktiveSpieler.filter {
                feld.position in erreichbarkeit.felder.getValue(it) ||
                    (it == betrachtenderSpieler && feld.position in lokaleFelder)
            }
                .sortedBy { it.wert }
        }
        val bankAuswertung = if (karte.belegung.felder.any { AnleihenAuswertung.istGeschaeftsbank(it.anlage) }) {
            KartenAuswertung.feldAnlagenAuswertung(karte, zustand.konflikte)
        } else emptyMap()
        // Auch inaktive Seewege fremder/ehemaliger Besitzer bleiben in der
        // Beobachtung. Deshalb alle Seewegbesitzer erfassen, nicht nur aktive Spieler.
        val hafenBetrieb = karte.belegung.seewege.asSequence().map { it.besitzer }.distinct().associateWith { besitzer ->
            HafenBetrieb(
                eigeneIntakteHaefen = karte.belegung.ecken.asSequence()
                    .filter { it.besitzer == besitzer && it.zustand == BauwerkZustand.INTAKT &&
                        it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN) }
                    .mapTo(mutableSetOf()) { it.position },
                blockierteHaefen = ErreichbarkeitsAuswertung.blockierteHaefen(karte, besitzer, zustand.konflikte),
            )
        }
        val blockaden = aktiveSpieler.flatMap { blockiert ->
            karte.belegung.kriegseinheiten.filter { einheit ->
                einheit.besitzer != blockiert && zustand.konflikte.any {
                    it.betrifft(blockiert, einheit.besitzer)
                }
            }.map { einheit ->
                BlockadeBeobachtung(
                    blockierterSpieler = blockiert,
                    kante = einheit.position,
                    durchSpieler = listOf(einheit.besitzer),
                    art = if (einheit.typ == KriegsEinheitTyp.PANZER) "LAND" else "SEE",
                )
            }
        }.distinct().sortedWith(compareBy({ it.blockierterSpieler.wert }, { it.kante.anfang }, { it.kante.ende }))
        return KartenBeobachtung(
            id = karte.id,
            name = karte.name,
            hexagon = karte.hexagon,
            ausrichtung = karte.ausrichtung,
            felder = alleFelder.map { feld ->
                val gelaende = karte.landNachPosition[feld]
                TopologieFeldBeobachtung(
                    position = feld,
                    gelaende = gelaende,
                    wasser = gelaende == null,
                    spezialfeld = karte.spezialfelder.firstOrNull { feld in it.positionen }?.typ,
                )
            },
            knoten = alleKnoten,
            kanten = alleKanten.map { kante ->
                val nachbarn = angrenzendeFelder(kante).filter(karte::enthaeltFeld)
                TopologieKanteBeobachtung(
                    position = kante,
                    landkante = nachbarn.any { it in karte.landNachPosition },
                    seekante = nachbarn.any { it !in karte.landNachPosition },
                )
            },
            vorkommen = karte.vorkommen.sortedWith(
                compareBy({ it.position.zeile }, { it.position.spalte }, { it.position.haelfte.name }),
            ),
            gelaendefelder = karte.gelaendefelder.sortedWith(
                compareBy({ it.position.zeile }, { it.position.spalte }, { it.position.haelfte.name }),
            ),
            spezialfelder = karte.spezialfelder.sortedWith(
                compareBy({ it.mittelpunkt }, { it.typ.name }),
            ),
            eckBauwerke = karte.belegung.ecken.sortedBy { it.position }.map {
                EckBauwerkBeobachtung(it.position, it.typ, it.besitzer, it.zustand)
            },
            handelslinien = handelslinien.map { HandelslinieBeobachtung(it.position, it.erbautVon, it.zustand) },
            feldAnlagen = karte.belegung.felder.sortedWith(
                compareBy({ it.position.zeile }, { it.position.spalte }, { it.position.haelfte.name }),
            ).map {
                if (AnleihenAuswertung.istGeschaeftsbank(it.anlage)) {
                    val bank = bankAuswertung.getValue(it.position)
                    FeldAnlageBeobachtung(it.position, it.anlage, bank.zustand,
                        bank.anschlussStaerken.keys.sortedBy { spieler -> spieler.wert })
                } else {
                    FeldAnlageBeobachtung(it.position, it.anlage, it.zustand, kontrollen[it.position].orEmpty())
                }
            },
            seewege = karte.belegung.seewege.sortedBy { it.id }.map { seeweg ->
                val betrieb = hafenBetrieb.getValue(seeweg.besitzer)
                val eigeneIntakteHaefen = betrieb.eigeneIntakteHaefen
                val blockierte = betrieb.blockierteHaefen
                SeewegBeobachtung(
                    seeweg.id,
                    seeweg.hafenA,
                    seeweg.hafenB,
                    seeweg.besitzer,
                    seeweg.richtung,
                    frachtschiffVorhanden = zustand.zugStatus?.prozug?.oelabholungen.orEmpty().none { it.auftrag.schiff == seeweg.id },
                    aktiv = zustand.zugStatus?.prozug?.oelabholungen.orEmpty().none { it.auftrag.schiff == seeweg.id } &&
                        seeweg.hafenA in eigeneIntakteHaefen &&
                        seeweg.hafenB in eigeneIntakteHaefen &&
                        seeweg.hafenA !in blockierte && seeweg.hafenB !in blockierte,
                    route = karte.kuerzesterWasserweg(seeweg.hafenA, seeweg.hafenB).orEmpty(),
                )
            },
            kriegseinheiten = karte.belegung.kriegseinheiten.sortedBy { it.id }.map {
                KriegsEinheitBeobachtung(it.id, it.typ, it.besitzer, it.ort)
            },
            erreichbarkeit = aktiveSpieler.sortedBy { it.wert }.map { id ->
                ErreichbarkeitBeobachtung(
                    id,
                    erreichbarkeit.ecken.getValue(id).sorted(),
                    erreichbarkeit.felder.getValue(id).sortedMitKartenfeldern(),
                )
            },
            blockaden = blockaden,
        )
    }

    private fun alleAngebote(zustand: SpielZustand): List<AngebotBeobachtung> = buildList {
        zustand.handelsAngebote.forEach { angebot ->
            add(AngebotBeobachtung.RohstoffHandel(
                angebot.id,
                angebot.anbieter,
                angebot.empfaenger,
                rohstoffListe(angebot.angeboteneRohstoffe),
                rohstoffListe(angebot.geforderteRohstoffe),
                angebot.angebotenerGeldbetrag,
                angebot.geforderterGeldbetrag,
                angebot.status.name,
                angebot.mindestabnahme,
                angebot.kuerzel,
            ))
        }
        zustand.anleihenAngebote.forEach { angebot ->
            add(AngebotBeobachtung.AnleihenHandel(
                angebot.id,
                angebot.anbieter,
                angebot.empfaenger,
                angebot.anleihe,
                angebot.preis,
                angebot.status.name,
            ))
        }
    }.sortedBy { angebot -> when (angebot) {
        is AngebotBeobachtung.RohstoffHandel -> "H-${angebot.id.wert}"
        is AngebotBeobachtung.AnleihenHandel -> "A-${angebot.id.wert}"
    } }

    private fun rohstoffListe(mengen: Map<Rohstoff, Int>): List<RohstoffBestandBeobachtung> =
        Rohstoff.entries.map { RohstoffBestandBeobachtung(it, mengen.getOrDefault(it, 0)) }

    private fun Collection<KartenFeld>.sortedMitKartenfeldern(): List<KartenFeld> = sortedWith(
        compareBy({ it.zeile }, { it.spalte }, { it.haelfte.name }),
    )
}
