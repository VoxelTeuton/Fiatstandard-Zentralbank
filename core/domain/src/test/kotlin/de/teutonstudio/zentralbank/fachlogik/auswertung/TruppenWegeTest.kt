package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class TruppenWegeTest {
    private val a = SpielerId("a")
    private val b = SpielerId("b")
    private val engine = StandardSpielEngine(false)
    private fun k(x: Int) = KartenKante.zwischen(KartenEcke(x, 0), KartenEcke(x + 2, 0))
    private fun basis(vorrat: Int, typ: KriegsEinheitTyp = KriegsEinheitTyp.PANZER): SpielZustand {
        val hex = KartenHexagon(radius = 6)
        val land = if (typ == KriegsEinheitTyp.PANZER) hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) } else emptyList()
        return SpielZustand(spieler = listOf(Spieler(a, "Anna", rohstoffe = mapOf(typ.bewegungsRohstoff to vorrat)), Spieler(b, "Bert")),
            karte = Spielkarte(id = "test", name = "Test", hexagon = hex, gelaendefelder = land,
                belegung = KartenBelegung(kriegseinheiten = listOf("1", "2").map {
                    KriegsEinheitBelegung(it, typ, a, ort = KartenOrt.Kante(k(-6)))
                })),
            rundenzähler = 3, zugStatus = ZugStatus(1, a, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    }

    private fun brueckenkarte(diesel: Int, schiene: BauwerkZustand? = BauwerkZustand.INTAKT): SpielZustand {
        val s = basis(diesel)
        val land = listOf(k(-6), k(-2)).flatMap { angrenzendeFelder(it) }
        val karte = s.karte!!
        return s.copy(karte = karte.copy(
            gelaendefelder = karte.gelaendefelder.filter { it.position in land },
            belegung = karte.belegung.copy(kanten = listOfNotNull(schiene?.let { KantenBelegung(k(-4), it) }))))
    }

    @Test fun panzerErreichenDieBrueckeUndDasAndereUferMitDiesel() {
        val s = brueckenkarte(4)
        val bruecke = k(-4)
        val ziel = k(-2)
        assertTrue(angrenzendeFelder(bruecke).none { it in s.karte!!.landNachPosition })
        assertTrue(s.karte!!.istBefahrbar(KriegsEinheitTyp.KRIEGSSCHIFF, bruecke))
        val ids = listOf("1", "2")
        val ziele = TruppenWege.erreichbareZiele(s, a, ids)
        assertTrue(bruecke in ziele && ziel in ziele)
        val aktion = SpielAktion.KriegsEinheitenBewegen(a, ids, ziel)
        assertTrue(engine.pruefe(s, aktion).isSuccess)
        val fahrt = engine.anwenden(s, aktion).getOrThrow()
        val ereignis = fahrt.ereignisse.first() as SpielEreignis.KriegsEinheitenBewegt
        assertEquals(listOf(bruecke, ziel), ereignis.weg)
        val kosten = TruppenWege.kostenaufstellung(s, ereignis)!!
        assertEquals(KantenKosten(bruecke, BewegungsUntergrund.SCHIENE, 1), kosten.abschnitte.first())
        assertEquals(mapOf(Rohstoff.DIESEL to 4), kosten.mengen)
        assertTrue(fahrt.zustand.spieler.first().rohstoffe.isEmpty())
        assertTrue(fahrt.zustand.karte!!.belegung.kriegseinheiten.all { it.position == ziel })
        assertEquals(fahrt.zustand, SpielRegelwerk.wendeAn(s, ereignis).getOrThrow())

        val halt = engine.anwenden(s, SpielAktion.KriegsEinheitBewegen(a, "1", bruecke)).getOrThrow()
        assertEquals(bruecke, halt.zustand.karte!!.belegung.kriegseinheitenNachId.getValue("1").position)
        assertTrue(engine.anwenden(halt.zustand, SpielAktion.KriegsEinheitBewegen(a, "1", ziel)).isSuccess)
        assertTrue(SpielRegelwerk.wendeAn(s, ereignis.copy(unterBruecken = setOf(0))).isFailure)
    }

    @Test fun ohneIntakteBrueckeBleibtDieWasserkanteGesperrt() {
        for (schiene in listOf(null, BauwerkZustand.ZERSTOERT)) {
            val stand = brueckenkarte(10, schiene)
            val ziele = TruppenWege.erreichbareZiele(stand, a, listOf("1"))
            assertFalse(k(-4) in ziele)
            assertFalse(k(-2) in ziele)
            assertTrue(engine.anwenden(stand, SpielAktion.KriegsEinheitBewegen(a, "1", k(-4))).isFailure)
            assertTrue(engine.anwenden(stand, SpielAktion.KriegsEinheitBewegen(a, "1", k(-2))).isFailure)
        }
    }

    @Test fun aufDerselbenKanteSindSchienenfahrtUndPanzertransportPerSchiffMoeglich() {
        val s = brueckenkarte(2)
        val karte = s.karte!!
        val (west, ost) = k(-4)
        val haefen = listOf(west, ost).map { EckBelegung(it, EckGebaeudeTyp.HAFEN, a) }
        val route = SeewegBelegung("F", west, ost, a, FrachtRichtung.BEIDE)
        val stand = s.copy(karte = karte.copy(belegung = karte.belegung.copy(ecken = haefen, seewege = listOf(route))),
            spieler = listOf(s.spieler.first().copy(rohstoffe = mapOf(Rohstoff.DIESEL to 2, Rohstoff.SCHWEROEL to 1)), s.spieler.last()))
        val aktion = SpielAktion.KriegsEinheitBewegen(a, "1", k(-2))
        val schiff = engine.anwenden(stand, aktion).getOrThrow()
        val ereignis = schiff.ereignisse.first() as SpielEreignis.KriegsEinheitBewegt
        assertEquals(setOf(0), ereignis.unterBruecken)
        assertEquals(mapOf(Rohstoff.DIESEL to 2, Rohstoff.SCHWEROEL to 1), TruppenWege.kostenaufstellung(stand, ereignis)!!.mengen)
        assertEquals(schiff.zustand, SpielRegelwerk.wendeAn(stand, ereignis).getOrThrow())
        val alt = SpielEreignis.KriegsEinheitBewegt(a, "1", ereignis.weg)
        assertEquals(schiff.zustand, SpielRegelwerk.wendeAn(stand, alt).getOrThrow())
        val genugDiesel = stand.copy(spieler = basis(3).spieler)
        val bahn = engine.anwenden(genugDiesel, aktion).getOrThrow()
        val ueberBruecke = bahn.ereignisse.first() as SpielEreignis.KriegsEinheitBewegt
        assertEquals(mapOf(Rohstoff.DIESEL to 3), TruppenWege.kostenaufstellung(genugDiesel, ueberBruecke)!!.mengen)
        assertEquals(emptySet<Int>(), ueberBruecke.unterBruecken)
        for (fahrt in listOf(alt, ereignis, ueberBruecke)) {
            val daten = Json.encodeToString(SpielEreignis.serializer(), fahrt)
            assertEquals(fahrt != alt, "unterBruecken" in daten)
            assertEquals(fahrt, Json.decodeFromString(SpielEreignis.serializer(), daten))
        }
    }

    @Test fun gruppeBezahltJedeKanteUndDerPlanZeigtNurErfolgreicheSchritte() {
        val aktion = SpielAktion.KriegsEinheitenBewegen(a, listOf("2", "1"), k(0))
        val s = basis(9)
        assertTrue(engine.pruefe(s, aktion).isSuccess)
        assertTrue(engine.anwenden(basis(8), aktion).isFailure)
        assertFalse(k(0) in TruppenWege.erreichbareZiele(basis(8), a, aktion.ids))
        assertTrue(k(0) in TruppenWege.erreichbareZiele(s, a, aktion.ids))
        val plan = PhasenPlan(a, 1, ZugPhase.Epizug, 0, listOf(PlanEintrag("hin", aktion),
            PlanEintrag("weiter", aktion.copy(naechsteKante = k(4)))))
        val auswertung = PhasenPlanAuswertung.auswerten(s, plan, engine)
        val weg = listOf(k(-4), k(-2), k(0))
        assertEquals(weg, (auswertung.ereignisse.first() as SpielEreignis.KriegsEinheitenBewegt).weg)
        assertEquals("weiter", auswertung.konflikte.single().eintragId)
        assertEquals(GeplanteBewegung(a, KriegsEinheitTyp.PANZER, k(-6), weg), auswertung.verlauf!!.bewegungen.single())
        assertNull(auswertung.vorschau.spieler.first().rohstoffe[Rohstoff.DIESEL])
        assertTrue(auswertung.vorschau.karte!!.belegung.kriegseinheiten.all { it.position == k(0) })
        assertTrue(PhasenPlanAuswertung.auswerten(s, plan.copy(eintraege = emptyList()), engine).verlauf!!.bewegungen.isEmpty())
        val genug = PhasenPlanAuswertung.auswerten(basis(15), plan, engine)
        assertTrue(genug.konflikte.isEmpty())
        assertEquals(listOf(k(-6), k(0)), genug.verlauf!!.bewegungen.map { it.start })
    }

    @Test fun gemischteKantenStimmenMitDerAbbuchungUeberein() {
        val s = basis(13)
        val karte = requireNotNull(s.karte)
        val berge = listOf(k(-4), k(0)).flatMap { angrenzendeFelder(it) }
        val stand = s.copy(karte = karte.copy(
            gelaendefelder = karte.gelaendefelder.map {
                if (it.position in berge) GelaendeFeld(it.position, GelaendeTyp.GEBIRGE) else it
            }, belegung = karte.belegung.copy(kanten = listOf(KantenBelegung(k(-4)),
                KantenBelegung(k(0), BauwerkZustand.ZERSTOERT)))))
        val aktion = SpielAktion.KriegsEinheitenBewegen(a, listOf("1", "2"), k(0))
        val schritt = engine.anwenden(stand, aktion).getOrThrow()
        val kosten = requireNotNull(TruppenWege.kostenaufstellung(stand, schritt.ereignisse.first()))
        assertEquals(listOf(
            KantenKosten(k(-4), BewegungsUntergrund.SCHIENE, 1),
            KantenKosten(k(-2), BewegungsUntergrund.GELAENDE, 3),
            KantenKosten(k(0), BewegungsUntergrund.GEBIRGE, 9),
        ), kosten.abschnitte)
        assertEquals(13, kosten.gesamt)
        assertTrue(schritt.zustand.spieler.first().rohstoffe.isEmpty())
    }

    @Test fun guenstigereSchienenUmfahrungStattDirektemWeg() {
        val s = basis(4)
        val umweg = listOf(KartenEcke(-4, 0), KartenEcke(-3, -2), KartenEcke(-1, -2), KartenEcke(0, 0), KartenEcke(2, 0))
            .zipWithNext(KartenKante::zwischen)
        val karte = s.karte!!
        val stand = s.copy(karte = karte.copy(belegung = karte.belegung.copy(kanten = umweg.map { KantenBelegung(it) })))
        val aktion = SpielAktion.KriegsEinheitenBewegen(a, listOf("1", "2"), k(0))
        val ergebnis = engine.anwenden(stand, aktion).getOrThrow()
        assertEquals(umweg, (ergebnis.ereignisse.first() as SpielEreignis.KriegsEinheitenBewegt).weg)
        assertTrue(ergebnis.zustand.spieler.first().rohstoffe.isEmpty())
    }

    @Test fun schiffBewegtSichUeberDenGesamtenBezahlbarenWasserweg() {
        val s = basis(5, KriegsEinheitTyp.KRIEGSSCHIFF)
        val aktion = SpielAktion.KriegsEinheitBewegen(a, "1", k(4))
        val ergebnis = engine.anwenden(s, aktion).getOrThrow()
        assertEquals(5, (ergebnis.ereignisse.first() as SpielEreignis.KriegsEinheitBewegt).weg.size)
        assertTrue(ergebnis.zustand.spieler.first().rohstoffe.isEmpty())
        assertTrue(engine.anwenden(s, aktion.copy(naechsteKante = k(6))).isFailure)
        assertEquals(k(-6), ergebnis.zustand.karte!!.belegung.kriegseinheitenNachId.getValue("2").position)
    }

    @Test fun keinUeberspringenEinerSchlachtOderEinerWasserluecke() {
        val s = basis(6)
        val karte = s.karte!!
        val gegner = KriegsEinheitBelegung("3", KriegsEinheitTyp.PANZER, b, ort = KartenOrt.Kante(k(-2)))
        val krieg = s.copy(konflikte = setOf(Konflikt(a, b)), karte = karte.copy(belegung = karte.belegung.copy(
            kriegseinheiten = karte.belegung.kriegseinheiten + gegner)))
        val aktion = SpielAktion.KriegsEinheitBewegen(a, "1", k(0))
        assertTrue(engine.anwenden(krieg, aktion).isFailure)
        val kampf = engine.anwenden(krieg, aktion.copy(naechsteKante = k(-2))).getOrThrow()
        assertEquals(k(-2), kampf.zustand.letzteLandschlachten.single().kante)
        val inseln = s.copy(karte = karte.copy(gelaendefelder = karte.gelaendefelder.filter { feld ->
            feld.position.ecken().none { it.x == 0 }
        }))
        assertTrue(engine.anwenden(inseln, aktion.copy(naechsteKante = k(2))).isFailure)
    }

    private fun inseln(diesel: Int = 3, oel: Int = 3, richtung: FrachtRichtung = FrachtRichtung.BEIDE): SpielZustand {
        val s = basis(diesel)
        val karte = s.karte!!
        val links = k(-6).ende
        val rechts = k(2).anfang
        val haefen = listOf(links, rechts).map { EckBelegung(it, EckGebaeudeTyp.HAFEN, a) }
        val route = SeewegBelegung("F", links, rechts, a, richtung)
        return s.copy(spieler = listOf(s.spieler.first().copy(rohstoffe = mapOf(
            Rohstoff.DIESEL to diesel, Rohstoff.SCHWEROEL to oel)), s.spieler.last()),
            karte = karte.copy(gelaendefelder = karte.gelaendefelder.filter { feld ->
                feld.position.ecken().all { it.x <= -4 } || feld.position.ecken().all { it.x >= 2 }
            }, belegung = karte.belegung.copy(ecken = haefen, seewege = listOf(route))))
    }

    @Test fun panzergruppeNutztDieGanzeFrachtrouteUndZahltBeideTreibstoffe() {
        val stand = inseln()
        val aktion = SpielAktion.KriegsEinheitenBewegen(a, listOf("1", "2"), k(2))
        val ziele = TruppenWege.erreichbareZiele(stand, a, aktion.ids)
        assertTrue(k(2) in ziele)
        assertFalse(k(-2) in ziele)
        val schritt = engine.anwenden(stand, aktion).getOrThrow()
        val ereignis = schritt.ereignisse.first() as SpielEreignis.KriegsEinheitenBewegt
        assertEquals(listOf(k(-4), k(-2), k(0), k(2)), ereignis.weg)
        val kosten = TruppenWege.kostenaufstellung(stand, ereignis)!!
        assertEquals(mapOf(Rohstoff.SCHWEROEL to 3, Rohstoff.DIESEL to 3), kosten.mengen)
        assertTrue(kosten.fehlend.isEmpty())
        assertTrue(schritt.zustand.spieler.first().rohstoffe.isEmpty())
        assertTrue(schritt.zustand.karte!!.belegung.kriegseinheiten.all { it.position == k(2) })
        assertEquals(schritt.zustand, SpielRegelwerk.wendeAn(stand, ereignis).getOrThrow())
        assertTrue(SpielRegelwerk.wendeAn(stand, ereignis.copy(weg = ereignis.weg.dropLast(1))).isFailure)
        assertTrue(SpielRegelwerk.wendeAn(stand, ereignis.copy(weg = listOf(k(-4), k(0), k(2)))).isFailure)
    }

    @Test fun fehlendesSchweroelUndDieselWerdenGetrenntGeprueft() {
        val aktion = SpielAktion.KriegsEinheitBewegen(a, "1", k(2))
        for (stand in listOf(inseln(2, 2), inseln(1, 3))) {
            val ids = listOf("1")
            assertFalse(k(2) in TruppenWege.erreichbareZiele(stand, a, ids))
            assertTrue(engine.anwenden(stand, aktion).isFailure)
            val weg = TruppenWege.zumZiel(stand, a, ids, k(2), nurKostenvorschau = true)
            val ereignis = SpielEreignis.KriegsEinheitBewegt(a, "1", weg)
            val fehlt = if (stand.spieler.first().rohstoffe[Rohstoff.DIESEL] == 1) Rohstoff.DIESEL else Rohstoff.SCHWEROEL
            assertEquals(mapOf(fehlt to 1), TruppenWege.kostenaufstellung(stand, ereignis)!!.fehlend)
            assertTrue(SpielRegelwerk.wendeAn(stand, ereignis).isFailure)
        }
    }

    @Test fun nurEigeneFreieFahrtenInFrachtrichtungErlaubenPanzertransport() {
        val aktion = SpielAktion.KriegsEinheitBewegen(a, "1", k(2))
        val stand = inseln(10, 10, FrachtRichtung.A_NACH_B)
        val hin = engine.anwenden(stand, aktion).getOrThrow()
        assertTrue(engine.anwenden(hin.zustand, aktion.copy(naechsteKante = k(-6))).isFailure)
        val karte = stand.karte!!
        val belegung = karte.belegung
        val schiff = KriegsEinheitBelegung("3", KriegsEinheitTyp.KRIEGSSCHIFF, b, ort = KartenOrt.Kante(k(0)))
        val blockiert = stand.copy(konflikte = setOf(Konflikt(a, b)), karte = karte.copy(belegung =
            belegung.copy(kriegseinheiten = belegung.kriegseinheiten + schiff)))
        val fremd = stand.copy(karte = karte.copy(belegung = belegung.copy(
            seewege = listOf(belegung.seewege.single().copy(besitzer = b)))))
        val auftrag = Oelauftrag("F", a, angrenzendeFelder(k(-4)).first(), k(-4).anfang, false)
        val zug = stand.zugStatus!!
        val abholung = stand.copy(zugStatus = zug.copy(prozug = zug.prozug.copy(
            oelabholungen = listOf(Oelabholung(auftrag, 1, listOf(k(-4)))))))
        for (gesperrt in listOf(blockiert, fremd, abholung, inseln(richtung = FrachtRichtung.B_NACH_A))) {
            assertFalse(k(2) in TruppenWege.erreichbareZiele(gesperrt, a, listOf("1")))
            assertTrue(SpielRegelwerk.wendeAn(gesperrt, hin.ereignisse.first()).isFailure)
        }
    }

    @Test fun vorschauNutztDenBezahlbarenUmwegBeiFehlendemSchweroel() {
        val s = inseln(diesel = 20, oel = 0)
        val karte = s.karte!!
        val land = karte.hexagon.felder().filter { feld ->
            feld in karte.landNachPosition || feld.ecken().all { it.y <= -2 }
        }.map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val stand = s.copy(karte = karte.copy(gelaendefelder = land))
        val aktion = SpielAktion.KriegsEinheitBewegen(a, "1", k(2))
        val vorschau = TruppenWege.zumZiel(stand, a, listOf("1"), k(2), nurKostenvorschau = true)
        val schritt = engine.anwenden(stand, aktion).getOrThrow()
        assertTrue(vorschau.all { stand.karte!!.istBefahrbar(KriegsEinheitTyp.PANZER, it) })
        assertEquals(vorschau, (schritt.ereignisse.first() as SpielEreignis.KriegsEinheitBewegt).weg)
        val mitOel = stand.copy(spieler = inseln(20, 3).spieler)
        assertEquals(listOf(k(-4), k(-2), k(0), k(2)), TruppenWege.zumZiel(mitOel, a, listOf("1"), k(2)))
    }
}
