package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.BitmapCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlin.math.abs
import kotlin.math.roundToInt

private val aenderungen = linkedMapOf(
    Rohstoff.BRETTER to listOf(10, 0, -10, 4, 3, 12),
    Rohstoff.STAHL to listOf(3, 0, 6, 4, 3, 11),
)

internal class Bankbeispiel(val runden: Int, val fehlt: Boolean) {
    val korb = mapOf(Rohstoff.BRETTER to 2, Rohstoff.STAHL to 1)
    val zins = Basispunkte.prozent(2)
    private val basis = SpielZustand(spieler = emptyList(), warenkorb = korb, leitzins = zins).neuesRegelprofil()
    val politik = basis.geldpolitik
    val aktuell = runden + 1
    // Der Balken mit Index i steht für die abgeschlossene Runde i + 1.
    val fenster = (runden - politik.inflationsRunden).coerceAtLeast(0) until runden
    fun rate(art: Rohstoff, index: Int) = aenderungen.getValue(art)[index]
        .takeUnless { fehlt && art == Rohstoff.STAHL && index == 0 }
    val vergleiche = korb.keys.associateWith { art -> fenster.mapNotNull { rate(art, it) } }

    // Nur gleich viele gültige Vergleiche pro Ware lassen sich vor die Summe ziehen.
    val gemeinsamerFaktor = vergleiche.values.map { it.size }.distinct().singleOrNull()
    val nenner = if (gemeinsamerFaktor != null) {
        "$gemeinsamerFaktor × (${korb.values.joinToString(" + ")})"
    } else korb.entries.joinToString(" + ") { (art, anzahl) ->
        "$anzahl × ${vergleiche.getValue(art).size}"
    }

    // Ein hoher Startindex hält alle Beispieländerungen centgenau. Zins und Rundung folgen der Spielregel.
    private val ergebnis: Rundenwerte = run {
        val preise = (0 until runden).runningFold(korb.keys.associateWith { Geld.mark(100_000_000L) }) { alt, i ->
            alt.mapValues { (art, preis) -> (preis * (100 + aenderungen.getValue(art)[i])).geteiltDurch(100) }
        }
        val verlauf = preise.dropLast(1).mapIndexed { i, werte ->
            Rundenwerte(i + 1, if (i == 0 && fehlt) werte - Rohstoff.STAHL else werte, zins)
        }
        RundenAuswertung.naechsteRundenwerte(basis.copy(rundenzähler = aktuell,
            marktpreise = preise.last(), rundenStartMarktpreise = verlauf.last().marktpreise, rundenwerte = verlauf))
    }
    val inflation = requireNotNull(ergebnis.preisinflation)
    val leitzins = ergebnis.leitzins
}

private fun Basispunkte.kurz() = zuProzentString().removeSuffix(" %").trimEnd('0').trimEnd(',') + " %"

@Composable
internal fun KatalogKopf(eintrag: KatalogEintrag) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (eintrag.modell != null) KatalogTitelModell(KatalogZiel(KatalogBereich.WIRTSCHAFT, eintrag), 82.dp)
        else KatalogSymbol(eintrag, 46.dp)
        Text(eintrag.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun KatalogMenge(art: Rohstoff, menge: Int, groesse: Dp = 32.dp, vorzeichen: Boolean = false) {
    val name = rohstoffZiele.getValue(art).eintrag.titel
    Row(Modifier.clearAndSetSemantics { contentDescription = "$menge $name" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (vorzeichen && menge > 0) "+$menge" else menge.toString(), style = MaterialTheme.typography.titleMedium)
        Image(rememberSpielIcon(art.rohstoffIconPfad(), groesse), null, Modifier.size(groesse))
    }
}

@Composable
internal fun KatalogZentralbank() {
    var runden by rememberSaveable { mutableIntStateOf(5) }
    var luecke by rememberSaveable { mutableStateOf(false) }
    val beispiel = remember(runden, luecke) { Bankbeispiel(runden, luecke) }
    val blatt = blattFarben
    val farben = WirtschaftsFarben(blatt)
    val inflation = beispiel.inflation.kurz()
    val leitzins = beispiel.leitzins.kurz()
    LazyColumn(Modifier.fillMaxSize().testTag("katalog-detail-liste"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { KatalogKopf(zentralbank) }
        item {
            Surface(color = blatt.kopf, contentColor = Elfenbein, shape = RoundedCornerShape(12.dp)) {
                FlowRow(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bankwert("Preisinflation", inflation)
                    Bankwert("Ziel", beispiel.politik.inflationsziel.kurz())
                    Bankwert("Leitzins", "${beispiel.zins.kurz()} → $leitzins")
                }
            }
        }
        item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text("Beispiel · aktuelle Runde", style = MaterialTheme.typography.titleMedium)
                for (n in listOf(3, 5, 6)) FilterChip(runden == n, { runden = n },
                    label = { Text("Runde ${n + 1}") }, modifier = Modifier.testTag("bank-runden-$n"))
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                val skalierung = LocalDensity.current.fontScale
                if (maxWidth >= 550.dp * skalierung) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        WarenkorbTabelle(beispiel, farben, Modifier.width(166.dp * skalierung))
                        Column(Modifier.weight(1f)) { Aenderungsgraph(beispiel, farben) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WarenkorbTabelle(beispiel, farben, Modifier.fillMaxWidth())
                        Aenderungsgraph(beispiel, farben)
                    }
                }
            }
            if (0 in beispiel.fenster) {
                Row(Modifier.fillMaxWidth().testTag("bank-preisluecke")
                    .toggleable(luecke, role = Role.Checkbox, onValueChange = { luecke = it }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(luecke, onCheckedChange = null, modifier = Modifier.padding(10.dp))
                    Text("Erster Stahlpreis fehlt", style = MaterialTheme.typography.bodyMedium)
                }
            } else Text("${beispiel.aktuell - beispiel.politik.inflationsRunden} ≤ Runde < ${beispiel.aktuell}    →    Runden ${beispiel.fenster.first + 1}–$runden",
                style = MaterialTheme.typography.bodyMedium)
        }
        item("formeln") {
            BankRechnung("Preisinflation im Warenkorb", R.drawable.formel_inflation, 788.dp,
                "Für die letzten fünf abgeschlossenen Runden je Rohstoff die Anzahl mit der Preisinflation multiplizieren. " +
                    "Die Summe durch das Fünffache der Gesamtanzahl im Warenkorb teilen.") {
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            beispiel.korb.entries.forEachIndexed { index, (art, menge) ->
                                if (index != 0) Text("+")
                                KatalogMenge(art, menge, 24.dp)
                                val rate = beispiel.vergleiche.getValue(art).sum()
                                Text(if (rate >= 0) "× $rate %" else "× ($rate %)")
                            }
                        }
                        HorizontalDivider(color = blatt.text)
                        Text(beispiel.nenner, style = MaterialTheme.typography.titleMedium)
                    }
                    Text("= $inflation", color = farben.ertrag, style = MaterialTheme.typography.titleLarge)
                }
            }
            when (beispiel.gemeinsamerFaktor) {
                null -> Text("Fehlt ein Preis, entfällt nur dieser Vergleich. 0 % zählt mit.",
                    style = MaterialTheme.typography.bodySmall)
                beispiel.politik.inflationsRunden -> Unit
                else -> Text("Erst $runden abgeschlossene Runden → Faktor $runden.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        item("rohstoffrate") {
            BankRechnung("Einzelner Rohstoff", R.drawable.formel_preisrate, 652.dp,
                "Preisinflation eines Rohstoffs. Marktpreis durch den Marktpreis der Vorrunde, minus hundert Prozent.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KatalogMenge(Rohstoff.BRETTER, 1)
                        Markbetrag("100")
                        Text("→")
                        Markbetrag("110")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("110 % − 100 % =")
                        Text("+10 %", color = farben.ertrag, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item("marktpreis") {
            BankRechnung("Marktpreis", R.drawable.formel_marktpreis, 435.dp, "Gesamtumsatz geteilt durch gehandelte Menge") {
                MarktpreisTabelle(farben)
            }
            Text("Ohne Handel bleibt der letzte Preis.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            BankRechnung("Leitzins der nächsten Runde", R.drawable.formel_leitzins, 578.dp,
                "Leitzins plus Zinsänderung, mindestens null Prozent") {
                Text("${beispiel.zins.kurz()} → $leitzins", style = MaterialTheme.typography.titleLarge)
            }
            Text("Abstand zum Ziel · Prozentpunkte", style = MaterialTheme.typography.labelLarge)
            val abstand = abs(beispiel.inflation.wert - beispiel.politik.inflationsziel.wert)
            val normal = beispiel.politik.normaleAbweichung.wert
            val stark = beispiel.politik.starkeAbweichung.wert
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("unter 0,5" to "± 0", "ab 0,5" to "± 1", "ab 2" to "± 2").forEachIndexed { i, (grenze, schritt) ->
                    val aktiv = i == listOf(normal, stark).count { abstand >= it }
                    Surface(color = if (aktiv) blatt.kopf else blatt.auswahl, shape = RoundedCornerShape(8.dp),
                        contentColor = if (aktiv) Elfenbein else blatt.text, modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(grenze, style = MaterialTheme.typography.labelLarge)
                            Text(schritt, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            Text("Unter Ziel ↓    Über Ziel ↑    Untergrenze 0 %", style = MaterialTheme.typography.bodyMedium)
            Text("Bestehende Anleihen behalten ihren Zins.", style = MaterialTheme.typography.bodySmall)
            Text("Einstellbar bei der Gründung → Wirtschaft → Zentralbank", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Bankwert(titel: String, wert: String) {
    Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(titel, style = MaterialTheme.typography.labelMedium)
        Text(wert, style = MaterialTheme.typography.titleLarge, color = Gold)
    }
}

private fun WirtschaftsFarben.korbfarbe(art: Rohstoff) =
    if (art == Rohstoff.BRETTER) ertrag else blatt.messing

@Composable
private fun WarenkorbTabelle(beispiel: Bankbeispiel, farben: WirtschaftsFarben, modifier: Modifier) {
    val blatt = farben.blatt
    Surface(modifier.testTag("bank-warenkorb"), color = blatt.urkunde, contentColor = blatt.text,
        shape = RoundedCornerShape(10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Warenkorb", Modifier.padding(vertical = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().background(blatt.auswahl).padding(vertical = 5.dp)) {
                for (titel in listOf("Anzahl", "Rohstoff")) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(titel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            beispiel.korb.forEach { (art, anzahl) ->
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag("bank-korb-${art.name}"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(anzahl.toString(), style = MaterialTheme.typography.titleLarge)
                    }
                    VerticalDivider()
                    Box(Modifier.weight(1f).heightIn(min = 50.dp), contentAlignment = Alignment.Center) {
                        Image(rememberSpielIcon(art.rohstoffIconPfad(), 38.dp),
                            rohstoffZiele.getValue(art).eintrag.titel, Modifier.size(38.dp))
                        Box(Modifier.align(Alignment.CenterEnd).size(5.dp, 32.dp)
                            .background(farben.korbfarbe(art), RoundedCornerShape(3.dp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun Aenderungsgraph(beispiel: Bankbeispiel, farben: WirtschaftsFarben) {
    Text("Preisänderung je abgeschlossener Runde in %", style = MaterialTheme.typography.labelMedium)
    val blatt = farben.blatt
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gruppe = (maxWidth / beispiel.runden).coerceAtLeast(54.dp * LocalDensity.current.fontScale)
        Row(Modifier.horizontalScroll(rememberScrollState()).testTag("bank-graph")) {
            // Jede Säule hat ober- und unterhalb der Nulllinie denselben Maßstab.
            repeat(beispiel.runden) { index ->
                Column(Modifier.width(gruppe).alpha(if (index in beispiel.fenster) 1f else .35f),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(150.dp)) {
                        HorizontalDivider(Modifier.align(Alignment.Center), color = blatt.text.copy(alpha = .4f))
                        Row(Modifier.align(Alignment.Center).widthIn(max = 94.dp).fillMaxSize()) {
                            for (art in beispiel.korb.keys) {
                                val rate = beispiel.rate(art, index)
                                val farbe = farben.korbfarbe(art)
                                val hoehe = (abs(rate ?: 0) * 4).dp
                                val oben = (rate ?: 0) >= 0
                                Box(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics {
                                    contentDescription = "${rohstoffZiele.getValue(art).eintrag.titel}, " +
                                        (rate?.let { "$it Prozent" } ?: "kein Preisvergleich")
                                }) {
                                    if (rate != null) Box(Modifier.align(Alignment.Center)
                                        .offset(y = hoehe / if (oben) -2 else 2).width(17.dp).height(hoehe.coerceAtLeast(2.dp))
                                        .background(farbe, RoundedCornerShape(3.dp)))
                                    Text(when {
                                        rate == null -> "–"
                                        rate > 0 -> "+$rate"
                                        else -> "$rate"
                                    }, Modifier.align(Alignment.Center).offset(y = (hoehe + 11.dp) * if (oben) -1 else 1),
                                        style = MaterialTheme.typography.labelMedium, color = farbe, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Text("${index + 1}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun BankRechnung(titel: String, bild: Int, breite: Dp, beschreibung: String, beispiel: @Composable () -> Unit) {
    val blatt = blattFarben
    HorizontalDivider()
    val zielbreite = breite * LocalDensity.current.fontScale
    val formel = ImageBitmap.imageResource(bild)
    var gross by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val schmal = maxWidth < zielbreite
        // Mehrstufig verkleinern, damit feine Bruchstriche und Minuszeichen auch bei mdpi sichtbar bleiben.
        val breitePx = with(LocalDensity.current) {
            (if (schmal && !gross) maxWidth else zielbreite).roundToPx().coerceIn(1, formel.width)
        }
        val anzeige = remember(formel, breitePx) {
            if (breitePx == formel.width) formel else BitmapCompat.createScaledBitmap(formel.asAndroidBitmap(),
                breitePx, (formel.height * breitePx.toFloat() / formel.width).roundToInt().coerceAtLeast(1),
                null, false).asImageBitmap()
        }
        Column {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(titel, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (schmal) TextButton(onClick = { gross = !gross }, modifier = Modifier.testTag("formel-zoom-$bild")) {
                    Text(if (gross) "Einpassen" else "Vergrößern")
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                val platz = if (schmal && gross) Modifier.horizontalScroll(rememberScrollState()) else Modifier
                Image(anzeige, beschreibung, platz.width(zielbreite).aspectRatio(anzeige.width.toFloat() / anzeige.height),
                    colorFilter = ColorFilter.tint(blatt.text), filterQuality = FilterQuality.Medium)
                beispiel()
            }
        }
    }
}

@Composable
private fun MarktpreisTabelle(farben: WirtschaftsFarben) {
    val breite = 150.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.width(breite).testTag("bank-marktpreis"), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row {
            val kopf = Modifier.weight(1f).height(32.dp).semantics { heading() }
            Image(rememberSpielIcon(Rohstoff.BRETTER.rohstoffIconPfad(), 32.dp), "Bretter", kopf)
            Spacer(Modifier.weight(1f))
            Image(rememberSpielIcon(R.drawable.katalog_mark, 32.dp), "Mark", kopf)
        }
        Preiszeile(2, "→", "10")
        Preiszeile(10, "→", "70")
        HorizontalDivider(color = farben.blatt.text.copy(alpha = .5f))
        val preis = Handelsumsatz(Geld.mark(80), 12).stueckpreis.zuMarkString().substringBefore(' ')
        Preiszeile(1, "≈", preis, farben.ertrag)
    }
}

@Composable
private fun Preiszeile(menge: Int, zeichen: String, betrag: String, farbe: Color = LocalContentColor.current) {
    Row {
        val spalte = Modifier.weight(1f)
        val stil = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, color = farbe)
        Text(menge.toString(), spalte, style = stil)
        Text(zeichen, spalte, style = stil)
        Text(betrag, spalte, style = stil)
    }
}

@Composable
private fun Markbetrag(wert: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(wert, style = MaterialTheme.typography.titleMedium)
        Image(rememberSpielIcon(R.drawable.katalog_mark, 24.dp), "Mark", Modifier.size(24.dp))
    }
}
