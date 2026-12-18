package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.regelwerk.KonfliktRegelwerk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class KampfvorschauTest {
    @Test fun vorschauZaehltFuerBeideSeitenWieDieSpielregel() {
        for (a in 1..20) for (v in 1..20) {
            val (angriff, verteidigung) = MilitaerAuswertung.kampfvorschau(a, v)
            val (nachA, nachV) = KonfliktRegelwerk.ueberlebendeTruppen(a, v)
            assertEquals(nachA, angriff.uebrig)
            assertEquals(nachV, verteidigung.uebrig)
            assertEquals(a - nachA, angriff.verluste)
            assertEquals(v - nachV, verteidigung.verluste)
        }
    }

    @Test fun keineSchlachtOhneGegner() {
        assertThrows(IllegalArgumentException::class.java) { MilitaerAuswertung.kampfvorschau(0, 3) }
        assertThrows(IllegalArgumentException::class.java) { MilitaerAuswertung.kampfvorschau(3, 0) }
    }
}
