package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsStand
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import io.github.sceneview.math.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class WirtschaftsGebaeudeKlickTest {
    private val feld = KartenFeld(0, 0, DreieckHaelfte.OBEN)
    private val ziel = BauwerkHoverZiel(
        schluessel = "fabrik",
        typ = SpielObjektTyp("Stahlfabrik", Color.White, SpielObjektForm.ABBAUEINHEIT, ObjektDarstellungsZustand.VERLASSEN),
        trefferAnfang = Position(0f, 0f, 0f),
        trefferEnde = Position(0f, 0.6f, 0f),
        trefferRadius = 0.4f,
        prioritaet = 1,
        infoPosition = Position(0f, 1f, 0f),
        feld = feld,
    )

    @Test
    fun belegtesDreieckWaehltGebaeudeOhneModelltreffer() {
        val gebaeude = listOf(ziel).wirtschaftsGebaeudeNachOrt()
        val treffer = DreieckTreffer(feld.zu3DPosition(), naechsteEcke = 0, abstandZurNaechstenEcke = 1f)

        assertEquals(ziel, gebaeude.wirtschaftsGebaeudeTreffer(null, treffer))
        assertNull(gebaeude.wirtschaftsGebaeudeTreffer(null, treffer.copy(position =
            feld.copy(haelfte = DreieckHaelfte.UNTEN).zu3DPosition())))
    }

    @Test
    fun gebaeudeOhneWirtschaftsbeobachtungZeigtNameUndZustand() {
        val ort = KartenOrt.Feld(feld)
        val inhalt = WirtschaftsBeobachtung(WirtschaftsStand(emptyList(), emptyMap()))
        val auswahl = WirtschaftsKartenAuswahl().apply {
            modus = WirtschaftsModus.GEBAEUDE
            waehle(ort, inhalt)
        }

        val karte = auswahl.karten(inhalt, emptyList(), modellkarten = mapOf(ort to ziel.alsWirtschaftsModellkarte(ort))).single()

        assertEquals(ort, karte.ort)
        assertEquals("Stahlfabrik", karte.titel)
        assertEquals("Verlassen", karte.status)
        assertFalse(karte.hatErtrag || karte.hatVerbrauch)
    }
}
