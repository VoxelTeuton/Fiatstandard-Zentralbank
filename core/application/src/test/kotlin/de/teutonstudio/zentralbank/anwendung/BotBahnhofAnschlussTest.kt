package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotBahnhofAnschlussTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val bahnhof=KartenEcke(8,0)
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        val feld=angrenzendeFelder(bahnhof).first { it.ecken().any { e -> e.x>8 } }
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 2,Rohstoff.STAHL to 2,Rohstoff.NAHRUNG to 20,Rohstoff.KOHLE to 20)),Spieler(mensch,"Mensch")),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="bahnhofanschluss",name="Bahnhofanschluss",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(bahnhof,EckGebaeudeTyp.BAHNHOF,bot)),
                    kanten=(0..1).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0)),erbautVon=mensch) },
                    felder=listOf(FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))))))
    }
    private fun projekt(s: SpielZustand)=BotBauPlaner(s,s.spieler.first()).schienenProjekt(BotAktionsAuswahl.erlaubteAktionen(s,bot))
    @Test fun vorhandenerBahnhofWirdOhneNeueBahnhofkostenMitZweiSchienenAngeschlossen() {
        val s=start()
        assertEquals(0,KartenAuswertung.abbauErtrag(s.karte!!,bot).getOrDefault(Rohstoff.KOHLE,0))
        val plan=requireNotNull(projekt(s))
        assertTrue(plan.second.second,plan.second.second.contains("2 neue Schienen"))
        var probe=engine.anwenden(s,plan.first).getOrThrow().zustand
        val zweite=requireNotNull(projekt(probe))
        probe=engine.anwenden(probe,zweite.first).getOrThrow().zustand
        assertEquals(1,KartenAuswertung.abbauErtrag(probe.karte!!,bot)[Rohstoff.KOHLE])
        assertEquals(0,probe.spieler.first().rohstoffe.getOrDefault(Rohstoff.BRETTER,0))
        assertEquals(0,probe.spieler.first().rohstoffe.getOrDefault(Rohstoff.STAHL,0))
        assertEquals(2,probe.karte!!.belegung.ecken.size)
        assertEquals(2,s.karte!!.belegung.kanten.size)
        assertNull(projekt(probe))
    }
    @Test fun botPlantDieBrueckeMitZufahrtUndBehaeltSieBeimLaden() {
        val stand = start()
        val karte = requireNotNull(stand.karte)
        val bruecke = KartenKante.zwischen(KartenEcke(4, 0), KartenEcke(6, 0))
        val wasser = angrenzendeFelder(bruecke)
        val bucht = stand.copy(karte = karte.copy(gelaendefelder = karte.gelaendefelder.filterNot { it.position in wasser }))
        val sitzung = SpielSitzung(bucht)
        repeat(2) {
            val plan = requireNotNull(projekt(sitzung.zustand))
            sitzung.aktionAnwenden(plan.first).getOrThrow()
        }
        val geladen = requireNotNull(sitzung.alsGespeichertesSpiel(1).sitzung().zustand.karte)
        assertTrue(bruecke in geladen.belegung.kantenNachPosition)
        assertEquals(1, KartenAuswertung.abbauErtrag(geladen, bot)[Rohstoff.KOHLE])
    }

    @Test fun unvollstaendigesBudgetFehlenderErtragOderOffeneVersorgungVerhindernDasProjekt() {
        val s=start()
        for((bretter,stahl,nahrung) in listOf(Triple(1,2,20),Triple(2,1,20),Triple(2,2,0))) {
            val knapp=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+
                mapOf(Rohstoff.BRETTER to bretter,Rohstoff.STAHL to stahl,Rohstoff.NAHRUNG to nahrung)) else it })
            assertNull(projekt(knapp))
        }
        val k=s.karte!!
        for(felder in listOf(emptyList(),k.belegung.felder.map { it.copy(zustand=AnlagenZustand.ZERSTOERT) }))
            assertNull(projekt(s.copy(karte=k.copy(belegung=k.belegung.copy(felder=felder)))))
    }
    @Test fun alleProfileSchliessenDenStandortImKoordinatorAnUndVersorgenIhnDanach() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==bot && schritte++<30) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(mensch,sitzung.zustand.aktiverSpieler)
            assertEquals(4,sitzung.zustand.karte!!.belegung.kanten.size)
            for(a in listOf(SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),SpielAktion.ZugBeenden,
                SpielAktion.ProzugBeginnen(3),SpielAktion.VerwaltungsstandortVersorgen(3,KartenEcke(0,0)),
                SpielAktion.VerwaltungsstandortVersorgen(3,bahnhof),SpielAktion.ProzugAbschliessen(3)))
                sitzung.aktionAnwenden(a).getOrThrow()
            assertEquals(17,sitzung.zustand.spieler.first().rohstoffe[Rohstoff.KOHLE])
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_BAHNHOF profil=$profil schritte=$schritte kohle=17 angeschlossen=true")
        }
    }
}
