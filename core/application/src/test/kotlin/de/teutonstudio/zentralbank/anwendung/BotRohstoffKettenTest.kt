package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotRohstoffKettenTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private fun start(verarbeiter: BauteilTyp=BauteilTyp.ZIEGELBRENNER): Pair<SpielZustand,KartenFeld> {
        val hex=KartenHexagon(radius=4)
        val hbf=KartenEcke(0,0)
        val gebiet=KartenAuswertung.felderImEinzugsgebiet(Spielkarte(id="leer",name="leer",hexagon=hex,
            gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) }),hbf,3).sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val typen=listOf(BauteilTyp.VIEHHOF,BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE,BauteilTyp.KOHLEMINE,BauteilTyp.FOERSTER,BauteilTyp.SCHREINER,verarbeiter)
        val anlagen=gebiet.take(typen.size).zip(typen).toMap()
        val frei=gebiet[typen.size]
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2)),Spieler(mensch,"Mensch")),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="rohstoffkette",name="Rohstoffkette",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,if(anlagen[it]==BauteilTyp.FOERSTER) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(hbf,EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                    felder=hex.felder().filter { it!=frei }.map { f -> FeldBelegung(f,anlagen[f]?.let { FeldAnlage.Wirtschaftsregion(it) } ?: FeldAnlage.Geschaeftsbank) }))) to frei
    }
    @Test fun fehlenderLehmFuerVorhandenenBrennerHatMehrNutzenAlsEisenOhneVerarbeiter() {
        val (s,feld)=start()
        val lehm=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE))
        val eisen=lehm.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.EISENMINE))
        val engine=StandardSpielEngine(false)
        for(a in listOf(lehm,eisen)) engine.anwenden(s,a).getOrThrow()
        for(profil in BotProfil.entries) {
            val stand=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            val planer=BotBauPlaner(stand,stand.spieler.first())
            assertTrue(planer.bewerten(lehm)!!.first>planer.bewerten(eisen)!!.first)
            assertEquals(lehm,BotStrategie().entscheiden(stand,bot,listOf(eisen,lehm,SpielAktion.ZugBeenden))!!.aktion)
        }
        val k=s.karte!!
        for(stand in listOf(
            s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map { if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it }))),
            s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 3)) else it }))) {
            val planer=BotBauPlaner(stand,stand.spieler.first())
            assertEquals(planer.bewerten(lehm)!!.first,planer.bewerten(eisen)!!.first)
        }
    }
    @Test fun vorhandeneEinsaetzeFuellenProduktzielOhneZusaetzlicheMine() {
        val (basis,feld)=start()
        val mine=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE))
        for(profil in BotProfil.entries) for((ziegel,lehm,verzicht) in listOf(
            Triple(4,3,true),Triple(4,2,true),Triple(4,1,false),Triple(6,0,true))) {
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil,
                rohstoffe=it.rohstoffe+mapOf(Rohstoff.ZIEGEL to ziegel,Rohstoff.LEHM to lehm,
                    Rohstoff.NAHRUNG to 0,Rohstoff.KOHLE to 0)) else it })
            StandardSpielEngine(false).anwenden(s,mine).getOrThrow()
            val wert=BotBauPlaner(s,s.spieler.first()).bewerten(mine)
            if(verzicht) assertNull("$profil Ziegel=$ziegel Lehm=$lehm",wert)
            else assertNotNull("$profil fehlender Einsatz muss erschliessbar bleiben",wert)
        }
    }
    @Test fun abbauDecktNurVerwaltungUndErfindetKeineVerarbeitungseinsaetze() {
        val (basis,feld)=start()
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=mapOf(Rohstoff.LEHM to 2)) else it },
            karte=basis.karte!!.copy(belegung=basis.karte!!.belegung.copy(felder=basis.karte!!.belegung.felder+
                FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)))))
        val ziel=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3,Rohstoff.ZIEGEL to 6)
        assertTrue(bevorrateterProduktionsErtrag(s,bot,ziel).isEmpty())
        // Beide Brenner teilen die tatsaechlichen zwei Lehm, nicht zweimal zwei.
        assertEquals(mapOf(Rohstoff.ZIEGEL to 2),bevorrateterProduktionsErtrag(s,bot,ziel,true))
        val k=s.karte!!
        val ohneNahrung=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))
        assertTrue(bevorrateterProduktionsErtrag(ohneNahrung,bot,ziel,true).isEmpty())
        val mitMine=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=emptyMap()) else it },
            karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
                if(it.position==feld) it.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE)) else it })))
        assertTrue(KartenAuswertung.abbauErtrag(mitMine.karte!!,bot).getOrDefault(Rohstoff.LEHM,0)>0)
        assertTrue(bevorrateterProduktionsErtrag(mitMine,bot,ziel,true).isEmpty())
    }
    @Test fun eisenNutzenDerStahlfabrikBrauchtAuchEchteKohle() {
        val (s,feld)=start(BauteilTyp.STAHLFABRIK)
        val eisen=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.EISENMINE))
        val lehm=eisen.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE))
        val planer=BotBauPlaner(s,s.spieler.first())
        assertTrue(planer.bewerten(eisen)!!.first>planer.bewerten(lehm)!!.first)
        val k=s.karte!!
        // Die Einsatzbewertung isolieren: eine weitere freie Kohleflaeche
        // verhindert, dass die neue Platzschutzregel beide Alternativen ausschliesst.
        val kohlePlatz=k.belegung.felder.first { it.anlage==FeldAnlage.Geschaeftsbank &&
            (KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke ?: 0)>0 }.position
        val ohneKohle=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it }.filter { it.position!=kohlePlatz })),
            spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.KOHLE to 3)) else it })
        val knapp=BotBauPlaner(ohneKohle,ohneKohle.spieler.first())
        assertEquals(knapp.bewerten(eisen)!!.first,knapp.bewerten(lehm)!!.first)
    }
    @Test fun koordinatorBautDieLehmquelleUndVerarbeitetDenErstenEchtenErtragZuZiegeln() {
        for(profil in BotProfil.entries) {
            val (basis,feld)=start()
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==bot && schritte++<30) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE),sitzung.zustand.karte!!.belegung.felderNachPosition[feld]!!.anlage)
            assertEquals(0,sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
            for(a in listOf(SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),SpielAktion.ZugBeenden)) sitzung.aktionAnwenden(a).getOrThrow()
            while(sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)<3 && schritte++<60)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertEquals(3,sitzung.vorschauZustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
            while(sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && schritte++<80) assertTrue(bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(3,sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_ROHSTOFFKETTE profil=$profil schritte=$schritte ziegel=3")
        }
    }
}
