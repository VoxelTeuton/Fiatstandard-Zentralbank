package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.schnittstelle.theme.Vollbildmodus
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.schnittstelle.theme.Elfenbein
import de.teutonstudio.zentralbank.schnittstelle.theme.Gold
import de.teutonstudio.zentralbank.schnittstelle.theme.Symbol
import de.teutonstudio.zentralbank.schnittstelle.theme.Tinte
import de.teutonstudio.zentralbank.schnittstelle.theme.Zeichen
import kotlin.math.roundToInt

internal enum class KartenAnsicht(val titel: String) {
    WIRTSCHAFTLICH("Wirtschaftlich"),
    STRATEGISCH("Strategisch"),
    MILITAERISCH("Militärisch");

    val zeigtVorkommen: Boolean get() = this == STRATEGISCH

    fun zeigt(typ: SpielObjektTyp): Boolean {
        val truppe = typ.form == SpielObjektForm.PANZER || typ.form == SpielObjektForm.KRIEGSSCHIFF
        return when (this) {
            WIRTSCHAFTLICH -> typ.baukosten.values.any { it > 0 }
            STRATEGISCH -> !truppe
            MILITAERISCH -> truppe || typ.form == SpielObjektForm.HAFEN || typ.form == SpielObjektForm.GROSSHAFEN ||
                typ.zustand == ObjektDarstellungsZustand.BELAGERT ||
                typ.zustand == ObjektDarstellungsZustand.ZERSTOERT
        }
    }
}

internal val SpielObjektTyp.baukosten: Map<Rohstoff, Int>
    get() = infos.firstOrNull { it.bezeichnung == "Kosten" }?.rohstoffMengen.orEmpty()

@Composable
internal fun kartenOverlayFreiraum(freiraum: PaddingValues, unten: Dp = freiraum.calculateBottomPadding()): PaddingValues {
    val richtung = LocalLayoutDirection.current
    val system = WindowInsets.safeDrawing.asPaddingValues()
    return PaddingValues(
        start = maxOf(8.dp, freiraum.calculateStartPadding(richtung), system.calculateStartPadding(richtung)),
        top = maxOf(8.dp, freiraum.calculateTopPadding(), system.calculateTopPadding()),
        end = maxOf(8.dp, freiraum.calculateEndPadding(richtung), system.calculateEndPadding(richtung)),
        bottom = maxOf(8.dp, unten, system.calculateBottomPadding()),
    )
}

/** Die interaktive Szene stellt der unteren Spielleiste ihre aktuelle Steuerung bereit. */
internal class Kartenleiste {
    var steuerung by mutableStateOf<KartenSteuerung?>(null)
}

internal val LocalAktionsleistenHoehe = compositionLocalOf { 0.dp }
internal val LocalKartenleiste = compositionLocalOf<Kartenleiste?> { null }

internal class KartenSteuerung(
    val ansicht: KartenAnsicht,
    val beiWechsel: (KartenAnsicht) -> Unit,
    val wirtschaft: WirtschaftsBeobachtung?,
    val wirtschaftsAuswahl: WirtschaftsKartenAuswahl,
    val drehung: KartenDrehung,
)

/** Die Auswahl sitzt am oberen Rand der gesamten Leiste, unabhängig von der Position der Taste. */
private object UeberUnterleiste : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ) = IntOffset(anchorBounds.left, anchorBounds.top - popupContentSize.height)
}

@Composable
internal fun KartenUnterleiste(
    steuerung: KartenSteuerung?,
    modifier: Modifier = Modifier,
    beiBedienung: () -> Unit = {},
    inhalt: @Composable BoxWithConstraintsScope.(kartentasten: @Composable () -> Unit) -> Unit,
) {
    var offen by remember(steuerung) { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        inhalt {
            if (steuerung != null) {
                CompositionLocalProvider(LocalContentColor provides Elfenbein) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        steuerung.AnsichtsTaste(offen) { offen = !offen }
                        Drehtasten(steuerung.drehung, beiBedienung)
                    }
                }
            }
        }
        if (offen && steuerung != null) {
            // Der Fokus fängt auch Zurück und den ersten Klick auf die 3D-Fläche ab.
            val breite = maxWidth
            Popup(popupPositionProvider = UeberUnterleiste, onDismissRequest = { offen = false },
                properties = PopupProperties(focusable = true)) {
                Vollbildmodus()
                Column(Modifier.width(breite).background(blattFarben.kopf).testTag("karten-ansichtsleiste")) {
                    HorizontalDivider(color = Gold.copy(alpha = .4f))
                    steuerung.Ansichten {
                        offen = false
                        beiBedienung()
                    }
                    HorizontalDivider(color = Gold.copy(alpha = .4f))
                }
            }
        }
    }
}

@Composable
private fun Drehtasten(drehung: KartenDrehung, beiBedienung: () -> Unit) {
    val ziel = if (drehung.draufsicht) "Karte" else "Brett"
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { beiBedienung(); drehung.schritt(nachRechts = false) },
            modifier = Modifier.semantics { contentDescription = "$ziel um $DREHSCHRITT° nach links drehen" }) {
            Symbol(Zeichen.LinksDrehen)
        }
        Text("${drehung.winkel.roundToInt() % 360}°", Modifier.widthIn(min = 40.dp),
            color = Gold, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        IconButton(onClick = { beiBedienung(); drehung.schritt(nachRechts = true) },
            modifier = Modifier.semantics { contentDescription = "$ziel um $DREHSCHRITT° nach rechts drehen" }) {
            Symbol(Zeichen.RechtsDrehen)
        }
    }
}

@Composable
private fun KartenSteuerung.AnsichtsTaste(offen: Boolean, umschalten: () -> Unit) {
    Surface(onClick = umschalten, modifier = Modifier.testTag("karten-ansichtsmodus"),
        shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, Gold),
        color = Color.Transparent, contentColor = Elfenbein) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Symbol(Zeichen.Karte)
            val titel = wirtschaftsAuswahl.modus?.titel?.takeIf { wirtschaft != null } ?: ansicht.titel
            val vorschau = wirtschaftsAuswahl.modus != null && wirtschaftsAuswahl.vorschau && wirtschaft?.naechsterProzug != null
            Text(if (vorschau) "$titel · Vorschau" else titel, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.rotate(if (offen) 90f else -90f)) { Symbol(Zeichen.Weiter, 15.dp) }
        }
    }
}

@Composable
private fun KartenSteuerung.Ansichten(gewaehlt: () -> Unit) {
    val modus = wirtschaftsAuswahl.modus.takeIf { wirtschaft != null }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        KartenAnsicht.entries.forEach { eintrag ->
            AnsichtsEintrag(eintrag.titel, modus == null && eintrag == ansicht) {
                beiWechsel(eintrag)
                gewaehlt()
            }
        }
        if (wirtschaft != null) {
            VerticalDivider(Modifier.padding(horizontal = 6.dp).height(28.dp), color = Gold.copy(alpha = .4f))
            WirtschaftsEintraege(wirtschaft, wirtschaftsAuswahl) { titel, aktiv, waehlen ->
                AnsichtsEintrag(titel, aktiv) {
                    waehlen()
                    gewaehlt()
                }
            }
        }
    }
}

@Composable
private fun AnsichtsEintrag(titel: String, aktiv: Boolean, beiKlick: () -> Unit) {
    val fokus = remember { BringIntoViewRequester() }
    LaunchedEffect(aktiv) { if (aktiv) fokus.bringIntoView() }
    Surface(onClick = beiKlick, shape = RoundedCornerShape(9.dp),
        modifier = Modifier.bringIntoViewRequester(fokus).semantics { selected = aktiv },
        color = if (aktiv) Gold else Color.Transparent,
        contentColor = if (aktiv) Tinte else Elfenbein) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center) {
            Text(titel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
