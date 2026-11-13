package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import de.teutonstudio.zentralbank.datenbank.SpielerAblaufEintrag
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel

internal data class SpielerAblaufSachfilter(
    val eintraege: List<SpielerAblaufEintrag>,
    val maximaleRunde: Int?,
)

internal data class SpielerAblaufFilterung(
    val eintraege: List<SpielerAblaufEintrag>,
    val rundenGruppen: Map<Int, List<SpielerAblaufEintrag>>,
    val minRundenSaldo: Zahlungsmittel,
)

internal fun spielerAblaufSachfilter(
    ablauf: List<SpielerAblaufEintrag>,
    geschaeftspartner: String?,
    rohstoff: String?,
): SpielerAblaufSachfilter {
    val eintraege = ArrayList<SpielerAblaufEintrag>()
    var maximaleRunde: Int? = null
    for (eintrag in ablauf) {
        if ((geschaeftspartner == null || eintrag.geschaeftspartner == geschaeftspartner) &&
            (rohstoff == null || eintrag.rohstoffOderVorgang == rohstoff)) {
            eintraege += eintrag
            maximaleRunde = maximaleRunde?.let { maxOf(it, eintrag.runde) } ?: eintrag.runde
        }
    }
    return SpielerAblaufSachfilter(eintraege, maximaleRunde)
}

internal fun spielerAblaufRundenfilter(sachfilter: SpielerAblaufSachfilter, minRunde: Int): SpielerAblaufFilterung {
    val eintraege = ArrayList<SpielerAblaufEintrag>()
    val gruppen = linkedMapOf<Int, MutableList<SpielerAblaufEintrag>>()
    var saldo = Zahlungsmittel()
    for (eintrag in sachfilter.eintraege) {
        if (eintrag.runde <= minRunde) saldo += eintrag.preis
        if (if (minRunde == 0) eintrag.runde >= 0 else eintrag.runde > minRunde) {
            eintraege += eintrag
            gruppen.getOrPut(eintrag.runde) { ArrayList() } += eintrag
        }
    }
    if (minRunde > 0 && sachfilter.maximaleRunde != null && minRunde <= sachfilter.maximaleRunde) {
        gruppen.putIfAbsent(minRunde, ArrayList())
    }
    return SpielerAblaufFilterung(eintraege, gruppen.toSortedMap(reverseOrder()), saldo)
}

@Composable
internal fun rememberSpielerAblaufFilterung(
    ablauf: List<SpielerAblaufEintrag>,
    geschaeftspartner: String?,
    rohstoff: String?,
    minRunde: Int,
): SpielerAblaufFilterung {
    val sachfilter = remember(ablauf, geschaeftspartner, rohstoff) {
        spielerAblaufSachfilter(ablauf, geschaeftspartner, rohstoff)
    }
    return remember(sachfilter, minRunde) { spielerAblaufRundenfilter(sachfilter, minRunde) }
}
