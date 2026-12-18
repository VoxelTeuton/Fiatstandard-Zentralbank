package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotVersorgungsFlaecheTest {
    private val bot=SpielerId("bot")
    private val felder=angrenzendeFelder(KartenEcke(0,0))
    private val nahrung=felder[0]
    private val kohle=felder[2]
    private val alternativ=felder[3]
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=4)
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 2,Rohstoff.LEHM to 3))),
            rundenzähler=1,aktiverSpieler=bot,
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=4,id="letzte-versorgung",name="Letzte Versorgung",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,when(it) {
                    nahrung -> GelaendeTyp.EBENE
                    felder[1] -> GelaendeTyp.WALD
                    else -> GelaendeTyp.GEBIRGE
                }) },vorkommen=listOf(RohstoffVorkommen(kohle,VorkommensArt.KOHLE)),
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)))))
    }
    private fun brenner(feld: KartenFeld)=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))
    @Test fun verarbeiterBelegtTrotzGrossemVorratNichtDieLetzteNahrungsOderKohleflaeche() {
        val engine=StandardSpielEngine(false)
        for(profil in BotProfil.entries) {
            val basis=start(); val s=basis.copy(spieler=basis.spieler.map { it.copy(botProfil=profil) })
            for(feld in listOf(nahrung,kohle)) {
                assertTrue(engine.pruefe(s,brenner(feld)).isSuccess)
                assertNull(BotBauPlaner(s,s.spieler.first()).bewerten(brenner(feld)))
            }
            assertEquals(brenner(alternativ),BotStrategie().entscheiden(s,bot,listOf(brenner(nahrung),brenner(kohle),brenner(alternativ)))!!.aktion)
        }
    }
    @Test fun zweiteFreieGeeigneteFlaecheGibtDenBauplatzFrei() {
        val s=start(); val k=s.karte!!
        val zweite=felder[4]
        val stand=s.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map { if(it.position==zweite) it.copy(gelaende=GelaendeTyp.EBENE) else it }))
        assertNotNull(BotBauPlaner(stand,stand.spieler.first()).bewerten(brenner(nahrung)))
    }
    @Test fun bereitsBestehenderVersorgungsertragGibtDieLetzteFreieFlaecheFrei() {
        val s=start(); val k=s.karte!!; val farm=felder[4]
        val stand=s.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map { if(it.position==farm) it.copy(gelaende=GelaendeTyp.EBENE) else it },
            belegung=k.belegung.copy(felder=listOf(FeldBelegung(farm,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))))))
        assertNotNull(BotBauPlaner(stand,stand.spieler.first()).bewerten(brenner(nahrung)))
    }
    @Test fun benoetigteVersorgungsanlagenDuerfenDieGeschuetzteFlaecheNutzen() {
        val s=start(); val planer=BotBauPlaner(s,s.spieler.first())
        assertNotNull(planer.bewerten(SpielAktion.AnlageErrichten(bot,nahrung,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))))
        assertNotNull(planer.bewerten(SpielAktion.AnlageErrichten(bot,kohle,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))))
    }
    @Test fun einzigerGemeinsamerVersorgungsplatzErlaubtEineDerBenoetigtenQuellen() {
        val s=start(); val k=s.karte!!
        val stand=s.copy(karte=k.copy(formatVersion=3,vorkommen=emptyList(),belegung=k.belegung.copy(felder=k.landNachPosition.keys
            .filter { it!=nahrung }.map { FeldBelegung(it,FeldAnlage.Geschaeftsbank) })))
        val planer=BotBauPlaner(stand,stand.spieler.first())
        assertNotNull(planer.bewerten(SpielAktion.AnlageErrichten(bot,nahrung,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))))
        assertNotNull(planer.bewerten(SpielAktion.AnlageErrichten(bot,nahrung,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))))
        assertNull(planer.bewerten(brenner(nahrung)))
    }
    @Test fun nurAngeschlossenerBezahlbarerImportMitBekanntenPreisenErlaubtDieAlternative() {
        val s=start(); val k=s.karte!!
        val mitImport=s.copy(marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            spieler=s.spieler.map { it.copy(geldkonto=Geld.mark(100),rohstoffe=it.rohstoffe+(Rohstoff.SCHWEROEL to 30)) },
            karte=k.copy(belegung=k.belegung.copy(ecken=k.belegung.ecken+EckBelegung(KartenEcke(8,0),EckGebaeudeTyp.HAFEN,bot),
                kanten=(0..3).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0))) })))
        assertTrue(KartenAuswertung.kannAussenhandelBetreiben(mitImport.karte!!,bot))
        assertNotNull(BotBauPlaner(mitImport,mitImport.spieler.first()).bewerten(brenner(nahrung)))
        for(stand in listOf(mitImport.copy(marktpreise=mitImport.marktpreise-Rohstoff.KOHLE),
            mitImport.copy(spieler=mitImport.spieler.map { it.copy(geldkonto=Geld.NULL) }),
            mitImport.copy(karte=mitImport.karte!!.copy(belegung=mitImport.karte!!.belegung.copy(kanten=emptyList())))))
            assertNull(BotBauPlaner(stand,stand.spieler.first()).bewerten(brenner(nahrung)))
    }
}
