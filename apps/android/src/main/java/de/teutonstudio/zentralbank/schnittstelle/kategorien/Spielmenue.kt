package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkSchaltflaeche
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.LocalRegelwerkAbschnitt

import de.teutonstudio.zentralbank.schnittstelle.farbe

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenRohstoffBestand
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.ROHSTOFF_ICON_SKALIERUNG
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogDialog
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeRohstoff
import de.teutonstudio.zentralbank.schnittstelle.erhalteSpielerFarbe
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe

enum class SpielmenueBereich(
    val beschriftung: String,
    val icon: Int,
) {
    SALDO("Saldo", R.drawable.saldo),
    SCHULDEN("Schulden", R.drawable.debt),
    MARKTPLATZ("Marktplatz", R.drawable.market),
    AUSSENHANDEL("Außenhandel", R.drawable.foreign),
    AKTIONEN("Aktionen", R.drawable.dice),
}

internal val verarbeiteteRohstoffe = listOf(
    Rohstoff.ZIEGEL,
    Rohstoff.DIESEL,
    Rohstoff.SCHWEROEL,
    Rohstoff.STAHL,
)

internal val unverarbeiteteRohstoffe = listOf(
    Rohstoff.NAHRUNG,
    Rohstoff.LEHM,
    Rohstoff.HOLZ,
    Rohstoff.ROHOEL,
    Rohstoff.KOHLE,
    Rohstoff.EISEN,
)

@Composable
fun Spielmenü(
    zustand: SpielZustand,
    zugText: String,
    zugZeitText: String?,
    beiBereich: (SpielmenueBereich) -> Unit,
    beiZugBeenden: () -> Unit,
    beiSpielBeenden: () -> Unit,
    modifier: Modifier = Modifier,
    kopfRechts: (@Composable () -> Unit)? = null,
    aktiverBereich: SpielmenueBereich? = null,
    beiVorraeten: (() -> Unit)? = null,
    phasenAktion: String = "Zug beenden",
    phasenAktionAktiv: Boolean = de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.kannZugBeenden(zustand),
    rohstoffPlan: PhasenRohstoffBestand? = null,
    kartenInhalt: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val angezeigterSpieler = rohstoffPlan?.spieler ?: zustand.aktiverSpieler
    val aktiverSpieler = zustand.spieler.firstOrNull { spieler ->
        spieler.id == angezeigterSpieler
    }
    val aktiverSpielerIndex = zustand.spieler.indexOfFirst { spieler ->
        spieler.id == angezeigterSpieler
    }
    val leistenFarbe = if (aktiverSpielerIndex >= 0) {
        erhalteSpielerFarbe(aktiverSpielerIndex)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val leistenInhaltFarbe = leistenFarbe.lesbareSchriftfarbe()

    val bestand: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .horizontalScroll(rememberScrollState())

                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = 120.dp)
                    .fillMaxHeight(),
                shape = MaterialTheme.shapes.large,
                tonalElevation = 5.dp,
                shadowElevation = 4.dp,
                color = leistenFarbe,
                contentColor = leistenInhaltFarbe,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = aktiverSpieler?.name ?: "Kein Spieler",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = aktiverSpieler?.geldkonto?.zuMarkString() ?: "–",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    val phase = when ((rohstoffPlan?.phase ?: zustand.zugStatus?.phase)
                        .takeIf { zustand.spielabschnitt != Spielabschnitt.RUNDE_NULL }) {
                        ZugPhase.Prozug -> "Prozug"
                        ZugPhase.Epizug -> "Epizug"
                        null -> "Startaufbau"
                    }
                    Text("Runde ${zustand.rundenzähler} · $phase", style = MaterialTheme.typography.labelSmall)
                    Text("Leitzins ${zustand.leitzins.zuProzentString()}", style = MaterialTheme.typography.labelSmall)
                    zugZeitText?.let { zeit ->
                        Text(
                            text = "$zeit Uhr",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            if (beiVorraeten != null) OutlinedButton(onClick = beiVorraeten) { Text("Vorräte") }
            RohstoffBestandsGruppen(rohstoffPlan) { rohstoff -> aktiverSpieler?.rohstoffe?.getOrDefault(rohstoff, 0) ?: 0 }
        }
    }
    val kopfleiste: @Composable () -> Unit = {
        if (kopfRechts == null) {
            bestand()
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 640.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { bestand() }
                        Box(Modifier.padding(top = 8.dp, end = 8.dp).heightIn(max = 132.dp)) { kopfRechts() }
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                        bestand()
                        Box(Modifier.padding(end = 8.dp).heightIn(max = 112.dp)) { kopfRechts() }
                    }
                }
            }
        }
    }

    val unterleiste: @Composable () -> Unit = {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    val bereiche = listOf(SpielmenueBereich.MARKTPLATZ, SpielmenueBereich.AUSSENHANDEL,
                        SpielmenueBereich.AKTIONEN, SpielmenueBereich.SALDO, SpielmenueBereich.SCHULDEN)
                    bereiche.forEach { bereich ->
                        if (bereich == aktiverBereich) {
                            OutlinedButton(onClick = { beiBereich(bereich) }, modifier = Modifier.testTag("spiel-bereich:${bereich.name}")) {
                                Text(bereich.beschriftung)
                            }
                        } else {
                            TextButton(onClick = { beiBereich(bereich) }, modifier = Modifier.testTag("spiel-bereich:${bereich.name}")) {
                                Text(bereich.beschriftung)
                            }
                        }
                    }
                    TextButton(onClick = beiSpielBeenden) { Text("Spielstand beenden") }
                }
                Button(onClick = beiZugBeenden, enabled = phasenAktionAktiv) { Text(phasenAktion) }
            }
        }
    }

    SpielrandLayout(kopfleiste, { Box(Modifier.size(0.dp)) }, modifier,
        unterleiste = unterleiste, spielbrett = kartenInhalt)
}

@Composable
internal fun RohstoffBestandsGruppen(rohstoffPlan: PhasenRohstoffBestand? = null, bestand: (Rohstoff) -> Int) {
    var katalogRohstoff by rememberSaveable { mutableStateOf<Rohstoff?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RohstoffBestandsGruppe("Verarbeitete Rohstoffe", verarbeiteteRohstoffe, rohstoffPlan, bestand) { katalogRohstoff = it }
        RohstoffBestandsGruppe("Unverarbeitete Rohstoffe", unverarbeiteteRohstoffe, rohstoffPlan, bestand) { katalogRohstoff = it }
    }
    katalogRohstoff?.let { KatalogDialog(it) { katalogRohstoff = null } }
}

@Composable
private fun RohstoffBestandsGruppe(
    titel: String,
    rohstoffe: List<Rohstoff>,
    rohstoffPlan: PhasenRohstoffBestand?,
    bestand: (Rohstoff) -> Int,
    beiRohstoff: (Rohstoff) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(titel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                rohstoffe.forEach { rohstoff ->
                    RohstoffBestandsKarte(rohstoff, bestand(rohstoff), rohstoffPlan) { beiRohstoff(rohstoff) }
                }
            }
        }
    }
}

@Composable
private fun RohstoffBestandsKarte(rohstoff: Rohstoff, bestand: Int, plan: PhasenRohstoffBestand?, beiKlick: () -> Unit) {
    val darstellung = rohstoff.zuRohstoffe()
    val farbe = darstellung.farbe
    val name = darstellung.str.replaceFirstChar(Char::uppercase)
    val oben = plan?.phasenstart?.getOrDefault(rohstoff, 0) ?: bestand
    val unten = plan?.mitPlan?.getOrDefault(rohstoff, 0)
    val richtung = unten?.compareTo(requireNotNull(plan).ohnePlan.getOrDefault(rohstoff, 0)) ?: 0
    val farbschema = MaterialTheme.colorScheme
    val vorschaufarbe = when {
        richtung < 0 -> farbschema.error
        richtung > 0 && farbschema.surface.luminance() < 0.5f -> Color(0xFF91E5A5)
        richtung > 0 -> Color(0xFF146C2E)
        else -> farbschema.onSurface
    }
    Surface(
        modifier = Modifier.testTag("rohstoff-bestand:${rohstoff.name}")
            .clickable(role = Role.Button, onClickLabel = "$name im Katalog öffnen", onClick = beiKlick)
            .semantics {
                stateDescription = if (unten == null) "$name, Bestand $oben" else {
                    val aenderung = when {
                        richtung > 0 -> "Zuwachs"
                        richtung < 0 -> "Verbrauch"
                        else -> "keine Planänderung"
                    }
                    "$name, Phasenbeginn $oben, nach Planung $unten, $aenderung"
                }
            },
        shape = MaterialTheme.shapes.medium,
        color = farbschema.surface,
        contentColor = farbschema.onSurface,
        border = BorderStroke(1.dp, farbe),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Text(oben.toString(), Modifier.testTag("rohstoff-start:${rohstoff.name}"),
                    style = MaterialTheme.typography.titleSmall)
                if (unten != null) {
                    Text(unten.toString(), Modifier.testTag("rohstoff-plan:${rohstoff.name}"),
                        color = vorschaufarbe, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                modifier = Modifier.size(28.dp * ROHSTOFF_ICON_SKALIERUNG).testTag("rohstoff-symbol:${rohstoff.name}"),
                contentAlignment = Alignment.Center,
            ) {
                zeigeRohstoff(rohstoff = darstellung, iconSize = 28.dp, text = false)
            }
        }
    }
}

@Composable
fun SpielmenueDialog(
    titel: String,
    beiSchliessen: () -> Unit,
    regelwerkAbschnitt: RegelwerkAbschnitt = LocalRegelwerkAbschnitt.current,
    inhalt: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = beiSchliessen,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.9f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(titel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = beiSchliessen) { Text("Schließen") }
                }
                RegelwerkSchaltflaeche(regelwerkAbschnitt, Modifier.padding(horizontal = 10.dp))
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp)) {
                    inhalt()
                }
            }
        }
    }
}
