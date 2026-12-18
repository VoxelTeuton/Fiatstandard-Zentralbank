package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ErreichbarkeitsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZonenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BelagerungsRegelwerkV2Test {
    private val angreifer = SpielerId("angreifer")
    private val verteidiger = SpielerId("verteidiger")

    @Test
    fun freieLinieVerhindertBelagerungUndUnterbrechungLoeschtGesamtenFortschritt() {
        val beginn = beginneBelagerung()
        val begonnen = rundenwechsel(rundenwechsel(beginn))
        assertEquals(1, begonnen.belagerungen.single().fortschrittRunden)
        assertTrue(begonnen.belagerungen.single().gespeicherterErtrag.isNotEmpty())

        val freieLinie = begonnen.copy(
            karte = begonnen.karte!!.copy(
                belegung = begonnen.karte.belegung.copy(
                    kriegseinheiten = begonnen.karte.belegung.kriegseinheiten.drop(1),
                ),
            ),
        )
        val unterbrochen = BelagerungsRegelwerk.aktualisieren(
            freieLinie,
            SpielEreignis.BelagerungAktualisiert(KartenEcke(0, 0)),
        )

        assertTrue(unterbrochen.belagerungen.isEmpty())
        assertEquals(
            BauwerkZustand.INTAKT,
            unterbrochen.karte!!.belegung.eckenNachPosition.getValue(KartenEcke(0, 0)).zustand,
        )
        assertTrue(unterbrochen.spieler.single { it.id == angreifer }.rohstoffe.isEmpty())
    }

    @Test
    fun historischerSpielstandRekonstruiertHauptbahnhofAlsRuine() {
        var zustand = rundenwechsel(beginneBelagerung())
        assertEquals(0, zustand.belagerungen.single().fortschrittRunden)
        assertTrue(zustand.belagerungen.single().gespeicherterErtrag.isEmpty())
        repeat(6) { zustand = rundenwechsel(zustand) }
        assertEquals(6, zustand.belagerungen.single().fortschrittRunden)
        assertEquals(BauwerkZustand.BELAGERT, zustand.karte!!.belegung.eckenNachPosition.getValue(KartenEcke(0, 0)).zustand)
        zustand = rundenwechsel(zustand)

        val ruine = zustand.karte!!.belegung.eckenNachPosition.getValue(KartenEcke(0, 0))
        assertEquals(BauwerkZustand.ZERSTOERT, ruine.zustand)
        assertEquals(null, ruine.besitzer)
        assertTrue(zustand.belagerungen.isEmpty())
        assertTrue(zustand.spieler.single { it.id == angreifer }.rohstoffe.values.sum() > 0)
    }

    @Test
    fun historischerWiederaufbauUebernimmtNeutralisierteFeldanlagen() {
        val basis = belagerungsZustand()
        val ziel = KartenEcke(0, 0)
        val feld = basis.karte!!.belegung.felder.single().position
        val start = basis.copy(
            zonenwirtschaftAktiv = true,
            lagerwirtschaft = Lagerwirtschaft(hauptbestaende = mapOf(
                angreifer to rohstoffe(Rohstoff.ZIEGEL to 3, Rohstoff.KOHLE to 2),
                verteidiger to emptyMap(),
            )),
        )
        var ruine = beginneBelagerung(start)
        repeat(8) { ruine = rundenwechsel(ruine) }
        assertEquals(listOf(EroberteFeldanlage(feld, ziel)), ruine.lagerwirtschaft!!.eroberteFeldanlagen)
        assertTrue(ZonenAuswertung.ermittle(ruine, angreifer).all { it.felder.isEmpty() })

        val karte = ruine.karte!!
        val vorbereitet = ruine.copy(karte = karte.copy(belegung = karte.belegung.copy(
            kanten = karte.belegung.kanten.map { it.copy(erbautVon = angreifer) },
            kriegseinheiten = emptyList(),
        )))
        val repariert = KartenRegelwerk.verwaltungsruineReparieren(
            vorbereitet, SpielEreignis.VerwaltungsruineRepariert(angreifer, ziel),
        )
        val zone = ZonenAuswertung.ermittle(repariert, angreifer).single { it.standort.position == ziel }
        assertEquals(EckGebaeudeTyp.BAHNHOF, zone.standort.typ)
        assertEquals(feld, zone.felder.single().position)
    }

    @Test
    fun jederSpielerMitFreierBahnlinieKannBahnhofUndGebaeudeUebernehmen() {
        val dritterSpieler = SpielerId("unbeteiligt")
        val spieler = listOf(verteidiger, angreifer, dritterSpieler)
        val ziel = KartenEcke(0, 0)
        val hexagon = KartenHexagon(radius = 8)
        val (abbau, lager) = angrenzendeFelder(ziel).take(2)
        val strecken = spieler.zip(listOf((-2) to 0, 2 to 0, 1 to -2)).associate { (id, richtung) ->
            id to List(7) { KartenEcke(it * richtung.first, it * richtung.second) }
        }
        val panzer = strecken.values.mapIndexed { index, strecke ->
            KriegsEinheitBelegung("sperre-$index", KriegsEinheitTyp.PANZER, angreifer,
                ort = KartenOrt.Kante(KartenKante.zwischen(strecke[0], strecke[1])))
        }
        val karte = Spielkarte(
            id = "wiederaufbau", name = "Wiederaufbau", hexagon = hexagon,
            gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(ziel, EckGebaeudeTyp.BAHNHOF, verteidiger)) +
                    strecken.map { (id, strecke) -> EckBelegung(strecke.last(), EckGebaeudeTyp.HAUPTBAHNHOF, id) },
                kanten = strecken.flatMap { (id, strecke) ->
                    strecke.zipWithNext { a, b -> KantenBelegung(KartenKante.zwischen(a, b), erbautVon = id) }
                },
                felder = listOf(
                    FeldBelegung(abbau, FeldAnlage.Abbaueinheit(Rohstoff.KOHLE)),
                    FeldBelegung(lager, FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)),
                ),
                kriegseinheiten = panzer,
            ),
        )
        val start = SpielZustand(
            spieler = spieler.map { Spieler(it, it.wert) }, karte = karte, rundenzähler = 1,
            konflikte = setOf(Konflikt(angreifer, verteidiger, KriegId("krieg"))),
            zonenwirtschaftAktiv = true,
            lagerwirtschaft = Lagerwirtschaft(
                hauptbestaende = spieler.associateWith { rohstoffe(Rohstoff.ZIEGEL to 3, Rohstoff.KOHLE to 2) },
                gebaeude = listOf(LagerGebaeude(lager, ziel, verteidiger)),
            ),
        )
        var ruine = beginneBelagerung(start)
        repeat(EckGebaeudeTyp.BAHNHOF.belagerungsRunden + 1) { ruine = rundenwechsel(ruine) }
        val ruinenkarte = requireNotNull(ruine.karte)
        assertEquals(EckBelegung(ziel, EckGebaeudeTyp.BAHNHOF, zustand = BauwerkZustand.ZERSTOERT),
            ruinenkarte.belegung.eckenNachPosition.getValue(ziel))
        assertEquals(listOf(EroberteFeldanlage(abbau, ziel)), ruine.lagerwirtschaft!!.eroberteFeldanlagen)
        assertEquals(LagerGebaeude(lager, ziel, null), ruine.lagerwirtschaft!!.gebaeude.single())

        val engine = StandardSpielEngine()
        fun imEpizug(zustand: SpielZustand, id: SpielerId) = zustand.copy(
            aktiverSpieler = id,
            zugStatus = ZugStatus(1, id, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
        )
        val blockiert = imEpizug(ruine, verteidiger)
        val blockierteReparatur = SpielAktion.VerwaltungsruineReparieren(verteidiger, ziel)
        assertTrue(blockierteReparatur !in AktionsAuswertung.erlaubteAktionen(blockiert, verteidiger).aktionen)
        assertTrue(engine.pruefe(blockiert, blockierteReparatur).isFailure)

        val frei = ruine.copy(karte = ruinenkarte.copy(belegung = ruinenkarte.belegung.copy(kriegseinheiten = emptyList())))
        val dritterBahnhof = strecken.getValue(dritterSpieler).last()
        val ohneAnschluss = imEpizug(frei.copy(karte = frei.karte!!.copy(belegung = frei.karte.belegung.copy(
            kanten = frei.karte.belegung.kanten.filterNot { dritterBahnhof in listOf(it.position.anfang, it.position.ende) },
        ))), dritterSpieler)
        val unerreichbareReparatur = SpielAktion.VerwaltungsruineReparieren(dritterSpieler, ziel)
        assertTrue(unerreichbareReparatur !in AktionsAuswertung.erlaubteAktionen(ohneAnschluss, dritterSpieler).aktionen)
        assertTrue(engine.pruefe(ohneAnschluss, unerreichbareReparatur).isFailure)

        for (besitzer in spieler) {
            val zug = imEpizug(frei, besitzer)
            val reparatur = SpielAktion.VerwaltungsruineReparieren(besitzer, ziel)
            val angebot = AktionsAuswertung.erlaubteAktionen(zug, besitzer).aktionen
            assertTrue("Reparatur im Aktionsangebot für $besitzer", reparatur in angebot)
            val aufgebaut = engine.anwenden(zug, reparatur).getOrThrow().zustand
            assertEquals(EckBelegung(ziel, EckGebaeudeTyp.BAHNHOF, besitzer),
                aufgebaut.karte!!.belegung.eckenNachPosition.getValue(ziel))
            assertEquals(LagerGebaeude(lager, ziel, besitzer), aufgebaut.lagerwirtschaft!!.gebaeude.single())
            val zone = ZonenAuswertung.ermittle(aufgebaut, besitzer).single { it.standort.position == ziel }
            assertEquals(setOf(abbau, lager), zone.felder.map { it.position }.toSet())
            assertTrue(zone.bruttoErtrag.getValue(Rohstoff.KOHLE) > 0)
            for (anderer in spieler - besitzer) {
                assertTrue(ZonenAuswertung.ermittle(aufgebaut, anderer).flatMap { it.felder }.none { it.position in setOf(abbau, lager) })
                assertTrue(engine.pruefe(imEpizug(aufgebaut, anderer), SpielAktion.VerwaltungsruineReparieren(anderer, ziel)).isFailure)
            }
        }
    }

    @Test fun fremderBetriebNebenDemGleisErstNachBelagerungUndWiederaufbau() {
        val ziel = KartenEcke(0, 0)
        val hexagon = KartenHexagon(radius = 8)
        val gleise = (-6..6).map { KartenEcke(it * 2, 0) }.zipWithNext { a, b ->
            KantenBelegung(KartenKante.zwischen(a, b), erbautVon = if (a.x < 0) verteidiger else angreifer)
        }
        val amBahnhof = gleise.filter { it.position.anfang == ziel || it.position.ende == ziel }
        val feld = angrenzendeFelder(amBahnhof.last().position).first()
        val hbf = KartenEcke(12, 0)
        val karte = Spielkarte(id = "fremde-produktion", name = "Anschluss", hexagon = hexagon, gitterringe = true,
            gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(kanten = gleise, ecken = listOf(
                EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, angreifer),
                EckBelegung(KartenEcke(-12, 0), EckGebaeudeTyp.HAUPTBAHNHOF, verteidiger),
                EckBelegung(ziel, EckGebaeudeTyp.BAHNHOF, verteidiger)),
                felder = listOf(FeldBelegung(feld, FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)))))
        val material = rohstoffe(Rohstoff.ZIEGEL to 3, Rohstoff.KOHLE to 5, Rohstoff.LEHM to 3)
        val start = SpielZustand(karte = karte, rundenzähler = 1, zonenwirtschaftAktiv = true,
            dualzugRegelnAktiv = true, spieler = listOf(Spieler(angreifer, "A", rohstoffe = material), Spieler(verteidiger, "B")),
            konflikte = setOf(Konflikt(angreifer, verteidiger, KriegId("krieg"))),
            lagerwirtschaft = Lagerwirtschaft(hauptbestaende = mapOf(angreifer to material, verteidiger to emptyMap())))
        val motor = StandardSpielEngine()
        fun pruefen(s: SpielZustand, erlaubt: Boolean) {
            val zug = s.copy(aktiverSpieler = angreifer, zugStatus = ZugStatus(1L, angreifer, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true,
                    versorgteStandorte = s.karte!!.belegung.ecken.filter { it.besitzer == angreifer }
                        .mapTo(mutableSetOf()) { VerwaltungsVerpflichtungId(1, it.position) })))
            val aktion = SpielAktion.VerarbeitungAusfuehren(1L, feld)
            assertEquals(erlaubt, ZonenAuswertung.verarbeitung(zug, angreifer).any { it.feld == feld })
            assertEquals(erlaubt, aktion in AktionsAuswertung.wirtschaftsAktionen(zug, angreifer))
            assertEquals(erlaubt, motor.pruefe(zug, aktion).isSuccess)
        }
        assertTrue(ZonenAuswertung.verarbeitung(start, verteidiger).any { it.feld == feld })
        pruefen(start, false)
        // Auch eine direkte Verbindung zum fremden Hauptbahnhof erschließt den Brenner nicht.
        val fremderHbf = start.copy(konflikte = emptySet(), karte = karte.copy(belegung = karte.belegung.copy(
            ecken = listOf(karte.belegung.ecken.first(), EckBelegung(ziel, EckGebaeudeTyp.HAUPTBAHNHOF, verteidiger)))))
        pruefen(fremderHbf, false)
        val direkt = requireNotNull(fremderHbf.karte)
        assertTrue(KartenAuswertung.transportWeg(direkt, feld, angreifer) == null)
        assertTrue(feld !in ErreichbarkeitsAuswertung.erreichbareWirtschaftsstandorte(direkt, angreifer, emptySet()))
        for (typ in listOf(EckGebaeudeTyp.BAHNHOF, EckGebaeudeTyp.HAFEN)) {
            val gemeinsam = fremderHbf.copy(karte = direkt.copy(belegung = direkt.belegung.copy(ecken = listOf(
                EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, angreifer),
                EckBelegung(KartenEcke(-4, 0), EckGebaeudeTyp.HAUPTBAHNHOF, verteidiger),
                EckBelegung(KartenEcke(4, 0), typ, angreifer),
            ))))
            pruefen(gemeinsam, true)
            assertTrue(ZonenAuswertung.verarbeitung(gemeinsam, verteidiger).any { it.feld == feld })
        }
        val einheiten = amBahnhof.mapIndexed { i, k -> KriegsEinheitBelegung("sperre-$i",
            KriegsEinheitTyp.PANZER, angreifer, ort = KartenOrt.Kante(k.position)) }
        var belegt = beginneBelagerung(start.copy(karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = einheiten))))
        pruefen(belegt, false)
        repeat(EckGebaeudeTyp.BAHNHOF.belagerungsRunden + 1) { belegt = rundenwechsel(belegt) }
        val ruine = belegt.copy(karte = belegt.karte!!.let { it.copy(belegung = it.belegung.copy(kriegseinheiten = emptyList())) })
        assertEquals(listOf(EroberteFeldanlage(feld, ziel)), ruine.lagerwirtschaft!!.eroberteFeldanlagen)
        pruefen(ruine, false)
        val aufgebaut = KartenRegelwerk.verwaltungsruineReparieren(ruine, SpielEreignis.VerwaltungsruineRepariert(angreifer, ziel))
        pruefen(aufgebaut, true)
        assertTrue(ZonenAuswertung.verarbeitung(aufgebaut, verteidiger).none { it.feld == feld })
    }

    @Test
    fun ruineKannUeberFreieRouteRepariertOderOhneErtragAbgerissenWerden() {
        val basis = belagerungsZustand().let { start ->
            val ziel = KartenEcke(0, 0)
            val hq = start.karte!!.belegung.ecken.first { it.position != ziel }
            start.copy(
                spieler = start.spieler.map {
                    if (it.id == verteidiger) it.copy(
                        rohstoffe = mapOf(Rohstoff.ZIEGEL to 3, Rohstoff.KOHLE to 2),
                    ) else it
                },
                konflikte = emptySet(),
                karte = start.karte.copy(
                    belegung = start.karte.belegung.copy(
                        ecken = listOf(
                            hq.copy(typ = EckGebaeudeTyp.HAUPTBAHNHOF, besitzer = verteidiger),
                            EckBelegung(
                                ziel,
                                EckGebaeudeTyp.BAHNHOF,
                                besitzer = null,
                                zustand = BauwerkZustand.ZERSTOERT,
                            ),
                        ),
                        kriegseinheiten = emptyList(),
                    ),
                ),
            )
        }
        val repariert = KartenRegelwerk.verwaltungsruineReparieren(
            basis,
            SpielEreignis.VerwaltungsruineRepariert(verteidiger, KartenEcke(0, 0)),
        )
        assertEquals(
            verteidiger,
            repariert.karte!!.belegung.eckenNachPosition.getValue(KartenEcke(0, 0)).besitzer,
        )
        assertEquals(
            0,
            repariert.spieler.single { it.id == verteidiger }.rohstoffe.getOrDefault(Rohstoff.ZIEGEL, 0),
        )

        val abgerissen = KartenRegelwerk.verwaltungsruineAbreissen(
            basis,
            SpielEreignis.VerwaltungsruineAbgerissen(verteidiger, KartenEcke(0, 0)),
        )
        assertTrue(KartenEcke(0, 0) !in abgerissen.karte!!.belegung.eckenNachPosition)
        assertEquals(
            basis.spieler.single { it.id == verteidiger }.rohstoffe,
            abgerissen.spieler.single { it.id == verteidiger }.rohstoffe,
        )
    }

    @Test
    fun stichgleisErhaeltBelagerungBisDieVerbindungZumFremdenBahnhofFertigIst() {
        val basis = belagerungsZustand()
        val karte = basis.karte!!
        val ziel = KartenEcke(0, 0)
        val neueLinie = karte.belegung.kanten.last().position
        val mitte = if (neueLinie.anfang == ziel) neueLinie.ende else neueLinie.anfang
        val andererBahnhof = KartenEcke(2 * mitte.x, 2 * mitte.y)
        val vorbereitet = basis.copy(
            rundenzähler = 4,
            aktiverSpieler = verteidiger,
            zugStatus = ZugStatus(1L, verteidiger, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            spieler = basis.spieler.map {
                if (it.id == verteidiger) it.copy(rohstoffe = mapOf(Rohstoff.BRETTER to 2, Rohstoff.STAHL to 2)) else it
            },
            karte = karte.copy(belegung = karte.belegung.copy(
                ecken = karte.belegung.ecken + EckBelegung(andererBahnhof, EckGebaeudeTyp.GROSSBAHNHOF, angreifer),
                kanten = karte.belegung.kanten.dropLast(1),
                kriegseinheiten = karte.belegung.kriegseinheiten.dropLast(1),
            )),
        )
        val belagert = rundenwechsel(rundenwechsel(beginneBelagerung(vorbereitet)))
        assertEquals(1, belagert.belagerungen.single().fortschrittRunden)
        val schritt = StandardSpielEngine().anwenden(
            belagert, SpielAktion.SchieneBauen(verteidiger, neueLinie),
        ).getOrThrow()
        assertEquals(belagert.belagerungen, schritt.zustand.belagerungen)
        assertEquals(BauwerkZustand.BELAGERT, schritt.zustand.karte!!.belegung.eckenNachPosition.getValue(ziel).zustand)
        assertEquals(schritt.zustand, SpielAblauf(belagert, schritt.ereignisse).zustand)

        val verbunden = StandardSpielEngine().anwenden(schritt.zustand,
            SpielAktion.SchieneBauen(verteidiger, KartenKante.zwischen(mitte, andererBahnhof))).getOrThrow()
        assertTrue(verbunden.zustand.belagerungen.isEmpty())
        assertEquals(BauwerkZustand.INTAKT, verbunden.zustand.karte!!.belegung.eckenNachPosition.getValue(ziel).zustand)
        assertEquals(SpielEreignis.BelagerungAktualisiert(ziel), verbunden.ereignisse.last())
        assertEquals(verbunden.zustand, SpielAblauf(belagert, schritt.ereignisse + verbunden.ereignisse).zustand)
    }

    @Test fun ohneBahnhofsverbindungGenuegtEineBesetzteNachbarkanteAuchOhneSchiene() {
        val basis = belagerungsZustand()
        val karte = requireNotNull(basis.karte)
        val einheit = karte.belegung.kriegseinheiten.last()
        for (gleise in listOf(emptyList(), karte.belegung.kanten.drop(1), karte.belegung.kanten.drop(1).dropLast(1))) {
            val isoliert = basis.copy(karte = karte.copy(belegung = karte.belegung.copy(
                kanten = gleise, kriegseinheiten = listOf(einheit))))
            assertEquals(mapOf(angreifer to 1), beginneBelagerung(isoliert).belagerungen.single().beteiligteBelagerer)
            assertTrue(beginneBelagerung(isoliert.copy(konflikte = emptySet())).belagerungen.isEmpty())
            val ruhe = basis.konflikte.single().copy(waffenstillstaende = setOf(SpielerPaar.aus(angreifer, verteidiger)))
            assertTrue(beginneBelagerung(isoliert.copy(konflikte = setOf(ruhe))).belagerungen.isEmpty())
        }
        // Solange die echte Bahnhofsverbindung frei ist, reicht der Panzer am Stumpf nicht.
        val frei = basis.copy(karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = listOf(einheit))))
        assertTrue(beginneBelagerung(frei).belagerungen.isEmpty())
    }

    @Test fun nurZufahrtenZuAnderenBahnhoefenZaehlenAuchBeiSchleifenUndUnterbrechungen() {
        val hexagon = KartenHexagon(radius = 6)
        val ziel = KartenEcke(0, 0)
        val links = KartenEcke(-2, 0)
        val rechts = KartenEcke(2, 0)
        val oben = KartenEcke(1, -2)
        val gerade = (-4..4).map { KartenEcke(it * 2, 0) }.zipWithNext(KartenKante::zwischen)
        val west = KartenKante.zwischen(ziel, links)
        val ost = KartenKante.zwischen(ziel, rechts)
        val stich = KartenKante.zwischen(ziel, oben)
        val dritter = SpielerId("dritter")
        val konflikte = setOf(Konflikt(verteidiger, angreifer), Konflikt(verteidiger, dritter))
        fun pruefen(
            besetzt: List<KartenKante>, ostTyp: EckGebaeudeTyp = EckGebaeudeTyp.BAHNHOF,
            unterbrochen: Boolean = false, schleife: Boolean = false,
        ): Map<SpielerId, Int> {
            val gleise = gerade + stich + if (schleife) listOf(KartenKante.zwischen(oben, rechts)) else emptyList()
            val karte = Spielkarte(id = "linien", name = "Linien", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(EckBelegung(ziel, EckGebaeudeTyp.BAHNHOF, verteidiger),
                        EckBelegung(gerade.first().anfang, EckGebaeudeTyp.HAUPTBAHNHOF, verteidiger),
                        EckBelegung(gerade.last().ende, ostTyp, angreifer)),
                    kanten = gleise.map { k -> KantenBelegung(k, if (unterbrochen && k == gerade.last())
                        BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) },
                    kriegseinheiten = besetzt.mapIndexed { i, k -> KriegsEinheitBelegung("p$i",
                        KriegsEinheitTyp.PANZER, if (k == stich) dritter else angreifer, ort = KartenOrt.Kante(k)) }))
            return ErreichbarkeitsAuswertung.blockierendePanzerNachSpieler(karte, ziel, verteidiger, konflikte)
        }
        assertTrue(pruefen(listOf(west, stich)).isEmpty())
        assertTrue(pruefen(listOf(ost, stich)).isEmpty())
        assertEquals(mapOf(angreifer to 2), pruefen(listOf(west, ost, stich)))
        assertEquals(mapOf(angreifer to 1), pruefen(listOf(west), ostTyp = EckGebaeudeTyp.HAFEN))
        assertEquals(mapOf(angreifer to 1), pruefen(listOf(west), unterbrochen = true, schleife = true))
        assertTrue(pruefen(listOf(west, ost), schleife = true).isEmpty())
        assertTrue(pruefen(listOf(west, gerade.last())).isEmpty())
    }

    @Test fun alteEreignisseZaehlenWeiterhinAlleSchienenNurBeiDerWiedergabe() {
        val basis = belagerungsZustand()
        val karte = requireNotNull(basis.karte)
        val start = basis.copy(karte = karte.copy(belegung = karte.belegung.copy(
            kriegseinheiten = karte.belegung.kriegseinheiten.take(1))))
        val format = SpielEreignis.BelagerungAktualisiert.serializer()
        val alt = Json.decodeFromString(format, """{"standort":{"x":0,"y":0},"holzkette":true}""")
        assertTrue(SpielAblauf(start, listOf(alt)).zustand.belagerungen.isEmpty())
        val neu = SpielEreignis.BelagerungAktualisiert(KartenEcke(0, 0))
        val gelesen = Json.decodeFromString(format, Json.encodeToString(format, neu))
        assertEquals(1, SpielAblauf(start, listOf(gelesen)).zustand.belagerungen.size)
    }

    @Test
    fun einzelzugMeldetDenSiegAmExaktenRundenwechselUndReplayBuchtIhnEinmal() {
        val ziel = KartenEcke(0, 0)
        val engine = StandardSpielEngine(false)
        for (typ in EckGebaeudeTyp.entries) {
            val alt = belagerungsZustand()
            val karte = requireNotNull(alt.karte)
            val belegung = karte.belegung.copy(ecken = karte.belegung.ecken.map {
                if (it.position == ziel) it.copy(typ = typ) else it
            })
            var s = beginneBelagerung(alt.copy(karte = karte.copy(belegung = belegung),
                rundenzähler = 1, aktiverSpieler = verteidiger, zugStatus = ZugStatus(1, verteidiger, ZugPhase.Zug), einzelzug = true, dualzugRegelnAktiv = true))
            repeat(typ.belagerungsRunden + 1) { index ->
                assertTrue(s.kriegsurkunden.isEmpty())
                assertEquals((index - 1).coerceAtLeast(0), s.belagerungen.single().fortschrittRunden)
                val vor = s.copy(aktiverSpieler = verteidiger, zugStatus = ZugStatus(index + 1L, verteidiger,
                    ZugPhase.Zug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
                val schritt = engine.anwenden(vor, SpielAktion.ZugBeenden).getOrThrow()
                s = schritt.zustand
                val replay = schritt.ereignisse.fold(vor) { stand, e ->
                    val daten = Json.encodeToString(SpielEreignis.serializer(), e)
                    SpielRegelwerk.wendeAn(stand, Json.decodeFromString(SpielEreignis.serializer(), daten)).getOrThrow()
                }
                assertEquals(s, replay)
            }
            val urkunde = s.kriegsurkunden.single()
            assertEquals(2 + typ.belagerungsRunden, urkunde.runde)
            assertEquals(typ.belagerungsRunden, urkunde.siege.single().dauer)
            assertTrue(s.belagerungen.isEmpty() && s.offeneSiege.isEmpty())
            val ecke = s.karte!!.belegung.eckenNachPosition.getValue(ziel)
            if (typ == EckGebaeudeTyp.HAUPTBAHNHOF) {
                assertEquals(Friedensart.MILITAERSIEG, urkunde.art)
                assertEquals(verteidiger, ecke.besitzer)
                assertEquals(BauwerkZustand.INTAKT, ecke.zustand)
                assertTrue(s.ausgeschiedeneSpieler.isEmpty() && s.ergebnis == null && s.konflikte.isEmpty())
            } else {
                assertEquals(Friedensstand.ENTWURF, urkunde.stand)
                assertEquals(BauwerkZustand.ZERSTOERT, ecke.zustand)
                assertTrue(s.konflikte.isNotEmpty())
            }
        }
    }

    @Test
    fun amHauptbahnhofWirdNurDerBelagerungsertragZurBeute() {
        val ziel = KartenEcke(0, 0)
        val start = beginneBelagerung(belagerungsZustand().copy(rundenzähler = 1))
        val lager = Lagerwirtschaft(hauptbestaende = mapOf(verteidiger to mapOf(Rohstoff.BRETTER to 23)),
            gebaeude = listOf(LagerGebaeude(start.karte!!.belegung.felder.single().position, ziel,
                verteidiger, mapOf(Rohstoff.STAHL to 5))))
        val kurzDavor = start.copy(rundenzähler = 9, lagerwirtschaft = lager, belagerungen = listOf(
            start.belagerungen.single().copy(fortschrittRunden = 6, gespeicherterErtrag = mapOf(Rohstoff.KOHLE to 6))))
        val sieg = BelagerungsRegelwerk.aktualisieren(kurzDavor, SpielEreignis.BelagerungAktualisiert(
            ziel, rundeFortschreiben = true))
        val nachher = requireNotNull(sieg.lagerwirtschaft)
        val beute = nachher.offeneBeute.single()
        assertEquals(angreifer, beute.spieler)
        assertEquals(sieg.offeneSiege.single().beute, beute.mengen)
        assertEquals(setOf(Rohstoff.KOHLE), beute.mengen.keys)
        assertEquals(lager, nachher.copy(offeneBeute = emptyList()))
        assertEquals(start.karte!!.belegung.felder, sieg.karte!!.belegung.felder)
    }

    private fun beginneBelagerung(zustand: SpielZustand = belagerungsZustand()) =
        BelagerungsRegelwerk.aktualisieren(zustand, SpielEreignis.BelagerungAktualisiert(KartenEcke(0, 0)))

    private fun rundenwechsel(zustand: SpielZustand) = BelagerungsRegelwerk.aktualisieren(
        zustand.copy(rundenzähler = zustand.rundenzähler + 1),
        // Das Archivformat vor der Siegesurkunde bleibt unverändert rekonstruierbar.
        Json.decodeFromString(SpielEreignis.BelagerungAktualisiert.serializer(),
            """{"standort":{"x":0,"y":0},"rundeFortschreiben":true,"holzkette":true,"nurBahnhofsverbindungen":true}"""),
    )

    private fun belagerungsZustand(): SpielZustand {
        val hexagon = KartenHexagon(radius = 2)
        val felder = hexagon.felder()
        val ziel = KartenEcke(0, 0)
        val linien = felder.flatMap { it.kanten() }.distinct().filter {
            it.anfang == ziel || it.ende == ziel
        }.sortedWith(compareBy({ it.anfang }, { it.ende }))
        val wirtschaft = felder.first { ziel in it.ecken() }
        val andereEcke = linien.first().let { if (it.anfang == ziel) it.ende else it.anfang }
        val karte = Spielkarte(
            id = "belagerung",
            name = "Belagerung",
            hexagon = hexagon,
            gelaendefelder = felder.map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
                ecken = listOf(
                    EckBelegung(ziel, EckGebaeudeTyp.HAUPTBAHNHOF, verteidiger),
                    EckBelegung(andereEcke, EckGebaeudeTyp.HAUPTBAHNHOF, angreifer),
                ),
                kanten = linien.map { KantenBelegung(it, erbautVon = verteidiger) },
                felder = listOf(FeldBelegung(wirtschaft, FeldAnlage.Abbaueinheit(Rohstoff.KOHLE))),
                kriegseinheiten = linien.mapIndexed { index, linie ->
                    KriegsEinheitBelegung(
                        id = "panzer-$index",
                        typ = KriegsEinheitTyp.PANZER,
                        besitzer = angreifer,
                        ort = KartenOrt.Kante(linie),
                    )
                },
            ),
        )
        return SpielZustand(
            spieler = listOf(Spieler(angreifer, "A"), Spieler(verteidiger, "V")),
            karte = karte,
            konflikte = setOf(Konflikt(angreifer, verteidiger, KriegId("krieg"))),
        )
    }
}
