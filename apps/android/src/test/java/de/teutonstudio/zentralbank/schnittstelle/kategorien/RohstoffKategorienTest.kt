package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import org.junit.Assert.assertEquals
import org.junit.Test

class RohstoffKategorienTest {
    @Test
    fun bestandsleisteZeigtHolzUndOeleAmEndeUndJedeWareEinmal() {
        val ende = listOf(Rohstoff.STAMM, Rohstoff.BRETTER, Rohstoff.ROHOEL, Rohstoff.SCHWEROEL, Rohstoff.DIESEL)
        assertEquals(ende, bestandsReihenfolge.takeLast(5))
        assertEquals(Rohstoff.entries, bestandsReihenfolge.sortedBy { it.ordinal })
    }

    @Test
    fun verarbeiteteRohstoffeSindKorrektZugeordnet() {
        assertEquals(
            listOf(Rohstoff.NAHRUNG, Rohstoff.MEHL, Rohstoff.ZIEGEL, Rohstoff.BRETTER, Rohstoff.DIESEL, Rohstoff.SCHWEROEL, Rohstoff.STAHL),
            verarbeiteteRohstoffe,
        )
    }

    @Test
    fun unverarbeiteteRohstoffeSindKorrektZugeordnet() {
        assertEquals(
            listOf(
                Rohstoff.FLEISCH,
                Rohstoff.FISCH,
                Rohstoff.WOLLE,
                Rohstoff.GETREIDE,
                Rohstoff.LEHM,
                Rohstoff.STAMM,
                Rohstoff.ROHOEL,
                Rohstoff.KOHLE,
                Rohstoff.EISEN,
            ),
            unverarbeiteteRohstoffe,
        )
    }

    @Test
    fun jedeRohstoffartStehtInGenauEinerKategorie() {
        val alleKategorien = verarbeiteteRohstoffe + unverarbeiteteRohstoffe

        assertEquals(Rohstoff.entries.toSet(), alleKategorien.toSet())
        assertEquals(alleKategorien.size, alleKategorien.distinct().size)
    }
}
