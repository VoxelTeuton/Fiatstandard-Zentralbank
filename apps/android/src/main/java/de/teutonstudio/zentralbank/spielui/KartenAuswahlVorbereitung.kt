package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3DModell
import de.teutonstudio.zentralbank.spielbrett.mitKartenAuswahl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class KartenAuswahlQuelle(val basis: Spielbrett3DModell?, val ort: KartenOrt?) {
    override fun equals(other: Any?): Boolean = other is KartenAuswahlQuelle && basis === other.basis && ort == other.ort
    override fun hashCode(): Int = System.identityHashCode(basis) * 31 + (ort?.hashCode() ?: 0)
}

internal class VorbereiteteKartenAuswahl(val quelle: KartenAuswahlQuelle, val modell: Spielbrett3DModell?)

internal suspend fun bereiteKartenAuswahlVor(quelle: KartenAuswahlQuelle): VorbereiteteKartenAuswahl =
    withContext(Dispatchers.Default) {
        ensureActive()
        val modell = quelle.basis?.mitKartenAuswahl(quelle.ort)
        ensureActive()
        VorbereiteteKartenAuswahl(quelle, modell)
    }

/** Bei neuer Auswahl oder neuer Basis sofort das aktuelle Grundmodell zeigen.
 * Ein altes Auswahlmodell darf weder eine alte Karte noch einen alten Ort einblenden. */
@Composable
internal fun rememberKartenAuswahlModell(quelle: KartenAuswahlQuelle): Spielbrett3DModell? {
    val ergebnis = remember { mutableStateOf<VorbereiteteKartenAuswahl?>(null, referentialEqualityPolicy()) }
    LaunchedEffect(quelle) {
        ergebnis.value = if (quelle.basis == null || quelle.ort == null) null else bereiteKartenAuswahlVor(quelle)
    }
    return if (quelle.ort == null) quelle.basis
        else ergebnis.value?.takeIf { it.quelle == quelle }?.modell ?: quelle.basis
}
