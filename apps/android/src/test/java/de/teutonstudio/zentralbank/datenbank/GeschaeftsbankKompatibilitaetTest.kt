package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class GeschaeftsbankKompatibilitaetTest {
    @Test
    fun asciiKlassennameErhaeltBestehendeIdentitaetUndGespeichertenNamen() {
        assertSame(Geschaeftsbank, Geschäftsbank)
        assertEquals("Geschaeftsbank", Geschaeftsbank.javaClass.simpleName)
        assertEquals("Geschäftsbank", Geschäftsbank.name)
        assertEquals("Geschäftsbank", Geschäftsbank.toString())
    }
}
