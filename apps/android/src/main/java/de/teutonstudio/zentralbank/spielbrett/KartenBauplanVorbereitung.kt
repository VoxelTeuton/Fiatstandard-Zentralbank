package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import de.teutonstudio.zentralbank.daten.zuordnung.bauimporte
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal interface BauplanAuftrag {
    val kosten: Map<Rohstoff, Int>
    val ereignis: SpielEreignis
}

internal class BauplanQuelle(val zustand: SpielZustand, val auftraege: List<BauplanAuftrag>) {
    override fun equals(other: Any?): Boolean = other is BauplanQuelle && zustand === other.zustand && auftraege === other.auftraege
    override fun hashCode(): Int = System.identityHashCode(zustand) * 31 + System.identityHashCode(auftraege)
}

internal class GepruefterBauplan(
    val quelle: BauplanQuelle,
    val projektion: Result<SpielZustand>,
    val kosten: Map<Rohstoff, Int>,
    val fehlende: Map<Rohstoff, Int>,
    val lager: Result<SpielZustand>,
    val finanziert: Result<SpielZustand>,
    val einkauf: Result<List<SpielEreignis.AuslandsHandel>>,
) {
    fun istAktuell(aktuell: BauplanQuelle): Boolean = quelle == aktuell
}

private inline fun <T> baupruefung(block: () -> T): Result<T> = runCatching(block).onFailure {
    if (it is CancellationException) throw it
}

internal fun projiziereBauauftraege(zustand: SpielZustand, auftraege: List<BauplanAuftrag>,
    abbruchPruefen: () -> Unit = {}): Result<SpielZustand> = baupruefung {
    auftraege.fold(zustand) { aktuell, auftrag ->
        abbruchPruefen()
        val aufgefuellt = aktuell.mitZusaetzlichenRohstoffen(fehlendeBauRohstoffe(aktuell, auftrag.kosten))
        SpielRegelwerk.wendeAn(aufgefuellt, auftrag.ereignis).getOrThrow()
    }
}

internal fun pruefeBauereignisse(zustand: SpielZustand, ereignisse: List<SpielEreignis>,
    abbruchPruefen: () -> Unit = {}): Result<SpielZustand> = baupruefung {
    ereignisse.fold(zustand) { aktuell, ereignis ->
        abbruchPruefen()
        SpielRegelwerk.wendeAn(aktuell, ereignis).getOrThrow()
    }
}

private fun berechneBauplan(quelle: BauplanQuelle, vorher: GepruefterBauplan? = null, abbruchPruefen: () -> Unit): GepruefterBauplan {
    abbruchPruefen()
    val kosten = summiereRohstoffKosten(quelle.auftraege.map { abbruchPruefen(); it.kosten })
    val fehlende = fehlendeBauRohstoffe(quelle.zustand, kosten)
    // Beim Verlängern einer Strecke nur die neu angehängten Aufträge prüfen.
    val prefix = vorher?.takeIf { alt ->
        alt.quelle.zustand === quelle.zustand && alt.quelle.auftraege.size <= quelle.auftraege.size &&
            alt.quelle.auftraege.indices.all { alt.quelle.auftraege[it] === quelle.auftraege[it] }
    }
    val start = prefix?.projektion?.getOrNull()
    val rest = if (start == null) quelle.auftraege else quelle.auftraege.drop(prefix.quelle.auftraege.size)
    val projektion = projiziereBauauftraege(start ?: quelle.zustand, rest, abbruchPruefen)
    abbruchPruefen()
    val ereignisse = quelle.auftraege.map { abbruchPruefen(); it.ereignis }
    val lager = if (fehlende.isEmpty() && (prefix == null || prefix.fehlende.isEmpty())) projektion else pruefeBauereignisse(quelle.zustand, ereignisse, abbruchPruefen)
    abbruchPruefen()
    val finanziert = if (fehlende.isEmpty()) lager else
        pruefeBauereignisse(quelle.zustand.mitZusaetzlichenRohstoffen(fehlende), ereignisse, abbruchPruefen)
    abbruchPruefen()
    val einkauf = baupruefung {
        val importe = bauimporte(quelle.zustand, fehlende)
        if (importe.isNotEmpty()) pruefeBauereignisse(quelle.zustand, importe + ereignisse, abbruchPruefen).getOrThrow()
        importe
    }
    return GepruefterBauplan(quelle, projektion, kosten, fehlende, lager, finanziert, einkauf)
}

internal suspend fun bereiteBauplanVor(quelle: BauplanQuelle): GepruefterBauplan = withContext(Dispatchers.Default) {
    berechneBauplan(quelle) { ensureActive() }
}

@Composable
internal fun rememberBauplanPruefung(quelle: BauplanQuelle): GepruefterBauplan? {
    // Ein leerer Plan führt keine Regeln aus und kann sofort bereitstehen.
    val leer = remember(quelle) { if (quelle.auftraege.isEmpty()) berechneBauplan(quelle) {} else null }
    val ergebnis = remember { mutableStateOf<GepruefterBauplan?>(null, referentialEqualityPolicy()) }
    LaunchedEffect(quelle) {
        val vorher = ergebnis.value
        ergebnis.value = leer ?: withContext(Dispatchers.Default) {
            berechneBauplan(quelle, vorher) { ensureActive() }
        }
    }
    return leer ?: ergebnis.value
}
