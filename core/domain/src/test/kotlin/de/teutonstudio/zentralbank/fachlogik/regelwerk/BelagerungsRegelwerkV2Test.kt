package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZonenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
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
    fun hauptbahnhofWirdNachSiebenVollenRundenRuineUndFuerBelagererAusgezahlt() {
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
    fun eroberterHauptbahnhofUebernimmtSeineNeutralisiertenFeldanlagenBeimWiederaufbau() {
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
    fun ausweichschieneBeendetBelagerungSofortUndEndzustandLaesstSichRekonstruieren() {
        val basis = belagerungsZustand()
        val karte = basis.karte!!
        val ziel = KartenEcke(0, 0)
        val neueLinie = karte.belegung.kanten.last().position
        val vorbereitet = basis.copy(
            rundenzähler = 4,
            aktiverSpieler = verteidiger,
            zugStatus = ZugStatus(1L, verteidiger, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            spieler = basis.spieler.map {
                if (it.id == verteidiger) it.copy(rohstoffe = mapOf(Rohstoff.HOLZ to 1, Rohstoff.STAHL to 1)) else it
            },
            karte = karte.copy(belegung = karte.belegung.copy(
                kanten = karte.belegung.kanten.dropLast(1),
                kriegseinheiten = karte.belegung.kriegseinheiten.dropLast(1),
            )),
        )
        val belagert = rundenwechsel(rundenwechsel(beginneBelagerung(vorbereitet)))
        assertEquals(1, belagert.belagerungen.single().fortschrittRunden)
        val schritt = StandardSpielEngine().anwenden(
            belagert, SpielAktion.SchieneBauen(verteidiger, neueLinie),
        ).getOrThrow()
        assertTrue(schritt.zustand.belagerungen.isEmpty())
        assertEquals(BauwerkZustand.INTAKT, schritt.zustand.karte!!.belegung.eckenNachPosition.getValue(ziel).zustand)
        assertEquals(SpielEreignis.BelagerungAktualisiert(ziel), schritt.ereignisse.last())
        assertEquals(schritt.zustand, SpielAblauf(belagert, schritt.ereignisse).zustand)
    }

    private fun beginneBelagerung(zustand: SpielZustand = belagerungsZustand()) =
        BelagerungsRegelwerk.aktualisieren(zustand, SpielEreignis.BelagerungAktualisiert(KartenEcke(0, 0)))

    private fun rundenwechsel(zustand: SpielZustand) = BelagerungsRegelwerk.aktualisieren(
        zustand.copy(rundenzähler = zustand.rundenzähler + 1),
        SpielEreignis.BelagerungAktualisiert(KartenEcke(0, 0), rundeFortschreiben = true),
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
