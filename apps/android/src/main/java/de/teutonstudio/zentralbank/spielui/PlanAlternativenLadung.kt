package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenPlan
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

@Composable
internal fun rememberPlanAlternativen(
    plan: PhasenPlan,
    id: String?,
    laden: (String, (List<SpielAktion>) -> Unit) -> Unit,
): State<List<SpielAktion>?> {
    val aktuellerLader by rememberUpdatedState(laden)
    // Der Token vermeidet ein Hashing sämtlicher Planschritte als Compose-Gruppenschlüssel.
    val schluessel = remember(plan, id) { Any() }
    return key(schluessel) {
        produceState<List<SpielAktion>?>(null) {
            if (id != null && plan.eintraege.any { it.id == id }) {
                value = planAlternativenLaden(id, aktuellerLader)
            }
        }
    }
}

internal suspend fun planAlternativenLaden(
    id: String,
    laden: (String, (List<SpielAktion>) -> Unit) -> Unit,
): List<SpielAktion> = suspendCancellableCoroutine { fortsetzung ->
    val beantwortet = AtomicBoolean(false)
    laden(id) { alternativen ->
        if (fortsetzung.isActive && beantwortet.compareAndSet(false, true)) fortsetzung.resume(alternativen.toList())
    }
}
