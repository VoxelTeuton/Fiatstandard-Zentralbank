package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotHandelsPaketeTest {
    private val anna=SpielerId("anna")
    private val bert=SpielerId("bert")
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        return SpielZustand(spieler=listOf(
            Spieler(anna,"Anna",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),rohstoffe=mapOf(Rohstoff.LEHM to 3,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30)),
            Spieler(bert,"Bert",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30))),
            rundenzähler=1,aktiverSpieler=anna,marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,anna,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="handelspaket",name="Handelspaket",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(-6,0),EckGebaeudeTyp.HAUPTBAHNHOF,anna),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAUPTBAHNHOF,bert)),
                    felder=listOf(FeldBelegung(angrenzendeFelder(KartenEcke(6,0)).first(),FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))))))
    }
    @Test fun paketPasstZumZweierbedarfStattNurEinheitOderGesamtbestand() {
        val s=start()
        val alt=AktionsAuswertung.erlaubteAktionen(s,anna).aktionen.filterIsInstance<SpielAktion.HandelsangebotErstellen>()
            .filter { it.angeboteneRohstoffe.keys==setOf(Rohstoff.LEHM) }
        assertEquals(setOf(1,3),alt.map { it.angeboteneRohstoffe.getValue(Rohstoff.LEHM) }.toSet())
        val a=BotHandelsPakete.erzeugen(s,anna).single()
        assertEquals(mapOf(Rohstoff.LEHM to 2),a.angeboteneRohstoffe)
        assertEquals(Geld.mark(2),a.geforderterGeldbetrag)
        StandardSpielEngine(false).anwenden(s,a).getOrThrow()
        assertEquals(a,BotStrategie().entscheiden(s,anna,BotAktionsAuswahl.erlaubteAktionen(s,anna))!!.aktion)
        assertEquals(3,s.spieler.first().rohstoffe[Rohstoff.LEHM])
    }
    @Test fun kaufpaketUndGrenzenBeachtenEigenbedarfLieferreserveUndGeld() {
        val s=start()
        val kauf=s.copy(aktiverSpieler=bert,zugStatus=ZugStatus(1,bert,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)))
        val a=BotHandelsPakete.erzeugen(kauf,bert).single()
        assertEquals(mapOf(Rohstoff.LEHM to 2),a.geforderteRohstoffe)
        assertEquals(Geld.mark(2),a.angebotenerGeldbetrag)
        val offen=StandardSpielEngine(false).anwenden(kauf,a).getOrThrow().zustand
        assertTrue(BotHandelsPakete.erzeugen(offen,bert).isEmpty())
        assertTrue(BotHandelsPakete.erzeugen(s.copy(spieler=s.spieler.map { if(it.id==bert) it.copy(geldkonto=Geld.mark(1)) else it }),anna).isEmpty())
        assertTrue(BotHandelsPakete.erzeugen(s.copy(spieler=s.spieler.map { if(it.id==anna) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 1)) else it }),anna).isEmpty())
        val k=s.karte!!
        val reserviert=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder+
            FeldBelegung(angrenzendeFelder(KartenEcke(-6,0)).first(),FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)))))
        assertTrue(BotHandelsPakete.erzeugen(reserviert,anna).isEmpty())
    }
    @Test fun koordinatorLiefertZweiLehmAufEinmalUndDerEmpfaengerProduziertZweiZiegel() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> p.copy(botProfil=profil) }) }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==anna && schritte++<30) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            val tausch=sitzung.zustand.handelsAngebote.single { it.status==HandelsAngebotStatus.ANGENOMMEN }
            assertEquals(mapOf(Rohstoff.LEHM to 2),tausch.angeboteneRohstoffe)
            assertEquals(2,sitzung.zustand.spieler.last().rohstoffe[Rohstoff.LEHM])
            assertEquals(Geld.mark(102),sitzung.zustand.spieler.first().geldkonto)
            assertEquals(Geld.mark(98),sitzung.zustand.spieler.last().geldkonto)
            while(sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && schritte++<60) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(2,sitzung.zustand.spieler.last().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
            assertEquals(0,sitzung.zustand.spieler.last().rohstoffe.getOrDefault(Rohstoff.LEHM,0))
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_HANDELSPAKET profil=$profil schritte=$schritte lehm=2 ziegel=2")
        }
    }
}
