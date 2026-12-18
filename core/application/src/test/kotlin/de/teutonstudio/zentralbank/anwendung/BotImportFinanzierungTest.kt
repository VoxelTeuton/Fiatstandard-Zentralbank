package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotImportFinanzierungTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=5)
        val felder=hex.felder().filter { it.ecken().all { e -> e.x<=6 } }
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 1,Rohstoff.KOHLE to 8,Rohstoff.SCHWEROEL to 2,
                Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2)),Spieler(mensch,"Andere")),
            rundenzähler=1,aktiverSpieler=bot,auslandskonto=Geld.mark(1000),
            zugStatus=ZugStatus(1,bot,ZugPhase.Prozug),marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=Spielkarte(formatVersion=4,id="importfinanzierung",name="Importfinanzierung",hexagon=hex,
                gelaendefelder=felder.map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAFEN,bot)),
                    kanten=(0..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke(it*2+2,0))) },
                    felder=felder.map { FeldBelegung(it,FeldAnlage.Geschaeftsbank) })))
        return engine.anwenden(s,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
    }
    @Test fun echteExporteFinanzierenAktuelleImporteOhneOffenePflichtenZuVerkaufen() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val reserve=BotStrategie().reserve(s,bot)
            assertEquals(4,reserve[Rohstoff.KOHLE])
            assertEquals(1,reserve[Rohstoff.SCHWEROEL])
            assertEquals(4,reserve[Rohstoff.NAHRUNG])
            assertEquals(0,reserve.getOrDefault(Rohstoff.BRETTER,0))
            val sitzung=SpielSitzung(s); val gewaehlt=mutableListOf<SpielAktion>(); val strategie=BotStrategie()
            val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
                strategie.entscheiden(stand,id,aktionen,ausgeschlossen)?.also { gewaehlt+=it.aktion }
            })
            var schritte=0
            while(sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && schritte++<40) {
                val ok=bots.schritt(); assertTrue(sitzung.botFortschritt.meldung,ok)
            }
            assertEquals(ZugPhase.Epizug,sitzung.zustand.zugStatus!!.phase)
            assertTrue(gewaehlt.filterIsInstance<SpielAktion.MitAuslandHandeln>().any { it.art==AussenhandelsArt.EXPORT })
            assertEquals(3,gewaehlt.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.art==AussenhandelsArt.IMPORT }.sumOf { it.menge })
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        }
    }
    @Test fun genugGeldUnbekannteImportpreiseOderFehlenderHafenErhaltenDieZukunftsreserve() {
        val s=start()
        val genugGeld=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.mark(100)) else it })
        val keinPreis=s.copy(marktpreise=s.marktpreise-Rohstoff.NAHRUNG)
        val k=s.karte!!
        val ohneHafen=s.copy(karte=k.copy(belegung=k.belegung.copy(ecken=k.belegung.ecken.filter { it.typ!=EckGebaeudeTyp.HAFEN })))
        for(stand in listOf(genugGeld,keinPreis,ohneHafen)) {
            val reserve=BotStrategie().reserve(stand,bot)
            assertEquals(3,reserve.getOrDefault(Rohstoff.BRETTER,0))
            assertEquals(if (stand === ohneHafen) 7 else 8,reserve[Rohstoff.KOHLE])
            assertTrue(reserve.getOrDefault(Rohstoff.NAHRUNG,0)>4)
        }
    }
}
