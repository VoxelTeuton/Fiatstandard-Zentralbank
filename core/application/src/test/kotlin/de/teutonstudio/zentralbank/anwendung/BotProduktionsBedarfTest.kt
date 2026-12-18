package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotProduktionsBedarfTest {
    private val id=SpielerId("bot")
    private val fremd=SpielerId("fremd")
    private val feld=angrenzendeFelder(KartenEcke(0,0)).first()
    private fun basis(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        return SpielZustand(spieler=listOf(Spieler(id,"Bot",geldkonto=Geld.mark(100),steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.BRETTER to 3)),Spieler(fremd,"Andere")),
            rundenzähler=1,aktiverSpieler=id,
            zugStatus=ZugStatus(1,id,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="einsatzbedarf",name="Einsatzbedarf",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,id)),
                    felder=listOf(FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))))))
    }
    @Test fun fehlendeAusgabeBestimmtEinsatzmengeUndAnschlussBegrenztDenHorizont() {
        val s=basis()
        assertEquals(mapOf(Rohstoff.ZIEGEL to 2,Rohstoff.LEHM to 2),mitProduktionsBedarf(s,id,mapOf(Rohstoff.ZIEGEL to 2)))
        assertEquals(3,mitProduktionsBedarf(s,id,mapOf(Rohstoff.ZIEGEL to 8))[Rohstoff.LEHM])
        val einsVorhanden=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.ZIEGEL to 1)) else it })
        assertEquals(1,mitProduktionsBedarf(einsVorhanden,id,mapOf(Rohstoff.ZIEGEL to 2))[Rohstoff.LEHM])
        val voll=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.ZIEGEL to 2)) else it })
        assertFalse(mitProduktionsBedarf(voll,id,mapOf(Rohstoff.ZIEGEL to 2)).containsKey(Rohstoff.LEHM))
        val doppelt=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=s.karte!!.belegung.felder+
            FeldBelegung(angrenzendeFelder(KartenEcke(0,0)).last(),FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)))))
        assertEquals(2,mitProduktionsBedarf(doppelt,id,mapOf(Rohstoff.ZIEGEL to 2))[Rohstoff.LEHM])
    }
    @Test fun bevorrateteVerarbeitungDarfGleicheEinsaetzeNichtDoppeltZaehlen() {
        val s=basis().let { it.copy(spieler=it.spieler.map { p -> if(p.id==id) p.copy(rohstoffe=p.rohstoffe+(Rohstoff.LEHM to 2)) else p }) }
        val karte=s.karte!!
        val doppelt=s.copy(karte=karte.copy(belegung=karte.belegung.copy(felder=karte.belegung.felder+
            FeldBelegung(angrenzendeFelder(KartenEcke(0,0)).last(),FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)))))
        assertEquals(2,bevorrateterProduktionsErtrag(doppelt,id,mapOf(Rohstoff.ZIEGEL to 4))[Rohstoff.ZIEGEL])
        val ohneEinsatz=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 0)) else it })
        assertTrue(bevorrateterProduktionsErtrag(ohneEinsatz,id,mapOf(Rohstoff.ZIEGEL to 2)).isEmpty())
        val ohneVersorgung=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 0)) else it })
        assertTrue(bevorrateterProduktionsErtrag(ohneVersorgung,id,mapOf(Rohstoff.ZIEGEL to 2)).isEmpty())
    }

    @Test fun keinEinsatzbedarfFuerRuinenUnangeschlosseneAnlagenOderAndereProdukte() {
        val s=basis()
        val ruine=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=listOf(
            FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER),AnlagenZustand.ZERSTOERT)))))
        val fern=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(ecken=emptyList())))
        val anderesProdukt=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=listOf(
            FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE))))))
        for(stand in listOf(ruine,fern,anderesProdukt))
            assertEquals(mapOf(Rohstoff.ZIEGEL to 2),mitProduktionsBedarf(stand,id,mapOf(Rohstoff.ZIEGEL to 2)))
    }
    @Test fun tauschInFertigeAusgabeGibtErledigtenEinsatzbedarfFrei() {
        val grund=basis().let { s -> s.copy(naechsteAngebotsNummer=2,
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 2))
                else it.copy(rohstoffe=mapOf(Rohstoff.ZIEGEL to 2)) }) }
        val angebot=HandelsAngebot(HandelsAngebotId(1),fremd,id,angeboteneRohstoffe=mapOf(Rohstoff.ZIEGEL to 2),
            geforderteRohstoffe=mapOf(Rohstoff.LEHM to 2),erstelltInZug=1,erstelltInRunde=1)
        val s=grund.copy(handelsAngebote=listOf(angebot))
        val aktion=SpielAktion.HandelsangebotAnnehmen(id,angebot.id)
        assertEquals(aktion,BotStrategie().entscheiden(s,id,listOf(aktion,SpielAktion.ZugBeenden))!!.aktion)
        val nachher=de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false).anwenden(s,aktion).getOrThrow().zustand
        assertEquals(2,nachher.spieler.first().rohstoffe[Rohstoff.ZIEGEL])
        assertEquals(0,BotStrategie().reserve(nachher,id).getOrDefault(Rohstoff.LEHM,0))
    }

    @Test fun vorgesehenerLehmBleibtGeschuetztOhneVerwaltungsvorratZuVerkaufen() {
        val s=basis().let { it.copy(spieler=it.spieler.map { p -> if(p.id==id)
            p.copy(rohstoffe=p.rohstoffe+(Rohstoff.LEHM to 2)) else p }) }
        val strategie=BotStrategie()
        assertEquals(2,strategie.reserve(s,id)[Rohstoff.LEHM])
        val verkaufen=SpielAktion.HandelsangebotErstellen(id,fremd,angeboteneRohstoffe=mapOf(Rohstoff.LEHM to 1),geforderterGeldbetrag=Geld.mark(1))
        assertEquals(SpielAktion.ZugBeenden,strategie.entscheiden(s,id,listOf(verkaufen,SpielAktion.ZugBeenden))!!.aktion)
        val industrie=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=listOf(
            FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.STAHLFABRIK))))))
        val bedarf=mitProduktionsBedarf(industrie,id,mapOf(Rohstoff.KOHLE to 4,Rohstoff.STAHL to 2))
        assertEquals("Einsatzkohle kommt zur Versorgung hinzu",5,bedarf[Rohstoff.KOHLE])
        assertEquals(1,bedarf[Rohstoff.EISEN])
    }
}
