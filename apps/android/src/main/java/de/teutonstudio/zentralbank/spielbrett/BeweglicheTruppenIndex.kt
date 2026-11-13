package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
internal fun rememberBeweglicheTruppenNachZiel(
    ziele: Map<String, BauwerkHoverZiel>, beweglicheTruppen: Set<String>,
): Map<String, List<String>> = remember(ziele, beweglicheTruppen) {
    ziele.mapValues { (_, ziel) -> if (beweglicheTruppen.isEmpty()) emptyList() else ziel.objektIds.filter { it in beweglicheTruppen } }
}
