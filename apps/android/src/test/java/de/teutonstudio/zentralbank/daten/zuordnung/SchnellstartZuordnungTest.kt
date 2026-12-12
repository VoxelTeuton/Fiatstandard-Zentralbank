package de.teutonstudio.zentralbank.daten.zuordnung

import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.start.erstelleSchnellspiel
import org.junit.Assert.*
import org.junit.Test

class SchnellstartZuordnungTest {
    @Test fun tabellenansichtUebernimmtKarteSpielerRohstoffeUndGeld() {
        val start = erstelleSchnellspiel(42L)
        val spiel = start.alsSchnellstartSpiel()
        assertEquals(start.karte, spiel.karte)
        assertEquals(start.spieler.map { it.name }, spiel.spielerStringListe)
        for ((index, p) in spiel.spielerListe.withIndex()) {
            val fach = start.spieler[index]
            assertEquals(fach.rohstoffe, spiel.startRohstoffe.getValue(p.name).mapKeys { it.key.zuRohstoff() })
            assertEquals(fach.bauteile, p.erhalteBauSaldoZurRunde().filterValues { it > 0 }.mapKeys { it.key.zuBauteilTyp() })
            assertEquals(fach.geldkonto, spiel.spielerSaldo.last().getValue(p).zuGeld())
            assertEquals(fach.botProfil.takeIf { fach.steuerung == SpielerSteuerung.BOT }, p.botProfil)
        }
        assertEquals(start.warenkorb, spiel.warenkorb.mapKeys { it.key.zuRohstoff() })
    }
}
