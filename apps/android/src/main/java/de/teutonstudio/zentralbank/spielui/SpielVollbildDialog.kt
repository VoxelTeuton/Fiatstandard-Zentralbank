package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal enum class Darstellung { STANDARD, DOKUMENT, TABELLE, ARTIKEL, REGELBUCH }

@Composable
internal fun SpielVollbildDialog(
    titel: String,
    beiSchliessen: () -> Unit,
    modifier: Modifier = Modifier,
    beiMinimieren: (() -> Unit)? = null,
    darstellung: Darstellung = Darstellung.STANDARD,
    kontext: String? = null,
    rueckweg: String? = null,
    inhalt: @Composable () -> Unit,
) {
    val zustand = rememberSaveableStateHolder()
    SpielDialog(
        onDismissRequest = beiMinimieren ?: beiSchliessen,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val standard = darstellung == Darstellung.STANDARD
        val farben = blattFarben
        val grund = when (darstellung) {
            Darstellung.STANDARD -> MaterialTheme.colorScheme.surface
            Darstellung.REGELBUCH -> farben.kopf
            else -> farben.grund
        }
        Surface(modifier.fillMaxSize(), color = grund,
            contentColor = if (standard) MaterialTheme.colorScheme.onSurface else Elfenbein) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                BoxWithConstraints(Modifier.fillMaxWidth().background(if (standard) Tannengruen else farben.kopf)) {
                    val kompakt = maxWidth < 620.dp * LocalDensity.current.fontScale
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = if (standard || kompakt) 60.dp else 72.dp)
                            .padding(start = if (kompakt) 12.dp else 22.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!standard && !kompakt) MarkSiegel(klein = true)
                        val platz = if (kompakt || kontext == null) Modifier.weight(1f) else Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * .5f)
                        Text(titel, platz.semantics { heading() },
                            style = if (kompakt) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, color = Elfenbein)
                        if (!kompakt && kontext != null) {
                            Text(kontext, Modifier.weight(1f), color = Elfenbein, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (beiMinimieren != null) TextButton(onClick = beiMinimieren) { Text("Minimieren", color = Elfenbein) }
                        val symbol = if (rueckweg == null) Zeichen.Schliessen else Zeichen.Zurueck
                        val label = rueckweg ?: "Schließen"
                        if (kompakt && !standard) IconButton(onClick = beiSchliessen,
                            modifier = Modifier.size(48.dp).semantics { contentDescription = label },
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Elfenbein)) {
                            Symbol(symbol)
                        } else SpielTaste(label, symbol, beiKlick = beiSchliessen)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    zustand.SaveableStateProvider("inhalt") { inhalt() }
                }
            }
        }
    }
}

/** Maße im verfügbaren Fenster nach Systemleisten und Tastatur. */
internal data class BlattMass(val rand: Dp, val seite: Dp, val spalten: Boolean)

internal fun blattMass(breite: Dp, hoehe: Dp, schrift: Float): BlattMass {
    val rand = when {
        breite >= 1000.dp -> 24.dp
        breite >= 720.dp -> 12.dp
        else -> 8.dp
    }
    val seite = if (breite >= 1000.dp) (breite * .27f).coerceIn(300.dp, 360.dp)
        else (breite - rand * 3 - 440.dp).coerceIn(260.dp, 300.dp)
    val platz = breite - rand * 3 - seite
    val passt = breite >= 720.dp && platz >= 440.dp && seite >= 205.dp * schrift &&
        hoehe >= 300.dp * schrift
    return BlattMass(rand, seite, passt)
}

@Composable
internal fun BlattBereich(
    modifier: Modifier = Modifier,
    inhalt: @Composable BoxScope.(BlattMass) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val mass = blattMass(maxWidth, maxHeight, LocalDensity.current.fontScale)
        Box(Modifier.widthIn(max = 1440.dp).fillMaxSize().padding(horizontal = mass.rand,
            vertical = if (maxHeight < 420.dp) 6.dp else mass.rand)) { inhalt(mass) }
    }
}

@Composable
internal fun DokumentBereich(
    dokument: @Composable () -> Unit,
    seite: @Composable ColumnScope.() -> Unit,
) {
    BlattBereich { mass ->
        if (mass.spalten) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { dokument() }
                Column(Modifier.width(mass.seite).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = seite)
            }
        } else {
            Column(Modifier.widthIn(max = 780.dp).align(Alignment.TopCenter).fillMaxWidth()
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                dokument()
                seite()
            }
        }
    }
}
