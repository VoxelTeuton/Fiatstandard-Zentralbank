package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class VerwaltungsAnleihe(val schuldiger: String, val laufzeit: Int, val faelligkeit: Int)

internal class VerwaltungsAnleihenIndex(private val runden: Map<String, List<IntArray>>) {
    fun anzahl(spieler: String, runde: Int): List<Int> = runden[spieler]?.map { faelligkeiten ->
        var links = 0
        var rechts = faelligkeiten.size
        while (links < rechts) {
            val mitte = links + (rechts - links) / 2
            if (faelligkeiten[mitte] < runde) links = mitte + 1 else rechts = mitte
        }
        faelligkeiten.size - links
    } ?: listOf(0, 0, 0)
}

internal suspend fun verwaltungsAnleihenIndex(anleihen: List<VerwaltungsAnleihe>): VerwaltungsAnleihenIndex {
    val kontext = currentCoroutineContext()
    val gruppen = linkedMapOf<String, List<MutableList<Int>>>()
    anleihen.forEach { anleihe ->
        kontext.ensureActive()
        val klasse = when (anleihe.laufzeit) { in 1..2 -> 0; in 3..6 -> 1; in 7..Int.MAX_VALUE -> 2; else -> return@forEach }
        gruppen.getOrPut(anleihe.schuldiger) { List(3) { ArrayList() } }[klasse] += anleihe.faelligkeit
    }
    return VerwaltungsAnleihenIndex(gruppen.mapValues { (_, klassen) -> klassen.map { runden ->
        kontext.ensureActive()
        runden.sorted().toIntArray()
    } })
}

@Composable
internal fun rememberVerwaltungsAnleihenIndex(anleihen: List<VerwaltungsAnleihe>): State<VerwaltungsAnleihenIndex?> {
    val schluessel = remember(anleihen) { Any() }
    return key(schluessel) {
        produceState<VerwaltungsAnleihenIndex?>(null) {
            value = withContext(Dispatchers.Default) { verwaltungsAnleihenIndex(anleihen) }
        }
    }
}
