package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class SzenarioVorkommenTest {
    @Test fun kompakteKartenHabenReproduzierbareVorkommenOhneGeaenderteStartmittel() {
        var bergbauGeprueft=0
        for(anzahl in 3..7) for(seed in listOf(42L,43L)) {
            val szenario=SzenarioKatalog.szenario("generiert-wirtschaft-$anzahl")
            val s=szenario.startzustand(seed)
            val k=requireNotNull(s.karte)
            assertEquals(KARTEN_FORMAT_VERSION_MIT_VORKOMMEN,k.formatVersion)
            assertEquals(k,szenario.startzustand(seed).karte)
            for((index,feld) in k.gelaendefelder.withIndex())
                assertEquals(GelaendeTyp.entries[Math.floorMod(seed+index,GelaendeTyp.entries.size.toLong()).toInt()],feld.gelaende)
            for(feld in k.gelaendefelder) when(feld.gelaende) {
                GelaendeTyp.GEBIRGE -> assertTrue(k.vorkommenAn(feld.position) in setOf(VorkommensArt.KOHLE,VorkommensArt.LEHM,VorkommensArt.EISENERZ))
                GelaendeTyp.WUESTE -> assertEquals(VorkommensArt.ROHOEL,k.vorkommenAn(feld.position))
                else -> assertNull(k.vorkommenAn(feld.position))
            }
            for(p in s.spieler) {
                assertEquals(Geld.mark(100),p.geldkonto)
                assertTrue(p.rohstoffe.values.all { it==6 })
                val hbf=k.belegung.ecken.single { it.besitzer==p.id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF }
                val berg=k.gelaendefelder.firstOrNull { it.gelaende==GelaendeTyp.GEBIRGE && it.position in angrenzendeFelder(hbf.position) }
                if(berg!=null) {
                    assertEquals(VorkommensArt.KOHLE,k.vorkommenAn(berg.position))
                    val probe=s.copy(rundenzähler=1,aktiverSpieler=p.id,
                        zugStatus=ZugStatus(1,p.id,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)))
                    StandardSpielEngine(false).anwenden(probe,SpielAktion.AnlageErrichten(p.id,berg.position,
                        FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))).getOrThrow()
                    bergbauGeprueft++
                }
            }
        }
        assertTrue(bergbauGeprueft>0)
        println("SZENARIO_VORKOMMEN karten=10 legaleKohleminen=$bergbauGeprueft")
    }
}
