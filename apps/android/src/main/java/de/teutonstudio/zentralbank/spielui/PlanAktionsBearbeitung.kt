package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.Geld

private data class PlanFeld(val name: String, val wert: String)

/** Mengen und Beträge lassen sich auch dann korrigieren, wenn der Folgezustand ungültig ist. */
@Composable
internal fun PlanAktionsBearbeitung(aktion: SpielAktion, beiUebernehmen: (SpielAktion) -> Unit) {
    val definition = when (aktion) {
        is SpielAktion.RohstoffHandeln -> listOf(PlanFeld("Menge", "${aktion.menge}"), PlanFeld("Gesamtpreis in Mark", aktion.preis.eingabe()))
        is SpielAktion.MitAuslandHandeln -> listOf(PlanFeld("Menge", "${aktion.menge}"))
        is SpielAktion.VerarbeitungAusfuehren -> listOf(PlanFeld("Durchläufe", "${aktion.laeufe}"))
        is SpielAktion.AnleiheEmittieren -> listOf(PlanFeld("Nennwert in Mark", aktion.nennwert.eingabe()),
            PlanFeld("Zins in Basispunkten", "${aktion.zinsBasispunkte}"), PlanFeld("Laufzeit in Runden", "${aktion.laufzeitRunden}"))
        is SpielAktion.AnleiheFreiwilligZurueckkaufen -> listOf(PlanFeld("Preis in Mark", aktion.preis.eingabe()))
        is SpielAktion.AnleiheAufstocken -> listOf(PlanFeld("Neuer Nennwert in Mark", aktion.neuerNennwert.eingabe()),
            PlanFeld("Zins in Basispunkten", "${aktion.zinsBasispunkte}"), PlanFeld("Laufzeit in Runden", "${aktion.laufzeitRunden}"))
        is SpielAktion.RessourcenUebertragen -> listOf(PlanFeld("Geld in Mark", aktion.geld.eingabe())) +
            aktion.rohstoffe.map { PlanFeld(it.key.name.lowercase(), it.value.toString()) }
        is SpielAktion.WarenkorbAendern -> aktion.warenkorb.map { PlanFeld(it.key.name.lowercase(), it.value.toString()) }
        else -> emptyList()
    }
    if (definition.isEmpty()) return
    var werte by rememberSaveable(aktion) { mutableStateOf(definition.map { it.wert }) }
    val ersatz = runCatching {
        fun zahl(index: Int) = werte[index].toInt().also { require(it >= 0) }
        fun menge(index: Int) = zahl(index).also { require(it > 0) }
        fun geld(index: Int) = geldEingabe(werte[index])
        when (aktion) {
            is SpielAktion.RohstoffHandeln -> aktion.copy(menge = menge(0), preis = geld(1))
            is SpielAktion.MitAuslandHandeln -> aktion.copy(menge = menge(0), preis =
                Geld.cent((aktion.preis.centWert * menge(0).toBigInteger()).divide(aktion.menge.toBigInteger())))
            is SpielAktion.VerarbeitungAusfuehren -> aktion.copy(laeufe = menge(0))
            is SpielAktion.AnleiheEmittieren -> aktion.copy(nennwert = geld(0), zinsBasispunkte = zahl(1), laufzeitRunden = menge(2),
                erloes = if (aktion.erloes == aktion.nennwert) geld(0) else aktion.erloes)
            is SpielAktion.AnleiheFreiwilligZurueckkaufen -> aktion.copy(preis = geld(0))
            is SpielAktion.AnleiheAufstocken -> aktion.copy(neuerNennwert = geld(0), zinsBasispunkte = zahl(1), laufzeitRunden = menge(2))
            is SpielAktion.RessourcenUebertragen -> aktion.copy(geld = geld(0), rohstoffe =
                aktion.rohstoffe.keys.mapIndexed { index, rohstoff -> rohstoff to zahl(index + 1) }.toMap())
            is SpielAktion.WarenkorbAendern -> aktion.copy(warenkorb =
                aktion.warenkorb.keys.mapIndexed { index, rohstoff -> rohstoff to zahl(index) }.toMap())
            else -> aktion
        }
    }.getOrNull()
    Column {
        definition.forEachIndexed { index, feld ->
            OutlinedTextField(value = werte[index], onValueChange = { neu ->
                werte = werte.mapIndexed { i, alt -> if (i == index) neu else alt }
            }, label = { Text(feld.name) }, singleLine = true)
        }
        Button(enabled = ersatz != null, onClick = { ersatz?.let(beiUebernehmen) }) { Text("Änderung übernehmen") }
        Text("Abhängige Schritte werden anschließend erneut geprüft.")
    }
}

internal fun Geld.eingabe(): String = centWert.toBigDecimal().movePointLeft(2).toPlainString()
internal fun geldEingabe(text: String): Geld = Geld.cent(text.trim().replace(',', '.')
    .toBigDecimal().movePointRight(2).toBigIntegerExact()).also { require(it >= Geld.NULL) }
