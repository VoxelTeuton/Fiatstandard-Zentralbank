package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsUntergrund
import de.teutonstudio.zentralbank.fachlogik.auswertung.TruppenWege
import de.teutonstudio.zentralbank.fachlogik.ereignis.KartenAenderungsGrund
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.Frachter
import de.teutonstudio.zentralbank.fachlogik.modell.kantenAbstand
import de.teutonstudio.zentralbank.fachlogik.auswertung.ErreichbarkeitsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.FeldBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.KantenBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.SeewegBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.ZugStatus
import de.teutonstudio.zentralbank.fachlogik.modell.enthaeltFeld
import de.teutonstudio.zentralbank.fachlogik.modell.istBefahrbar
import de.teutonstudio.zentralbank.fachlogik.modell.istSchienenbruecke
import de.teutonstudio.zentralbank.fachlogik.modell.istSpezialfeldInnenkante
import de.teutonstudio.zentralbank.fachlogik.modell.istSpezialfeldMittelpunkt
import de.teutonstudio.zentralbank.fachlogik.modell.istTeichfeld
import de.teutonstudio.zentralbank.fachlogik.modell.benachbarteEcken
import de.teutonstudio.zentralbank.fachlogik.modell.bauKosten
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import de.teutonstudio.zentralbank.fachlogik.modell.sindBenachbarteKanten
import de.teutonstudio.zentralbank.fachlogik.modell.GelaendeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

internal object KartenRegelwerk {
    fun hauptbahnhofPlatzieren(
        zustand: SpielZustand,
        ereignis: SpielEreignis.HauptbahnhofPlatziert,
    ): SpielZustand {
        val karte = requireNotNull(zustand.karte) { "Der Spielstand besitzt keine Spielkarte." }
        require(zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            "Hauptbahnhöfe werden nur in Runde 0 platziert."
        }
        require(ereignis.spieler == zustand.aktiverSpieler) {
            "Nur der aktive Spieler darf seinen Hauptbahnhof platzieren."
        }
        require(ereignis.spieler in zustand.spieler.map { it.id }) {
            "Unbekannter Spieler: ${ereignis.spieler.wert}."
        }
        if (zustand.rundeNullRestbestand != null) {
            pruefeRundeNullPlatzierung(
                zustand = zustand,
                spieler = ereignis.spieler,
                bauteil = BauteilTyp.HAUPTBAHNHOF,
            )
        }
        require(karte.belegung.ecken.none { it.position == ereignis.ecke }) {
            "Die gewählte Ecke ist bereits belegt."
        }
        require(!karte.istSpezialfeldMittelpunkt(ereignis.ecke)) {
            "Die Teichmitte eines Spezialfelds darf nicht bebaut werden."
        }
        require(karte.belegung.ecken.none {
            it.typ == EckGebaeudeTyp.HAUPTBAHNHOF && it.besitzer == ereignis.spieler
        }) {
            "${ereignis.spieler.wert} hat bereits einen Hauptbahnhof."
        }
        require(angrenzendeFelder(ereignis.ecke).all { feld -> feld in karte.landNachPosition }) {
            "Ein Hauptbahnhof kann nur an einer Ecke mit sechs Geländefeldern stehen."
        }
        pruefeEckMindestabstand(karte, ereignis.ecke, hauptbahnhof = true)

        val neueEcken = karte.belegung.ecken + EckBelegung(
            position = ereignis.ecke,
            typ = EckGebaeudeTyp.HAUPTBAHNHOF,
            besitzer = ereignis.spieler,
            gebautInRunde = zustand.rundenzähler,
        )
        val neueKarte = karte.copy(
            belegung = karte.belegung.copy(ecken = neueEcken.eckenSortiert()),
        )
        val mitPlatzierung = zustand.copy(karte = neueKarte)
        if (zustand.rundeNullRestbestand != null) {
            return schliesseRundeNullPlatzierungAb(
                zustand = mitPlatzierung,
                spieler = ereignis.spieler,
                bauteil = BauteilTyp.HAUPTBAHNHOF,
            )
        }
        val ohneHauptbahnhof = zustand.spieler.filter { spieler ->
            neueEcken.none { belegung ->
                belegung.typ == EckGebaeudeTyp.HAUPTBAHNHOF && belegung.besitzer == spieler.id
            }
        }
        val fertig = ohneHauptbahnhof.isEmpty()
        val naechster = if (fertig) zustand.spieler.firstOrNull()?.id else {
            val index = zustand.spieler.indexOfFirst { it.id == ereignis.spieler }
            (1..zustand.spieler.size)
                .asSequence()
                .map { versatz -> zustand.spieler[(index + versatz) % zustand.spieler.size].id }
                .first { kandidat -> kandidat in ohneHauptbahnhof.map { it.id } }
        }
        return mitPlatzierung.copy(
            spielabschnitt = if (fertig) Spielabschnitt.REGULAER else Spielabschnitt.RUNDE_NULL,
            rundenzähler = if (fertig) 1 else zustand.rundenzähler,
            aktiverSpieler = naechster,
            zugStatus = if (fertig && naechster != null) {
                ZugStatus(
                    zugId = zustand.zugStatus?.zugId ?: 1L,
                    spieler = naechster,
                    phase = if (zustand.einzelzug) ZugPhase.Zug else ZugPhase.Prozug,
                )
            } else {
                zustand.zugStatus?.copy(spieler = naechster ?: zustand.zugStatus.spieler)
            },
        )
    }

    private fun pruefeHafenstandort(karte: Spielkarte, ecke: KartenEcke) {
        require(KartenAuswertung.istHafenstandort(karte, ecke)) {
            "Ein Hafen braucht mindestens zwei Wasserfelder und zwei Landfelder. " +
                "Wasser und Land müssen um die Ecke jeweils zusammenhängen."
        }
    }

    fun eckGebaeudeBauen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.EckGebaeudeGebaut,
    ): SpielZustand {
        require(ereignis.typ != EckGebaeudeTyp.HAUPTBAHNHOF) {
            "Ein Hauptbahnhof braucht die Runde-0-Platzierung."
        }
        require(
            ereignis.typ != EckGebaeudeTyp.GROSSBAHNHOF &&
                ereignis.typ != EckGebaeudeTyp.GROSSHAFEN,
        ) {
            "Großbahnhof und Großhafen entstehen ausschließlich durch Aufwertung."
        }
        val anschluss = ereignis.seeanschluss
        require(anschluss == null || (zustand.mk3 && ereignis.typ == EckGebaeudeTyp.HAFEN &&
            zustand.spielabschnitt == Spielabschnitt.REGULAER)) {
            "Ein Seeanschluss ist nur beim regulären Hafenbau im Profil mk3 möglich."
        }
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            return startEckGebaeudePlatzieren(zustand, ereignis)
        }
        val karte = regulaereKarte(zustand)
        require(karte.belegung.ecken.none { it.position == ereignis.ecke }) {
            "Die gewählte Ecke ist bereits belegt."
        }
        require(!karte.istSpezialfeldMittelpunkt(ereignis.ecke)) {
            "Die Teichmitte eines Spezialfelds darf nicht bebaut werden."
        }
        pruefeEckMindestabstand(karte, ereignis.ecke)
        require(zustand.einzelzug || anschluss == null || anschluss.richtung == de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.A_NACH_B) {
            "Der neue Hafen braucht den Frachtweg zum angebundenen Gegenhafen."
        }
        if (anschluss == null) pruefeHandelslinienAnschluss(karte, ereignis.ecke)
        else require(anschluss.gegenhafen in FlottenAuswertung.angeschlosseneHaefen(zustand, ereignis.spieler)) {
            if (zustand.einzelzug) "Ein eigener, intakter und ungesperrter Starthafen ist erforderlich."
            else "Der eigene Gegenhafen muss bereits mit dem Hauptbahnhof verbunden sein."
        }
        if (ereignis.typ == EckGebaeudeTyp.HAFEN) pruefeHafenstandort(karte, ereignis.ecke)
        val nachKosten = bucheBauteil(zustand, ereignis.spieler, ereignis.typ.bauteilTyp(), 1)
        val aktuelleKarte = requireNotNull(nachKosten.karte)
        val gebaut = nachKosten.copy(
            karte = aktuelleKarte.copy(
                belegung = aktuelleKarte.belegung.copy(
                    ecken = (aktuelleKarte.belegung.ecken + EckBelegung(
                        position = ereignis.ecke,
                        typ = ereignis.typ,
                        besitzer = ereignis.spieler,
                        gebautInRunde = zustand.rundenzähler,
                    )).eckenSortiert(),
                ),
            ),
        )
        if (anschluss == null) return gebaut
        val verbunden = seewegEinrichten(gebaut, SpielEreignis.SeewegEingerichtet(
            anschluss.frachter, ereignis.spieler, ereignis.ecke, anschluss.gegenhafen, anschluss.richtung,
        ))
        require(ereignis.ecke in FlottenAuswertung.angeschlosseneHaefen(verbunden, ereignis.spieler)) {
            if (zustand.einzelzug) "Der neue Hafen ist blockiert."
            else "Der neue Hafen braucht einen freien Seeweg in Richtung Hauptbahnhof."
        }
        return verbunden
    }

    fun eckGebaeudeAufwerten(
        zustand: SpielZustand,
        ereignis: SpielEreignis.EckGebaeudeAufgewertet,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        val bisher = karte.belegung.eckenNachPosition[ereignis.ecke]
            ?: error("Auf der gewählten Ecke steht kein Gebäude.")
        require(bisher.besitzer == ereignis.spieler) { "Nur der Besitzer darf aufwerten." }
        require(bisher.zustand == BauwerkZustand.INTAKT) { "Nur intakte Gebäude können aufwerten." }
        require(
            bisher.typ == EckGebaeudeTyp.BAHNHOF && ereignis.zu == EckGebaeudeTyp.GROSSBAHNHOF ||
                bisher.typ == EckGebaeudeTyp.HAFEN && ereignis.zu == EckGebaeudeTyp.GROSSHAFEN,
        ) { "Diese Gebäudeaufwertung ist nicht erlaubt." }
        if (ereignis.zu == EckGebaeudeTyp.GROSSHAFEN) pruefeHafenstandort(karte, ereignis.ecke)
        val nachKosten = bucheBauteil(zustand, ereignis.spieler, ereignis.zu.bauteilTyp(), 1)
        val nachTausch = bisher.typ.bauteilTyp()?.let { alt ->
            bucheBauteil(nachKosten, ereignis.spieler, alt, -1, kostenBuchen = false)
        } ?: nachKosten
        val aktuelleKarte = requireNotNull(nachTausch.karte)
        return nachTausch.copy(
            karte = aktuelleKarte.copy(
                belegung = aktuelleKarte.belegung.copy(
                    ecken = aktuelleKarte.belegung.ecken.map { belegung ->
                        if (belegung.position == ereignis.ecke) {
                            belegung.copy(
                                typ = ereignis.zu,
                                gebautInRunde = zustand.rundenzähler,
                            )
                        } else {
                            belegung
                        }
                    }.eckenSortiert(),
                ),
            ),
        )
    }

    private fun pruefeSchienenbauplatz(karte: Spielkarte, kante: KartenKante) {
        require(kante !in karte.belegung.kantenNachPosition) { "Die gewählte Kante ist bereits belegt." }
        require(!karte.istSpezialfeldInnenkante(kante)) {
            "Eine zur Teichmitte führende Kante darf nicht bebaut werden."
        }
        require(karte.istSchienenkante(kante)) {
            "Schienen brauchen eine Landkante, eine Küstenkante oder eine Brücke zwischen zwei Ufern."
        }
    }

    fun schieneBauen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.SchieneGebaut,
    ): SpielZustand {
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            return startSchienePlatzieren(zustand, ereignis)
        }
        val karte = regulaereKarte(zustand)
        pruefeSchienenbauplatz(karte, ereignis.kante)
        val probeKarte = karte.copy(
            belegung = karte.belegung.copy(
                kanten = karte.belegung.kanten + KantenBelegung(ereignis.kante),
            ),
        )
        pruefeSchienenRichtungen(probeKarte)
        require(
            ereignis.spieler in
                KartenAuswertung.abrissberechtigteSpieler(probeKarte, ereignis.kante),
        ) {
            "Eine Handelslinie muss von einem eigenen Bauwerk oder Schienenweg ausgehen."
        }
        val nachKosten = bucheKosten(zustand, ereignis.spieler, BauteilTyp.EISENBAHNLINIE)
        val aktuelleKarte = requireNotNull(nachKosten.karte)
        return nachKosten.copy(
            karte = aktuelleKarte.copy(
                belegung = aktuelleKarte.belegung.copy(
                    kanten = (aktuelleKarte.belegung.kanten +
                        KantenBelegung(
                            position = ereignis.kante,
                            gebautInRunde = zustand.rundenzähler,
                            erbautVon = ereignis.spieler,
                        )).kantenSortiert(),
                ),
            ),
        )
    }

    /** Gemeinsame Prüfung für Aktionslisten und die tatsächliche Buchung. */
    internal fun pruefeAnlagenbau(
        zustand: SpielZustand,
        ereignis: SpielEreignis.NeutraleAnlageErrichtet,
    ): BauteilTyp {
        val bauteil = when (val anlage = ereignis.anlage) {
            FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK
            is FeldAnlage.Wirtschaftsregion -> anlage.bauteil
            is FeldAnlage.Abbaueinheit -> error("Wähle eine konkrete Wirtschaftsregion für diesen Rohstoff.")
        }
        val karte = requireNotNull(zustand.karte) { "Der Spielstand besitzt keine Spielkarte." }
        require(ereignis.feld !in karte.belegung.felderNachPosition) { "Das gewählte Feld ist bereits belegt." }
        karte.pruefeFeldAnlage(ereignis.feld, ereignis.anlage)
        if (bauteil == BauteilTyp.LAGER) {
            require(zustand.lagerwirtschaft != null && zustand.spielabschnitt == Spielabschnitt.REGULAER) {
                "Lager können erst im regulären Spiel gebaut werden."
            }
            require(de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
                .baustandort(zustand, ereignis.errichter, ereignis.feld) != null) {
                "Ein Lager braucht ein freies Landfeld im Einzugsgebiet eines erreichbaren eigenen Standorts."
            }
        }
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            pruefeRundeNullPlatzierung(zustand, ereignis.errichter, bauteil)
        } else {
            val spieler = zustand.spieler.first { it.id == ereignis.errichter }
            if (zustand.entwurf == null) bauteil.kosten.forEach { (rohstoff, menge) ->
                require(spieler.rohstoffe.getOrDefault(rohstoff, 0) >= menge) {
                    "${spieler.name} hat nicht genug ${rohstoff.name}."
                }
            }
        }
        return bauteil
    }

    fun neutraleAnlageErrichten(
        zustand: SpielZustand,
        ereignis: SpielEreignis.NeutraleAnlageErrichtet,
    ): SpielZustand {
        val bauteil = pruefeAnlagenbau(zustand, ereignis)
        val startbau = zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL
        val nachKosten = if (startbau) zustand else bucheKosten(zustand, ereignis.errichter, bauteil)
        val danach = nachKosten.mitBelegung { belegung ->
            belegung.copy(felder = (belegung.felder + FeldBelegung(
                position = ereignis.feld,
                anlage = ereignis.anlage,
                gebautInRunde = zustand.rundenzähler,
            )).felderSortiert())
        }
        if (bauteil == BauteilTyp.LAGER) {
            val standort = requireNotNull(de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
                .baustandort(zustand, ereignis.errichter, ereignis.feld))
            val lager = requireNotNull(danach.lagerwirtschaft)
            return danach.copy(lagerwirtschaft = lager.copy(gebaeude = lager.gebaeude +
                de.teutonstudio.zentralbank.fachlogik.modell.LagerGebaeude(ereignis.feld, standort, ereignis.errichter)))
        }
        return if (startbau) schliesseRundeNullPlatzierungAb(danach, ereignis.errichter, bauteil) else danach
    }

    fun belegungEntfernen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KartenBelegungEntfernt,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        return when (val ort = ereignis.ort) {
            is KartenOrt.Ecke -> {
                val bisher = karte.belegung.eckenNachPosition[ort.position]
                    ?: error("Die gewählte Ecke ist nicht belegt.")
                pruefeEntfernung(ereignis.spieler, bisher.besitzer, ereignis.grund)
                require(karte.schienenAn(ort.position).size <= 2) {
                    "Ein Bahnhof mit mehr als zwei Schienenrichtungen muss vor dem Abbau " +
                        "zurückgebaut werden."
                }
                val nachBestand = bisher.besitzer?.let { besitzer ->
                    bisher.typ.bauteilTyp()?.let { typ ->
                        bucheBauteil(zustand, besitzer, typ, -1, kostenBuchen = false)
                    }
                } ?: zustand
                nachBestand.mitBelegung { belegung ->
                    belegung.copy(
                        ecken = belegung.ecken.filterNot { it.position == ort.position },
                    )
                }.entferneUnverbundeneSchienen()
            }
            is KartenOrt.Kante -> {
                val bisher = karte.belegung.kantenNachPosition[ort.position]
                    ?: error("Die gewählte Kante ist nicht belegt.")
                if (ereignis.grund == KartenAenderungsGrund.SPIELERAKTION) {
                    require(
                        ereignis.spieler in
                            KartenAuswertung.abrissberechtigteSpieler(karte, ort.position),
                    ) {
                        "Nur ein Besitzer an einem Ende der Handelslinie darf sie abbauen."
                    }
                }
                val erloes = if (ereignis.schienenerstattung &&
                    ereignis.grund == KartenAenderungsGrund.SPIELERAKTION &&
                    bisher.zustand == BauwerkZustand.INTAKT) MarktAuswertung.schienenerstattung(zustand) else Geld.NULL
                val danach = if (erloes.istNull()) zustand else FinanzRegelwerk.geldUebertragen(
                    zustand, KontoId.Ausland, KontoId.Spieler(ereignis.spieler), erloes)
                danach.mitBelegung { belegung ->
                    belegung.copy(kanten = belegung.kanten.filterNot { it.position == ort.position })
                }
            }
            is KartenOrt.Feld -> {
                val bisher = karte.belegung.felderNachPosition[ort.position]
                    ?: error("Das gewählte Feld ist nicht belegt.")
                zustand.lagerwirtschaft?.gebaeude?.firstOrNull { it.feld == ort.position }?.let {
                    require(it.besitzer == null || it.besitzer == ereignis.spieler) { "Das Lager gehört einem anderen Spieler." }
                    require(it.bestand.isEmpty()) { "Leere das Lager vor dem Abriss." }
                }
                zustand.mitBelegung { belegung ->
                    belegung.copy(felder = belegung.felder.filterNot { it.position == ort.position })
                }
            }
        }
    }

    fun bauwerkZustandAendern(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KartenBauwerkZustandGeaendert,
    ): SpielZustand {
        regulaereKarte(zustand)
        return when (val ort = ereignis.ort) {
            is KartenOrt.Feld -> error("Feldanlagen verwenden einen Anlagenzustand.")
            is KartenOrt.Ecke -> {
                val bisher = requireNotNull(zustand.karte)
                    .belegung.eckenNachPosition[ort.position]
                    ?: error("Die gewählte Ecke ist nicht belegt.")
                pruefeZustandsAenderung(
                    zustand,
                    ereignis.spieler,
                    bisher.besitzer,
                    ereignis.grund,
                )
                if (bisher.zustand == BauwerkZustand.ZERSTOERT) {
                    require(ereignis.zustand == BauwerkZustand.ZERSTOERT) {
                        "Zerstörte Gebäude müssen vor einem Neubau entfernt werden."
                    }
                }
                val danach = zustand.mitBelegung { belegung ->
                    belegung.copy(
                        ecken = belegung.ecken.map { eintrag ->
                            if (eintrag.position == ort.position) {
                                eintrag.copy(
                                    zustand = ereignis.zustand,
                                    besitzer = if (ereignis.zustand == BauwerkZustand.ZERSTOERT) null
                                    else eintrag.besitzer,
                                )
                            } else eintrag
                        },
                    )
                }.passeBestandAnZustand(
                    besitzer = bisher.besitzer,
                    bauteil = bisher.typ.bauteilTyp(),
                    vorher = bisher.zustand,
                    nachher = ereignis.zustand,
                )
                if (ereignis.zustand == BauwerkZustand.ZERSTOERT) {
                    danach.entferneUnverbundeneSchienen()
                } else {
                    danach
                }
            }
            is KartenOrt.Kante -> zustand.mitBelegung { belegung ->
                val bisher = belegung.kantenNachPosition[ort.position]
                    ?: error("Die gewählte Kante ist nicht belegt.")
                if (ereignis.grund == KartenAenderungsGrund.SPIELERAKTION) {
                    require(
                        ereignis.spieler in KartenAuswertung.abrissberechtigteSpieler(
                            requireNotNull(zustand.karte),
                            ort.position,
                        ),
                    ) { "Nur ein Besitzer an einem Routenende darf die Handelslinie verändern." }
                }
                require(ereignis.zustand != BauwerkZustand.BELAGERT) {
                    "Eine Handelslinie kann nicht belagert sein."
                }
                belegung.copy(
                    kanten = belegung.kanten.map { eintrag ->
                        if (eintrag.position == ort.position) eintrag.copy(zustand = ereignis.zustand)
                        else eintrag
                    },
                )
            }
        }
    }

    fun anlagenZustandAendern(
        zustand: SpielZustand,
        ereignis: SpielEreignis.FeldAnlagenZustandGeaendert,
    ): SpielZustand {
        regulaereKarte(zustand)
        return zustand.mitBelegung { belegung ->
            require(ereignis.feld in belegung.felderNachPosition) {
                "Das gewählte Feld ist nicht belegt."
            }
            belegung.copy(
                felder = belegung.felder.map { eintrag ->
                    if (eintrag.position == ereignis.feld) eintrag.copy(zustand = ereignis.zustand)
                    else eintrag
                },
            )
        }
    }

    fun frachtschiffBauen(zustand: SpielZustand, ereignis: SpielEreignis.FrachtschiffGebaut): SpielZustand {
        regulaereKarte(zustand)
        require(zustand.mk3) { "Einzelne Frachter erfordern das Regelprofil mk3." }
        require(ereignis.hafen in FlottenAuswertung.angeschlosseneHaefen(zustand, ereignis.spieler)) {
            "Der Bau benötigt einen eigenen, angeschlossenen Hafen."
        }
        val id = "frachter-${zustand.naechsteSeewegNummer}"
        require(zustand.flotte.none { it.id == id })
        val bezahlt = bucheBauteil(zustand, ereignis.spieler, BauteilTyp.FRACHTSCHIFF, 1)
        return bezahlt.copy(
            flotte = bezahlt.flotte + Frachter(id, ereignis.spieler, ereignis.hafen),
            naechsteSeewegNummer = Math.incrementExact(bezahlt.naechsteSeewegNummer),
        )
    }

    fun seewegEinrichten(
        zustand: SpielZustand,
        ereignis: SpielEreignis.SeewegEingerichtet,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        require(zustand.einzelzug || ereignis.richtung != de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.BEIDE) {
            "Historische Routen benötigen die ursprüngliche Fahrtrichtung."
        }
        require(ereignis.id.isNotBlank()) { "Eine Seeweg-ID darf nicht leer sein." }
        require(karte.belegung.seewege.none { it.id == ereignis.id }) {
            "Die Seeweg-ID ist bereits vergeben."
        }
        val nachKosten = if (zustand.mk3) {
            val frei = FlottenAuswertung.freieFrachter(zustand, ereignis.spieler)
            require(frei.any { it.id == ereignis.id && it.heimathafen in listOf(ereignis.hafenA, ereignis.hafenB) }) {
                "Kein freier, erreichbarer Frachter mit dieser Kennung an einem der beiden Häfen."
            }
            for (ort in listOf(ereignis.hafenA, ereignis.hafenB)) {
                val hafen = karte.belegung.eckenNachPosition[ort]
                require(hafen != null && hafen.besitzer == ereignis.spieler &&
                    hafen.typ.frachterLiegeplaetze > 0 && hafen.zustand == BauwerkZustand.INTAKT) {
                    "Beide Häfen müssen eigene intakte Häfen sein."
                }
            }
            zustand
        } else bucheBauteil(zustand, ereignis.spieler, BauteilTyp.FRACHTSCHIFF, 1)
        val aktuelleKarte = requireNotNull(nachKosten.karte)
        return nachKosten.copy(
            naechsteSeewegNummer = zustand.naechsteSeewegNummer + if (zustand.mk3) 0L else 1L,
            karte = aktuelleKarte.copy(
                belegung = aktuelleKarte.belegung.copy(
                    seewege = (aktuelleKarte.belegung.seewege + SeewegBelegung(
                        id = ereignis.id,
                        hafenA = ereignis.hafenA,
                        hafenB = ereignis.hafenB,
                        besitzer = ereignis.spieler,
                        richtung = if (zustand.einzelzug) de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.BEIDE else ereignis.richtung,
                    )).sortedBy(SeewegBelegung::id),
                ),
            ),
        ).also(OffshoreRegelwerk::pruefeLiegeplaetze)
    }

    fun seewegEntfernen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.SeewegEntfernt,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        val bisher = karte.belegung.seewege.firstOrNull { it.id == ereignis.id }
            ?: error("Der Seeweg wurde nicht gefunden.")
        require(bisher.besitzer == ereignis.spieler) { "Nur der Besitzer darf den Seeweg entfernen." }
        require(zustand.zugStatus?.prozug?.oelabholungen.orEmpty().none { it.auftrag.schiff == bisher.id }) {
            "Der Frachter ist bis Zugende auf Ölauftrag."
        }
        if (zustand.mk3) {
            require(zustand.oelauftraege.none { it.schiff == bisher.id }) { "Zuerst den Ölauftrag lösen." }
            return zustand.mitBelegung { belegung ->
                belegung.copy(seewege = belegung.seewege.filterNot { it.id == bisher.id })
            }
        }
        return bucheBauteil(
            zustand,
            ereignis.spieler,
            BauteilTyp.FRACHTSCHIFF,
            -1,
            kostenBuchen = false,
        ).mitBelegung { belegung ->
            belegung.copy(seewege = belegung.seewege.filterNot { it.id == ereignis.id })
        }.copy(oelauftraege = zustand.oelauftraege.filterNot { it.schiff == ereignis.id })
    }

    fun seewegRouteAendern(
        zustand: SpielZustand,
        ereignis: SpielEreignis.SeewegRouteGeaendert,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        val bisher = karte.belegung.seewege.firstOrNull { seeweg -> seeweg.id == ereignis.id }
            ?: error("Der Seeweg wurde nicht gefunden.")
        require(bisher.besitzer == ereignis.spieler) {
            "Nur der Besitzer darf die Frachtschiffroute ändern."
        }
        require(zustand.zugStatus?.prozug?.oelabholungen.orEmpty().none { it.auftrag.schiff == bisher.id }) {
            "Der Frachter ist bis Zugende auf Ölauftrag."
        }
        return zustand.mitBelegung { belegung ->
            belegung.copy(
                seewege = belegung.seewege.map { seeweg ->
                    if (seeweg.id == ereignis.id) {
                        seeweg.copy(hafenA = ereignis.hafenA, hafenB = ereignis.hafenB)
                    } else {
                        seeweg
                    }
                },
            )
        }.let { stand ->
            val neueRoute = requireNotNull(stand.karte).belegung.seewege.first { it.id == bisher.id }
            stand.copy(oelauftraege = stand.oelauftraege.filter {
                it.schiff != bisher.id || it.hafen in listOf(neueRoute.hafenA, neueRoute.hafenB)
            })
        }.also(OffshoreRegelwerk::pruefeLiegeplaetze)
    }

    fun kriegsEinheitEinsetzen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KriegsEinheitEingesetzt,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        require(zustand.konflikte.any { it.betrifft(ereignis.spieler, ereignis.gegner) }) {
            "Kriegseinheiten dürfen nur in einem bestehenden Krieg eingesetzt werden."
        }
        require(karte.belegung.kriegseinheiten.none { it.id == ereignis.id }) {
            "Die Kriegseinheiten-ID ist bereits vergeben."
        }
        val kante = when (val alterOrt = ereignis.ort) {
            is KartenOrt.Kante -> alterOrt.position
            is KartenOrt.Feld -> alterOrt.position.kanten().firstOrNull { kandidat ->
                karte.istBefahrbar(ereignis.typ, kandidat)
            } ?: error("Der alte Feldort kann keiner befahrbaren Kartenkante zugeordnet werden.")
            is KartenOrt.Ecke -> error("Kriegseinheiten werden auf einer Kartenkante eingesetzt.")
        }
        pruefeBefahrbareKante(karte, ereignis.typ, kante)
        return zustand.mitBelegung { belegung ->
            belegung.copy(
                kriegseinheiten = (belegung.kriegseinheiten + KriegsEinheitBelegung(
                    id = ereignis.id,
                    typ = ereignis.typ,
                    besitzer = ereignis.spieler,
                    gegner = ereignis.gegner,
                    ort = KartenOrt.Kante(kante),
                )).sortedBy(KriegsEinheitBelegung::id),
            )
        }.copy(naechsteEinheitenNummer = zustand.naechsteEinheitenNummer + 1L)
    }

    fun kriegsEinheitBauen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KriegsEinheitGebaut,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        require(ereignis.id.isNotBlank()) { "Eine Kriegseinheiten-ID darf nicht leer sein." }
        require(zustand.spieler.any { spieler -> spieler.id == ereignis.spieler }) {
            "Unbekannter Spieler: ${ereignis.spieler.wert}."
        }
        require(karte.belegung.kriegseinheiten.none { einheit -> einheit.id == ereignis.id }) {
            "Die Kriegseinheiten-ID ist bereits vergeben."
        }
        pruefeBefahrbareKante(karte, ereignis.typ, ereignis.kante)
        when (ereignis.typ) {
            KriegsEinheitTyp.PANZER -> require(
                karte.belegung.kantenNachPosition[ereignis.kante]
                    ?.takeIf { handelslinie -> handelslinie.zustand == BauwerkZustand.INTAKT }
                    ?.let {
                        listOf(ereignis.kante.anfang, ereignis.kante.ende).any { ecke ->
                            karte.belegung.eckenNachPosition[ecke]?.let { bahnhof ->
                                bahnhof.besitzer == ereignis.spieler &&
                                    bahnhof.zustand == BauwerkZustand.INTAKT &&
                                    bahnhof.typ in setOf(
                                        EckGebaeudeTyp.HAUPTBAHNHOF,
                                        EckGebaeudeTyp.BAHNHOF,
                                        EckGebaeudeTyp.GROSSBAHNHOF,
                                    )
                            } == true
                        }
                    } == true,
            ) {
                "Ein Panzer kann nur an einem eigenen Bahnhof auf einer angrenzenden, " +
                    "intakten Handelslinie gebaut werden."
            }
            KriegsEinheitTyp.KRIEGSSCHIFF -> require(
                listOf(ereignis.kante.anfang, ereignis.kante.ende).any { ecke ->
                    karte.belegung.eckenNachPosition[ecke]?.let { hafen ->
                        hafen.besitzer == ereignis.spieler &&
                            hafen.zustand == BauwerkZustand.INTAKT &&
                            hafen.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)
                    } == true
                },
            ) {
                "Ein Kriegsschiff kann nur auf einer Seekante an einem eigenen, intakten Hafen " +
                    "gebaut werden."
            }
        }
        val kosten = ereignis.typ.bauKosten()
        return RohstoffRegelwerk.rohstoffeBuchen(zustand, ereignis.spieler, kosten, -1)
            .mitBelegung { belegung ->
            belegung.copy(
                kriegseinheiten = (belegung.kriegseinheiten + KriegsEinheitBelegung(
                    id = ereignis.id,
                    typ = ereignis.typ,
                    besitzer = ereignis.spieler,
                    ort = KartenOrt.Kante(ereignis.kante),
                )).sortedBy(KriegsEinheitBelegung::id),
            )
            }
            .copy(naechsteEinheitenNummer = zustand.naechsteEinheitenNummer + 1L)
    }

    fun kriegsEinheitBewegen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KriegsEinheitBewegt,
    ): SpielZustand = kriegsEinheitenBewegen(
        zustand = zustand,
        spieler = ereignis.spieler,
        ids = listOf(ereignis.id),
        weg = ereignis.weg,
        unterBruecken = ereignis.unterBruecken,
    )

    fun kriegsEinheitenBewegen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KriegsEinheitenBewegt,
    ): SpielZustand = kriegsEinheitenBewegen(
        zustand = zustand,
        spieler = ereignis.spieler,
        ids = ereignis.ids,
        weg = ereignis.weg,
        unterBruecken = ereignis.unterBruecken,
    )

    private fun kriegsEinheitenBewegen(
        zustand: SpielZustand,
        spieler: SpielerId,
        ids: List<String>,
        weg: List<KartenKante>,
        unterBruecken: Set<Int>?,
    ): SpielZustand {
        val vorbereitet = bereiteTruppenBewegungVor(zustand, spieler, ids, weg, unterBruecken)
        return vorbereitet.nachTreibstoff.mitBelegung { belegung ->
            belegung.copy(
                kriegseinheiten = belegung.kriegseinheiten.map { bisher ->
                    if (bisher.id in vorbereitet.bewegteIds) bisher.copy(ort = KartenOrt.Kante(vorbereitet.ziel)) else bisher
                },
            )
        }
    }

    internal data class VorbereiteteTruppenBewegung(
        val nachTreibstoff: SpielZustand,
        val bewegteIds: Set<String>,
        val ziel: KartenKante,
    )

    /** Gemeinsame Regel-/Bestandsprüfung, noch ohne die Truppenliste umzubauen. */
    internal fun bereiteTruppenBewegungVor(
        zustand: SpielZustand,
        spieler: SpielerId,
        ids: List<String>,
        weg: List<KartenKante>,
        unterBruecken: Set<Int>?,
    ): VorbereiteteTruppenBewegung = bereiteTruppenBewegungVor(bereiteTruppenAuswahlVor(zustand, spieler, ids), weg, unterBruecken)

    internal class VorbereiteteTruppenAuswahl(
        val zustand: SpielZustand,
        val spieler: SpielerId,
        val karte: Spielkarte,
        val ids: Set<String>,
        val start: KartenKante,
        val typ: KriegsEinheitTyp,
    ) {
        val gewalthaber = KartenAuswertung.gewalthaberSuche(karte)
        val ueberfahrten by lazy { TruppenWege.ueberfahrten(zustand, spieler) }
    }

    internal fun bereiteTruppenAuswahlVor(zustand: SpielZustand, spieler: SpielerId, ids: List<String>): VorbereiteteTruppenAuswahl {
        val karte = regulaereKarte(zustand)
        require(ids.isNotEmpty()) { "Es muss mindestens eine Kriegseinheit gewählt werden." }
        val eindeutigeIds = ids.toSet()
        require(ids.size == eindeutigeIds.size) { "Jede Kriegseinheit darf nur einmal gewählt werden." }
        val einheitenNachId = karte.belegung.kriegseinheitenNachId
        val einheiten = ids.map { id ->
            einheitenNachId[id] ?: error("Die Kriegseinheit $id wurde nicht gefunden.")
        }
        require(einheiten.all { einheit -> einheit.besitzer == spieler }) {
            "Nur der Besitzer darf die Kriegseinheiten bewegen."
        }
        val start = einheiten.map(KriegsEinheitBelegung::position).distinct().singleOrNull()
            ?: error("Gemeinsam bewegte Kriegseinheiten müssen auf derselben Kante stehen.")
        val typ = einheiten.map(KriegsEinheitBelegung::typ).distinct().singleOrNull()
            ?: error("Gemeinsam bewegte Kriegseinheiten müssen denselben Typ haben.")
        return VorbereiteteTruppenAuswahl(zustand, spieler, karte, eindeutigeIds, start, typ)
    }

    internal fun bereiteTruppenBewegungVor(
        auswahl: VorbereiteteTruppenAuswahl, weg: List<KartenKante>, unterBruecken: Set<Int>?,
    ): VorbereiteteTruppenBewegung {
        val zustand = auswahl.zustand
        val spieler = auswahl.spieler
        val karte = auswahl.karte
        val typ = auswahl.typ
        require(weg.isNotEmpty()) { "Der Bewegungsweg darf nicht leer sein." }
        require(unterBruecken.orEmpty().all { i ->
            i in weg.indices && typ == KriegsEinheitTyp.PANZER && karte.istSchienenbruecke(weg[i])
        }) { "Eine Brückendurchfahrt erfordert eine Schienenbrücke auf dem Weg." }
        val kosten = TruppenWege.kostenaufstellung(zustand, spieler, typ, auswahl.ids.size, weg, unterBruecken)
        fun perSchiff(index: Int) = typ == KriegsEinheitTyp.PANZER &&
            kosten.abschnitte[index].untergrund == BewegungsUntergrund.SEE
        var vorher = auswahl.start
        var i = 0
        while (i < weg.size) {
            if (perSchiff(i)) {
                // Auch bei direkt eingespielten Ereignissen nur vollständige Fahrten zwischen den beiden Häfen.
                val abfahrt = i
                while (i < weg.size && perSchiff(i)) i++
                require(i < weg.size && auswahl.ueberfahrten[vorher].orEmpty().any {
                    it.ziel == weg[i] && it.wasserweg == weg.subList(abfahrt, i)
                }) { "Panzer brauchen eine aktive eigene Frachtroute und eine Landkante am Zielhafen." }
            } else {
                require(sindBenachbarteKanten(vorher, weg[i])) {
                    "Kriegseinheiten können nur auf eine benachbarte Kante ziehen."
                }
            }
            val ziel = weg[i++]
            pruefeBewegungsZiel(zustand, karte, spieler, typ, ziel, auswahl.gewalthaber)
            require(i == weg.size || karte.belegung.kriegseinheitenNachPosition[ziel].orEmpty()
                .none { it.typ == typ && it.besitzer != spieler }) { "Die Bewegung endet an der ersten Schlacht." }
            vorher = ziel
        }
        val nachTreibstoff = RohstoffRegelwerk.rohstoffeBuchen(zustand, spieler, kosten.mengen, -1)
        return VorbereiteteTruppenBewegung(nachTreibstoff, auswahl.ids, weg.last())
    }

    fun kriegsEinheitEntfernen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.KriegsEinheitEntfernt,
    ): SpielZustand {
        regulaereKarte(zustand)
        val bisher = zustand.karte?.belegung?.kriegseinheiten?.firstOrNull { it.id == ereignis.id }
            ?: error("Die Kriegseinheit wurde nicht gefunden.")
        require(bisher.besitzer == ereignis.spieler) {
            "Nur der Besitzer darf die Kriegseinheit entfernen."
        }
        return zustand.mitBelegung { belegung ->
            belegung.copy(
                kriegseinheiten = belegung.kriegseinheiten.filterNot { it.id == ereignis.id },
            )
        }
    }

    fun verwaltungsruineReparieren(
        zustand: SpielZustand,
        ereignis: SpielEreignis.VerwaltungsruineRepariert,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        val ruine = karte.belegung.eckenNachPosition[ereignis.ecke]
            ?: error("An der gewählten Ecke steht keine Verwaltungsruine.")
        require(ruine.zustand == BauwerkZustand.ZERSTOERT && ruine.besitzer == null) {
            "Nur eine beschädigte, neutrale Verwaltungsruine kann repariert werden."
        }
        require(ErreichbarkeitsAuswertung.istErreichbar(
            karte,
            ereignis.ecke,
            ereignis.spieler,
            zustand.konflikte,
        )) { "Die Ruine ist über keine eigene gültige Handelsroute erreichbar." }
        require(!ErreichbarkeitsAuswertung.istVollstaendigFeindlichBlockiert(
            karte,
            ereignis.ecke,
            ereignis.spieler,
            zustand.konflikte,
        )) { "Eine vollständig feindlich blockierte Ruine kann nicht repariert werden." }
        val nachKosten = RohstoffRegelwerk.rohstoffeBuchen(
            zustand,
            ereignis.spieler,
            mapOf(Rohstoff.ZIEGEL to 3, Rohstoff.KOHLE to 2),
            -1,
        )
        val aufgebaut = nachKosten.mitBelegung { belegung ->
            belegung.copy(
                ecken = belegung.ecken.map {
                    if (it.position == ereignis.ecke) it.copy(
                        besitzer = ereignis.spieler,
                        typ = if (zustand.lagerwirtschaft != null && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF)
                            EckGebaeudeTyp.BAHNHOF else it.typ,
                        zustand = BauwerkZustand.INTAKT,
                    ) else it
                },
            )
        }
        val lager = aufgebaut.lagerwirtschaft ?: return aufgebaut
        return aufgebaut.copy(lagerwirtschaft = lager.copy(gebaeude = lager.gebaeude.map {
            if (it.standort == ereignis.ecke && it.besitzer == null) it.copy(besitzer = ereignis.spieler) else it
        }))
    }

    fun verwaltungsruineAbreissen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.VerwaltungsruineAbgerissen,
    ): SpielZustand {
        val karte = regulaereKarte(zustand)
        val ruine = karte.belegung.eckenNachPosition[ereignis.ecke]
            ?: error("An der gewählten Ecke steht keine Verwaltungsruine.")
        require(ruine.zustand == BauwerkZustand.ZERSTOERT) {
            "Nur eine beschädigte Verwaltungsruine kann so abgerissen werden."
        }
        require(ErreichbarkeitsAuswertung.istErreichbar(
            karte,
            ereignis.ecke,
            ereignis.spieler,
            zustand.konflikte,
        )) { "Die Ruine ist nicht erreichbar." }
        return zustand.mitBelegung { belegung ->
            belegung.copy(ecken = belegung.ecken.filterNot { it.position == ereignis.ecke })
        }
    }

    internal fun pruefeBewegungsZiel(
        zustand: SpielZustand,
        karte: Spielkarte,
        spieler: SpielerId,
        typ: KriegsEinheitTyp,
        ziel: KartenKante,
        gewalthaber: (KartenKante) -> SpielerId? = { KartenAuswertung.gewalthaber(karte, it) },
    ) {
        pruefeBefahrbareKante(karte, typ, ziel)
        if (ziel in karte.belegung.kantenNachPosition) {
            val besitzer = gewalthaber(ziel)
            require(besitzer == null || besitzer == spieler || zustand.konflikte.any { it.betrifft(spieler, besitzer) }) {
                "Eine fremde Handelslinie darf nur während eines Krieges mit ihrem Besitzer befahren werden."
            }
        }
        pruefeFeindlicheEinheiten(zustand, karte, spieler, typ, ziel)
    }

    private fun pruefeBefahrbareKante(
        karte: Spielkarte,
        typ: KriegsEinheitTyp,
        kante: KartenKante,
    ) {
        require(karte.istBefahrbar(typ, kante)) {
            when (typ) {
                KriegsEinheitTyp.PANZER ->
                    "Ein Panzer braucht eine Kante mit Landkontakt oder eine intakte Schienenbrücke."
                KriegsEinheitTyp.KRIEGSSCHIFF ->
                    "Ein Kriegsschiff muss auf einer an Wasser grenzenden Kartenkante stehen."
            }
        }
    }

    private fun pruefeFeindlicheEinheiten(
        zustand: SpielZustand,
        karte: Spielkarte,
        spieler: SpielerId,
        typ: KriegsEinheitTyp,
        kante: KartenKante,
    ) {
        karte.belegung.kriegseinheitenNachPosition[kante].orEmpty().asSequence()
            .filter { it.typ == typ && it.besitzer != spieler }
            .map { it.besitzer }
            .distinct()
            .forEach { gegner ->
                val krieg = zustand.konflikte.firstOrNull { it.betrifft(spieler, gegner) }
                    ?: error("Eine Kante mit fremden Einheiten kann nur im Krieg betreten werden.")
                require(!krieg.hatWaffenstillstand(spieler, gegner)) {
                    "Eine Kante mit Waffenstillstandsgegnern kann nicht betreten werden."
                }
            }
    }

    internal fun bewegungsGrundkosten(
        karte: Spielkarte,
        typ: KriegsEinheitTyp,
        kante: KartenKante,
    ): Int = bewegungsUntergrund(karte, typ, kante).grundkosten

    internal fun bewegungsUntergrund(
        karte: Spielkarte, typ: KriegsEinheitTyp, kante: KartenKante,
    ): BewegungsUntergrund = when {
        typ == KriegsEinheitTyp.KRIEGSSCHIFF -> BewegungsUntergrund.SEE
        karte.belegung.kantenNachPosition[kante]?.zustand == BauwerkZustand.INTAKT -> BewegungsUntergrund.SCHIENE
        angrenzendeFelder(kante).any { karte.landNachPosition[it] == GelaendeTyp.GEBIRGE } -> BewegungsUntergrund.GEBIRGE
        else -> BewegungsUntergrund.GELAENDE
    }

    private fun startEckGebaeudePlatzieren(
        zustand: SpielZustand,
        ereignis: SpielEreignis.EckGebaeudeGebaut,
    ): SpielZustand {
        val bauteil = requireNotNull(ereignis.typ.bauteilTyp())
        pruefeRundeNullPlatzierung(zustand, ereignis.spieler, bauteil)
        val karte = requireNotNull(zustand.karte) { "Der Spielstand besitzt keine Spielkarte." }
        require(karte.belegung.ecken.none { it.position == ereignis.ecke }) {
            "Die gewählte Ecke ist bereits belegt."
        }
        require(!karte.istSpezialfeldMittelpunkt(ereignis.ecke)) {
            "Die Teichmitte eines Spezialfelds darf nicht bebaut werden."
        }
        pruefeEckMindestabstand(karte, ereignis.ecke)
        pruefeHandelslinienAnschluss(karte, ereignis.ecke)
        if (ereignis.typ == EckGebaeudeTyp.HAFEN) pruefeHafenstandort(karte, ereignis.ecke)
        val danach = zustand.copy(
            karte = karte.copy(
                belegung = karte.belegung.copy(
                    ecken = (karte.belegung.ecken + EckBelegung(
                        position = ereignis.ecke,
                        typ = ereignis.typ,
                        besitzer = ereignis.spieler,
                        gebautInRunde = zustand.rundenzähler,
                    )).eckenSortiert(),
                ),
            ),
        )
        return schliesseRundeNullPlatzierungAb(danach, ereignis.spieler, bauteil)
    }

    private fun startSchienePlatzieren(
        zustand: SpielZustand,
        ereignis: SpielEreignis.SchieneGebaut,
    ): SpielZustand {
        pruefeRundeNullPlatzierung(zustand, ereignis.spieler, BauteilTyp.EISENBAHNLINIE)
        val karte = requireNotNull(zustand.karte) { "Der Spielstand besitzt keine Spielkarte." }
        pruefeSchienenbauplatz(karte, ereignis.kante)
        val neueKarte = karte.copy(
            belegung = karte.belegung.copy(
                kanten = (karte.belegung.kanten + KantenBelegung(
                    position = ereignis.kante,
                    gebautInRunde = zustand.rundenzähler,
                    erbautVon = ereignis.spieler,
                )).kantenSortiert(),
            ),
        )
        pruefeSchienenRichtungen(neueKarte)
        require(
            ereignis.spieler in
                KartenAuswertung.abrissberechtigteSpieler(neueKarte, ereignis.kante),
        ) {
            "Eine Handelslinie muss von einem eigenen Bauwerk oder Schienenweg ausgehen."
        }
        return schliesseRundeNullPlatzierungAb(
            zustand.copy(karte = neueKarte),
            ereignis.spieler,
            BauteilTyp.EISENBAHNLINIE,
        )
    }

    private fun pruefeRundeNullPlatzierung(
        zustand: SpielZustand,
        spieler: SpielerId,
        bauteil: BauteilTyp,
    ) {
        require(zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            "Startbauwerke werden nur in Runde 0 platziert."
        }
        require(spieler == zustand.aktiverSpieler) {
            "Nur der aktive Spieler darf seine Startbauwerke platzieren."
        }
        val restbestand = requireNotNull(zustand.rundeNullRestbestand) {
            "Dieser Spielstand besitzt keinen individuellen Runde-0-Bestand."
        }
        val freieWirtschaft = bauteil.art == de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt.WIRTSCHAFTSREGION &&
            zustand.rundeNullFreieWirtschaftseinheiten.getOrDefault(spieler, 0) > 0
        require(freieWirtschaft || (restbestand[spieler]?.getOrDefault(bauteil, 0) ?: 0) > 0) {
            "Für ${bauteil.name.lowercase().replace('_', ' ')} ist keine weitere Startplatzierung vorgesehen."
        }
    }

    private fun schliesseRundeNullPlatzierungAb(
        zustand: SpielZustand,
        spieler: SpielerId,
        bauteil: BauteilTyp,
    ): SpielZustand {
        val restbestand = requireNotNull(zustand.rundeNullRestbestand)
        val nutztFreieWirtschaft = bauteil.art == de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt.WIRTSCHAFTSREGION &&
            zustand.rundeNullFreieWirtschaftseinheiten.getOrDefault(spieler, 0) > 0
        val neuerRestbestand = restbestand.mapValues { (id, bauteile) ->
            if (id != spieler) {
                bauteile
            } else {
                bauteile.mapValues { (typ, menge) ->
                    if (!nutztFreieWirtschaft && typ == bauteil) menge - 1 else menge
                }.filterValues { menge -> menge > 0 }
            }
        }.filterValues { bauteile -> bauteile.isNotEmpty() }
        val neueFreieWirtschaft = zustand.rundeNullFreieWirtschaftseinheiten.mapValues { (id, menge) ->
            if (nutztFreieWirtschaft && id == spieler) menge - 1 else menge
        }.filterValues { it > 0 }
        val offeneSpieler = neuerRestbestand.keys + neueFreieWirtschaft.keys
        val fertig = offeneSpieler.isEmpty()
        val naechster = if (fertig) {
            zustand.spieler.firstOrNull()?.id
        } else if (spieler in offeneSpieler) {
            spieler
        } else {
            val index = zustand.spieler.indexOfFirst { it.id == spieler }
            (1..zustand.spieler.size)
                .asSequence()
                .map { versatz -> zustand.spieler[(index + versatz) % zustand.spieler.size].id }
                .first { kandidat -> kandidat in offeneSpieler }
        }
        return zustand.copy(
            spielabschnitt = if (fertig) Spielabschnitt.REGULAER else Spielabschnitt.RUNDE_NULL,
            rundenzähler = if (fertig) 1 else zustand.rundenzähler,
            rundeNullRestbestand = neuerRestbestand,
            rundeNullFreieWirtschaftseinheiten = neueFreieWirtschaft,
            aktiverSpieler = naechster,
            zugStatus = if (fertig && naechster != null) {
                ZugStatus(
                    zugId = zustand.zugStatus?.zugId ?: 1L,
                    spieler = naechster,
                    phase = if (zustand.einzelzug) ZugPhase.Zug else ZugPhase.Prozug,
                )
            } else {
                zustand.zugStatus?.copy(
                    spieler = naechster ?: zustand.zugStatus.spieler,
                )
            },
        )
    }

    private fun regulaereKarte(zustand: SpielZustand) =
        requireNotNull(zustand.karte) { "Der Spielstand besitzt keine Spielkarte." }.also {
            require(zustand.spielabschnitt == Spielabschnitt.REGULAER) {
                "Zuerst müssen alle Hauptbahnhöfe in Runde 0 platziert werden."
            }
        }

    private fun SpielZustand.mitBelegung(
        aenderung: (KartenBelegung) -> KartenBelegung,
    ): SpielZustand {
        val karte = requireNotNull(karte)
        return copy(karte = karte.copy(belegung = aenderung(karte.belegung)))
    }

    private fun bucheBauteil(
        zustand: SpielZustand,
        spieler: SpielerId,
        bauteil: BauteilTyp?,
        delta: Int,
        kostenBuchen: Boolean = true,
    ): SpielZustand {
        if (bauteil == null) return zustand
        val nachKosten = if (kostenBuchen && delta > 0 && bauteil.kosten.isNotEmpty()) {
            RohstoffRegelwerk.rohstoffeBuchen(zustand, spieler, bauteil.kosten, -1)
        } else {
            zustand
        }
        return SpielerRegelwerk.aendereSpieler(nachKosten, spieler) { bestand ->
            val bisher = bestand.bauteile.getOrDefault(bauteil, 0)
            val neu = bisher + delta
            require(neu >= 0) {
                "Der Bauteilbestand ${bauteil.name.lowercase().replace('_', ' ')} darf nicht negativ werden."
            }
            val bauteile = bestand.bauteile.toMutableMap()
            if (neu == 0) bauteile.remove(bauteil) else bauteile[bauteil] = neu
            bestand.copy(bauteile = bauteile.toMap())
        }
    }

    private fun pruefeEckMindestabstand(
        karte: Spielkarte,
        ecke: KartenEcke,
        hauptbahnhof: Boolean = false,
    ) {
        if (karte.gitterringe) {
            require(karte.belegung.ecken.none {
                (hauptbahnhof || it.typ == EckGebaeudeTyp.HAUPTBAHNHOF) &&
                    kantenAbstand(ecke, it.position, 3) != null
            }) { "Zum Hauptbahnhof müssen mindestens vier Kanten Abstand bleiben." }
        }
        if (karte.belegung.ecken.isEmpty()) return
        // Der Abstand gilt auf dem unbegrenzten Gitter. Die kleine Umgebung
        // der neuen Ecke einmal prüfen, statt je Bestandsbauwerk erneut zu suchen.
        val besucht = mutableSetOf(ecke)
        var rand = listOf(ecke)
        repeat(3) { abstand ->
            require(rand.none { it in karte.belegung.eckenNachPosition }) {
                "Bebaute Ecken müssen auf dem kürzesten Kantenweg mindestens drei Kanten " +
                    "Abstand halten."
            }
            if (abstand < 2) {
                rand = rand.flatMap(::benachbarteEcken).filter { besucht.add(it) }
            }
        }
    }

    private fun pruefeHandelslinienAnschluss(
        karte: Spielkarte,
        ecke: KartenEcke,
    ) {
        require(karte.belegung.kanten.any { handelslinie ->
            handelslinie.zustand == BauwerkZustand.INTAKT &&
                (handelslinie.position.anfang == ecke || handelslinie.position.ende == ecke)
        }) {
            "Eine Ecke kann nur bebaut werden, wenn eine intakte Handelslinie dorthin führt."
        }
    }

    private fun pruefeSchienenRichtungen(karte: Spielkarte) {
        val ecken = karte.belegung.kanten
            .flatMap { schiene -> listOf(schiene.position.anfang, schiene.position.ende) }
            .distinct()
        ecken.forEach { ecke ->
            val anzahl = karte.schienenAn(ecke).size
            val bauwerk = karte.belegung.eckenNachPosition[ecke]
            val maximal = bauwerk?.typ?.maximaleSchienenrichtungen ?: 2
            require(anzahl <= maximal) {
                if (bauwerk == null) {
                    "Eine Schienenkreuzung mit mehr als zwei Richtungen braucht einen Bahnhof."
                } else {
                    "${bauwerk.typ.name.lowercase().replaceFirstChar(Char::uppercase)} erlaubt " +
                        "höchstens $maximal Schienenrichtungen."
                }
            }
        }
    }

    private fun Spielkarte.schienenAn(ecke: KartenEcke): List<KantenBelegung> =
        belegung.kanten.filter { schiene ->
            schiene.position.anfang == ecke || schiene.position.ende == ecke
        }

    private fun bucheKosten(
        zustand: SpielZustand,
        spieler: SpielerId,
        bauteil: BauteilTyp,
    ): SpielZustand = if (bauteil.kosten.isEmpty()) {
        zustand
    } else {
        RohstoffRegelwerk.rohstoffeBuchen(zustand, spieler, bauteil.kosten, -1)
    }

    private fun SpielZustand.passeBestandAnZustand(
        besitzer: SpielerId?,
        bauteil: BauteilTyp?,
        vorher: BauwerkZustand?,
        nachher: BauwerkZustand,
    ): SpielZustand {
        if (besitzer == null || bauteil == null || vorher == null) return this
        val vorherZaehlt = vorher != BauwerkZustand.ZERSTOERT
        val nachherZaehlt = nachher != BauwerkZustand.ZERSTOERT
        val delta = when {
            vorherZaehlt == nachherZaehlt -> 0
            nachherZaehlt -> 1
            else -> -1
        }
        return if (delta == 0) this else {
            bucheBauteil(this, besitzer, bauteil, delta, kostenBuchen = false)
        }
    }

    private fun SpielZustand.entferneUnverbundeneSchienen(): SpielZustand {
        val karte = karte ?: return this
        if (karte.belegung.kanten.none { it.zustand == BauwerkZustand.INTAKT }) return this
        val kontrollen = KartenAuswertung.handelslinienKontrolle(karte)
        val zuEntfernen = karte.belegung.kanten.filter {
            it.zustand == BauwerkZustand.INTAKT &&
                kontrollen.getValue(it.position).verbundeneSpieler.isEmpty()
        }
        if (zuEntfernen.isEmpty()) return this
        val positionen = zuEntfernen.mapTo(mutableSetOf()) { it.position }
        return mitBelegung { belegung ->
            belegung.copy(kanten = belegung.kanten.filterNot { it.position in positionen })
        }
    }

    private fun pruefeEntfernung(
        spieler: SpielerId,
        besitzer: SpielerId?,
        grund: KartenAenderungsGrund,
    ) {
        require(grund != KartenAenderungsGrund.SPIELERAKTION || besitzer == null || besitzer == spieler) {
            "Nur der Besitzer darf diese Belegung entfernen."
        }
    }

    private fun pruefeZustandsAenderung(
        zustand: SpielZustand,
        spieler: SpielerId,
        besitzer: SpielerId?,
        grund: KartenAenderungsGrund,
    ) {
        require(grund != KartenAenderungsGrund.SPIELERAKTION || besitzer == spieler) {
            "Nur der Besitzer darf den Zustand dieses Bauwerks ändern."
        }
        if (grund == KartenAenderungsGrund.BELAGERUNG && besitzer != null) {
            require(zustand.konflikte.any { it.betrifft(spieler, besitzer) }) {
                "Eine Belagerung ist nur zwischen bestehenden Kriegsparteien erlaubt."
            }
        }
    }

    private fun EckGebaeudeTyp.bauteilTyp(): BauteilTyp? = when (this) {
        // Der Hauptbahnhof ist Startmaterial und wird nicht über reguläre Bau-/Abrissbuchungen geführt.
        EckGebaeudeTyp.HAUPTBAHNHOF -> null
        EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
        EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
        EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
        EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
    }

    private fun List<EckBelegung>.eckenSortiert(): List<EckBelegung> =
        sortedWith(compareBy({ it.position.y }, { it.position.x }))

    private fun List<KantenBelegung>.kantenSortiert(): List<KantenBelegung> =
        sortedWith(
            compareBy(
                { it.position.anfang.y },
                { it.position.anfang.x },
                { it.position.ende.y },
                { it.position.ende.x },
            ),
        )

    private fun List<FeldBelegung>.felderSortiert(): List<FeldBelegung> =
        sortedWith(
            compareBy<FeldBelegung>({ it.position.zeile }, { it.position.spalte })
                .thenBy { it.position.haelfte.ordinal },
        )
}
