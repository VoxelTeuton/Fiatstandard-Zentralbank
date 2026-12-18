package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.daten.karten.KartenEintrag
import de.teutonstudio.zentralbank.daten.karten.KartenQuelle
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenKatalog
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KartenvorlagenListeTest {
    @Test
    fun jedeFamilieErzeugtEinenOrdnerUndEigeneKopienBleibenSeparat() {
        val vorlagen = KartenKatalog.familien.flatMap { familie ->
            familie.aufloesungen.mapIndexed { index, stufe ->
                KartenEintrag(KartenVorlage(id = stufe.vorlagenId, name = stufe.titel,
                    hexagon = KartenHexagon(radius = index + 1)), KartenQuelle.VORLAGE)
            }
        }
        val eigene = KartenEintrag(KartenVorlage(id = "eigene-europa-kopie", name = "Europa Kopie"),
            KartenQuelle.EIGENE_KARTE)
        val ordner = gruppiereKartenvorlagen((vorlagen + eigene).reversed())
        assertEquals(
            listOf("Globus", "Amerikanischer Doppelkontinent", "Eurasisch-afrikanischer Doppelkontinent",
                "Westeros", "Europa Kopie"),
            ordner.map { it.titel },
        )
        assertEquals(listOf(5, 5, 5, 5, 1), ordner.map { it.eintraege.size })
        ordner.filter { it.familie != null }.forEach { gruppe ->
            assertEquals(listOf(1, 2, 3, 4, 5), gruppe.eintraege.map { it.vorlage.hexagon.radius })
        }
        assertNull(ordner.last().familie)
    }
}
