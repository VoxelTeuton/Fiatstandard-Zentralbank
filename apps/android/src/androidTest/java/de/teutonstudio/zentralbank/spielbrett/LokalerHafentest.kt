package de.teutonstudio.zentralbank.spielbrett

import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.daten.RoomSpielPersistenz
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LokalerHafentest {
    @Test fun vertragBauplanSpeichernUndZugWechseln() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName.endsWith(".mk3test"))
        val ablage = RoomSpielPersistenz.oeffnen(context).spielAblage
        val id = 121204L
        val partie = SpielSitzung(Kuestenprobe.start())
        val fehler = Kuestenprobe.angebot.copy(geforderteRohstoffe = mapOf(Rohstoff.STAHL to 3))
        assertTrue(partie.lokalerVertrag(fehler).isFailure)
        assertTrue(partie.zustand.handelsAngebote.isEmpty())
        partie.lokalerVertrag(Kuestenprobe.angebot).getOrThrow()
        val bau = SpielKartenWerkzeug.HAFEN.erstelleEreignis(partie.vorschauZustand,
            KartenOrt.Ecke(Kuestenprobe.west), null, null, null, emptyList()) as SpielEreignis.EckGebaeudeGebaut
        assertEquals(Kuestenprobe.bau.seeanschluss, bau.seeanschluss)
        partie.planungsAktionAnwenden(SpielAktion.EckGebaeudeBauen(bau.spieler, bau.ecke, bau.typ, bau.seeanschluss)).getOrThrow()
        ablage.spielSpeichern(partie.alsGespeichertesSpiel(id))
        val geladen = requireNotNull(ablage.spielLaden(id)).sitzung()
        assertEquals(partie.vorschauZustand, geladen.vorschauZustand)
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        ablage.spielSpeichern(geladen.alsGespeichertesSpiel(id))
        val stand = requireNotNull(ablage.spielLaden(id)).aktuellerZustand()
        assertEquals(Kuestenprobe.clara, stand.aktiverSpieler)
        assertEquals(Geld.mark(71), stand.spieler.first().geldkonto)
        assertEquals("frachter-1", stand.karte!!.belegung.seewege.single().id)
        assertEquals("H-12-03", stand.handelsbelege.single().nummer)
    }
}
