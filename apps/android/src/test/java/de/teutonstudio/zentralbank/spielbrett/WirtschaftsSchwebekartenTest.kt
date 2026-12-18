package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class WirtschaftsSchwebekartenTest {
    @Test
    fun kartenbreiteFolgtDenModellabmessungen() {
        val fabrik = SchwebekartenUmriss(breite = 0.64f, tiefe = 0.42f, hoehe = 0.51f)
        val bank = SchwebekartenUmriss(breite = 0.94f, tiefe = 0.75f, hoehe = 1.18f)

        assertTrue(bank.kartenBreite() > fabrik.kartenBreite())
        assertTrue(fabrik.copy(tiefe = 0.7f).kartenBreite() > fabrik.kartenBreite())
        assertEquals(fabrik.kartenBreite(), fabrik.copy(breite = fabrik.tiefe, tiefe = fabrik.breite).kartenBreite())
        assertEquals(108.dp, SchwebekartenUmriss(0.1f, 0.1f, 0.1f).kartenBreite())
        assertEquals(176.dp, SchwebekartenUmriss(3f, 3f, 3f).kartenBreite())
    }

    @Test
    fun geschaeftsbankBleibtInAllenStufenKompaktUndDieTafelGleichGross() {
        val hexagon = KartenHexagon(radius = 1)
        val brett = berechneSpielbrettGeometrie(hexagon)
        val plan = brett.gleisplan(emptyList(), emptyList(), emptyList())
        val banken = listOf(
            SpielbrettModellAsset.GESCHAEFTSBANK,
            SpielbrettModellAsset.GESCHAEFTSBANK_EINE_ANLEIHE,
            SpielbrettModellAsset.GESCHAEFTSBANK_ZWEI_ANLEIHEN,
            SpielbrettModellAsset.GESCHAEFTSBANK_VIELE_ANLEIHEN,
        ).mapIndexed { stufe, asset ->
            val typ = SpielObjektTyp("Geschäftsbank", Color.White, SpielObjektForm.GESCHAEFTSBANK,
                modellAsset = asset, bankBestand = GeschaeftsbankBestand(stufe, Geld.NULL, stufe))
            FeldObjektAuflage(brett.dreiecke[stufe].position, typ)
        }
        val ziele = erstelleBauwerkHoverZiele(Spielbrett3DModell(hexagon, feldObjekte = banken), brett, plan)
        val hoehen = ziele.map { it.trefferEnde.y - it.trefferAnfang.y }
        assertEquals(4, hoehen.size)
        assertTrue(hoehen.zipWithNext().all { (a, b) -> a < b })
        assertTrue(hoehen.last() <= 0.70f)
        assertTrue(ziele.all { it.trefferRadius <= 0.48f })
        assertEquals(1, ziele.map { requireNotNull(it.kartenUmriss).weltBreite() }.distinct().size)
    }

    @Test
    fun reichswirtschaftZeigtEinzelorteUndReichskreiseNurDieStandortsaldi() {
        val reich = SpielerId("Nordmark")
        val eigenerHafen = KartenEcke(0, 0)
        val bahnhof = KartenEcke(2, 0)
        val fabrik = KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.OBEN))
        val insel = KartenOrt.Feld(KartenFeld(0, 1, DreieckHaelfte.OBEN))
        val fremdeInsel = KartenOrt.Feld(KartenFeld(0, 2, DreieckHaelfte.OBEN))
        val zonen = listOf(
            ZonenBeobachtung(eigenerHafen, EckGebaeudeTyp.HAFEN, ZonenVerbindung.ANGESCHLOSSEN,
                ZonenVersorgung.VERSORGT, null, mapOf(Rohstoff.STAHL to 2, Rohstoff.KOHLE to -3), emptyMap(),
                emptyMap(), listOf(GebaeudeWirtschaft(fabrik, "STAHLFABRIK", mapOf(Rohstoff.STAHL to 2),
                    mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.GEBUCHT))),
            ZonenBeobachtung(bahnhof, EckGebaeudeTyp.BAHNHOF, ZonenVerbindung.ANGESCHLOSSEN,
                ZonenVersorgung.VERSORGT, null, emptyMap(), emptyMap(), emptyMap(), listOf(
                    GebaeudeWirtschaft(KartenOrt.Ecke(bahnhof), "BAHNHOF", emptyMap(), emptyMap(), WirtschaftsBuchung.GEBUCHT))),
        )
        val inhalt = WirtschaftsBeobachtung(
            WirtschaftsStand(zonen, emptyMap(), listOf(insel, fremdeInsel).map {
                GebaeudeWirtschaft(it, "Bohrinsel", mapOf(Rohstoff.ROHOEL to 1), emptyMap(), WirtschaftsBuchung.GEBUCHT)
            }),
            bohrinseln = listOf(Bohrinsel(insel.position, reich), Bohrinsel(fremdeInsel.position, SpielerId("Südmark"))),
        )
        val auswahl = WirtschaftsKartenAuswahl()
        auswahl.modus = WirtschaftsModus.REICHSWIRTSCHAFT
        assertEquals(setOf(fabrik, KartenOrt.Ecke(bahnhof), insel),
            auswahl.karten(inhalt, emptyList(), reich).map { it.ort }.toSet())
        auswahl.modus = WirtschaftsModus.ZONEN
        auswahl.waehle(KartenOrt.Ecke(eigenerHafen), inhalt)
        val saldi = auswahl.karten(inhalt, emptyList(), reich)
        assertEquals(listOf(KartenOrt.Ecke(eigenerHafen), KartenOrt.Ecke(bahnhof)), saldi.map { it.ort })
        assertEquals(mapOf(Rohstoff.KOHLE to 3), saldi.first().minus)
    }

    @Test
    fun wirtschaftskartenUnterscheidenVerarbeitungUndStandortversorgung() {
        val ecke = KartenEcke(0, 0)
        val bahnhof = KartenOrt.Ecke(ecke)
        val fabrik = KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.OBEN))
        val foerster = KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.UNTEN))
        val zone = ZonenBeobachtung(
            ecke, EckGebaeudeTyp.BAHNHOF, ZonenVerbindung.ANGESCHLOSSEN, ZonenVersorgung.DECKBAR,
            null, emptyMap(), emptyMap(), emptyMap(), listOf(
                GebaeudeWirtschaft(bahnhof, "BAHNHOF", emptyMap(), mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.GEPLANT),
                GebaeudeWirtschaft(fabrik, "STAHLFABRIK", mapOf(Rohstoff.STAHL to 2),
                    mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.MOEGLICH),
                GebaeudeWirtschaft(foerster, "FOERSTER", mapOf(Rohstoff.BRETTER to 1), emptyMap(), WirtschaftsBuchung.GEBUCHT),
            ),
        )
        fun karten(z: ZonenBeobachtung) = WirtschaftsStand(listOf(z), emptyMap()).gebaeudekarten()
        val karten = karten(zone)
        assertEquals(WirtschaftsVorgang.PFLICHT, karten.getValue(bahnhof).verbrauchsart)
        assertEquals(WirtschaftsVorgang.OPTIONAL, karten.getValue(fabrik).ertragsart)
        assertEquals(WirtschaftsVorgang.OPTIONAL, karten.getValue(fabrik).verbrauchsart)
        assertEquals(WirtschaftsVorgang.AUTOMATISCH, karten.getValue(foerster).ertragsart)
        assertNull(karten.getValue(foerster).verbrauchsart)
        assertEquals(WirtschaftsVorgang.OPTIONAL,
            karten(zone.copy(zustand = ZonenVerbindung.ABGETRENNT, versorgungOptional = true)).getValue(bahnhof).verbrauchsart)
        assertEquals(WirtschaftsVorgang.PFLICHT,
            karten(zone.copy(zustand = ZonenVerbindung.ABGETRENNT, versorgungOptional = false)).getValue(bahnhof).verbrauchsart)
        assertEquals(WirtschaftsVorgang.AUTOMATISCH,
            karten(zone.copy(versorgung = ZonenVersorgung.SELBSTVERSORGER)).getValue(bahnhof).verbrauchsart)
        assertNull(karten(zone.copy(zustand = ZonenVerbindung.BELAGERT,
            versorgung = ZonenVersorgung.GESPERRT)).getValue(bahnhof).verbrauchsart)
    }

    @Test
    fun untereKartenmitteBleibtBeiGroessenwechselAmAnker() {
        val anker = Offset(200.5f, 240.25f)
        val schmal = karteAmAnker(anker, IntSize(74, 30))
        val breit = karteAmAnker(anker, IntSize(135, 80))

        assertEquals(anker, schmal.bottomCenter)
        assertEquals(anker, breit.bottomCenter)
        assertEquals(Rect(163.5f, 210.25f, 237.5f, 240.25f), schmal)
        assertEquals(Rect(133f, 160.25f, 268f, 240.25f), breit)
    }

    @Test
    fun ansichtenWaehlenPassendeKartenobjekteAus() {
        val bahnhof = SpielObjektTyp("Bahnhof", Color.White, SpielObjektForm.BAHNHOF,
            infos = listOf(SpielObjektInfoEintrag("Kosten", "2 × Bretter", mapOf(Rohstoff.BRETTER to 2))))
        val panzer = SpielObjektTyp("Panzer", Color.White, SpielObjektForm.PANZER)
        val belagert = bahnhof.copy(zustand = ObjektDarstellungsZustand.BELAGERT)
        assertTrue(KartenAnsicht.WIRTSCHAFTLICH.zeigt(bahnhof))
        assertFalse(KartenAnsicht.WIRTSCHAFTLICH.zeigt(panzer))
        assertTrue(KartenAnsicht.STRATEGISCH.zeigt(bahnhof))
        assertFalse(KartenAnsicht.STRATEGISCH.zeigt(panzer))
        assertFalse(KartenAnsicht.MILITAERISCH.zeigt(bahnhof))
        assertTrue(KartenAnsicht.MILITAERISCH.zeigt(belagert))
        assertTrue(KartenAnsicht.MILITAERISCH.zeigt(panzer))
    }

    @Test
    fun kartenrechteckBleibtAuchAmAnsichtsrandAmAnker() {
        val flaeche = Rect(0f, 0f, 360f, 640f)
        val obenLinks = Offset(4f, 12f)
        val untenRechts = Offset(356f, 652f)
        val groesse = IntSize(100, 60)
        val links = karteAmAnker(obenLinks, groesse)
        val rechts = karteAmAnker(untenRechts, groesse)

        assertEquals(obenLinks, links.bottomCenter)
        assertEquals(untenRechts, rechts.bottomCenter)
        assertTrue(links.left < flaeche.left && links.top < flaeche.top)
        assertTrue(rechts.right > flaeche.right && rechts.bottom > flaeche.bottom)
    }
}
