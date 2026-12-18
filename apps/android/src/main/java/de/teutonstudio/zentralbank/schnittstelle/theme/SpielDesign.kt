package de.teutonstudio.zentralbank.schnittstelle.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class Zeichen(pfad: String) {
    Bauen("M3 21V10L12 3L21 10V21H3ZM9 21V14H15V21M2 10L12 2L22 10"),
    Neu("M5 12H19M12 5V19"),
    Weiter("M9 6L15 12L9 18"),
    Pfeil("M4 12H20M13 5L20 12L13 19"),
    Zurueck("M20 12H4M11 5L4 12L11 19"),
    Minimieren("M4 17H20"),
    Schliessen("M6 6L18 18M6 18L18 6"),
    Spieler("M13 7A4 4 0 1 1 5 7A4 4 0 1 1 13 7M2 21V19Q2 15 6 15H12Q16 15 16 19V21M17 3Q23 7 17 11M19 15Q22 16 22 20V21"),
    Welt("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M4 6L8 10H12V13H16V18L12 22M14 2V7H20M2 12L7 14L9 19"),
    Blatt("M5 2H14L20 8V22H5ZM14 2V8H20M9 8H10M9 13H16M9 17H16"),
    Brett("M2 10L12 4L22 10L12 16ZM2 10V14L12 20L22 14V10M12 16V20M7 7L17 13M7 13L17 7"),
    LinksDrehen("M3 4V10H9M3 10A9 9 0 1 1 5 18"),
    RechtsDrehen("M21 4V10H15M21 10A9 9 0 1 0 19 18"),
    Karte("M2 5L9 2L15 5L22 2V19L15 22L9 19L2 22ZM9 2V19M15 5V22"),
    Ebenen("M2 7L12 2L22 7L12 12ZM2 12L12 17L22 12M2 17L12 22L22 17"),
    Buch("M2 3H8Q12 3 12 7Q12 3 16 3H22V19H16Q12 19 12 22Q12 19 8 19H2ZM12 7V22"),
    Handel("M2 9L6 3H18L22 9Q22 15 15 11Q12 15 9 11Q2 15 2 9ZM4 13V21H20V13M10 21V16H14V21"),
    Finanzen("M2 7L12 2L22 7ZM5 11V17M10 11V17M14 11V17M19 11V17M3 21H21"),
    Menue("M4 5H20M4 12H20M4 19H20"),
    Lager("M2 8L12 2L22 8V21H2ZM6 21V10H18V21M6 14H18M6 17H18"),
    Pruefen("M2 6L4 8L8 3M12 6H22M2 16L4 18L8 13M12 16H22"),
    Schild("M4 5L12 2L20 5V12Q20 18 12 22Q4 18 4 12Z"),
    Ende("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M8 12L11 15L16 9");

    val linien by lazy { PathParser().parsePathString(pfad).toPath() }
}

@Composable
internal fun Symbol(zeichen: Zeichen, groesse: Dp = 21.dp) {
    val farbe = LocalContentColor.current
    Canvas(Modifier.size(groesse)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(zeichen.linien, farbe, style = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun MarkSiegel(klein: Boolean = false) {
    Box(
        Modifier.size(if (klein) 42.dp else 60.dp).background(Tannengruen, CircleShape)
            .border(1.dp, Gold, CircleShape).padding(3.dp).border(.7.dp, Gold, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("ℳ", fontFamily = MarkZeichenSchrift, color = Gold,
            fontSize = if (klein) 20.sp else 29.sp, maxLines = 1)
    }
}

@Composable
internal fun SpielTaste(
    titel: String,
    zeichen: Zeichen,
    modifier: Modifier = Modifier,
    betont: Boolean = false,
    aktiv: Boolean = true,
    rahmen: Color? = null,
    grund: Color = Color.Transparent,
    menue: Boolean = false,
    hinweis: String? = null,
    beiKlick: () -> Unit,
) {
    Surface(
        modifier = modifier.alpha(if (aktiv) 1f else .55f),
        onClick = beiKlick, enabled = aktiv, shape = RoundedCornerShape(9.dp),
        border = rahmen?.let { BorderStroke(1.dp, it) },
        color = if (betont) Gold else grund, contentColor = if (betont) Tinte else Elfenbein,
    ) {
        Row(
            Modifier.heightIn(min = if (menue) 58.dp else 48.dp)
                .padding(horizontal = if (menue) 18.dp else 12.dp, vertical = if (hinweis != null) 14.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (menue) 14.dp else 9.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Symbol(zeichen)
            Column(if (menue) Modifier.weight(1f) else Modifier) {
                Text(titel, fontWeight = FontWeight.SemiBold,
                    style = if (menue) MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                    else MaterialTheme.typography.labelLarge)
                if (hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (menue) Symbol(Zeichen.Weiter, 18.dp)
        }
    }
}

@Composable
internal fun MarkSymbol() {
    androidx.compose.foundation.Image(
        de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon(
            de.teutonstudio.zentralbank.R.drawable.katalog_mark, 30.dp),
        contentDescription = null, modifier = Modifier.size(30.dp),
    )
}

internal data class BlattFarben(
    val kopf: Color, val grund: Color, val papier: Color, val urkunde: Color, val text: Color,
    val auswahl: Color, val warnung: Color, val messing: Color,
)

private val TagBlatt = BlattFarben(Tannengruen, Tafelgruen, Color(0xFFF8F6ED), Elfenbein, Tinte,
    Color(0xFFE1EFE7), Color(0xFF994220), Color(0xFF916A2D))
private val NachtBlatt = BlattFarben(Color(0xFF0D2924), Color(0xFF112C26), Color(0xFF14231F),
    Color(0xFF20342D), Elfenbein, Color(0xFF25483F), Color(0xFFFFB694), Gold)

internal val blattFarben: BlattFarben
    @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() < .5f) NachtBlatt else TagBlatt

@Composable
internal fun Leseblatt(modifier: Modifier = Modifier, inhalt: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, color = blattFarben.papier, contentColor = blattFarben.text,
        shape = RoundedCornerShape(4.dp), shadowElevation = 5.dp) {
        Column(content = inhalt)
    }
}
