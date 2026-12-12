package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotEigenversorgungsReserveTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=5)
        val hbf=KartenEcke(0,0)
        val felder=angrenzendeFelder(hbf).take(2)
        return SpielZustand(spieler=listOf(
            Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3)),
            Spieler(mensch,"Käufer",geldkonto=Geld.mark(100))),
            rundenzähler=1,aktiverSpieler=bot,marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="eigenreserve",name="Eigenreserve",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(hbf,EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                    felder=felder.zip(listOf(BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE)).map { (f,t) ->
                        FeldBelegung(f,FeldAnlage.Wirtschaftsregion(t)) })))
    }
    private fun naechsterProzug(s: SpielZustand): SpielZustand {
        var probe=s.copy(rundenzähler=s.rundenzähler+1,aktiverSpieler=bot,zugStatus=ZugStatus(2,bot,ZugPhase.Prozug))
        probe=engine.anwenden(probe,SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        for (pflicht in probe.zugStatus!!.prozug.verwaltungsVerpflichtungen) {
            if(pflicht.id !in probe.zugStatus!!.prozug.versorgteStandorte)
                probe=engine.anwenden(probe,SpielAktion.VerwaltungsstandortVersorgen(2,pflicht.id.ecke)).getOrThrow().zustand
        }
        return engine.anwenden(probe,SpielAktion.ProzugAbschliessen(2)).getOrThrow().zustand
    }
    @Test fun lokaleEigenversorgungGibtVerkaufFreiUndNaechsterProzugBleibtAusfuehrbar() {
        for (profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val angebot=HandelsAngebot(HandelsAngebotId(1),mensch,bot,geforderteRohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3),
                angebotenerGeldbetrag=Geld.mark(6),erstelltInZug=1,erstelltInRunde=1)
            val stand=s.copy(handelsAngebote=listOf(angebot),naechsteAngebotsNummer=2)
            val verkauf=SpielAktion.HandelsangebotAnnehmen(bot,angebot.id)
            assertEquals(verkauf,BotStrategie().entscheiden(stand,bot,listOf(verkauf,SpielAktion.ZugBeenden))!!.aktion)
            val verkauft=engine.anwenden(stand,verkauf).getOrThrow().zustand
            assertEquals(0,verkauft.spieler.first().rohstoffe.getOrDefault(Rohstoff.NAHRUNG,0))
            assertEquals(0,verkauft.spieler.first().rohstoffe.getOrDefault(Rohstoff.KOHLE,0))
            assertEquals(ZugPhase.Epizug,naechsterProzug(verkauft).zugStatus!!.phase)
        }
    }
    @Test fun fehlendeOderZerstoerteAnlageLaesstDenEchtenRestbedarfGeschuetzt() {
        val s=start()
        val k=s.karte!!
        val mine=k.belegung.felder.single { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE) }
        for (felder in listOf(k.belegung.felder-mine,k.belegung.felder.map { if(it==mine) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })) {
            val stand=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=felder)))
            assertEquals(3,BotStrategie().reserve(stand,bot)[Rohstoff.KOHLE])
            val res=BotStrategie().grundReserve(stand,bot)
            assertEquals(0,res.getOrDefault(Rohstoff.NAHRUNG,0))
            naechsterProzug(stand)
        }
    }
    @Test fun zerstoerteVerarbeitungLiefertWederPlanertragNochAusfuehrbareAktion() {
        val s=start()
        val k=s.karte!!
        val feld=angrenzendeFelder(KartenEcke(0,0)).first { it !in k.belegung.felderNachPosition }
        val stand=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder+
            FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER),AnlagenZustand.ZERSTOERT))),
            spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 3)) else it },
            zugStatus=ZugStatus(2,bot,ZugPhase.Prozug))
        assertTrue(KartenAuswertung.verarbeitungsStandorte(stand.karte!!,bot).isEmpty())
        val begonnen=engine.anwenden(stand,SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        assertTrue(engine.anwenden(begonnen,SpielAktion.VerarbeitungAusfuehren(2,feld,1)).isFailure)
    }
    @Test fun verkaufsangeboteAnBotsBrauchenEinenAbnehmerMitBedarf() {
        val basis=start()
        val angebot=SpielAktion.HandelsangebotErstellen(bot,mensch,angeboteneRohstoffe=mapOf(Rohstoff.KOHLE to 1),geforderterGeldbetrag=Geld.mark(1))
        engine.anwenden(basis,angebot).getOrThrow()
        assertEquals(angebot,BotStrategie().entscheiden(basis,bot,listOf(angebot,SpielAktion.ZugBeenden))!!.aktion)
        val ohneBedarf=basis.copy(spieler=basis.spieler.map { if(it.id==mensch) it.copy(steuerung=SpielerSteuerung.BOT) else it })
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(ohneBedarf,bot,listOf(angebot,SpielAktion.ZugBeenden))!!.aktion)
        val k=ohneBedarf.karte!!
        val mitBedarf=ohneBedarf.copy(karte=k.copy(belegung=k.belegung.copy(ecken=k.belegung.ecken+
            EckBelegung(KartenEcke(8,0),EckGebaeudeTyp.HAUPTBAHNHOF,mensch))))
        engine.anwenden(mitBedarf,angebot).getOrThrow()
        assertEquals(angebot,BotStrategie().entscheiden(mitBedarf,bot,listOf(angebot,SpielAktion.ZugBeenden))!!.aktion)
        val rund=angebot.copy(empfaenger=null)
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(ohneBedarf,bot,listOf(rund,SpielAktion.ZugBeenden))!!.aktion)
        assertEquals(rund,BotStrategie().entscheiden(mitBedarf,bot,listOf(rund,SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun fernerUeberschussErsetztKeineLokaleEigenversorgung() {
        val s=start()
        val k=s.karte!!
        val fern=KartenEcke(8,0)
        val zusatz=angrenzendeFelder(KartenEcke(0,0)).first { it !in k.belegung.felderNachPosition }
        val erweitert=k.copy(belegung=k.belegung.copy(
            felder=k.belegung.felder+FeldBelegung(zusatz,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)),
            ecken=k.belegung.ecken+EckBelegung(fern,EckGebaeudeTyp.BAHNHOF,bot),
            kanten=(0..3).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0))) }))
        val stand=s.copy(karte=erweitert)
        val pflicht=KartenAuswertung.verwaltungsStandorte(erweitert,bot).single { it.ecke==fern }.bedarf
        assertEquals(pflicht[Rohstoff.NAHRUNG],BotStrategie().grundReserve(stand,bot)[Rohstoff.NAHRUNG])
        assertEquals(pflicht[Rohstoff.KOHLE],BotStrategie().grundReserve(stand,bot)[Rohstoff.KOHLE])
        naechsterProzug(stand)
    }
}
