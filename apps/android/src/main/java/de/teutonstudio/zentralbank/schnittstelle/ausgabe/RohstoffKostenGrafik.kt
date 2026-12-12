package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoff
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

/** Shared conversion for cost cards still using the legacy resource enum. */
fun Map<Rohstoffe, Int>.alsDomainRohstoffKosten(): Map<Rohstoff, Int> =
    mapKeys { (rohstoff, _) -> rohstoff.zuRohstoff() }

internal fun rohstoffKostenModelle(kosten: Map<Rohstoff, Int>): List<Rohstoff> = buildList {
    Rohstoff.entries.forEach { rohstoff ->
        repeat((kosten[rohstoff] ?: 0).coerceAtLeast(0)) { add(rohstoff) }
    }
}

private fun Rohstoff.kostenName(): String = when (this) {
    Rohstoff.ROHOEL -> "Rohöl"
    Rohstoff.SCHWEROEL -> "Schweröl"
    else -> name.lowercase().replaceFirstChar { it.uppercase() }
}

/** One rendered model per unit; rows wrap instead of hiding quantities. */
@Composable
fun RohstoffKostenGrafik(kosten: Map<Rohstoff, Int>, modifier: Modifier = Modifier, iconGroesse: Dp = 28.dp) {
    val modelle = remember(kosten) { rohstoffKostenModelle(kosten) }
    if (modelle.isEmpty()) return
    val beschreibung = remember(kosten) {
        "Rohstoffkosten: " + Rohstoff.entries.filter { (kosten[it] ?: 0) > 0 }
            .joinToString { "${kosten.getValue(it)} × ${it.kostenName()}" }
    }
    FlowRow(
        modifier = modifier.semantics { contentDescription = beschreibung },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        modelle.forEach { rohstoff ->
            Image(
                painter = rememberSpielIcon(rohstoff.rohstoffIconPfad(), iconGroesse),
                contentDescription = null,
                modifier = Modifier.size(iconGroesse),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
