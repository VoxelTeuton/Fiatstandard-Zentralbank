package de.teutonstudio.zentralbank.leistung

import org.junit.Assert.*
import org.junit.Test

class NativeBildHistogrammTest {
    @Test
    fun gewichtetNurNativePresentIntervalleUndVerlangtAuswertbareDaten() {
        val bericht = """
            presentToPresent histogram is as below:
            1000ms=999
            present2present histogram is as below:
            16ms=4 8ms=95 100ms=1 24ms=0
            latch2present histogram is as below:
            0ms=100
        """.trimIndent()
        assertEquals(NativeBildHistogramm(100, 8, 8, 16, 100), NativeBildHistogramm.ausBericht(bericht))
        fun histogramm(zeile: String) = NativeBildHistogramm.ausBericht(
            "present2present histogram is as below:\r\n$zeile\r\n")
        assertEquals(NativeBildHistogramm(3, 16, 24, 24, 24), histogramm("24ms=1 16ms=1 8ms=1"))
        // Gewichtete Auswertung muss auch große Zähler ohne expandierte Einzelbildliste verarbeiten.
        assertEquals(NativeBildHistogramm(4_000_000_000, 8, 8, 8, 33),
            histogramm("8ms=3999999999 33ms=1"))
        for (ungueltig in listOf("", "presentToPresent histogram is as below:\n8ms=10",
            "present2present histogram is as below:\n8ms=0", "present2present histogram is as below:\n8ms=fehlt")) {
            assertThrows(IllegalArgumentException::class.java) { NativeBildHistogramm.ausBericht(ungueltig) }
        }
    }
}
