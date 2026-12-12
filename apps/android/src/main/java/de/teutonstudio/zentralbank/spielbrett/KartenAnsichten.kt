package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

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
            MILITAERISCH -> truppe || typ.zustand == ObjektDarstellungsZustand.BELAGERT ||
                typ.zustand == ObjektDarstellungsZustand.ZERSTOERT
        }
    }
}

internal val SpielObjektTyp.baukosten: Map<Rohstoff, Int>
    get() = infos.firstOrNull { it.bezeichnung == "Kosten" }?.rohstoffMengen.orEmpty()

@Composable
internal fun kartenOverlayFreiraum(freiraum: PaddingValues): PaddingValues {
    val richtung = LocalLayoutDirection.current
    val system = WindowInsets.safeDrawing.asPaddingValues()
    return PaddingValues(
        start = maxOf(8.dp, freiraum.calculateStartPadding(richtung), system.calculateStartPadding(richtung)),
        top = maxOf(8.dp, freiraum.calculateTopPadding(), system.calculateTopPadding()),
        end = maxOf(8.dp, freiraum.calculateEndPadding(richtung), system.calculateEndPadding(richtung)),
        bottom = maxOf(8.dp, freiraum.calculateBottomPadding(), system.calculateBottomPadding()),
    )
}

@Composable
internal fun KartenAnsichtsAuswahl(
    ansicht: KartenAnsicht,
    beiWechsel: (KartenAnsicht) -> Unit,
    wirtschaft: WirtschaftsBeobachtung?,
    wirtschaftsAuswahl: WirtschaftsKartenAuswahl,
    modifier: Modifier = Modifier,
) {
    var offen by remember { mutableStateOf(false) }
    Box(modifier) {
        FilledTonalButton(onClick = { offen = true }, modifier = Modifier.testTag("karten-ansichtsmodus")) {
            val titel = wirtschaftsAuswahl.modus?.titel?.takeIf { wirtschaft != null } ?: ansicht.titel
            Text(
                if (wirtschaftsAuswahl.modus != null && wirtschaftsAuswahl.vorschau && wirtschaft?.naechsterProzug != null) {
                    "$titel · Vorschau"
                } else titel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = offen, onDismissRequest = { offen = false }) {
            KartenAnsicht.entries.forEach { eintrag ->
                DropdownMenuItem(
                    text = { Text(eintrag.titel) },
                    modifier = Modifier.semantics { selected = eintrag == ansicht },
                    onClick = { beiWechsel(eintrag); offen = false },
                )
            }
            if (wirtschaft != null) {
                HorizontalDivider()
                WirtschaftsMenueEintraege(wirtschaft, wirtschaftsAuswahl) { offen = false }
            }
        }
    }
}
