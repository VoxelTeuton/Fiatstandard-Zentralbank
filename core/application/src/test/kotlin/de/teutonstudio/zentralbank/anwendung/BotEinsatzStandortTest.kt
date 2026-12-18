package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotEinsatzStandortTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private fun start(): Triple<SpielZustand,KartenFeld,KartenFeld> {
        val hex=KartenHexagon(radius=4)
        val leer=Spielkarte(formatVersion=4,id="einsatzstandort",name="Einsatzstandort",hexagon=hex,
            gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val gebiet=KartenAuswertung.felderImEinzugsgebiet(leer,KartenEcke(0,0),3).sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val typen=listOf(BauteilTyp.VIEHHOF,BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE,BauteilTyp.KOHLEMINE,BauteilTyp.FOERSTER,BauteilTyp.SCHREINER)
        val gesetzt=gebiet.zip(typen).toMap(); val lehm=gebiet[typen.size]; val alternativ=gebiet[typen.size+1]
        val kohle=gesetzt.filterValues { it==BauteilTyp.KOHLEMINE }.keys
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2,Rohstoff.LEHM to 3,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,
                Rohstoff.SCHWEROEL to 6,Rohstoff.DIESEL to 6,Rohstoff.STAHL to 6,Rohstoff.ROHOEL to 6)),Spieler(mensch,"Mensch")),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=leer.copy(gelaendefelder=hex.felder().map { GelaendeFeld(it,when {
                it==lehm || it in kohle -> GelaendeTyp.GEBIRGE
                gesetzt[it]==BauteilTyp.FOERSTER -> GelaendeTyp.WALD
                else -> GelaendeTyp.EBENE
            }) },vorkommen=listOf(RohstoffVorkommen(lehm,VorkommensArt.LEHM))+kohle.map { RohstoffVorkommen(it,VorkommensArt.KOHLE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                    felder=hex.felder().filter { it!=lehm && it!=alternativ }.map { f ->
                        FeldBelegung(f,gesetzt[f]?.let { FeldAnlage.Wirtschaftsregion(it) } ?: FeldAnlage.Geschaeftsbank) })))
        return Triple(s,lehm,alternativ)
    }
    private fun brenner(f: KartenFeld)=SpielAktion.AnlageErrichten(bot,f,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))
    @Test fun alleProfileBevorzugenGleichwertigenBauplatzNebenDerLetztenEinsatzquelle() {
        val (basis,lehm,alternativ)=start()
        for(profil in BotProfil.entries) {
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            assertTrue(StandardSpielEngine(false).pruefe(s,brenner(lehm)).isSuccess)
            assertNull(BotBauPlaner(s,s.spieler.first()).bewerten(brenner(lehm)))
            assertEquals(brenner(alternativ),BotStrategie().entscheiden(s,bot,listOf(brenner(lehm),brenner(alternativ),SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun ohneGleichwertigeAlternativeBleibtDerEchteBauMoeglich() {
        val (basis,lehm,alternativ)=start(); val k=basis.karte!!
        val s=basis.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder+FeldBelegung(alternativ,FeldAnlage.Geschaeftsbank))))
        assertNotNull(BotBauPlaner(s,s.spieler.first()).bewerten(brenner(lehm)))
    }
    @Test fun bestehendeAusreichendeQuelleHebtDenZusaetzlichenStandortschutzAuf() {
        val (basis,lehm,_)=start(); val k=basis.karte!!
        val mine=k.belegung.felder.first { it.anlage==FeldAnlage.Geschaeftsbank &&
            (KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke ?: 0)==3 }.position
        val s=basis.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map { if(it.position==mine) it.copy(gelaende=GelaendeTyp.GEBIRGE) else it },
            vorkommen=k.vorkommen+RohstoffVorkommen(mine,VorkommensArt.LEHM),belegung=k.belegung.copy(felder=k.belegung.felder.map {
                if(it.position==mine) it.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE)) else it })))
        assertEquals(3,KartenAuswertung.abbauErtrag(s.karte!!,bot)[Rohstoff.LEHM])
        assertNotNull(BotBauPlaner(s,s.spieler.first()).bewerten(brenner(lehm)))
    }
    @Test fun koordinatorBautBrennerNebenQuelleUndNutztSpaeterNeuAbgebautenLehm() {
        val (s,lehm,alternativ)=start()
        val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
        var schritte=0
        fun eigenerZug() {
            while(sitzung.zustand.aktiverSpieler==bot && schritte++<100) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
        }
        fun fremderZug() {
            val nr=sitzung.zustand.zugStatus!!.zugId
            for(a in listOf(SpielAktion.ProzugBeginnen(nr),SpielAktion.ProzugAbschliessen(nr),SpielAktion.ZugBeenden))
                sitzung.aktionAnwenden(a).getOrThrow()
        }
        eigenerZug()
        assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER),sitzung.zustand.karte!!.belegung.felderNachPosition[alternativ]?.anlage)
        assertFalse(sitzung.zustand.karte!!.belegung.felderNachPosition.containsKey(lehm))
        fremderZug(); eigenerZug()
        assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE),sitzung.zustand.karte!!.belegung.felderNachPosition[lehm]?.anlage)
        assertEquals(0,sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.LEHM,0))
        fremderZug()
        while(sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && schritte++<100) assertTrue(bots.schritt())
        assertEquals(4,sitzung.zustand.spieler.first().rohstoffe[Rohstoff.ZIEGEL])
        assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
        assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
    }
}
