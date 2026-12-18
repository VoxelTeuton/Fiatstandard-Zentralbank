package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotProduktionsVorratTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val engine=StandardSpielEngine(false)
    private fun start(raffinerie: Boolean=true,schweroel: Int=6): Pair<SpielZustand,KartenFeld> {
        val hex=KartenHexagon(radius=6)
        val leer=Spielkarte(formatVersion=3,id="produktionsvorrat",name="Produktionsvorrat",hexagon=hex,
            gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val gebiet=KartenAuswertung.felderImEinzugsgebiet(leer,KartenEcke(0,0),3).sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val typen=listOf(BauteilTyp.VIEHHOF,BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE,BauteilTyp.KOHLEMINE,BauteilTyp.FOERSTER,BauteilTyp.SCHREINER)+
            if(raffinerie) listOf(BauteilTyp.RAFFINERIE) else emptyList()
        val gesetzt=gebiet.zip(typen).toMap(); val platz=gebiet[typen.size]
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2,Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,
                Rohstoff.ROHOEL to 20,Rohstoff.SCHWEROEL to schweroel,Rohstoff.DIESEL to 6)),Spieler(mensch,"Mensch")),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=leer.copy(gelaendefelder=hex.felder().map { GelaendeFeld(it,if(gesetzt[it]==BauteilTyp.FOERSTER) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                    felder=hex.felder().filter { raffinerie || it!=platz }.map { f ->
                        FeldBelegung(f,gesetzt[f]?.let { FeldAnlage.Wirtschaftsregion(it) } ?: FeldAnlage.Geschaeftsbank) })))
        return s to platz
    }
    private fun naechsterProzug(s: SpielZustand): SpielZustand {
        var stand=engine.anwenden(s,SpielAktion.ZugBeenden).getOrThrow().zustand
        val fremd=stand.zugStatus!!.zugId
        for(a in listOf(SpielAktion.ProzugBeginnen(fremd),SpielAktion.ProzugAbschliessen(fremd),SpielAktion.ZugBeenden))
            stand=engine.anwenden(stand,a).getOrThrow().zustand
        val nr=stand.zugStatus!!.zugId
        stand=engine.anwenden(stand,SpielAktion.ProzugBeginnen(nr)).getOrThrow().zustand
        for(pflicht in stand.zugStatus!!.prozug.verwaltungsVerpflichtungen)
            if(pflicht.id !in stand.zugStatus!!.prozug.versorgteStandorte)
                stand=engine.anwenden(stand,SpielAktion.VerwaltungsstandortVersorgen(nr,pflicht.id.ecke)).getOrThrow().zustand
        return stand
    }
    private fun prozugBeenden(s: SpielZustand): SpielZustand {
        var stand=s; var schritte=0
        while(stand.zugStatus!!.phase==ZugPhase.Prozug && schritte++<30) {
            val a=BotStrategie().entscheiden(stand,bot,BotAktionsAuswahl.erlaubteAktionen(stand,bot))!!.aktion
            stand=engine.anwenden(stand,a).getOrThrow().zustand
        }
        assertEquals(ZugPhase.Epizug,stand.zugStatus!!.phase)
        return stand
    }
    @Test fun gefuellteKoprodukteBeendenDieVerarbeitungUndErhaltenDenEinsatz() {
        for(profil in BotProfil.entries) {
            val (basis,_)=start(); val s=naechsterProzug(basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it }))
            val fertig=prozugBeenden(s)
            assertEquals(20,fertig.spieler.first().rohstoffe[Rohstoff.ROHOEL])
            assertEquals(6,fertig.spieler.first().rohstoffe[Rohstoff.DIESEL])
            assertEquals(6,fertig.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
        }
    }
    @Test fun benoetigtesKoproduktErlaubtUnvermeidbarenUeberschussUndStopptDanach() {
        var s=start(schweroel=0).first
        repeat(3) { s=prozugBeenden(naechsterProzug(s)) }
        assertEquals(6,s.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
        assertEquals(18,s.spieler.first().rohstoffe[Rohstoff.DIESEL])
        assertEquals(8,s.spieler.first().rohstoffe[Rohstoff.ROHOEL])
        assertTrue(s.ausgeschiedeneSpieler.isEmpty())
    }
    @Test fun unnoetigerErsterVerarbeiterWirdNichtGebautFehlendesProduktErlaubtIhn() {
        val (s,feld)=start(raffinerie=false)
        val bau=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE))
        assertTrue(engine.pruefe(s,bau).isSuccess)
        assertNull(BotBauPlaner(s,s.spieler.first()).bewerten(bau))
        val braucht=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.SCHWEROEL to 0)) else it })
        assertNotNull(BotBauPlaner(braucht,braucht.spieler.first()).bewerten(bau))
        val gebaut=engine.anwenden(braucht,bau).getOrThrow().zustand
        assertEquals(20,gebaut.spieler.first().rohstoffe[Rohstoff.ROHOEL])
        assertEquals(0,gebaut.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
    }
    @Test fun vierGrosshaefenRechtfertigenMehrAlsSechsSchweroel() {
        var s=start(schweroel=14).first.let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot)
            p.copy(rohstoffe=p.rohstoffe+mapOf(Rohstoff.BRETTER to 40,Rohstoff.ZIEGEL to 30,Rohstoff.STAHL to 48)) else p }) }
        for((dx,dy) in listOf(2 to 0,-2 to 0,1 to 2,-1 to -2)) {
            for(i in 0..5) s=engine.anwenden(s,SpielAktion.SchieneBauen(bot,
                KartenKante.zwischen(KartenEcke(dx*i,dy*i),KartenEcke(dx*(i+1),dy*(i+1))))).getOrThrow().zustand
            val ecke=KartenEcke(dx*6,dy*6)
            s=engine.anwenden(s,SpielAktion.EckGebaeudeBauen(bot,ecke,EckGebaeudeTyp.HAFEN)).getOrThrow().zustand
            s=engine.anwenden(s,SpielAktion.EckGebaeudeAufwerten(bot,ecke,EckGebaeudeTyp.GROSSHAFEN)).getOrThrow().zustand
        }
        val begonnen=naechsterProzug(s)
        assertEquals(6,begonnen.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
        val fertig=prozugBeenden(begonnen)
        // Vier Großhäfen verbrauchen acht Schweröl. Die Raffinerie nutzt alle drei Läufe.
        assertEquals(9,fertig.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
        assertEquals(14,fertig.spieler.first().rohstoffe[Rohstoff.ROHOEL])
        assertEquals(12,fertig.spieler.first().rohstoffe[Rohstoff.DIESEL])
    }
    @Test fun vollerRohstoffvorratOhneVerbraucherVerhindertZusaetzlicheFoerderung() {
        val (s,feld)=start(raffinerie=false)
        val bohren=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.BOHRTURM))
        assertTrue(engine.pruefe(s,bohren).isSuccess)
        for(profil in BotProfil.entries) {
            val stand=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            assertNull(BotBauPlaner(stand,stand.spieler.first()).bewerten(bohren))
            assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(stand,bot,listOf(bohren,SpielAktion.ZugBeenden))!!.aktion)
        }
        val knapp=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.ROHOEL to 0)) else it })
        assertNotNull(BotBauPlaner(knapp,knapp.spieler.first()).bewerten(bohren))
    }
    @Test fun nutzbareRaffinerieMitFehlendemProduktErlaubtDieFoerderquelle() {
        val (basis,feld)=start(schweroel=0); val k=basis.karte!!
        val s=basis.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.filter { it.position!=feld })))
        val bohren=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.BOHRTURM))
        assertNotNull(BotBauPlaner(s,s.spieler.first()).bewerten(bohren))
        for(stand in listOf(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.SCHWEROEL to 6)) else it }),
            s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=s.karte!!.belegung.felder.map {
                if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))))
            assertNull(BotBauPlaner(stand,stand.spieler.first()).bewerten(bohren))
    }
    @Test fun fehlenderKohleeinsatzMachtVollenEisenvorratNichtZumNeuenMinenbedarf() {
        val (basis,feld)=start(schweroel=0); val k=basis.karte!!
        val kohlePlatz=k.belegung.felder.first { it.anlage==FeldAnlage.Geschaeftsbank && it.position!=feld &&
            (KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke ?: 0)>0 }.position
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.EISEN to 6,Rohstoff.KOHLE to 3)) else it },
            karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.filter { it.position!=feld && it.position!=kohlePlatz }.map {
                when(it.anlage) {
                    FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE) -> it.copy(zustand=AnlagenZustand.ZERSTOERT)
                    FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE) -> it.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.STAHLFABRIK))
                    else -> it
                }
            })))
        val eisen=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.EISENMINE))
        assertNull(BotBauPlaner(s,s.spieler.first()).bewerten(eisen))
        val mitKohle=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.KOHLE to 6)) else it })
        // Mit Kohle reichen die bereits vorhandenen Eiseneinsaetze fuer das
        // Stahlziel; diese neue Minensperre geht dem bisherigen Quellenbonus vor.
        assertEquals(6,bevorrateterProduktionsErtrag(mitKohle,bot,
            mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3,Rohstoff.STAHL to 6),true)[Rohstoff.STAHL])
        assertNull(BotBauPlaner(mitKohle,mitKohle.spieler.first()).bewerten(eisen))
        val fehltEisen=mitKohle.copy(spieler=mitKohle.spieler.map {
            if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.EISEN to 0)) else it })
        assertNotNull(BotBauPlaner(fehltEisen,fehltEisen.spieler.first()).bewerten(eisen))
    }
    @Test fun verwaltungUndHolznachproduktionBleibenTrotzHoherBestaendeBewertbar() {
        val (basis,feld)=start(raffinerie=false); val k=basis.karte!!
        val ohneKohle=basis.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))
        assertNotNull(BotBauPlaner(ohneKohle,ohneKohle.spieler.first()).bewerten(
            SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))))
        val bretter=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=BotProfil.WIRTSCHAFTSORIENTIERT,
            rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 20)) else it },
            karte=k.copy(gelaendefelder=k.gelaendefelder.map { if(it.position==feld) it.copy(gelaende=GelaendeTyp.WALD) else it }))
        assertNotNull(BotBauPlaner(bretter,bretter.spieler.first()).bewerten(
            SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER))))
    }
}
