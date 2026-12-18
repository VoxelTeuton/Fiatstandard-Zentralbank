package de.teutonstudio.zentralbank.fachlogik.modell

import java.util.Base64

/** Eingabeformat neuer Freigaben. Bereits gespeicherte Verträge werden nicht neu bewertet. */
object Unterschrift {
    const val PRAEFIX = "stift1:"

    fun gueltig(text: String): Boolean {
        val wert = text.trim()
        if (wert.startsWith(PRAEFIX)) return striche(wert) != null
        return wert.length in 1..24 && wert.none { it.isISOControl() || it.category == CharCategory.FORMAT }
    }

    /** 0..254 je Koordinate, 255 trennt zwei Striche. */
    fun striche(text: String): List<List<Pair<Int, Int>>>? {
        if (!text.startsWith(PRAEFIX) || text.length > 2048) return null
        val daten = runCatching { Base64.getDecoder().decode(text.removePrefix(PRAEFIX)) }.getOrNull() ?: return null
        val striche = mutableListOf<List<Pair<Int, Int>>>()
        var punkte = mutableListOf<Pair<Int, Int>>()
        var i = 0
        while (i < daten.size) {
            val x = daten[i++].toInt() and 255
            if (x == 255) {
                if (punkte.size < 2 || striche.size >= 80) return null
                striche += punkte
                punkte = mutableListOf()
            } else {
                if (i == daten.size) return null
                val y = daten[i++].toInt() and 255
                if (y == 255) return null
                punkte += x to y
            }
        }
        return striche.takeIf { it.isNotEmpty() && punkte.isEmpty() }
    }
}
