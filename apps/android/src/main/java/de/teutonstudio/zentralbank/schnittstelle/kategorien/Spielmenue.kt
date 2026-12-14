package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielui.LocalEntwuerfeOeffnen
import de.teutonstudio.zentralbank.spielui.UrkundenArchiv
import de.teutonstudio.zentralbank.fachlogik.modell.belegeFuer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenRohstoffBestand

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
    beiBrett: () -> Unit = {},
    beiHandel: (() -> Unit)? = null,
    planTaste: (@Composable () -> Unit)? = null,
    kartenInhalt: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val spielerId = rohstoffPlan?.spieler ?: zustand.aktiverSpieler
    val spieler = zustand.spieler.firstOrNull { it.id == spielerId }
    val phase = when ((rohstoffPlan?.phase ?: zustand.zugStatus?.phase)
        .takeIf { zustand.spielabschnitt != Spielabschnitt.RUNDE_NULL }) {
        ZugPhase.Prozug -> "Prozug"
        ZugPhase.Epizug -> "Epizug"
        null -> "Startaufbau"
    }
    var offen by rememberSaveable(spielerId?.wert) { mutableStateOf<BrettMenue?>(null) }
    var regelbuch by rememberSaveable { mutableStateOf(false) }
    var urkunden by rememberSaveable(spielerId?.wert) { mutableStateOf(false) }
    val kopf: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth().background(blattFarben.kopf)) {
                val kompakt = maxWidth < 720.dp
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!kompakt) MarkSiegel(klein = true)
                    Column(Modifier.widthIn(max = if (kompakt) 155.dp else 295.dp).padding(end = 14.dp)) {
                        Text(if (kompakt) spieler?.name ?: "Spiel" else "Der Fiatstandard",
                            color = Elfenbein, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = if (kompakt) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                        val name = if (kompakt || spieler == null) "" else "${spieler.name} · "
                        Text("${name}Runde ${zustand.rundenzähler} · $phase", color = Gold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    SpielTaste("Brett", Zeichen.Karte, betont = offen == null && aktiverBereich == null, beiKlick = beiBrett)
                    BrettMenue.entries.forEach { ziel ->
                        if (ziel == BrettMenue.BOTS && kopfRechts == null) return@forEach
                        Box {
                            SpielTaste(ziel.titel, ziel.symbol, betont = offen == ziel) { offen = ziel }
                            if (ziel == BrettMenue.BOTS) {
                                if (offen == ziel) SpielDialog(onDismissRequest = { offen = null }) {
                                    Surface(shape = MaterialTheme.shapes.large) {
                                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.End) {
                                            kopfRechts?.invoke()
                                            TextButton(onClick = { offen = null }) { Text("Schließen") }
                                        }
                                    }
                                }
                            } else DropdownMenu(expanded = offen == ziel, onDismissRequest = { offen = null }) {
                                @Composable fun eintrag(text: String, tag: String = text, aktion: () -> Unit) {
                                    DropdownMenuItem(text = { Text(text) }, modifier = Modifier.testTag(tag),
                                        onClick = { offen = null; aktion() })
                                }
                                @Composable fun bereich(b: SpielmenueBereich) {
                                    eintrag(b.beschriftung, "spiel-bereich:${b.name}") { beiBereich(b) }
                                }
                                when (ziel) {
                                    BrettMenue.HANDEL -> {
                                        if (beiHandel != null) eintrag("Handel vereinbaren", aktion = beiHandel)
                                        bereich(SpielmenueBereich.MARKTPLATZ)
                                        bereich(SpielmenueBereich.AUSSENHANDEL)
                                        if (spielerId != null) eintrag("Handelsurkunden") { urkunden = true }
                                    }
                                    BrettMenue.FINANZEN -> {
                                        Text("Leitzins ${zustand.leitzins.zuProzentString()}", Modifier.padding(16.dp),
                                            style = MaterialTheme.typography.labelLarge)
                                        bereich(SpielmenueBereich.SALDO)
                                        bereich(SpielmenueBereich.SCHULDEN)
                                    }
                                    BrettMenue.MEHR -> {
                                        Text(listOfNotNull(zugText.takeIf { it.isNotBlank() }, zugZeitText?.let { "$it Uhr" })
                                            .joinToString(" · "), Modifier.padding(16.dp).widthIn(max = 240.dp),
                                            style = MaterialTheme.typography.bodySmall)
                                        LocalEntwuerfeOeffnen.current?.let { eintrag("Entwürfe", aktion = it) }
                                        eintrag("Regelbuch") { regelbuch = true }
                                        HorizontalDivider()
                                        eintrag("Spielstand beenden", aktion = beiSpielBeenden)
                                    }
                                    BrettMenue.BOTS -> Unit
                                }
                            }
                        }
                    }
                }
            }
            Surface(color = blattFarben.kopf, contentColor = Elfenbein) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Bestand", color = Gold, style = MaterialTheme.typography.bodySmall)
                    MarkSymbol()
                    Text(spieler?.geldkonto?.zuMarkString() ?: "–", style = MaterialTheme.typography.bodyMedium)
                    RohstoffBestandsGruppen(rohstoffPlan) { spieler?.rohstoffe?.get(it) ?: 0 }
                }
            }
        }
    }
    val fuss: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().background(blattFarben.kopf).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                SpielTaste("Aktionen", Zeichen.Ebenen, Modifier.testTag("spiel-bereich:AKTIONEN"),
                    betont = aktiverBereich == SpielmenueBereich.AKTIONEN) { beiBereich(SpielmenueBereich.AKTIONEN) }
                if (beiVorraeten != null) SpielTaste("Vorräte", Zeichen.Lager, beiKlick = beiVorraeten)
                planTaste?.invoke()
            }
            SpielTaste(phasenAktion, Zeichen.Ende, betont = phasenAktionAktiv, aktiv = phasenAktionAktiv, beiKlick = beiZugBeenden)
        }
    }
    SpielrandLayout(kopf, { Box(Modifier.size(0.dp)) }, modifier, unterleiste = fuss, spielbrett = kartenInhalt)
    if (regelbuch) Regelbuch { regelbuch = false }
    if (urkunden && spielerId != null) {
        UrkundenArchiv(zustand.belegeFuer(spielerId)) { urkunden = false }
    }
}

private enum class BrettMenue(val titel: String, val symbol: Zeichen) {
    HANDEL("Handel", Zeichen.Handel),
    FINANZEN("Finanzen", Zeichen.Finanzen),
    MEHR("Mehr", Zeichen.Menue),
    BOTS("Bots", Zeichen.Spieler),
}

@Composable
internal fun RohstoffBestandsGruppen(rohstoffPlan: PhasenRohstoffBestand? = null, bestand: (Rohstoff) -> Int) {
    var katalogRohstoff by rememberSaveable { mutableStateOf<Rohstoff?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Rohstoff.entries.forEach { art ->
            RohstoffBestandsKarte(art, bestand(art), rohstoffPlan) { katalogRohstoff = art }
        }
    }
    katalogRohstoff?.let { KatalogDialog(it) { katalogRohstoff = null } }
}

@Composable
private fun RohstoffBestandsKarte(rohstoff: Rohstoff, bestand: Int, plan: PhasenRohstoffBestand?, beiKlick: () -> Unit) {
    val darstellung = rohstoff.zuRohstoffe()
    val name = darstellung.str.replaceFirstChar(Char::uppercase)
    val oben = plan?.phasenstart?.getOrDefault(rohstoff, 0) ?: bestand
    val unten = plan?.mitPlan?.getOrDefault(rohstoff, 0)
    val richtung = unten?.compareTo(requireNotNull(plan).ohnePlan.getOrDefault(rohstoff, 0)) ?: 0
    val vorschaufarbe = when {
        richtung < 0 -> Color(0xFFFFB694)
        richtung > 0 -> Color(0xFF91E5A5)
        else -> LocalContentColor.current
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
        color = Color.Transparent,
        contentColor = LocalContentColor.current,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).testTag("rohstoff-symbol:${rohstoff.name}"),
                contentAlignment = Alignment.Center,
            ) {
                zeigeRohstoff(rohstoff = darstellung, iconSize = 48.dp, text = false)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(oben.toString(), Modifier.testTag("rohstoff-start:${rohstoff.name}"),
                    style = MaterialTheme.typography.titleSmall)
                if (unten != null) {
                    Text(unten.toString(), Modifier.testTag("rohstoff-plan:${rohstoff.name}"),
                        color = vorschaufarbe, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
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
    SpielDialog(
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
