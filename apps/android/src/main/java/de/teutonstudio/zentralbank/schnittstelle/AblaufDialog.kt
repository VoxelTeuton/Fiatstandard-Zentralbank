package de.teutonstudio.zentralbank.schnittstelle

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkSchaltflaeche

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielDialog

fun Modifier.mitAblaufRundentrenner(aktiv: Boolean): Modifier =
    if (!aktiv) {
        this
    } else {
        drawWithContent {
            drawContent()
            drawLine(
                color = Color(0xFF646464),
                start = Offset.Zero,
                end = Offset(size.width, 0f),
                strokeWidth = 2.dp.toPx(),
            )
        }
    }

@Composable
fun AblaufDialog(
    titel: String,
    breitenAnteil: Float = 0.92f,
    onDismiss: () -> Unit,
    inhalt: @Composable () -> Unit,
) {
    val konfiguration = LocalConfiguration.current
    val bildschirmbreite = konfiguration.screenWidthDp.dp
    val bildschirmhoehe = konfiguration.screenHeightDp.dp
    val maximaleDialogbreite = bildschirmbreite * breitenAnteil
    val minimaleDialogbreite = minOf(360.dp, maximaleDialogbreite)
    val minimaleDialoghoehe = minOf(360.dp, bildschirmhoehe * 0.60f)
    val maximaleDialoghoehe = bildschirmhoehe * 0.88f
    SpielDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            modifier = Modifier
                .widthIn(
                    min = minimaleDialogbreite,
                    max = maximaleDialogbreite,
                )
                .heightIn(
                    min = minimaleDialoghoehe,
                    max = maximaleDialoghoehe,
                ),
        ) {
            Column {
                Row(
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = titel,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss) {
                        Text(text = "×", fontSize = 30.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    inhalt()
                }
                RegelwerkSchaltflaeche(RegelwerkAbschnitt.SPIELZUG)
            }
        }
    }
}

@Composable
fun rememberAblaufSpaltenbreite(
    texte: List<String>,
    schriftgroesse: TextUnit,
    innenabstand: Dp = 10.dp,
    schriftgewicht: FontWeight? = null,
): Dp {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val stil = LocalTextStyle.current.merge(TextStyle(fontSize = schriftgroesse, fontWeight = schriftgewicht))
    val textbreite = remember(texte, stil, textMeasurer, density) {
        // Handelsverläufe enthalten dieselben Partner, Preise und Bezeichnungen oft tausendfach.
        // Ohne Umbruch entspricht die Absatzbreite der breitesten Zeile. Kleine Blöcke
        // vermeiden tausende einzelne Paragraph-Layouts und überlange Layoutflächen.
        texte.distinct().chunked(128).maxOfOrNull { block ->
            textMeasurer.measure(
                text = AnnotatedString(block.joinToString("\n")),
                style = stil,
                softWrap = false,
            ).size.width
        } ?: 0
    }
    return with(density) { textbreite.toDp() } + innenabstand
}
