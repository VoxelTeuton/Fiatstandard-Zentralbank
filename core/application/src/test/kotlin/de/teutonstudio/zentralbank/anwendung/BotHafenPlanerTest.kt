package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotHafenPlanerTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val hafen=KartenEcke(6,0)
    private fun basis(): SpielZustand {
        val hex=KartenHexagon(radius=5)
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.SCHWEROEL to 30,Rohstoff.HOLZ to 3,Rohstoff.STAHL to 3)),
            Spieler(mensch,"Andere")),rundenzähler=1,aktiverSpieler=bot,auslandskonto=Geld.mark(1000),
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=Spielkarte(formatVersion=3,id="hafenprojekt",name="Hafenprojekt",hexagon=hex,
                gelaendefelder=hex.felder().filter { it.ecken().all { e -> e.x<=6 } }.map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(hafen,EckGebaeudeTyp.HAFEN,bot)))))
    }
    private fun planen(s: SpielZustand)=BotHafenPlaner().planen(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))
    private fun neubau(): SpielZustand {
        val basis=basis(); val k=basis.karte!!
        return basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+
            mapOf(Rohstoff.HOLZ to 4,Rohstoff.STAHL to 5,Rohstoff.ZIEGEL to 2,Rohstoff.KOHLE to 0)) else it },
            karte=k.copy(formatVersion=4,belegung=k.belegung.copy(ecken=k.belegung.ecken.filter { it.typ==EckGebaeudeTyp.HAUPTBAHNHOF })))
    }
    @Test fun fehlendeKohleRechtfertigtEinenNeuenHafenMitEchterZweizyklusVersorgung() {
        val engine=StandardSpielEngine(false)
        for(profil in BotProfil.entries) {
            val s=neubau().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val plan=requireNotNull(planen(s))
            assertNotNull(plan.hafenBau)
            assertEquals(6,plan.importe.sumOf { it.menge })
            assertEquals(plan.ersteAktion,BotStrategie().entscheiden(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))!!.aktion)
            var replay=s
            for(a in plan.schienen+listOf(requireNotNull(plan.hafenBau))+plan.importe)
                replay=engine.anwenden(replay,a).getOrThrow().zustand
            assertEquals(plan.ergebnis,replay)
            repeat(2) {
                replay=engine.anwenden(replay,SpielAktion.ZugBeenden).getOrThrow().zustand
                val fremd=replay.zugStatus!!.zugId
                for(a in listOf(SpielAktion.ProzugBeginnen(fremd),SpielAktion.ProzugAbschliessen(fremd),SpielAktion.ZugBeenden))
                    replay=engine.anwenden(replay,a).getOrThrow().zustand
                val nr=replay.zugStatus!!.zugId
                replay=engine.anwenden(replay,SpielAktion.ProzugBeginnen(nr)).getOrThrow().zustand
                for(v in replay.zugStatus!!.prozug.verwaltungsVerpflichtungen)
                    if(v.id !in replay.zugStatus!!.prozug.versorgteStandorte)
                        replay=engine.anwenden(replay,SpielAktion.VerwaltungsstandortVersorgen(nr,v.id.ecke)).getOrThrow().zustand
                replay=engine.anwenden(replay,SpielAktion.ProzugAbschliessen(nr)).getOrThrow().zustand
            }
            assertEquals(0,replay.spieler.first().rohstoffe.getOrDefault(Rohstoff.KOHLE,0))
            assertTrue(replay.ausgeschiedeneSpieler.isEmpty())
        }
    }
    @Test fun einzelneFehlendeStahleinheitWirdVorDemGeprueftenHafenneubauBeschafft() {
        for(profil in BotProfil.entries) {
            val s=neubau().let { basis -> basis.copy(spieler=basis.spieler.map {
                if(it.id==bot) it.copy(botProfil=profil,rohstoffe=it.rohstoffe+(Rohstoff.STAHL to 4))
                else it.copy(steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.STAHL to 1)) }) }
            assertNull(planen(s))
            val entscheidung=BotStrategie().entscheiden(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))!!
            val kauf=entscheidung.aktion as? SpielAktion.HandelsangebotErstellen
            assertNotNull("Vor dem Hafen fehlt genau eine Stahleinheit",kauf)
            assertEquals(mapOf(Rohstoff.STAHL to 1),kauf!!.geforderteRohstoffe)
            val sitzung=SpielSitzung(s);val bots=BotKoordinator(sitzung)
            var schritte=0
            while(!(sitzung.zustand.rundenzähler>=3 && sitzung.zustand.aktiverSpieler==bot &&
                    sitzung.zustand.zugStatus?.phase==ZugPhase.Epizug) && schritte++<160)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertTrue(sitzung.zustand.rundenzähler>=3)
            assertTrue(KartenAuswertung.kannAussenhandelBetreiben(sitzung.zustand.karte!!,bot))
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            assertFalse(sitzung.botFortschritt.pausiert)
        }
    }
    @Test fun hafenneubauBrauchtMaterialImportpreiseUndGeldFuerDieTatsaechlichenFolgezyklen() {
        val s=neubau()
        for((r,q) in listOf(Rohstoff.HOLZ to 3,Rohstoff.STAHL to 4,Rohstoff.ZIEGEL to 1,Rohstoff.KOHLE to 6))
            assertNull(planen(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(r to q)) else it })))
        assertNull(planen(s.copy(marktpreise=s.marktpreise-Rohstoff.KOHLE)))
        assertNull(planen(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(779)) else it })))
        val genau=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(780)) else it })
        assertEquals(Geld.NULL,requireNotNull(planen(genau)).ergebnis.spieler.first().geldkonto)
        val anleihe=Anleihe(AnleiheId("faellig"),bot,Geld.mark(100),100,1,emissionsRunde=0)
        assertNull(planen(s.copy(anleihen=mapOf(anleihe.id to anleihe),bankAnleihen=listOf(anleihe.id))))
    }
    @Test fun hafeneinheitsBeschaffungBrauchtEchteLieferungUndBezahlbareGesamtfolge() {
        val basis=neubau()
        val s=basis.copy(spieler=basis.spieler.map {
            if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.STAHL to 4))
            else it.copy(steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.STAHL to 1)) })
        val kauf=SpielAktion.HandelsangebotErstellen(bot,mensch,geforderteRohstoffe=mapOf(Rohstoff.STAHL to 1),angebotenerGeldbetrag=Geld.mark(1))
        fun beschaffung(stand: SpielZustand)=BotBauBeschaffung().planen(stand,bot,listOf(kauf))
        assertNotNull(beschaffung(s))
        val faelle=listOf(
            s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(879)) else it }),
            s.copy(marktpreise=s.marktpreise-Rohstoff.KOHLE),
            s.copy(spieler=s.spieler.map { if(it.id==mensch) it.copy(rohstoffe=emptyMap()) else it }),
            s.copy(spieler=s.spieler.map { if(it.id==mensch) it.copy(steuerung=SpielerSteuerung.MENSCH) else it }),
            s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.STAHL to 3)) else it }),
            s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.HOLZ to 3)) else it }))
        for((index,stand) in faelle.withIndex()) assertNull("Unvollstaendiges Hafenprojekt $index",beschaffung(stand))
        val k=s.karte!!
        val kohleFeld=k.gelaendefelder.first { KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke==3 }.position
        val mitKohle=s.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map {
            if(it.position==kohleFeld) it.copy(gelaende=GelaendeTyp.GEBIRGE) else it },
            vorkommen=listOf(RohstoffVorkommen(kohleFeld,VorkommensArt.KOHLE))))
        assertNull("Direkt moeglicher Versorgungsabbau muss auch in der Beschaffungsprobe sichtbar bleiben",beschaffung(mitKohle))
    }
    @Test fun bereitsGelegteSchienenFuehrenZumDirektenHafenbauStattZuEinerLeerenBaufolge() {
        val s=neubau(); val plan=requireNotNull(planen(s))
        var stand=s
        for(a in plan.schienen) stand=StandardSpielEngine(false).anwenden(stand,a).getOrThrow().zustand
        val direkt=requireNotNull(planen(stand))
        assertTrue(direkt.schienen.isEmpty())
        assertEquals(direkt.hafenBau,direkt.ersteAktion)
        assertEquals(direkt.ersteAktion,BotStrategie().entscheiden(stand,bot,BotAktionsAuswahl.erlaubteAktionen(stand,bot))!!.aktion)
    }

    @Test fun dreiSchienenUndAlleImporteWerdenMitDemEchtenRestbudgetGeprueft() {
        val s=basis()
        assertFalse(KartenAuswertung.kannAussenhandelBetreiben(s.karte!!,bot))
        val plan=requireNotNull(planen(s))
        assertEquals(3,plan.schienen.size)
        assertEquals(5,plan.importe.size)
        var replay=s
        for(a in plan.schienen+plan.importe) replay=StandardSpielEngine(false).anwenden(replay,a).getOrThrow().zustand
        assertEquals(plan.ergebnis,replay)
        assertTrue(KartenAuswertung.kannAussenhandelBetreiben(replay.karte!!,bot))
        assertEquals(3,replay.spieler.first().rohstoffe[Rohstoff.HOLZ])
        assertEquals(2,replay.spieler.first().rohstoffe[Rohstoff.ZIEGEL])
        assertEquals(Geld.cent(9350),replay.spieler.first().geldkonto)
        assertEquals(0,s.karte!!.belegung.kanten.size)
        assertEquals(plan.schienen.first(),BotStrategie().entscheiden(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))!!.aktion)
    }

    @Test fun fehlendesBaumaterialImportgeldPreisOderBedarfVerhindertDenProjektstart() {
        val s=basis()
        for((holz,stahl) in listOf(2 to 3,3 to 2)) assertNull(planen(s.copy(spieler=s.spieler.map { if(it.id==bot)
            it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.HOLZ to holz,Rohstoff.STAHL to stahl)) else it })))
        assertNull(planen(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(649)) else it })))
        assertNotNull(planen(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(650)) else it })))
        assertNull(planen(s.copy(marktpreise=s.marktpreise-Rohstoff.ZIEGEL)))
        assertNull(planen(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.ZIEGEL to 2)) else it })))
    }

    @Test fun vorhandeneSchienenKostenNichtsUndEineBlockadeBleibtEinHindernis() {
        val s=basis()
        val vorhandene=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+
            mapOf(Rohstoff.HOLZ to 2,Rohstoff.STAHL to 2)) else it },
            karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(kanten=listOf(KantenBelegung(
                KartenKante.zwischen(KartenEcke(0,0),KartenEcke(2,0)),erbautVon=mensch)))))
        assertEquals(2,requireNotNull(planen(vorhandene)).schienen.size)
        val blockiert=s.copy(konflikte=setOf(Konflikt(bot,mensch)),karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(
            kriegseinheiten=listOf(KriegsEinheitBelegung("blockade",KriegsEinheitTyp.KRIEGSSCHIFF,mensch,
                ort=KartenOrt.Kante(KartenKante.zwischen(hafen,KartenEcke(8,0)))))) ))
        assertNull(planen(blockiert))
    }

    @Test fun koordinatorVerbindetDenHafenUndImportiertDanachBisZumBau() {
        for(profil in BotProfil.entries) {
            val s=basis().let { grund ->
                val k=grund.karte!!
                val frei=k.gelaendefelder.first { KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke==3 }.position
                grund.copy(spieler=grund.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it },
                    karte=k.copy(belegung=k.belegung.copy(felder=k.gelaendefelder.filter { it.position!=frei }
                        .map { FeldBelegung(it.position,FeldAnlage.Geschaeftsbank) })))
            }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==bot && schritte++<60) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(mensch,sitzung.zustand.aktiverSpieler)
            assertEquals(3,sitzung.zustand.karte!!.belegung.kanten.size)
            assertTrue(KartenAuswertung.kannAussenhandelBetreiben(sitzung.zustand.karte!!,bot))
            assertEquals(s.karte!!.belegung.felder.size+1,sitzung.zustand.karte!!.belegung.felder.size)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_HAFEN profil=$profil schritte=$schritte angeschlossen=true gebaut=true")
        }
    }
}
