package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    reiter: (@Composable () -> Unit)? = null,
    hauptseite: Boolean = false,
    mitNavigation: Boolean = true,
    mitBestand: Boolean = true,
    zustandsId: String = titel,
    schliessbar: Boolean = true,
    inhalt: @Composable () -> Unit,
) {
    val leisten = LocalSpielleisten.current.takeIf { mitNavigation }
    val ebene = remember { Spielebene() }
    val unten = LocalVonUnten.current
    // Ein direkt am Brett geöffneter Artikel hat keinen übergeordneten Bereich,
    // der ihn bei einem Wechsel aus der Komposition entfernt.
    val einzelseite = leisten != null && !hauptseite && leisten.vorWechsel == null
    val zustand = if (einzelseite) requireNotNull(leisten).seiten.zustand else rememberSaveableStateHolder()
    val schluessel = if (einzelseite) "brett:$zustandsId" else "inhalt"
    val schliessen = {
        if (einzelseite) zustand.removeState(schluessel)
        beiSchliessen()
    }
    val vorWechsel = leisten?.vorWechsel ?: if (einzelseite) beiSchliessen else ({})
    val eltern = LocalSpielleisten.current?.ebene
    if (eltern != null) DisposableEffect(eltern) {
        eltern.kinder++
        onDispose { eltern.kinder-- }
    }
    SpielDialog(
        onDismissRequest = if (schliessbar) beiMinimieren ?: schliessen else ({}),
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
            val sichtbar = if (ebene.kinder == 0) Modifier else Modifier.clearAndSetSemantics { }
            Column(sichtbar.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                if (leisten != null) leisten.kopf(vorWechsel)
                else if (mitBestand) LocalBestandszeile.current?.invoke()
                BoxWithConstraints(Modifier.fillMaxWidth().background(if (standard) Tannengruen else farben.kopf)) {
                    val kompakt = maxWidth < 620.dp * LocalDensity.current.fontScale
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = if (standard || kompakt) 60.dp else 72.dp)
                            .padding(start = if (kompakt) 12.dp else 22.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (leisten == null && !standard && !kompakt) MarkSiegel(klein = true)
                        if (reiter != null) {
                            Box(Modifier.weight(1f)) { reiter() }
                        } else {
                            val platz = if (kompakt || kontext == null) Modifier.weight(1f) else Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * .5f)
                            Text(titel, platz.semantics { heading() },
                                style = if (kompakt) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, color = Elfenbein)
                            if (!kompakt && kontext != null) {
                                Text(kontext, Modifier.weight(1f), color = Elfenbein, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (beiMinimieren != null) {
                            if (reiter != null && kompakt) {
                                IconButton(onClick = beiMinimieren,
                                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Minimieren" },
                                    colors = IconButtonDefaults.iconButtonColors(contentColor = Elfenbein)) {
                                    Symbol(Zeichen.Minimieren)
                                }
                            } else TextButton(onClick = beiMinimieren) { Text("Minimieren", color = Elfenbein) }
                        }
                        val symbol = if (rueckweg == null) Zeichen.Schliessen else Zeichen.Zurueck
                        val label = rueckweg ?: "Schließen"
                        if (schliessbar && kompakt && !standard) IconButton(onClick = schliessen,
                            modifier = Modifier.size(48.dp).semantics { contentDescription = label },
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Elfenbein)) {
                            Symbol(symbol)
                        } else if (schliessbar) SpielTaste(label, symbol, beiKlick = schliessen)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val kind = leisten?.let { Spielleisten(it.kopf, it.fuss, it.seiten, ebene, vorWechsel) }
                    CompositionLocalProvider(LocalSpielleisten provides kind) {
                        zustand.SaveableStateProvider(schluessel) { inhalt() }
                    }
                }
                if (unten && leisten != null) leisten.fuss(vorWechsel)
            }
        }
    }
}

internal enum class DialogReiter(val titel: String) {
    MARKTPLATZ(EventDatenseite.MARKTPLATZ.titel), AUSSENHANDEL(EventDatenseite.AUSSENHANDEL.titel),
    PREISE(EventDatenseite.PREISE.titel), URKUNDEN("Urkunden"),
    SALDO(EventDatenseite.SALDO.titel), SCHULDEN(EventDatenseite.SCHULDEN.titel),
    WAEHRUNGSPOLITIK(EventDatenseite.WAEHRUNGSPOLITIK.titel),
    VORRAETE("Vorräte nach Lagerort"), LAGER_3D("3D-Lageransicht"),
    PARTIE("Partie"), ENTWUERFE("Entwürfe"), REGELBUCH("Regelbuch"), PDF("Regelwerk als PDF"),
}

@Composable
internal fun DialogReiterLeiste(
    seiten: List<DialogReiter>, aktuell: DialogReiter, waehlen: (DialogReiter) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val breite = maxWidth / LocalDensity.current.fontScale
        val finanzen = DialogReiter.WAEHRUNGSPOLITIK in seiten
        val breit = breite >= (if (finanzen) 980.dp else 820.dp)
        val eng = breite < 560.dp || (seiten.size == 4 && breite < 660.dp) || (finanzen && breite < 860.dp)
        val rand = when {
            breit -> 42.dp
            finanzen && eng -> 5.dp
            eng -> 8.dp
            else -> 16.dp
        }
        val stil = when {
            breit -> MaterialTheme.typography.headlineSmall
            finanzen && breite < 610.dp -> MaterialTheme.typography.titleLarge.copy(fontSize = 14.sp, lineHeight = 20.sp)
            eng -> MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp)
            else -> MaterialTheme.typography.titleLarge
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
            seiten.forEach { seite ->
                key(seite) {
                    val aktiv = aktuell == seite
                    val fokus = remember { BringIntoViewRequester() }
                    LaunchedEffect(aktiv, breite) { if (aktiv) fokus.bringIntoView() }
                    Box(Modifier.testTag("spiel-bereich:${seite.name}").bringIntoViewRequester(fokus)
                        .heightIn(min = 48.dp).selectable(aktiv, role = Role.Tab) { if (!aktiv) waehlen(seite) }
                        .padding(horizontal = rand, vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(seite.titel, style = stil, color = Elfenbein, maxLines = 1,
                                textDecoration = if (aktiv) TextDecoration.Underline else TextDecoration.None)
                            EventDatenseite.entries.find { it.name == seite.name }?.untertitel?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                    color = if (aktiv) Gold else Elfenbein.copy(alpha = .8f))
                            }
                        }
                    }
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
