package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.*
import org.junit.Test

class HandelsgewichtTest {
    @Test fun auchStahlimportBaupauseUndExportZaehlenImFuenfrundenmittel() = with(Kuestenprobe) {
        val ware = Rohstoff.STAHL
        val zins = Basispunkte.prozent(2)
        val preise = listOf(924L, 942L, 961L, 980L, 1000L).mapIndexed { i, cent ->
            Rundenwerte(8 + i, mapOf(ware to Geld.cent(cent)), zins)
        }
        val basis = start()
        val vorrat = rohstoffe(Rohstoff.NAHRUNG to 12, Rohstoff.KOHLE to 12, Rohstoff.SCHWEROEL to 5)
        val spiel = SpielSitzung(basis.copy(
            spieler = listOf(basis.spieler.first().copy(rohstoffe = vorrat)), alleinspiel = true,
            leitzins = zins, rundenwerte = preise, inflationsWarenkorb = mapOf(ware to 1),
            marktpreise = preise.last().marktpreise, rundenStartMarktpreise = preise.last().marktpreise,
        ))
        fun handel(art: AussenhandelsArt, menge: Int): Rundenwerte {
            val preis = AussenhandelsAuswertung.gesamtpreis(spiel.vorschauZustand, bruno, ware, menge, art)
            spiel.planungsAktionAnwenden(SpielAktion.MitAuslandHandeln(bruno, ware, menge, preis, art)).getOrThrow()
            spiel.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
            return spiel.zustand.rundenwerte.last()
        }
        val nachImport = handel(AussenhandelsArt.IMPORT, 6)
        val pause = spiel.alsGespeichertesSpiel(1).sitzung()
        pause.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val nachPause = pause.zustand.rundenwerte.last()
        val nachExport = handel(AussenhandelsArt.EXPORT, 1)
        assertEquals(Geld.mark(14), nachImport.marktpreise[ware])
        assertEquals(Geld.mark(14), nachPause.marktpreise[ware])
        assertEquals(Geld.cent(980), nachExport.marktpreise[ware])
        // 40 % Import, danach entweder 0 % Handelspause oder −30 % Export.
        // Beide Folgerunden verdrängen den ersten Vergleich 924 → 942.
        assertEquals(Basispunkte(959), nachImport.preisinflation)
        assertEquals(Basispunkte(920), nachPause.preisinflation)
        assertEquals(Basispunkte(320), nachExport.preisinflation)
        assertEquals(Basispunkte.prozent(4), nachImport.leitzins)
        assertEquals(Basispunkte.prozent(6), nachPause.leitzins)
        assertEquals(Basispunkte.prozent(5), nachExport.leitzins)
        assertEquals(spiel.zustand, spiel.alsGespeichertesSpiel(1).aktuellerZustand())
    }

    @Test fun importUndExportBleibenBeiJederStueckelungGleich() {
        val ware = Rohstoff.STAHL
        val basis = mapOf(ware to Geld.mark(10))
        for (art in AussenhandelsArt.entries) for (teile in listOf(listOf(3), listOf(1, 2), listOf(2, 1), listOf(1, 1, 1))) {
            val sitzung = SpielSitzung(Kuestenprobe.start(stahl = 3).copy(
                marktpreise = basis, rundenStartMarktpreise = basis, inflationsWarenkorb = mapOf(ware to 1)))
            for (q in teile) {
                val preis = AussenhandelsAuswertung.gesamtpreis(sitzung.vorschauZustand, Kuestenprobe.bruno, ware, q, art)
                sitzung.planungsAktionAnwenden(SpielAktion.MitAuslandHandeln(Kuestenprobe.bruno, ware, q, preis, art)).getOrThrow()
            }
            sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
            val s = sitzung.zustand
            val cent = if (art == AussenhandelsArt.IMPORT) 1350L else 650L
            assertEquals(cent * 3, s.aussenhandelsbelege.sumOf { it.preis.cent })
            assertEquals(Geld.cent(cent), RundenAuswertung.naechsteRundenwerte(s).marktpreise[ware])
            assertEquals(Geld.cent(cent), s.preisHistorie.last().zwischenpreise?.get(ware))
            assertEquals(s, sitzung.alsGespeichertesSpiel(1).aktuellerZustand())
        }
    }
}
