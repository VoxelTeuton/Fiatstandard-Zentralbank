package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AktionsAuswertungTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val engine = StandardSpielEngine()

    @Test
    fun aktionsraumIstDeterministischSortiertUndNurGueltig() {
        val start = SpielZustand(
            spieler = listOf(
                Spieler(
                    anna,
                    "Anna",
                    rohstoffe = mapOf(Rohstoff.BRETTER to 2, Rohstoff.KOHLE to 1),
                    geldkonto = Geld.mark(100),
                ),
                Spieler(bert, "Bert", geldkonto = Geld.mark(100)),
            ),
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(4), Rohstoff.KOHLE to Geld.mark(3)),
        )
        val begonnen = engine.anwenden(start, SpielAktion.ProzugBeginnen(1L)).getOrThrow().zustand

        val links = AktionsAuswertung.erlaubteAktionen(begonnen, anna)
        val rechts = AktionsAuswertung.erlaubteAktionen(begonnen, anna)

        assertEquals(links, rechts)
        assertFalse(links.aktionen.isEmpty())
        assertEquals(
            links.aktionen.sortedBy(AktionsAuswertung::aktionsSchluessel),
            links.aktionen,
        )
        assertTrue(links.aktionen.all { engine.pruefe(begonnen, it).isSuccess })
        assertTrue(links.aktionen.any { it is SpielAktion.HandelsangebotErstellen })
        assertTrue(links.aktionen.any { it is SpielAktion.ProzugAbschliessen })
    }

    @Test
    fun nichtAktiveSpielerErhaltenNurHandelsaktionen() {
        val start = SpielZustand(
            spieler = listOf(
                Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.BRETTER to 1)),
                Spieler(bert, "Bert", rohstoffe = mapOf(Rohstoff.BRETTER to 1)),
            ),
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(2)),
        )

        val bertAktionen = AktionsAuswertung.erlaubteAktionen(start, bert).aktionen
        assertTrue(bertAktionen.any { it is SpielAktion.HandelsangebotErstellen })
        assertFalse(bertAktionen.any { it is SpielAktion.ProzugBeginnen })
        assertFalse(bertAktionen.any { it is SpielAktion.EckGebaeudeBauen })
        val annaAktionen = AktionsAuswertung.erlaubteAktionen(start, anna).aktionen
        assertTrue(annaAktionen.any { it is SpielAktion.ProzugBeginnen })
        assertTrue(annaAktionen.any { it is SpielAktion.HandelsangebotErstellen })
        val ausgeschieden = start.copy(ausgeschiedeneSpieler = setOf(anna))
        assertTrue(AktionsAuswertung.erlaubteAktionen(ausgeschieden, anna).aktionen.isEmpty())
    }
}
