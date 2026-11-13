package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

private val regelwerkRenderSperre = Mutex()

/** Native Renderarbeit ist blockierend; wartende veraltete Aufträge bleiben dagegen abbrechbar. */
internal suspend fun <T> regelwerkBildRendern(rendern: () -> T): T = withContext(Dispatchers.IO) {
    regelwerkRenderSperre.withLock {
        coroutineContext.ensureActive()
        rendern()
    }
}

@Composable
internal fun <T> rememberRegelwerkBild(
    datei: File,
    seite: Int,
    breite: Int,
    rendern: (File, Int, Int) -> T,
): State<Result<T>?> {
    val aktuellerRenderer by rememberUpdatedState(rendern)
    return key(datei, seite, breite) {
        produceState<Result<T>?>(null) {
            value = try { Result.success(regelwerkBildRendern { aktuellerRenderer(datei, seite, breite) }) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Result.failure(e) }
        }
    }
}
