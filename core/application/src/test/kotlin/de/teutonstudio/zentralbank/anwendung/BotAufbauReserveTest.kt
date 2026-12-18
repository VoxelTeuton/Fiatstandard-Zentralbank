package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotAufbauReserveTest {
    private val bot=SpielerId("bot")
    private val lieferant=SpielerId("lieferant")
    private fun start(): Pair<SpielZustand,KartenFeld> {
        val hex=KartenHexagon(radius=6)
        val leer=Spielkarte(formatVersion=3,id="aufbaureserve",name="Aufbaureserve",hexagon=hex,gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val gebiet=KartenAuswertung.felderImEinzugsgebiet(leer,KartenEcke(0,0),3).sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val typen=listOf(BauteilTyp.VIEHHOF,BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE,BauteilTyp.KOHLEMINE,BauteilTyp.FOERSTER,BauteilTyp.ZIEGELBRENNER)
        val gesetzt=gebiet.zip(typen).toMap()+(gebiet.last() to BauteilTyp.SCHREINER); val frei=gebiet[typen.size]
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.EISEN to 3,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30)),
            Spieler(lieferant,"Lieferant",steuerung=SpielerSteuerung.BOT,
                rohstoffe=mapOf(Rohstoff.LEHM to 4,Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30))),
            rundenzähler=1,aktiverSpieler=bot,marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,bot,ZugPhase.Prozug),
            karte=leer.copy(gelaendefelder=hex.felder().map { GelaendeFeld(it,if(gesetzt[it]==BauteilTyp.FOERSTER) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(8,0),EckGebaeudeTyp.HAUPTBAHNHOF,lieferant)),
                    felder=hex.felder().filter { it!=frei }.map { f -> FeldBelegung(f,gesetzt[f]?.let { FeldAnlage.Wirtschaftsregion(it) } ?: FeldAnlage.Geschaeftsbank) }))) to frei
    }
    @Test fun versorgterBotBehaeltBaustoffUndVerarbeitungseinsatzFuerKonkretenAusbau() {
        val (s,_)=start()
        assertEquals(6,KartenAuswertung.abbauErtrag(s.karte!!,bot)[Rohstoff.NAHRUNG])
        assertEquals(6,KartenAuswertung.abbauErtrag(s.karte!!,bot)[Rohstoff.KOHLE])
        val reserve=BotStrategie().reserve(s,bot)
        assertEquals(3,reserve[Rohstoff.BRETTER]); assertEquals(2,reserve[Rohstoff.ZIEGEL]); assertEquals(2,reserve[Rohstoff.LEHM])
        assertEquals(0,reserve.getOrDefault(Rohstoff.NAHRUNG,0))
        assertEquals(0,reserve.getOrDefault(Rohstoff.KOHLE,0))
    }
    @Test fun ohneFreienAngeschlossenenBauplatzEntstehtKeineZusaetzlicheReserve() {
        val (s,feld)=start(); val k=s.karte!!
        val voll=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder+FeldBelegung(feld,FeldAnlage.Geschaeftsbank))))
        assertEquals(0,BotStrategie().reserve(voll,bot).getOrDefault(Rohstoff.ZIEGEL,0))
        assertEquals(0,BotStrategie().reserve(voll,bot).getOrDefault(Rohstoff.LEHM,0))
    }
    @Test fun versorgungsLueckeOhneBauplatzErzeugtKeinenBlindenBaustoffkauf() {
        val (basis,feld)=start(); val k=basis.karte!!
        val voll=basis.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)) it.copy(anlage=FeldAnlage.Geschaeftsbank) else it
        }+FeldBelegung(feld,FeldAnlage.Geschaeftsbank))))
        assertEquals(0,KartenAuswertung.abbauErtrag(voll.karte!!,bot).getOrDefault(Rohstoff.NAHRUNG,0))
        assertEquals(0,BotStrategie().reserve(voll,bot).getOrDefault(Rohstoff.ZIEGEL,0))
    }
    @Test fun koordinatorBeschafftLehmUndBautNachVersorgungWeiterBisZurStahlproduktion() {
        for(profil in BotProfil.entries) {
            val (basis,feld)=start()
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.STAHL,0)<6 && schritte++<100)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.STAHLFABRIK),sitzung.zustand.karte!!.belegung.felderNachPosition[feld]!!.anlage)
            assertEquals(6,sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.STAHL,0))
            assertTrue(sitzung.zustand.handelsAngebote.any { it.status==HandelsAngebotStatus.ANGENOMMEN && it.geforderteRohstoffe.getOrDefault(Rohstoff.LEHM,0)>0 })
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_AUFBAURESERVE profil=$profil schritte=$schritte stahl=6")
        }
    }
}
