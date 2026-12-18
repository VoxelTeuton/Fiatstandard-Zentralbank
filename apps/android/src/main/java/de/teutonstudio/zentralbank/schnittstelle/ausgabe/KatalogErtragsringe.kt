package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ring
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.spielbrett.*

private val faktorfarben = mapOf(1 to Color(0xFF5898DE), 2 to Color(0xFF29BDA3), 3 to Color(0xFFFFB733))

/** Je Entfernung eine Fläche. Die zwei mittleren Ringe des Hauptbahnhofs haben beide Faktor 2. */
internal class KatalogEinzug(val typ: EckGebaeudeTyp) {
    private val mitte = KartenEcke(0, 0)
    private val kueste = typ.frachterLiegeplaetze > 0
    // Ein zusätzlicher Gitterring gehört zum Einzug, ein weiterer zeigt die Umgebung.
    private val reichweite = typ.einzugsRadius + 1
    private val insel = KartenHexagon(radius = reichweite + 1)
    // Gleichmäßig verteilte Tore. An der Küste zeigen alle Zufahrten ins Landesinnere.
    private val ziele = listOf(KartenEcke(-1, -2), KartenEcke(1, -2), KartenEcke(2, 0),
        KartenEcke(1, 2), KartenEcke(-1, 2), KartenEcke(-2, 0))
    private val schienen = when {
        kueste -> ziele.take(typ.maximaleSchienenrichtungen)
        typ.maximaleSchienenrichtungen == 3 -> ziele.filterIndexed { i, _ -> i % 2 == 0 }
        typ.maximaleSchienenrichtungen == 4 -> ziele.filter { it.y != 0 }
        else -> ziele
    }.map { KartenKante.zwischen(mitte, it) }
    private val land = insel.felder().filterTo(linkedSetOf()) { feld ->
        // Die beiden flachen Landzungen liegen neben der Hafeneinfahrt.
        !kueste || feld.zeile < 0 || (feld.zeile == 0 && mitte.ring(feld) > reichweite)
    }.apply { schienen.forEach { addAll(angrenzendeFelder(it)) } }
    private val faktoren = KartenAuswertung.einzugsFaktoren(land, true, mitte, typ)
    val ringe = faktoren.keys.groupBy(mitte::ring).toSortedMap().values.map { felder ->
        val faktor = faktoren.getValue(felder.first())
        // Die Schilder stehen vom Gebäude nach rechts in einer Reihe, auch an der Küste.
        val reihe = if (kueste) -1 else 0
        val sortiert = felder.sortedWith(compareBy<KartenFeld> { it.zeile != reihe }.thenByDescending { it.spalte })
        Wirtschaftsring(mitte, SpielerId("Reich"), faktorfarben.getValue(faktor), faktor, sortiert, festeFaktorfarbe = true)
    }
    private val grund = Spielbrett3DModell(
        hexagon = insel,
        auflagen = land.map { feld ->
            val x = feld.ecken().sumOf { it.x }
            val boden = when {
                feld in faktoren -> GelaendeTyp.EBENE
                feld.zeile < 0 && x < -3 * reichweite -> GelaendeTyp.GEBIRGE
                feld.zeile < -1 || x > 3 * reichweite -> GelaendeTyp.WALD
                else -> GelaendeTyp.EBENE
            }
            DreieckAuflage(feld.zu3DPosition(), GelaendeDarstellung.getValue(boden))
        },
        kantenObjekte = schienen.map { kante ->
            KantenObjektAuflage(kante, SpielObjektTyp("Schiene", Color(0xFF254654), SpielObjektForm.SCHIENE))
        },
        eckObjekte = listOf(EckObjektAuflage(mitte, SpielObjektTyp(typ.name, Color(0xFF117C90),
            SpielObjektForm.valueOf(typ.name), istVerwaltungsstandort = true))),
    )

    fun modell(auswahl: Int?) = grund.copy(
        wirtschaftsringe = ringe.filterIndexed { index, _ -> auswahl == null || auswahl == index },
    )
}

@Composable
internal fun KatalogErtragsringe(typ: EckGebaeudeTyp, titel: String) {
    val einzug = remember(typ) { KatalogEinzug(typ) }
    var auswahl by rememberSaveable(typ) { mutableStateOf<Int?>(null) }
    val modell = remember(einzug, auswahl) { einzug.modell(auswahl) }
    val schraeg = BetrachtungsTransformation(zoom = 1.04f, neigungGrad = 52f,
        fokusZ = if (typ.frachterLiegeplaetze > 0) -1.6f else .24f * modell.hexagon.radius)
    val kamera = rememberBetrachtungsTransformationsStatus(schraeg)
    val blatt = blattFarben
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KatalogBrettKopf("Ertragsringe", kamera, schraeg)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val legendenBreite = 188.dp * LocalDensity.current.fontScale
            val breit = maxWidth >= 540.dp * LocalDensity.current.fontScale
            val vorschau: @Composable (Modifier) -> Unit = { platz ->
                val szene = LocalKatalogVorschau.current
                val beschreibung = "$titel in 3D. " + einzug.ringe.mapIndexed { i, ring ->
                    "Ring ${i + 1} mit ${ring.felder.size} Landfeldern und Faktor ${ring.faktor}"
                }.joinToString(". ") + ". Maximal ${typ.maximaleSchienenrichtungen} Schienenanschlüsse."
                Spielbrett3D(modell, modifier = platz.clip(RoundedCornerShape(10.dp))
                    .testTag("ertragsringe-${typ.name}").drehbareKatalogSzene(kamera, beschreibung),
                    betrachtungsStatus = kamera, eingabeAktiv = false, eingebetteteVorschau = true,
                    statischeVorschau = szene != null && !szene.bereit(),
                    vorschauAktiv = szene?.aktiv)
            }
            val legende: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Ertrag je Feld", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { auswahl = null }, enabled = auswahl != null,
                            modifier = Modifier.testTag("ringe-alle")) { Text("Alle") }
                    }
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = if (breit) 1 else 2) {
                        einzug.ringe.forEachIndexed { index, ring ->
                            val aktiv = index == auswahl
                            Surface(onClick = { auswahl = if (aktiv) null else index },
                                modifier = Modifier.weight(1f).testTag("ertragsring-${index + 1}")
                                    .semantics { selected = aktiv },
                                color = if (aktiv) blatt.kopf else blatt.auswahl,
                                contentColor = if (aktiv) Color.White else blatt.text,
                                shape = RoundedCornerShape(8.dp)) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(14.dp).background(ring.farbe, CircleShape))
                                    Column(Modifier.weight(1f)) {
                                        Text("Ring ${index + 1}", style = MaterialTheme.typography.titleSmall)
                                        Text("${ring.felder.size} Felder", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text("×${ring.faktor}", style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                }
            }
            if (breit) {
                val hoehe = ((maxWidth - legendenBreite - 16.dp) / 1.35f).coerceIn(260.dp, 400.dp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    vorschau(Modifier.weight(1f).height(hoehe))
                    Box(Modifier.width(legendenBreite)) { legende() }
                }
            } else Column {
                vorschau(Modifier.fillMaxWidth().aspectRatio(1.26f))
                legende()
            }
        }
    }
}
