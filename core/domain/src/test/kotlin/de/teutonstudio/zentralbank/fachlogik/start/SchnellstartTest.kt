package de.teutonstudio.zentralbank.fachlogik.start

import de.teutonstudio.zentralbank.fachlogik.auswertung.ZustandsInvarianten
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenKatalog
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenQualitaetsPruefung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class SchnellstartTest {
    @Test fun seedBestimmtDieKomplettePartieMitEinemMenschenUndBots() {
        val anzahl = mutableSetOf<Int>()
        val karten = mutableSetOf<String>()
        val vorrat = mutableSetOf<Int>()
        for (seed in (0L..29L) + listOf(Long.MIN_VALUE, Long.MAX_VALUE, -1L)) {
            val s = erstelleSchnellspiel(seed)
            assertEquals(s, erstelleSchnellspiel(seed))
            assertTrue(ZustandsInvarianten.pruefe(s).exceptionOrNull()?.message,
                ZustandsInvarianten.pruefe(s).isSuccess)
            assertTrue(s.spieler.size in 3..7)
            assertEquals(1, s.spieler.count { it.steuerung == SpielerSteuerung.MENSCH })
            assertEquals(SpielerSteuerung.MENSCH, s.spieler.first().steuerung)
            assertEquals(s.spieler.first().id, s.aktiverSpieler)
            assertEquals(s.spieler.size, s.spieler.map { it.farbe }.distinct().size)
            assertEquals(s.spieler.size, s.spieler.map { it.id }.distinct().size)
            assertTrue(s.spieler.all { it.passwortHash.isEmpty() })
            assertEquals(Spielabschnitt.RUNDE_NULL, s.spielabschnitt)
            for (p in s.spieler) {
                assertEquals(s.spieler.first().rohstoffe, p.rohstoffe)
                assertEquals(s.spieler.first().geldkonto, p.geldkonto)
                assertEquals(p.bauteile, s.rundeNullRestbestand?.get(p.id))
                assertEquals(3, s.rundeNullFreieWirtschaftseinheiten[p.id])
            }
            assertTrue(s.warenkorb.values.all { it > 0 })
            assertTrue(s.marktpreise.isEmpty())
            val k = requireNotNull(s.karte)
            assertTrue(k.belegung.ecken.isEmpty() && k.belegung.kanten.isEmpty() && k.belegung.felder.isEmpty())
            assertTrue(KartenQualitaetsPruefung.pruefe(k.alsVorlage()).spielbar)
            anzahl += s.spieler.size
            karten += k.name.substringBefore(" – ")
            vorrat += s.spieler.first().rohstoffe.getValue(Rohstoff.NAHRUNG)
        }
        assertEquals((3..7).toSet(), anzahl)
        assertEquals(KartenKatalog.familien.map { it.titel }.toSet() + "Generierte Welt", karten)
        assertTrue(vorrat.size > 1)
    }
}
