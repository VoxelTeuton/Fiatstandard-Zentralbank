package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsbeleg
import de.teutonstudio.zentralbank.schnittstelle.theme.Elfenbein
import de.teutonstudio.zentralbank.schnittstelle.theme.Gold
import de.teutonstudio.zentralbank.schnittstelle.theme.Tinte

@Composable
internal fun UrkundenPapier(inhalt: @Composable ColumnScope.() -> Unit) {
    val dunkel = MaterialTheme.colorScheme.surface.luminance() < .5f
    val linie = if (dunkel) Gold else Color(0xFFB17C2C)
    Surface(color = if (dunkel) Tinte else Elfenbein, contentColor = if (dunkel) Elfenbein else Tinte) {
        Column(Modifier.fillMaxWidth().padding(5.dp).border(1.dp, linie).padding(3.dp)
            .border(.75.dp, linie).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            content = inhalt)
    }
}

@Composable
internal fun Urkunde(beleg: Handelsbeleg) {
    val angebot = beleg.leistung
    UrkundenPapier {
        Text("HANDELSVERTRAG   /   ${beleg.nummer}", style = MaterialTheme.typography.labelLarge)
        Text("Runde ${beleg.runde} · ${beleg.phase}", style = MaterialTheme.typography.titleLarge)
        Text("${angebot.anbieter.wert} gibt ${leistung(angebot.angebotenerGeldbetrag, angebot.angeboteneRohstoffe)}")
        Text("${beleg.kaeuferOderPartner.wert} gibt ${leistung(angebot.geforderterGeldbetrag, angebot.geforderteRohstoffe)}")
        Zeichnung(angebot.anbieter.wert, angebot.kuerzel)
        Zeichnung(beleg.kaeuferOderPartner.wert, beleg.gegenzeichnung)
    }
}

@Composable
private fun Zeichnung(name: String, kuerzel: String) {
    Text(name, style = MaterialTheme.typography.labelLarge)
    val bild = remember(kuerzel) { stiftZeichnung(kuerzel) }
    if (bild != null) Tintenbild(bild) else Text(if (kuerzel.isBlank()) "Ohne Kürzel bestätigt" else "Kürzel · $kuerzel")
    HorizontalDivider()
}

@Composable
internal fun BelegVerweis(beleg: Handelsbeleg) {
    var offen by rememberSaveable(beleg.nummer) { mutableStateOf(false) }
    Surface(onClick = { offen = true }, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${beleg.nummer} · Runde ${beleg.runde}", style = MaterialTheme.typography.titleMedium)
                Text("${beleg.leistung.anbieter.wert} · ${beleg.kaeuferOderPartner.wert}", style = MaterialTheme.typography.bodyMedium)
            }
            Text("Urkunde öffnen", Modifier.widthIn(max = 102.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (offen) SpielVollbildDialog("Handelsvertrag · ${beleg.nummer}", { offen = false }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.widthIn(max = 610.dp)) { Urkunde(beleg) }
        }
    }
}

@Composable
internal fun UrkundenArchiv(belege: List<Handelsbeleg>, schliessen: () -> Unit) {
    SpielVollbildDialog("Handelsurkunden", schliessen) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            if (belege.isEmpty()) Text("Für dich liegen noch keine Handelsurkunden vor.")
            else LazyColumn(Modifier.widthIn(max = 660.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(belege.asReversed(), key = { it.nummer }) { BelegVerweis(it) }
            }
        }
    }
}
