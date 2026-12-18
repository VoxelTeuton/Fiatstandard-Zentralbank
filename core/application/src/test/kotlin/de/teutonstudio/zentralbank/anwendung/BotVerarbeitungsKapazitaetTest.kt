package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotVerarbeitungsKapazitaetTest {
    private val bot=SpielerId("bot")
    private fun start(minen: Int=1,vorrat: Int=0,profil: BotProfil=BotProfil.VORSICHTIG): Pair<SpielZustand,SpielAktion.AnlageErrichten> {
        val hex=KartenHexagon(radius=4)
        val leer=Spielkarte(formatVersion=3,id="kapazitaet",name="Kapazitaet",hexagon=hex,gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val gebiet=KartenAuswertung.felderImEinzugsgebiet(leer,KartenEcke(0,0),3).sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val typen=listOf(BauteilTyp.ZIEGELBRENNER,BauteilTyp.FOERSTER,BauteilTyp.VIEHHOF,BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE,BauteilTyp.KOHLEMINE)+List(minen) { BauteilTyp.LEHMINE }
        val gesetzt=gebiet.zip(typen).toMap()+(gebiet.last() to BauteilTyp.SCHREINER)
        val frei=gebiet[typen.size]
        val k=leer.copy(gelaendefelder=hex.felder().map { GelaendeFeld(it,if(gesetzt[it]==BauteilTyp.FOERSTER) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
            belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                felder=hex.felder().filter { it!=frei }.map { f -> FeldBelegung(f,gesetzt[f]?.let { FeldAnlage.Wirtschaftsregion(it) } ?: FeldAnlage.Geschaeftsbank) }))
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,botProfil=profil,
            rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2,Rohstoff.LEHM to vorrat,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30)),Spieler(SpielerId("mensch"),"Mensch")),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),karte=k)
        return s to SpielAktion.AnlageErrichten(bot,frei,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))
    }
    @Test fun vorhandeneKapazitaetUndNachschubVerhindernUnnoetigenZweitenBrenner() {
        for(profil in BotProfil.entries) {
            val (s,a)=start(1,5,profil)
            StandardSpielEngine(false).anwenden(s,a).getOrThrow()
            assertNull(BotBauPlaner(s,s.spieler.first()).bewerten(a))
            assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,bot,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun echteMehrkapazitaetUndAusreichenderEndlicherVorratBleibenMoeglich() {
        for((minen,vorrat) in listOf(2 to 0,0 to 18)) {
            val (s,a)=start(minen,vorrat,BotProfil.WIRTSCHAFTSORIENTIERT)
            assertNotNull("Minen=$minen Vorrat=$vorrat",BotBauPlaner(s,s.spieler.first()).bewerten(a))
        }
        val (knapp,a)=start(0,9,BotProfil.WIRTSCHAFTSORIENTIERT)
        assertNull(BotBauPlaner(knapp,knapp.spieler.first()).bewerten(a))
    }
    @Test fun zerstoerterBrennerBlockiertKeinenErsatz() {
        val (basis,a)=start(1,0)
        val k=basis.karte!!
        val s=basis.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))
        assertNotNull(BotBauPlaner(s,s.spieler.first()).bewerten(a))
    }
    @Test fun koordinatorBautBeiSechsEinsatzProRundeUndProduziertMitBeidenBrennern() {
        val (s,a)=start(2,0,BotProfil.WIRTSCHAFTSORIENTIERT)
        val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
        var schritte=0
        while(sitzung.zustand.aktiverSpieler==bot && schritte++<30) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
        assertEquals(a.anlage,sitzung.zustand.karte!!.belegung.felderNachPosition[a.feld]!!.anlage)
        for(aktion in listOf(SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),SpielAktion.ZugBeenden)) sitzung.aktionAnwenden(aktion).getOrThrow()
        while(sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && schritte++<60) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
        assertEquals(6,sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        println("BOT_MEHRKAPAZITAET schritte=$schritte ziegel=6")
    }
}
