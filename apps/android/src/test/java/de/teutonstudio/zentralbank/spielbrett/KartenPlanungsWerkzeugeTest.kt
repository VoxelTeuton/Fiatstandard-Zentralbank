package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KartenPlanungsWerkzeugeTest {
    @Test
    fun kompakteRundeNullNimmtKartentippsOhnePlanungsmodusAn() {
        assertTrue(
            direkteKartenAuswahlAktiv(
                spielabschnitt = Spielabschnitt.RUNDE_NULL,
                kompakteZentrale = true,
                planungsmodus = false,
                bauteilVorgewaehlt = false,
                seewegWirdBearbeitet = false,
                truppenWerdenBewegt = false,
            ),
        )
        assertFalse(
            direkteKartenAuswahlAktiv(
                spielabschnitt = Spielabschnitt.REGULAER,
                kompakteZentrale = true,
                planungsmodus = false,
                bauteilVorgewaehlt = false,
                seewegWirdBearbeitet = false,
                truppenWerdenBewegt = false,
            ),
        )
    }

    @Test
    fun planungsmodusEnthaeltAlleWirtschaftsstandorteEinschliesslichAngler() {
        val wirtschaftsstandorte = BauteilTyp.entries
            .filter { bauteil -> bauteil.art == BauteilArt.WIRTSCHAFTSREGION }
            .toSet()

        assertTrue(planbareBauteilTypen.containsAll(wirtschaftsstandorte))
        assertTrue(BauteilTyp.ANGLER in planbareBauteilTypen)
    }

    @Test
    fun planungsrasterUndKlickErkennenFlaechenKantenUndEcken() {
        val hexagon = KartenHexagon(zentrum = KartenEcke(4, 4), radius = 2)
        val brett = berechneSpielbrettGeometrie(hexagon)
        val felder = brett.dreiecke.map { it.position.zuKartenFeld() }
        val raster = brett.planungsRaster {}
        assertEquals(3 * felder.size, raster.felder.ecken.size)
        assertEquals(4 * felder.flatMap { it.kanten() }.distinct().size, raster.kanten.ecken.size)
        assertEquals(4 * felder.flatMap { it.ecken() }.distinct().size, raster.ecken.ecken.size)

        brett.dreiecke.forEach { dreieck ->
            val feld = dreieck.position.zuKartenFeld()
            assertEquals(KartenOrt.Feld(feld), brett.planungsOrt(dreieck.mittelpunkt, hexagon))
            dreieck.ecken.forEachIndexed { index, ecke ->
                assertEquals(KartenOrt.Ecke(feld.ecken()[index]), brett.planungsOrt(ecke, hexagon))
                val nachbar = dreieck.ecken[(index + 1) % dreieck.ecken.size]
                val kantenMitte = BrettPunkt((ecke.x + nachbar.x) / 2f, (ecke.z + nachbar.z) / 2f)
                assertEquals(KartenOrt.Kante(feld.kanten()[index]), brett.planungsOrt(kantenMitte, hexagon))
            }
        }
        assertNull(brett.planungsOrt(BrettPunkt(50f, 50f), hexagon))
    }

    @Test
    fun bauauswahlBeschraenktWerkzeugeAufDenGewaehltenOrtstyp() {
        val feld = berechneSpielbrettGeometrie(KartenHexagon()).dreiecke.first().position.zuKartenFeld()
        val ecke = planbareWerkzeugeAmOrt(KartenOrt.Ecke(feld.ecken().first()))
        val kante = planbareWerkzeugeAmOrt(KartenOrt.Kante(feld.kanten().first()))
        val flaeche = planbareWerkzeugeAmOrt(KartenOrt.Feld(feld))

        assertTrue(ecke.all { it.ziel == KartenZielModus.ECKE } && SpielKartenWerkzeug.BAHNHOF in ecke)
        assertTrue(kante.all { it.ziel == KartenZielModus.KANTE } && SpielKartenWerkzeug.SCHIENE in kante)
        assertTrue(flaeche.all { it.ziel == KartenZielModus.FELD } && SpielKartenWerkzeug.VIEHHOF in flaeche)
    }
}
