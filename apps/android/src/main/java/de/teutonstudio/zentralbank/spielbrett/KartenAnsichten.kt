package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RohstoffKostenGrafik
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

internal fun baukartenPosition(
    anker: Offset,
    groesse: IntSize,
    rahmen: Rect,
    belegt: List<Rect>,
    abstand: Float,
): Rect? {
    if (!rahmen.contains(anker) || groesse.width > rahmen.width) return null
    val x = (anker.x - groesse.width / 2f).coerceIn(rahmen.left, rahmen.right - groesse.width)
    val y = anker.y - groesse.height - abstand
    val karte = Rect(x, y, x + groesse.width, y + groesse.height)
    return karte.takeIf { it.top >= rahmen.top && belegt.none { andere -> andere.inflate(abstand).overlaps(it) } }
}

@Composable
internal fun BauwerkWirtschaftsEbene(
    kosten: Map<KartenOrt, Map<Rohstoff, Int>>,
    wirtschaftskarte: WirtschaftsSchwebekarte?,
    positionen: State<Map<KartenOrt, Offset>>,
    freiraum: PaddingValues,
    modifier: Modifier = Modifier,
    bankBestaende: Map<KartenOrt, GeschaeftsbankBestand> = emptyMap(),
    beiAnleihenregisterOeffnen: (() -> Unit)? = null,
) {
    if (kosten.isEmpty() && wirtschaftskarte == null && bankBestaende.isEmpty()) return
    val richtung = LocalLayoutDirection.current
    SubcomposeLayout(modifier) { constraints ->
        val breite = constraints.maxWidth
        val hoehe = constraints.maxHeight
        val rahmen = Rect(
            freiraum.calculateLeftPadding(richtung).toPx(),
            freiraum.calculateTopPadding().toPx(),
            breite - freiraum.calculateRightPadding(richtung).toPx(),
            hoehe - freiraum.calculateBottomPadding().toPx(),
        )
        if (rahmen.width < 1f || rahmen.height < 1f) return@SubcomposeLayout layout(breite, hoehe) {}
        val anker = positionen.value
        val belegt = mutableListOf<Rect>()
        val kartengroesse = Constraints(maxWidth = minOf(184.dp.roundToPx(), rahmen.width.toInt()))
        val kartenOrte = listOfNotNull(wirtschaftskarte?.ort).toSet() + bankBestaende.keys + kosten.keys
        val karten = buildList {
            fun platziere(element: Placeable, platz: Rect?) {
                if (platz == null) return
                belegt += platz
                add(element to platz)
            }
            for (ort in kartenOrte) {
                val punkt = anker[ort]?.takeIf(rahmen::contains) ?: continue
                val bankBestand = bankBestaende[ort]
                if (bankBestand != null) {
                    val karte = subcompose(ort) { BankAnleihenKarte(bankBestand, beiAnleihenregisterOeffnen) }
                        .single().measure(kartengroesse)
                    val groesse = IntSize(karte.width, karte.height)
                    platziere(karte, baukartenPosition(punkt, groesse, rahmen, belegt, 4.dp.toPx()))
                    continue
                }
                val mengen = kosten[ort]
                val fluesse = wirtschaftskarte?.takeIf { it.ort == ort }
                if (fluesse != null && mengen != null) {
                    val stapel = subcompose("wirtschaft-mit-baukosten") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            WirtschaftsKartenpaar(fluesse)
                            BaukostenKarte(mengen)
                        }
                    }.single().measure(kartengroesse)
                    val platz = baukartenPosition(punkt, IntSize(stapel.width, stapel.height), rahmen, belegt, 4.dp.toPx())
                    if (platz != null) {
                        platziere(stapel, platz)
                        continue
                    }
                }
                if (mengen != null) {
                    val kostenkarte = subcompose(ort) { BaukostenKarte(mengen) }.single().measure(kartengroesse)
                    val groesse = IntSize(kostenkarte.width, kostenkarte.height)
                    platziere(kostenkarte, baukartenPosition(punkt, groesse, rahmen, belegt, 4.dp.toPx()))
                }
                if (fluesse != null) {
                    val kartenpaar = subcompose("wirtschaft") { WirtschaftsKartenpaar(fluesse) }
                        .single().measure(kartengroesse)
                    val groesse = IntSize(kartenpaar.width, kartenpaar.height)
                    platziere(kartenpaar, schwebekartenPosition(punkt, groesse, rahmen, belegt, 6.dp.toPx()))
                }
            }
        }
        layout(breite, hoehe) {
            karten.forEach { (element, platz) -> element.place(platz.left.roundToInt(), platz.top.roundToInt()) }
        }
    }
}

@Composable
internal fun BankAnleihenKarte(bestand: GeschaeftsbankBestand, beiKlick: (() -> Unit)?) {
    val klick = if (beiKlick == null) Modifier else Modifier.clickable(
        role = Role.Button, onClickLabel = "Anleihenregister öffnen", onClick = beiKlick,
    )
    Surface(Modifier.then(klick).testTag("bank-anleihen"), shape = MaterialTheme.shapes.small,
        tonalElevation = 6.dp, shadowElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (bestand.anleihen == 1) "1 Anleihe" else "${bestand.anleihen} Anleihen",
                style = MaterialTheme.typography.labelLarge)
            Text("Rundenzinsen: ${bestand.rundenzinsen.zuMarkString()}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BaukostenKarte(mengen: Map<Rohstoff, Int>) {
    Surface(
        modifier = Modifier.testTag("baukosten-schwebekarte"),
        shape = MaterialTheme.shapes.small,
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
    ) {
        RohstoffKostenGrafik(mengen, Modifier.padding(horizontal = 6.dp, vertical = 4.dp), iconGroesse = 22.dp)
    }
}
