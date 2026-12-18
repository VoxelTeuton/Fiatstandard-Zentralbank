package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.gruppenBewegungsKosten
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsKosten
import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsUntergrund
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*

private fun KartenKante.koordinaten() = "(${anfang.x}, ${anfang.y}) – (${ende.x}, ${ende.y})"

private fun BewegungsUntergrund.titel() = when (this) {
    BewegungsUntergrund.SCHIENE -> "Schiene"
    BewegungsUntergrund.GELAENDE -> "Gelände"
    BewegungsUntergrund.GEBIRGE -> "Gebirge"
    BewegungsUntergrund.SEE -> "Seekante"
}

internal val SpielObjektForm.truppenTyp: KriegsEinheitTyp?
    get() = when (this) {
        SpielObjektForm.PANZER -> KriegsEinheitTyp.PANZER
        SpielObjektForm.KRIEGSSCHIFF -> KriegsEinheitTyp.KRIEGSSCHIFF
        else -> null
    }

internal fun bewegungstarife(typ: KriegsEinheitTyp, anzahl: Int): String =
    BewegungsUntergrund.entries.filter { (it == BewegungsUntergrund.SEE) == (typ == KriegsEinheitTyp.KRIEGSSCHIFF) }
        .joinToString(" · ") { "${it.titel()} ${gruppenBewegungsKosten(anzahl, it.grundkosten)}" }

@Composable
internal fun KostenJeKante(typ: KriegsEinheitTyp, anzahl: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val rohstoff = typ.bewegungsRohstoff
        Image(rememberSpielIcon(rohstoff.rohstoffIconPfad(), 28.dp), rohstoff.kartenName(), Modifier.size(28.dp))
        Column {
            Text(bewegungstarife(typ, anzahl), style = MaterialTheme.typography.bodySmall)
            if (typ == KriegsEinheitTyp.PANZER) {
                val tarif = gruppenBewegungsKosten(anzahl, BewegungsUntergrund.SEE.grundkosten)
                Text("Frachter · $tarif Schweröl je Seekante", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Auch für große Gruppen bleibt es bei einem Symbol je Betrag. */
@Composable
private fun Verbrauch(rohstoff: Rohstoff, menge: Int, gesamt: Boolean = false) {
    val groesse = if (gesamt) 36.dp else 32.dp
    Row(Modifier.clearAndSetSemantics { contentDescription = "$menge × ${rohstoff.kartenName()}" },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(menge.toString(), fontWeight = FontWeight.Bold,
            style = if (gesamt) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
        Image(rememberSpielIcon(rohstoff.rohstoffIconPfad(), groesse), null, Modifier.size(groesse))
    }
}

@Composable
internal fun BewegungsDialog(
    kosten: BewegungsKosten,
    titel: String,
    bestaetigung: String,
    aktiv: Boolean,
    fehler: String?,
    beiAbbrechen: () -> Unit,
    beiBestaetigen: () -> Unit,
) {
    val kanten = kosten.abschnitte.size
    val strecke = if (kanten == 1) "1 Kante" else "$kanten Kanten"
    val einheiten = when (kosten.typ) {
        KriegsEinheitTyp.PANZER -> "${kosten.anzahl} Panzer"
        KriegsEinheitTyp.KRIEGSSCHIFF -> if (kosten.anzahl == 1) "1 Kriegsschiff" else "${kosten.anzahl} Kriegsschiffe"
    }
    val fehlend = kosten.fehlend
    SpielDialog(onDismissRequest = beiAbbrechen, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val farben = blattFarben
        Leseblatt(Modifier.padding(12.dp).widthIn(max = 456.dp).fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().background(farben.kopf).padding(horizontal = 20.dp, vertical = 13.dp)) {
                Text(titel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Elfenbein)
                Text("$einheiten · $strecke", style = MaterialTheme.typography.bodyMedium, color = Gold)
            }
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                itemsIndexed(kosten.abschnitte) { index, abschnitt ->
                    if (index > 0) HorizontalDivider(color = farben.text.copy(alpha = .13f))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.background(farben.auswahl, CircleShape).sizeIn(minWidth = 30.dp, minHeight = 30.dp),
                            contentAlignment = Alignment.Center) {
                            Text((index + 1).toString(), Modifier.padding(horizontal = 4.dp),
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            val transport = kosten.typ == KriegsEinheitTyp.PANZER && abschnitt.untergrund == BewegungsUntergrund.SEE
                            Text(if (transport) "Frachter" else abschnitt.untergrund.titel(), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold)
                            Text(abschnitt.kante.koordinaten(), style = MaterialTheme.typography.bodySmall,
                                color = farben.text.copy(alpha = .78f))
                        }
                        Verbrauch(abschnitt.rohstoff, abschnitt.menge)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(farben.auswahl).padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Gesamt", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for ((art, menge) in kosten.mengen) Verbrauch(art, menge, gesamt = true)
                    }
                }
                if (kosten.anzahl > 1) {
                    Text("Gruppenrabatt bereits abgezogen", style = MaterialTheme.typography.bodySmall)
                }
                if (fehlend.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Fehlend", Modifier.weight(1f), color = farben.warnung, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for ((art, menge) in fehlend) Verbrauch(art, menge)
                        }
                    }
                } else if (fehler != null) {
                    Text(fehler, color = farben.warnung, style = MaterialTheme.typography.bodyMedium)
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                itemVerticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = beiAbbrechen) { Text("Abbrechen") }
                Button(onClick = beiBestaetigen, enabled = aktiv && fehlend.isEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Tannengruen, contentColor = Elfenbein)) {
                    Text(bestaetigung)
                }
            }
        }
    }
}
