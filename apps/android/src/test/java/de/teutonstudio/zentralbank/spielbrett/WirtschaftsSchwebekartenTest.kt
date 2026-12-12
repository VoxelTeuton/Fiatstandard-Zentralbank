package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class WirtschaftsSchwebekartenTest {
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
                GebaeudeWirtschaft(foerster, "FOERSTER", mapOf(Rohstoff.HOLZ to 1), emptyMap(), WirtschaftsBuchung.GEBUCHT),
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
    fun baukostenBleibenUeberDemKartenort() {
        val rahmen = Rect(20f, 60f, 380f, 360f)
        val groesse = IntSize(74, 30)
        val anker = Offset(200f, 240f)
        val platz = requireNotNull(baukartenPosition(anker, groesse, rahmen, emptyList(), 4f))
        assertEquals(anker.x, platz.center.x, 0f)
        assertEquals(anker.y - 4f, platz.bottom, 0f)
        assertNull(baukartenPosition(anker, groesse, rahmen, listOf(platz), 4f))
        assertNull(baukartenPosition(Offset(200f, 80f), groesse, rahmen, emptyList(), 4f))
    }

    @Test
    fun ansichtenWaehlenPassendeKartenobjekteAus() {
        val bahnhof = SpielObjektTyp("Bahnhof", Color.White, SpielObjektForm.BAHNHOF,
            infos = listOf(SpielObjektInfoEintrag("Kosten", "2 × Holz", mapOf(Rohstoff.HOLZ to 2))))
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
    fun schwebekartenWeichenAnJedemRandAusOderGehenInDieListe() {
        for (flaeche in listOf(Rect(16f, 60f, 385f, 680f), Rect(75f, 60f, 730f, 360f))) {
            for (anker in listOf(
                Offset(flaeche.left + 1, flaeche.center.y),
                Offset(flaeche.right - 1, flaeche.center.y),
                Offset(flaeche.center.x, flaeche.top + 1),
                Offset(flaeche.center.x, flaeche.bottom - 1),
            )) {
                val belegt = mutableListOf<Rect>()
                repeat(8) {
                    schwebekartenPosition(anker, IntSize(160, 110), flaeche, belegt, 6f)?.let { platz ->
                        assertTrue(platz.left >= flaeche.left && platz.right <= flaeche.right)
                        assertTrue(platz.top >= flaeche.top && platz.bottom <= flaeche.bottom)
                        assertFalse(belegt.any { it.overlaps(platz) })
                        belegt.add(platz)
                    }
                }
                assertTrue(belegt.isNotEmpty())
                assertTrue(belegt.size < 8)
            }
        }
    }

    @Test
    fun groessereKartenBleibenAlsPaarInDerRandliste() {
        val flaeche = Rect(10f, 10f, 150f, 330f)
        assertNull(schwebekartenPosition(flaeche.center, IntSize(155, 110), flaeche, emptyList(), 6f))
        assertNull(schwebekartenPosition(Offset(10f, 400f), IntSize(100, 110), flaeche, emptyList(), 6f))
    }
}
