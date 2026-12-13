package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase

object ZugAuswertung {
    fun naechsterSpieler(zustand: SpielZustand, nach: SpielerId? = zustand.aktiverSpieler): Spieler? {
        val sitz = zustand.spieler.indexOfFirst { it.id == nach }
        if (sitz < 0) return null
        return (1..zustand.spieler.size).asSequence()
            .map { zustand.spieler[(sitz + it) % zustand.spieler.size] }
            .firstOrNull { it.id !in zustand.ausgeschiedeneSpieler }
    }

    fun kannProzugAbschliessen(zustand: SpielZustand): Boolean =
        ProzugAuswertung.plan(zustand, mitVarianten = false)?.kannErfolgreichAbschliessen == true

    fun kannZugBeenden(zustand: SpielZustand): Boolean =
        zustand.zugStatus?.let { zug ->
            zug.phase == ZugPhase.Epizug && zug.prozug.erfolgreichAbgeschlossen &&
                WaffenstillstandsAuswertung.offeneAngebote(zustand).isEmpty()
        } == true
}
