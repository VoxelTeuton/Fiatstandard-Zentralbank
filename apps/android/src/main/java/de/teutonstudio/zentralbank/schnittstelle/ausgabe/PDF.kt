package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

@Serializable
data class RegelwerkZiel(val seite: Int, val hoehe: Float)

@Serializable
data class RegelwerkEintrag(val kennung: String, val titel: String, val seite: Int, val hoehe: Float)

@Serializable
data class RegelwerkVerweis(val links: Float, val oben: Float, val breite: Float, val hoehe: Float, val ziel: RegelwerkZiel)

@Serializable
data class RegelwerkSeite(val verhaeltnis: Float, val verweise: List<RegelwerkVerweis>)

@Serializable
data class RegelwerkVerzeichnis(val pruefsumme: String, val abschnitte: List<RegelwerkEintrag>, val seiten: List<RegelwerkSeite>)

private data class RegelwerkDatei(val datei: File, val verzeichnis: RegelwerkVerzeichnis)

private fun pruefsumme(bytes: ByteArray) = MessageDigest.getInstance("SHA-256")
    .digest(bytes).joinToString("") { "%02x".format(it) }

private fun ladeRegelwerk(context: Context): RegelwerkDatei {
    val verzeichnis = context.resources.openRawResource(R.raw.handbuch_abschnitte).bufferedReader().use {
        Json.decodeFromString<RegelwerkVerzeichnis>(it.readText())
    }
    val bytes = context.resources.openRawResource(R.raw.handbuch).use { it.readBytes() }
    check(pruefsumme(bytes) == verzeichnis.pruefsumme) { "Dokument und Verzeichnis passen nicht zusammen." }
    // Neue Fassungen überschreiben keine bereits geöffneten Dateien.
    val datei = File(context.cacheDir, "regelwerk-${verzeichnis.pruefsumme}.pdf")
    synchronized(RegelwerkVerzeichnis::class.java) {
        if (!datei.isFile || pruefsumme(datei.readBytes()) != verzeichnis.pruefsumme) {
            val zwischen = File.createTempFile("regelwerk-", ".pdf", context.cacheDir)
            try {
                zwischen.writeBytes(bytes)
                check(zwischen.renameTo(datei)) { "Das Dokument konnte nicht bereitgestellt werden." }
            } finally {
                zwischen.delete()
            }
        }
    }
    return RegelwerkDatei(datei, verzeichnis)
}

/** Öffentliche PdfRenderer-Schnittstelle, auch auf der Mindestversion der Anwendung.
 * Querverweise und Sprungziele stammen aus genau demselben gesetzten PDF. */
@Composable
fun RegelwerkPdf(kennung: String, modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current) {
        Text("Verfassung des Lebensraums", modifier)
        return
    }
    val context = LocalContext.current
    var versuch by remember { mutableIntStateOf(0) }
    val ergebnis by produceState<Result<RegelwerkDatei>?>(null, context, versuch) {
        value = null
        value = withContext(Dispatchers.IO) {
            try { Result.success(ladeRegelwerk(context)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Result.failure(e) }
        }
    }
    val geladen = ergebnis?.getOrNull()
    if (geladen != null) {
        key(geladen.verzeichnis.pruefsumme, kennung) { RegelwerkLesen(geladen, kennung, modifier) }
    } else {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (ergebnis == null) CircularProgressIndicator()
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Das Regelwerk konnte nicht geöffnet werden.")
                TextButton(onClick = { versuch++ }) { Text("Erneut versuchen") }
            }
        }
    }
}

@Composable
private fun RegelwerkLesen(dokument: RegelwerkDatei, kennung: String, modifier: Modifier) {
    val index = dokument.verzeichnis
    val start = index.abschnitte.firstOrNull { it.kennung == kennung } ?: index.abschnitte.first()
    var seite by rememberSaveable { mutableIntStateOf(start.seite) }
    var sprungHoehe by rememberSaveable { mutableFloatStateOf(start.hoehe) }
    var sprungOffen by rememberSaveable { mutableStateOf(true) }
    var vergroesserung by rememberSaveable { mutableFloatStateOf(1f) }
    var inhaltOffen by rememberSaveable { mutableStateOf(false) }
    val senkrecht = rememberScrollState()
    val waagerecht = rememberScrollState()
    val springen: (RegelwerkZiel) -> Unit = { ziel ->
        seite = ziel.seite.coerceIn(index.seiten.indices)
        sprungHoehe = ziel.hoehe
        sprungOffen = true
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { inhaltOffen = true }) { Text("Inhalt") }
            TextButton(onClick = { vergroesserung = (vergroesserung - .5f).coerceAtLeast(1f) }, enabled = vergroesserung > 1f) { Text("−", Modifier.semantics { contentDescription = "Verkleinern" }) }
            Text("${(vergroesserung * 100).roundToInt()} %")
            TextButton(onClick = { vergroesserung = (vergroesserung + .5f).coerceAtMost(3f) }, enabled = vergroesserung < 3f) { Text("+", Modifier.semantics { contentDescription = "Vergrößern" }) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val breite = maxWidth * vergroesserung
            val hoehe = breite * index.seiten[seite].verhaeltnis
            val density = LocalDensity.current
            val bildbreite = with(density) { breite.roundToPx() }.coerceIn(1, 2200)
            val bildhoehe = with(density) { hoehe.roundToPx() }
            val aktuelleSeite = seite
            val bild by produceState<Result<Bitmap>?>(null, dokument.datei, aktuelleSeite, bildbreite) {
                value = null
                value = withContext(Dispatchers.IO) {
                    try {
                        val bitmap = ParcelFileDescriptor.open(dokument.datei, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                            PdfRenderer(fd).use { renderer ->
                                renderer.openPage(aktuelleSeite).use { page ->
                                    Bitmap.createBitmap(bildbreite, (bildbreite * page.height.toFloat() / page.width).roundToInt(), Bitmap.Config.ARGB_8888).also {
                                        it.eraseColor(Color.WHITE)
                                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    }
                                }
                            }
                        }
                        Result.success(bitmap)
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Result.failure(e) }
                }
            }
            LaunchedEffect(sprungOffen, aktuelleSeite, bild?.getOrNull(), senkrecht.maxValue) {
                if (sprungOffen && bild?.isSuccess == true && senkrecht.maxValue != Int.MAX_VALUE) {
                    senkrecht.scrollTo((bildhoehe * sprungHoehe).roundToInt())
                    waagerecht.scrollTo(0)
                    sprungOffen = false
                }
            }
            Box(Modifier.fillMaxSize().verticalScroll(senkrecht).horizontalScroll(waagerecht)) {
                Box(Modifier.requiredSize(breite, hoehe)) {
                    val bitmap = bild?.getOrNull()
                    if (bitmap != null) {
                        Image(bitmap.asImageBitmap(), "Regelwerk, Seite ${seite + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        index.seiten[seite].verweise.forEach { verweis ->
                            Box(Modifier.offset(breite * verweis.links, hoehe * verweis.oben)
                                .size(breite * verweis.breite, hoehe * verweis.hoehe)
                                .semantics { contentDescription = "Verweis auf Seite ${verweis.ziel.seite + 1}" }
                                .clickable { springen(verweis.ziel) })
                        }
                    } else if (bild == null) CircularProgressIndicator(Modifier.align(Alignment.TopCenter).padding(24.dp))
                    else Text("Diese Seite konnte nicht dargestellt werden.", Modifier.padding(16.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { springen(RegelwerkZiel(seite - 1, 0f)) }, enabled = seite > 0) { Text("Vorherige") }
            Text("${seite + 1} / ${index.seiten.size}")
            TextButton(onClick = { springen(RegelwerkZiel(seite + 1, 0f)) }, enabled = seite < index.seiten.lastIndex) { Text("Nächste") }
        }
    }
    if (inhaltOffen) AlertDialog(
        onDismissRequest = { inhaltOffen = false },
        title = { Text("Inhaltsauswahl") },
        text = {
            LazyColumn {
                items(index.abschnitte, key = { it.kennung }) { eintrag ->
                    TextButton(onClick = {
                        springen(RegelwerkZiel(eintrag.seite, eintrag.hoehe))
                        inhaltOffen = false
                    }, modifier = Modifier.fillMaxWidth()) { Text(eintrag.titel, Modifier.fillMaxWidth()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { inhaltOffen = false }) { Text("Schließen") } },
    )
}
