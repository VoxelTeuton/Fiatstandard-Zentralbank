package de.teutonstudio.zentralbank.fachlogik.generierung

import de.teutonstudio.zentralbank.fachlogik.modell.VorkommensArt
import org.junit.Assert.assertTrue
import org.junit.Test

class KartenRessourcenTest {
    @Test
    fun alleEuropakartenSindSpielbarUndEnthaltenJedeProduktionsgrundlage() {
        KartenRessourcen.vorlagenDateien.filter { it.startsWith("europa-") }.forEach { datei ->
            val vorlage = KartenRessourcen.vorlage(datei)
            val qualitaet = KartenQualitaetsPruefung.pruefe(vorlage)
            assertTrue("$datei: ${qualitaet.hinweise}", qualitaet.spielbar)
            assertTrue(
                "$datei besitzt nicht alle Vorkommen",
                VorkommensArt.entries.all { art -> vorlage.vorkommen.any { it.art == art } },
            )
        }
    }
}
