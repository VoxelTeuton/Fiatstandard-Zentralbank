package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotHandelsBedarfTest {
    private val bot=SpielerId("bot")
    private val fremd=SpielerId("fremd")
    private fun stand(profil: BotProfil, vorrat: Int, ware: Map<Rohstoff,Int>, preis: Geld): SpielZustand {
        val hex=KartenHexagon(radius=3)
        return SpielZustand(spieler=listOf(
            Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,botProfil=profil,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to vorrat,Rohstoff.KOHLE to 30,Rohstoff.BRETTER to 30)),
            Spieler(fremd,"Lieferant",geldkonto=Geld.mark(100),rohstoffe=ware)),
            rundenzähler=1,aktiverSpieler=bot,naechsteAngebotsNummer=2,marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(id="handelsbedarf",name="Handelsbedarf",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)))),
            handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),fremd,bot,
                angeboteneRohstoffe=ware,geforderterGeldbetrag=preis,erstelltInZug=1,erstelltInRunde=1)))
    }
    private fun entscheidung(s: SpielZustand): SpielAktion {
        val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        StandardSpielEngine(false).anwenden(s,annehmen).getOrThrow()
        val alternative = if (s.zugStatus?.phase == ZugPhase.Prozug)
            SpielAktion.HandelsangebotAblehnen(bot,HandelsAngebotId(1)) else SpielAktion.ZugBeenden
        StandardSpielEngine(false).pruefe(s,alternative).getOrThrow()
        return requireNotNull(BotStrategie().entscheiden(s,bot,listOf(annehmen,alternative))).aktion
    }
    @Test fun volleReserveUndWareOhneVerwendungRechtfertigenKeinenKauf() {
        for(profil in BotProfil.entries) {
            assertEquals(profil.name,SpielAktion.ZugBeenden,entscheidung(stand(profil,21,mapOf(Rohstoff.NAHRUNG to 13),Geld.cent(349))))
            assertEquals(profil.name,SpielAktion.ZugBeenden,entscheidung(stand(profil,21,mapOf(Rohstoff.ROHOEL to 1),Geld.cent(1))))
        }
    }
    @Test fun notwendigeMengeBegrenztDenPaketpreisUndKostenloseZugabenBleibenMoeglich() {
        val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        for(profil in BotProfil.entries) {
            // Der Hauptbahnhof benötigt drei Nahrung; bei Bestand zwei fehlt genau eine.
            assertEquals(annehmen,entscheidung(stand(profil,2,mapOf(Rohstoff.NAHRUNG to 1),Geld.mark(1))))
            assertEquals(SpielAktion.ZugBeenden,entscheidung(stand(profil,2,mapOf(Rohstoff.NAHRUNG to 10),Geld.mark(2))))
            assertEquals(annehmen,entscheidung(stand(profil,2,mapOf(Rohstoff.NAHRUNG to 10),Geld.mark(1))))
            assertEquals(annehmen,entscheidung(stand(profil,2,mapOf(Rohstoff.NAHRUNG to 1,Rohstoff.ROHOEL to 10),Geld.mark(1))))
            assertEquals(annehmen,entscheidung(stand(profil,21,mapOf(Rohstoff.NAHRUNG to 10),Geld.NULL)))
        }
    }
    @Test fun bereitsFaelligeVersorgungKannEinGroesseresPaketRechtfertigen() {
        for (profil in BotProfil.entries) {
            val basis=stand(profil,2,mapOf(Rohstoff.NAHRUNG to 10),Geld.mark(5))
            val s=basis.copy(zugStatus=ZugStatus(1,bot,ZugPhase.Prozug,ProzugStatus(begonnen=true,
                verwaltungsVerpflichtungen=listOf(VerwaltungsVerpflichtung(
                    VerwaltungsVerpflichtungId(1,KartenEcke(0,0)),EckGebaeudeTyp.HAUPTBAHNHOF,
                    mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3))))))
            val kauf=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
            val versorge=SpielAktion.VerwaltungsstandortVersorgen(1,KartenEcke(0,0))
            val engine=StandardSpielEngine(false)
            assertTrue(engine.pruefe(s,versorge).isFailure)
            assertEquals(kauf,entscheidung(s))
            val nachKauf=engine.anwenden(s,kauf).getOrThrow().zustand
            engine.anwenden(nachKauf,versorge).getOrThrow()
            val freiwillig=basis.copy(spieler=basis.spieler.map { if(it.id==bot)
                it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 3)) else it },zugStatus=s.zugStatus)
            assertEquals(SpielAktion.HandelsangebotAblehnen(bot,HandelsAngebotId(1)),entscheidung(freiwillig))
        }
    }

    @Test fun gedeckteVerkaeufeBleibenMoeglichUndVerkaufteReservenGeschuetzt() {
        for(profil in BotProfil.entries) {
            val basis=stand(profil,5,emptyMap(),Geld.NULL)
            for ((menge,erwartet) in listOf(2 to true,3 to false)) {
                val angebot=basis.handelsAngebote.single().copy(angeboteneRohstoffe=emptyMap(),
                    geforderteRohstoffe=mapOf(Rohstoff.NAHRUNG to menge),angebotenerGeldbetrag=Geld.mark(menge.toLong()))
                val s=basis.copy(handelsAngebote=listOf(angebot))
                assertEquals(if(erwartet) SpielAktion.HandelsangebotAnnehmen(bot,angebot.id) else SpielAktion.ZugBeenden,entscheidung(s))
            }
        }
    }
}
