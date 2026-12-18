package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ring
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class NahrungsketteTest {
    private val anna = SpielerId("Anna")
    private val engine = StandardSpielEngine(automatischenProzugBeginnen = false)
    private val hbf = KartenEcke(0, 0)
    private val innen = angrenzendeFelder(hbf)
    private val metzger = innen[0]
    private val fischer = innen[5]
    private val hof = innen[2]
    private val kohle = innen[3]

    private fun start(
        ohne: KartenFeld? = null,
        vorrat: Map<Rohstoff, Int> = emptyMap(),
        hofplatz: KartenFeld = hof,
        laden: KartenFeld = metzger,
        anlagen: Map<KartenFeld, BauteilTyp> = mapOf(laden to BauteilTyp.METZGER, fischer to BauteilTyp.ANGLER,
            hofplatz to BauteilTyp.VIEHHOF, kohle to BauteilTyp.KOHLEMINE),
    ): SpielZustand {
        val karte = Spielkarte(
            id = "kette", name = "Küste", hexagon = KartenHexagon(radius = 4),
            gitterringe = true, nahrungskette = true,
            gelaendefelder = (innen + anlagen.keys).distinct().map {
                GelaendeFeld(it, if (it == kohle) GelaendeTyp.GEBIRGE else GelaendeTyp.EBENE)
            },
            vorkommen = listOf(RohstoffVorkommen(kohle, VorkommensArt.KOHLE)),
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                felder = anlagen.filterKeys { it != ohne }.map { (feld, typ) ->
                    FeldBelegung(feld, FeldAnlage.Wirtschaftsregion(typ))
                },
            ),
        )
        return SpielZustand(
            spieler = listOf(Spieler(anna, "Anna", rohstoffe = vorrat), Spieler(SpielerId("Bert"), "Bert")),
            karte = karte, zonenwirtschaftAktiv = true, lagerwirtschaft = Lagerwirtschaft(),
            dualzugRegelnAktiv = true,
        ).neuesRegelprofil().copy(einzelzug = false, zugStatus = ZugStatus(1, anna, ZugPhase.Prozug))
    }

    private fun schritt(s: SpielZustand, aktion: SpielAktion) = engine.anwenden(s, aktion).getOrThrow().zustand

    private val feld = innen[1]
    private val muehle = innen[2]
    private val baecker = innen[4]
    private val brotkette = mapOf(feld to BauteilTyp.ACKERBAU, muehle to BauteilTyp.WINDMUEHLE,
        baecker to BauteilTyp.BAECKER, kohle to BauteilTyp.KOHLEMINE)

    @Test fun brotVersorgtDenHauptbahnhofUndBelegtBeideLaufkontingente() {
        val s = start(anlagen = brotkette)
        assertEquals(rohstoffe(Rohstoff.GETREIDE to 3, Rohstoff.KOHLE to 3), KartenAuswertung.abbauErtrag(s.karte!!, anna))
        val geladen = Json.decodeFromString<SpielZustand>(Json.encodeToString(SpielZustand.serializer(), s))
        val ergebnis = engine.anwenden(geladen, SpielAktion.ProzugBeginnen(1)).getOrThrow()
        assertEquals(ergebnis.zustand, SpielAblauf(s, ergebnis.ereignisse).zustand)
        val prozug = ergebnis.zustand.zugStatus!!.prozug
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 3, Rohstoff.KOHLE to 3),
            prozug.verwaltungsVerpflichtungen.single().eigenversorgung)
        assertEquals(listOf(muehle to 3, baecker to 3), prozug.produktionsBuchungen.map { it.standort.feld to it.laeufe })
        assertTrue(ergebnis.zustand.spieler.first().rohstoffe.isEmpty())

        val plan = Einzelzug.auswerten(Einzelzug.aktivieren(s), PhasenPlan(anna, 1, ZugPhase.Zug, 0), engine)
        val bereich = plan.verlauf!!.bereiche.single()
        assertTrue(bereich.pflichten.single().bedarf.isEmpty())
        assertEquals(setOf(muehle, baecker), bereich.laufgrenzen.map { it.feld }.toSet())
        assertTrue(bereich.laufgrenzen.all { it.benutzt == 3 && it.maximum == 3 })
    }

    @Test fun ausgesetzteInstandhaltungStopptAbbauEigenversorgungUndFreieLaeufe() {
        val vorrat = rohstoffe(Rohstoff.FISCH to 3, Rohstoff.FLEISCH to 4)
        val basis = Einzelzug.aktivieren(start(vorrat = vorrat))
        val lauf = SpielAktion.VerarbeitungAusfuehren(1, metzger, 1, Rohstoff.FISCH)
        val plan = PhasenPlan(anna, 1, ZugPhase.Zug, 0, listOf(
            PlanEintrag("auto", lauf, automatisch = true),
            PlanEintrag("frei", lauf.copy(zutat = Rohstoff.FLEISCH)),
            PlanEintrag("aus", lauf, geplant = false),
        ))
        val aus = Einzelzug.auswerten(basis, plan.copy(unversorgt = setOf(hbf)), engine)
        assertTrue(aus.konflikte.toString(), aus.konflikte.isEmpty())
        val bereich = aus.verlauf!!.bereiche.single()
        assertEquals(hbf, bereich.pflichten.single().id.ecke)
        assertTrue(bereich.abbau.isEmpty() && bereich.ertraege.isEmpty() && bereich.eigenproduktion.isEmpty())
        assertTrue(bereich.laufgrenzen.all { it.maximum == 0 && it.benutzt == 0 })
        assertEquals(vorrat, bereich.ende.rohstoffe)
        assertEquals(plan.eintraege.map { it.id }, bereich.schritte.keys.toList())
        assertTrue(bereich.schritte.values.all { it.rohstoffe.isEmpty() })
        assertTrue(aus.verlauf!!.nachSchritt.values.all { it == bereich.ende })
        assertTrue(aus.vorschau.zugStatus!!.prozug.versorgteStandorte.isEmpty())
        assertTrue(AktionsAuswertung.wirtschaftsAktionen(aus.vorschau, anna).none { it is SpielAktion.VerarbeitungAusfuehren })
        val gebucht = SpielAblauf(basis, aus.ereignisse).zustand
        assertEquals(vorrat, gebucht.spieler.first().rohstoffe)
        assertTrue(gebucht.zugStatus!!.prozug.produktionsBuchungen.isEmpty())
        val an = Einzelzug.auswerten(basis, plan, engine)
        assertEquals(2, an.verlauf!!.bereiche.single().ende.rohstoffe[Rohstoff.NAHRUNG])
        assertEquals(5, an.verlauf!!.bereiche.single().laufgrenzen.single { it.feld == metzger }.benutzt)
    }

    @Test fun beiKleinemBaeckerBleibtUeberschuessigesGetreideErhalten() {
        val aussen = KartenHexagon(radius = 4).felder().first { hbf.ring(it) == 4 }
        val anlagen = brotkette - baecker + (aussen to BauteilTyp.BAECKER)
        val s = schritt(start(anlagen = anlagen), SpielAktion.ProzugBeginnen(1))
        val prozug = s.zugStatus!!.prozug
        val pflicht = prozug.verwaltungsVerpflichtungen.single()
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 2), pflicht.bedarf)
        assertEquals(rohstoffe(Rohstoff.GETREIDE to 2), pflicht.auszahlbarerErtrag)
        assertEquals(mapOf(muehle to 1, aussen to 1), prozug.produktionsBuchungen.associate { it.standort.feld to it.laeufe })
    }

    @Test fun unvollstaendigeBrotketteVerbrauchtKeineErnte() {
        for (fehlt in listOf(muehle, baecker)) {
            val basis = start(ohne = fehlt, anlagen = brotkette, vorrat = rohstoffe(Rohstoff.NAHRUNG to 3))
            val s = schritt(basis, SpielAktion.ProzugBeginnen(1))
            val prozug = s.zugStatus!!.prozug
            assertEquals(rohstoffe(Rohstoff.NAHRUNG to 3), prozug.verwaltungsVerpflichtungen.single().bedarf)
            assertEquals(rohstoffe(Rohstoff.GETREIDE to 3), prozug.verwaltungsVerpflichtungen.single().auszahlbarerErtrag)
            assertTrue(prozug.produktionsBuchungen.isEmpty())
            val versorgt = schritt(s, SpielAktion.VerwaltungsstandortVersorgen(1, hbf))
            assertEquals(rohstoffe(Rohstoff.GETREIDE to 3), versorgt.spieler.first().rohstoffe)
        }
    }

    @Test fun freiwilligesMahlenUndBackenBuchtNurDieJeweiligeZutat() {
        val s = start(ohne = feld, anlagen = brotkette, vorrat = rohstoffe(Rohstoff.NAHRUNG to 3, Rohstoff.GETREIDE to 4))
        val prozug = schritt(s, SpielAktion.ProzugBeginnen(1))
        val versorgt = schritt(prozug, SpielAktion.VerwaltungsstandortVersorgen(1, hbf))
        val mahlen = SpielAktion.VerarbeitungAusfuehren(1, muehle)
        val backen = SpielAktion.VerarbeitungAusfuehren(1, baecker)
        assertTrue(engine.anwenden(versorgt, backen).isFailure)
        val gemahlen = schritt(versorgt, mahlen.copy(laeufe = 3))
        assertEquals(rohstoffe(Rohstoff.GETREIDE to 1, Rohstoff.MEHL to 3), gemahlen.spieler.first().rohstoffe)
        assertTrue(engine.anwenden(gemahlen, mahlen).isFailure)
        val gebacken = schritt(gemahlen, backen.copy(laeufe = 2))
        assertEquals(rohstoffe(Rohstoff.GETREIDE to 1, Rohstoff.MEHL to 1, Rohstoff.NAHRUNG to 2),
            gebacken.spieler.first().rohstoffe)
    }

    @Test fun ackerbauBrauchtEineEbeneUndAltePartienBehaltenDieDirektversorgung() {
        val karte = start(anlagen = emptyMap()).karte!!
        val acker = FeldAnlage.Wirtschaftsregion(BauteilTyp.ACKERBAU)
        karte.pruefeFeldAnlage(feld, acker)
        assertThrows(IllegalArgumentException::class.java) { karte.pruefeFeldAnlage(kohle, acker) }
        val alt = karte.copy(nahrungskette = false)
        for (typ in listOf(BauteilTyp.ACKERBAU, BauteilTyp.WINDMUEHLE, BauteilTyp.BAECKER)) {
            assertThrows(IllegalArgumentException::class.java) {
                alt.pruefeFeldAnlage(feld, FeldAnlage.Wirtschaftsregion(typ))
            }
        }
    }

    @Test fun eigenversorgungUndBeideRezepteVerbrauchenDasselbeKontingent() {
        val basis = Einzelzug.aktivieren(start(vorrat = rohstoffe(Rohstoff.FISCH to 3, Rohstoff.FLEISCH to 4)))
        val plan = PhasenPlan(anna, 1, ZugPhase.Zug, 0)
        val pflicht = Einzelzug.auswerten(basis, plan, engine).verlauf!!.bereiche.single()
        assertTrue(pflicht.pflichten.single().bedarf.isEmpty())
        assertEquals(3, pflicht.eigenproduktion.single().laeufe)
        assertEquals(9, pflicht.laufgrenzen.single { it.feld == metzger }.maximum)
        val fleisch = SpielAktion.VerarbeitungAusfuehren(1, metzger, 3, Rohstoff.FLEISCH)
        val frei = plan.copy(eintraege = listOf(PlanEintrag("1", fleisch),
            PlanEintrag("2", fleisch.copy(zutat = Rohstoff.FISCH))))
        val voll = Einzelzug.auswerten(basis, frei, engine)
        assertTrue(voll.konflikte.toString(), voll.konflikte.isEmpty())
        assertEquals(6, voll.vorschau.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
        assertEquals(9, voll.verlauf!!.bereiche.single().laufgrenzen.single { it.feld == metzger }.benutzt)
        val zuViel = frei.copy(eintraege = frei.eintraege + PlanEintrag("3", fleisch.copy(laeufe = 1)))
        assertEquals("3", Einzelzug.auswerten(basis, zuViel, engine).konflikte.single().eintragId)
    }

    @Test fun neueVerarbeitungKannDenAktuellenRestbedarfDecken() {
        val basis = Einzelzug.aktivieren(start(ohne = metzger))
        val bau = SpielAktion.AnlageErrichten(anna, metzger, FeldAnlage.Wirtschaftsregion(BauteilTyp.METZGER))
        val lauf = SpielAktion.VerarbeitungAusfuehren(1, metzger, 3, Rohstoff.FLEISCH)
        val plan = PhasenPlan(anna, 1, ZugPhase.Zug, 0, listOf(PlanEintrag("1", bau), PlanEintrag("2", lauf)))
        val vorschau = Einzelzug.auswerten(basis, plan, engine)
        assertTrue(vorschau.konflikte.toString(), vorschau.konflikte.isEmpty())
        val bereich = vorschau.verlauf!!.bereiche.single()
        assertTrue(bereich.eigenproduktion.isEmpty())
        assertEquals(3, bereich.pflichten.single().bedarf[Rohstoff.NAHRUNG])
        assertEquals(0, bereich.ende.rohstoffe.getOrDefault(Rohstoff.NAHRUNG, 0))
    }

    @Test fun fleischVersorgtDenHauptbahnhofUndSpartDieWolle() {
        val s = start()
        assertEquals(rohstoffe(Rohstoff.FLEISCH to 3, Rohstoff.WOLLE to 3, Rohstoff.KOHLE to 3),
            KartenAuswertung.abbauErtrag(s.karte!!, anna))
        val ergebnis = engine.anwenden(s, SpielAktion.ProzugBeginnen(1)).getOrThrow()
        val danach = ergebnis.zustand
        val plan = ProzugAuswertung.plan(danach)!!
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 3, Rohstoff.KOHLE to 3),
            plan.verwaltungsVerpflichtungen.single().eigenversorgung)
        assertTrue(plan.kannErfolgreichAbschliessen)
        assertEquals(mapOf(fischer to 0, metzger to 3), plan.produktionsStandorte.associate { it.standort.feld to it.gebuchteLaeufe })
        assertEquals(rohstoffe(Rohstoff.WOLLE to 3), danach.spieler.first().rohstoffe)
        assertTrue(plan.produktionsStandorte.filter { it.typ == BauteilTyp.METZGER }.all {
            it.maximaleLaeufe == 9 && it.verbleibendeLaeufe == 6
        })
        assertTrue(WirtschaftsAuswertung.fuerSpieler(danach, anna)!!.aktuell.zonen.single().eigenversorgung)
        val geladen = Json.decodeFromString<SpielZustand>(Json.encodeToString(SpielZustand.serializer(), s))
        assertEquals(danach, SpielAblauf(geladen, ergebnis.ereignisse).zustand)
    }

    @Test fun ohneMetzgerBleibenDieRohstoffeUnberuehrt() {
        val s = schritt(start(ohne = metzger), SpielAktion.ProzugBeginnen(1))
        val prozug = s.zugStatus!!.prozug
        val pflicht = prozug.verwaltungsVerpflichtungen.single()
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 3), pflicht.bedarf)
        assertEquals(rohstoffe(Rohstoff.FLEISCH to 3, Rohstoff.WOLLE to 3), pflicht.auszahlbarerErtrag)
        assertTrue(prozug.produktionsBuchungen.isEmpty())
    }

    @Test fun eigenversorgungErgaenztZweiFleischMitEinemFisch() {
        val aussen = KartenHexagon(radius = 4).felder().first { hbf.ring(it) == 3 }
        val s = schritt(start(hofplatz = aussen), SpielAktion.ProzugBeginnen(1))
        val prozug = s.zugStatus!!.prozug
        val pflicht = prozug.verwaltungsVerpflichtungen.single()
        assertTrue(pflicht.bedarf.isEmpty())
        assertEquals(rohstoffe(Rohstoff.WOLLE to 1), pflicht.auszahlbarerErtrag)
        assertEquals(mapOf(null to 1, Rohstoff.FLEISCH to 2, Rohstoff.FISCH to 1),
            prozug.produktionsBuchungen.associate { it.zutat to it.laeufe })
        val zone = WirtschaftsAuswertung.fuerSpieler(s, anna)!!.aktuell.zonen.single()
        assertEquals(rohstoffe(Rohstoff.WOLLE to 1), zone.saldo)
        assertEquals(rohstoffe(Rohstoff.FLEISCH to 2, Rohstoff.FISCH to 1),
            zone.gebaeude.single { it.ort == KartenOrt.Feld(metzger) }.minus)
        val ohneFischer = schritt(start(ohne = fischer, hofplatz = aussen), SpielAktion.ProzugBeginnen(1))
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 1), ohneFischer.zugStatus!!.prozug.verwaltungsVerpflichtungen.single().bedarf)
    }

    @Test fun dreiGrundlaeufeSindFreiAufBeideRezepteVerteilbar() {
        val aussen = KartenHexagon(radius = 4).felder().first { hbf.ring(it) == 4 }
        val s = start(ohne = hof, laden = aussen,
            vorrat = rohstoffe(Rohstoff.NAHRUNG to 3, Rohstoff.FLEISCH to 2, Rohstoff.WOLLE to 2))
        val prozug = schritt(s, SpielAktion.ProzugBeginnen(1))
        val versorgt = schritt(prozug, SpielAktion.VerwaltungsstandortVersorgen(1, hbf))
        val fang = SpielAktion.VerarbeitungAusfuehren(1, fischer)
        val fisch = SpielAktion.VerarbeitungAusfuehren(1, aussen, zutat = Rohstoff.FISCH)
        val fleisch = fisch.copy(zutat = Rohstoff.FLEISCH)
        assertTrue(engine.anwenden(versorgt, fisch).isFailure)
        assertTrue(engine.anwenden(versorgt, fisch.copy(zutat = Rohstoff.WOLLE)).isFailure)
        val gefischt = schritt(versorgt, fang.copy(laeufe = 2))
        assertTrue(engine.anwenden(gefischt, fang).isFailure)
        val aktionen = AktionsAuswertung.erlaubteAktionenVomTyp(gefischt, anna, SpielAktion.VerarbeitungAusfuehren::class)
        assertTrue(aktionen.aktionen.containsAll(listOf(fleisch, fisch)))
        val lauf = engine.anwenden(gefischt, fisch.copy(laeufe = 2)).getOrThrow()
        assertEquals(lauf.zustand, SpielAblauf(gefischt, lauf.ereignisse).zustand)
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 2, Rohstoff.FLEISCH to 2), lauf.zustand.spieler.first().rohstoffe)
        assertTrue(engine.anwenden(lauf.zustand, fleisch.copy(laeufe = 2)).isFailure)
        val fertig = schritt(lauf.zustand, fleisch)
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 3, Rohstoff.FLEISCH to 1), fertig.spieler.first().rohstoffe)
        assertTrue(engine.anwenden(fertig, fleisch).isFailure)
        val zone = WirtschaftsAuswertung.fuerSpieler(fertig, anna)!!.aktuell.zonen.single()
        assertEquals(rohstoffe(Rohstoff.FISCH to 2, Rohstoff.FLEISCH to 1),
            zone.gebaeude.single { it.ort == KartenOrt.Feld(aussen) }.minus)
    }

    @Test fun fischAlleinReichtUndDerEpizugBleibtAufEinenLaufBegrenzt() {
        val s = start(ohne = hof, vorrat = rohstoffe(Rohstoff.NAHRUNG to 3, Rohstoff.FISCH to 2))
        val begonnen = schritt(s, SpielAktion.ProzugBeginnen(1))
        val versorgt = schritt(begonnen, SpielAktion.VerwaltungsstandortVersorgen(1, hbf))
        val aktion = SpielAktion.VerarbeitungAusfuehren(1, metzger)
        val fisch = aktion.copy(zutat = Rohstoff.FISCH)
        assertTrue(engine.anwenden(versorgt, aktion.copy(zutat = Rohstoff.FLEISCH)).isFailure)
        assertEquals(schritt(versorgt, fisch), schritt(versorgt, aktion))
        val epizug = schritt(versorgt, SpielAktion.ProzugAbschliessen(1))
        val nachher = schritt(epizug, fisch)
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 1, Rohstoff.FISCH to 1), nachher.spieler.first().rohstoffe)
        assertTrue(engine.anwenden(nachher, fisch).isFailure)
    }

    @Test fun alteMk3PartieLiefertWeiterDirektNahrung() {
        val neu = start(ohne = metzger)
        val alt = neu.copy(karte = neu.karte!!.copy(nahrungskette = false))
        val geladen = Json.decodeFromString<SpielZustand>(Json.encodeToString(SpielZustand.serializer(), alt))
        assertEquals("5.0.0-mk3", geladen.regelVersion)
        val stand = schritt(geladen, SpielAktion.ProzugBeginnen(1))
        assertEquals(rohstoffe(Rohstoff.NAHRUNG to 3), stand.spieler.first().rohstoffe)
        assertTrue(stand.zugStatus!!.prozug.produktionsBuchungen.isEmpty())
    }
}
