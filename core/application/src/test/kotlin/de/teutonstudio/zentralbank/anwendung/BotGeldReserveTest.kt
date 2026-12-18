package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotGeldReserveTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val engine=StandardSpielEngine(false)
    private fun start(runde: Int=2,konto: Geld=Geld.mark(101)): SpielZustand {
        val hex=KartenHexagon(radius=3)
        val anleihe=Anleihe(AnleiheId("zahlung"),bot,Geld.mark(100),1000,2,emissionsRunde=0)
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=konto,
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30)),
            Spieler(mensch,"Lieferant",geldkonto=Geld.mark(100),rohstoffe=mapOf(Rohstoff.BRETTER to 5,Rohstoff.NAHRUNG to 3))),
            rundenzähler=runde,aktiverSpieler=bot,anleihen=mapOf(anleihe.id to anleihe),bankAnleihen=listOf(anleihe.id),
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=Spielkarte(id="geldreserve",name="Geldreserve",hexagon=hex,gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)))))
    }
    private fun kauf(s: SpielZustand,r: Rohstoff=Rohstoff.BRETTER,q: Int=1,preis: Geld=Geld.mark(q.toLong())): SpielZustand =
        s.copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),mensch,bot,
            angeboteneRohstoffe=mapOf(r to q),geforderterGeldbetrag=preis,erstelltInZug=1,erstelltInRunde=s.rundenzähler)))
    @Test fun freiwilligerKaufErhaeltDieNaechsteRueckzahlungUndDieEngineFuehrtSieAus() {
        for(profil in BotProfil.entries) {
            val basis=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val a=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
            val zuViel=kauf(basis,q=2)
            engine.anwenden(zuViel,a).getOrThrow()
            assertNull(BotStrategie().entscheiden(zuViel,bot,listOf(a)))
            var probe=kauf(basis)
            assertEquals(a,BotStrategie().entscheiden(probe,bot,listOf(a))!!.aktion)
            probe=engine.anwenden(probe,a).getOrThrow().zustand
            assertEquals(Geld.mark(100),probe.spieler.first().geldkonto)
            for(aktion in listOf(SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),
                SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(3),SpielAktion.VerwaltungsstandortVersorgen(3,KartenEcke(0,0))))
                probe=engine.anwenden(probe,aktion).getOrThrow().zustand
            val faellig=probe.zugStatus!!.prozug.verbindlichkeiten.single()
            assertEquals(Geld.mark(100),faellig.betrag)
            probe=engine.anwenden(probe,SpielAktion.VerbindlichkeitBegleichen(3,faellig.id)).getOrThrow().zustand
            probe=engine.anwenden(probe,SpielAktion.ProzugAbschliessen(3)).getOrThrow().zustand
            assertEquals(Geld.NULL,probe.spieler.first().geldkonto)
            assertTrue(probe.ausgeschiedeneSpieler.isEmpty())
        }
    }
    @Test fun laufendeUndNaechsteZinsenWerdenGetrenntUndAkuteVersorgungBleibtMoeglich() {
        val basis=start(1,Geld.mark(21)).copy(zugStatus=ZugStatus(1,bot,ZugPhase.Prozug))
        var probe=engine.anwenden(basis,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
        assertEquals(Geld.mark(20),BotStrategie().freiwilligeGeldReserve(probe,bot))
        val faellig=probe.zugStatus!!.prozug.verbindlichkeiten.single()
        probe=engine.anwenden(probe,SpielAktion.VerbindlichkeitBegleichen(1,faellig.id)).getOrThrow().zustand
        assertEquals(Geld.mark(10),BotStrategie().freiwilligeGeldReserve(probe,bot))
        val knapp=start(1,Geld.mark(11)).let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot)
            p.copy(rohstoffe=p.rohstoffe+(Rohstoff.NAHRUNG to 0)) else p },zugStatus=ZugStatus(1,bot,ZugPhase.Prozug)) }
        var akut=engine.anwenden(knapp,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
        akut=kauf(akut,Rohstoff.NAHRUNG,3,Geld.mark(1))
        val a=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        assertEquals(a,BotStrategie().entscheiden(akut,bot,listOf(a))!!.aktion)
        akut=engine.anwenden(akut,a).getOrThrow().zustand
        akut=engine.anwenden(akut,SpielAktion.VerwaltungsstandortVersorgen(1,KartenEcke(0,0))).getOrThrow().zustand
        akut=engine.anwenden(akut,SpielAktion.VerbindlichkeitBegleichen(1,akut.zugStatus!!.prozug.verbindlichkeiten.single().id)).getOrThrow().zustand
        engine.anwenden(akut,SpielAktion.ProzugAbschliessen(1)).getOrThrow()
    }
    @Test fun spielerreihenfolgeUndSelbstGehalteneAnleiheBestimmenDieTatsaechlicheFaelligkeit() {
        val s=start()
        val strategie=BotStrategie()
        assertEquals(Geld.mark(100),strategie.freiwilligeGeldReserve(s,bot))
        val vorDemZug=s.copy(spieler=s.spieler.reversed(),aktiverSpieler=mensch,zugStatus=ZugStatus(1,mensch,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)))
        assertEquals(Geld.mark(10),strategie.freiwilligeGeldReserve(vorDemZug,bot))
        val nachDemZug=s.copy(aktiverSpieler=mensch,zugStatus=vorDemZug.zugStatus)
        assertEquals(Geld.mark(100),strategie.freiwilligeGeldReserve(nachDemZug,bot))
        val selbst=s.copy(bankAnleihen=emptyList(),spieler=s.spieler.map { if(it.id==bot) it.copy(anleihen=s.anleihen.keys.toList()) else it })
        assertEquals(Geld.NULL,strategie.freiwilligeGeldReserve(selbst,bot))
    }
    @Test fun kaufpaketeVerbrauchenKeinFuerDieNaechsteRueckzahlungNoetigesGeld() {
        val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==mensch) p.copy(steuerung=SpielerSteuerung.BOT) else p }) }
        assertTrue(BotHandelsPakete.erzeugen(s,bot).isEmpty())
        val mehr=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.mark(103)) else it })
        val paket=BotHandelsPakete.erzeugen(mehr,bot).single()
        assertEquals(mapOf(Rohstoff.BRETTER to 3),paket.geforderteRohstoffe)
        assertEquals(Geld.mark(3),paket.angebotenerGeldbetrag)
    }
}
