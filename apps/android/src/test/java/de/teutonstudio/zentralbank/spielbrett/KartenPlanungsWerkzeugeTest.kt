package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import org.junit.Assert.assertFalse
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
}
