package de.teutonstudio.zentralbank.fachlogik.start

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VorlagenKartenTest {
    @Test
    fun jedeDomainBauartBesitztGenauEineDigitaleVorlagenkarte() {
        assertEquals(BauteilTyp.entries.size, VorlagenKarten.alle.size)
        assertEquals(BauteilTyp.entries.size, VorlagenKarten.alle.map { it.id }.toSet().size)
    }

    @Test
    fun verwaltungsKartenZeigenMk2EinzugUndKapazitaet() {
        assertEquals(1, VorlagenKarten.fuer(BauteilTyp.BAHNHOF).einzugRadius)
        assertEquals(2, VorlagenKarten.fuer(BauteilTyp.GROSSHAFEN).produktionsFaktor)
        assertEquals(3, VorlagenKarten.fuer(BauteilTyp.HAUPTBAHNHOF).maximaleRezeptlaeufe)
        assertTrue(VorlagenKarten.fuer(BauteilTyp.GESCHAEFTSBANK).hinweis.contains("einen Platz"))
    }
}
