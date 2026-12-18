package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.bauteilIconPfadOderNull
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlin.math.*

class BauEbene internal constructor(
    internal val bau: Bauzustand,
    internal val pruefung: BauortPruefung?,
    internal val aktiv: Boolean,
    internal val freiraum: PaddingValues,
) {
    internal val ringOffen get() = !pruefung?.auswahl?.optionen.isNullOrEmpty()
}

private fun Bauoption.icon(): Int? {
    if ((auftrag?.ereignis as? SpielEreignis.OffshoreAusgefuehrt)?.aktion is SpielAktion.Offshore.BohrinselBauen)
        return de.teutonstudio.zentralbank.R.drawable.wirtschaftseinheit_bohrinsel
    return when (val e = auftrag?.ereignis) {
        is SpielEreignis.KartenBelegungEntfernt -> BauteilTyp.EISENBAHNLINIE
        is SpielEreignis.EckGebaeudeAufgewertet -> BauteilTyp.valueOf(e.zu.name)
        is SpielEreignis.EckGebaeudeGebaut -> BauteilTyp.valueOf(e.typ.name)
        else -> werkzeug.startBauteil ?: BauteilTyp.FRACHTSCHIFF
    }.bauteilIconPfadOderNull()
}

internal fun Bauoption.gruppe() = when (werkzeug) {
    SpielKartenWerkzeug.VIEHHOF, SpielKartenWerkzeug.ANGLER, SpielKartenWerkzeug.METZGER,
    SpielKartenWerkzeug.ACKERBAU, SpielKartenWerkzeug.WINDMUEHLE, SpielKartenWerkzeug.BAECKER -> "Landwirtschaft"
    SpielKartenWerkzeug.FOERSTER, SpielKartenWerkzeug.LEHMINE, SpielKartenWerkzeug.EISENMINE,
    SpielKartenWerkzeug.KOHLEMINE, SpielKartenWerkzeug.BOHRTURM -> "Rohstoffe"
    SpielKartenWerkzeug.SCHREINER, SpielKartenWerkzeug.ZIEGELBRENNER, SpielKartenWerkzeug.RAFFINERIE,
    SpielKartenWerkzeug.SYNTHETIK_RAFFINERIE, SpielKartenWerkzeug.STAHLFABRIK -> "Verarbeitung"
    else -> "Infrastruktur"
}

internal data class BauringEintrag(val option: Bauoption, val gruppe: String? = null) {
    val titel get() = gruppe ?: option.titel
}

internal fun bauringEintraege(optionen: List<Bauoption>, gruppe: String? = null): List<BauringEintrag> {
    if (gruppe == null && optionen.size > 6) {
        return optionen.groupBy { it.gruppe() }.map { (name, auswahl) ->
            BauringEintrag(auswahl.first(), name.takeIf { auswahl.size > 1 })
        }
    }
    val auswahl = if (gruppe == null) optionen else optionen.filter { it.gruppe() == gruppe }
    return auswahl.map { BauringEintrag(it) }
}

/** Nur Start und Ziel der aktuellen Auswahl werden markiert. */
internal fun BauEbene.anker(geometrie: SpielbrettGeometrie): Map<KartenOrt, List<BrettPunkt>> {
    val orte = buildSet {
        bau.ort?.let(::add)
        bau.von?.let(::add)
    }
    return orte.associateWith { ort ->
        when (ort) {
            is KartenOrt.Feld -> geometrie.dreieck(ort.position.zu3DPosition()).ecken
            is KartenOrt.Ecke -> listOfNotNull(geometrie.punkt(ort.position))
            is KartenOrt.Kante -> listOfNotNull(geometrie.punkt(ort.position.anfang), geometrie.punkt(ort.position.ende))
        }
    }
}

internal typealias Baupunkte = Map<KartenOrt, List<Offset>>

@Composable
internal fun BauEbene.Zeichnen(punkte: State<Baupunkte>, modifier: Modifier) {
    val ziel = bau.ort
    val anker = punkte.value[ziel]?.takeIf { it.isNotEmpty() }?.let { it.reduce(Offset::plus) / it.size.toFloat() }
    Box(modifier.clipToBounds()) {
        Canvas(Modifier.matchParentSize()) {
            for ((ort, p) in punkte.value) {
                val breite = 3.dp.toPx()
                when (ort) {
                    is KartenOrt.Feld -> {
                        val feld = Path().apply {
                            moveTo(p.first().x, p.first().y)
                            p.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        drawPath(feld, Gold.copy(alpha = .23f))
                        drawPath(feld, Gold, style = Stroke(breite))
                    }
                    is KartenOrt.Kante -> if (p.size == 2) {
                        drawLine(Tinte, p[0], p[1], breite + 2.dp.toPx(), StrokeCap.Round)
                        drawLine(Gold, p[0], p[1], breite, StrokeCap.Round)
                    }
                    is KartenOrt.Ecke -> p.firstOrNull()?.let {
                        drawCircle(Tinte, 12.dp.toPx(), it, style = Stroke(breite + 2.dp.toPx()))
                        drawCircle(Gold, 12.dp.toPx(), it, style = Stroke(breite))
                    }
                }
            }
        }
        if (anker != null && ringOffen && !bau.details) {
            val auswahl = requireNotNull(pruefung).auswahl
            if (auswahl.info != null || auswahl.optionen.any { it.auftrag?.ereignis is SpielEreignis.OffshoreAusgefuehrt }) {
                Seemenue(anker, auswahl)
            } else Bauring(anker, auswahl.optionen)
        }
    }
}

/** Die beiden Schiffsaktionen brauchen auch bei wenig Platz eine sichtbare Beschriftung. */
@Composable
private fun BauEbene.Seemenue(anker: Offset, auswahl: Bauauswahl) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = freiraum.calculateTopPadding() + 6.dp,
        bottom = freiraum.calculateBottomPadding() + 82.dp, start = 8.dp, end = 8.dp)) {
        // Im flachen Querformat verdeckt die zweizeilige Bauleiste sonst die unteren Aktionen.
        if (maxHeight < 242.dp * LocalDensity.current.fontScale) {
            SpielDialog(onDismissRequest = bau::auswahlBeenden) {
                Seeoptionen(auswahl, Modifier, mitAbbrechen = true)
            }
        } else {
            val seite = if (anker.x < constraints.maxWidth / 2f) Alignment.CenterEnd else Alignment.CenterStart
            Seeoptionen(auswahl, Modifier.align(seite))
        }
    }
}

@Composable
private fun BauEbene.Seeoptionen(auswahl: Bauauswahl, modifier: Modifier, mitAbbrechen: Boolean = false) {
    val ziel = bau.ort ?: return
    val basis = bau.entwurf
    Surface(modifier.widthIn(max = 284.dp).fillMaxWidth().testTag("bau-seemenue"),
        shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Gold), shadowElevation = 4.dp,
        color = Tannengruen, contentColor = Elfenbein) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(6.dp)) {
            if (mitAbbrechen) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(ziel.anzeigeText(), Modifier.weight(1f).padding(start = 8.dp),
                        style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = bau::auswahlBeenden, modifier = Modifier.semantics { contentDescription = "Abbrechen" }) {
                        Symbol(Zeichen.Schliessen)
                    }
                }
            }
            auswahl.info?.let {
                Text(it, Modifier.padding(8.dp), color = Gold, style = MaterialTheme.typography.bodyMedium)
            }
            for (option in auswahl.optionen) {
                val kosten = option.auftrag?.kosten
                val ereignis = option.auftrag?.ereignis
                val aktion = (ereignis as? SpielEreignis.OffshoreAusgefuehrt)?.aktion
                val loesen = ereignis is SpielEreignis.SeewegEntfernt || aktion is SpielAktion.Offshore.OelauftragEntfernen
                val kennung = when {
                    loesen -> option.titel
                    aktion is SpielAktion.Offshore.OelauftragSetzen -> "Ölauftrag:${aktion.vorhandenerFrachter}"
                    else -> option.werkzeug.name
                }
                Surface(onClick = { bau.waehlen(option, ziel, basis) }, enabled = aktiv,
                    modifier = Modifier.fillMaxWidth().testTag("bauoption:$kennung"),
                    color = if (option.auftrag == null) Gold else Tannengruen,
                    contentColor = if (option.auftrag == null) Tinte else Elfenbein,
                    shape = RoundedCornerShape(9.dp)) {
                    Row(Modifier.heightIn(min = 50.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        option.icon()?.let { Image(painterResource(it), null, Modifier.size(32.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(option.titel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            if (!kosten.isNullOrEmpty()) Text(kosten.alsKostenText(), color = Gold,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Symbol(when {
                            loesen -> Zeichen.Schliessen
                            option.auftrag == null -> Zeichen.Weiter
                            else -> Zeichen.Neu
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun BauEbene.Bauring(anker: Offset, optionen: List<Bauoption>) {
    val ziel = bau.ort ?: return
    val basis = bau.entwurf
    var gruppe by remember(ziel, optionen) { mutableStateOf<String?>(null) }
    val knoepfe = remember(optionen, gruppe) { bauringEintraege(optionen, gruppe) }
    val dichte = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().testTag("bauring")
        .padding(top = freiraum.calculateTopPadding() + 6.dp,
            bottom = freiraum.calculateBottomPadding() + 78.dp, start = 6.dp, end = 6.dp)) {
        val gross = maxWidth >= 360.dp && maxHeight >= 305.dp && dichte.fontScale <= 1.25f
        val breite = if (gross) minOf(112.dp, maxWidth / 3.4f) else 52.dp
        val hoehe = if (gross) 88.dp else 52.dp
        val rx = minOf((maxWidth - breite) / 2, if (gross) 154.dp else 90.dp).coerceAtLeast(0.dp)
        val ry = minOf((maxHeight - hoehe) / 2, if (gross) 124.dp else 84.dp).coerceAtLeast(0.dp)
        fun begrenzen(ort: Dp, platz: Dp, rand: Dp) =
            if (platz < 2 * rand) platz / 2 else ort.coerceIn(rand, platz - rand)
        val x = begrenzen(with(dichte) { anker.x.toDp() } - 6.dp, maxWidth, rx + breite / 2)
        val y = begrenzen(with(dichte) { anker.y.toDp() } - freiraum.calculateTopPadding() - 6.dp,
            maxHeight, ry + hoehe / 2)
        knoepfe.forEachIndexed { index, eintrag ->
            val option = eintrag.option
            val winkel = 2 * PI * index / knoepfe.size + if (knoepfe.size == 2) 0.0 else -PI / 2
            val links = x + rx * cos(winkel).toFloat() - breite / 2
            val oben = y + ry * sin(winkel).toFloat() - hoehe / 2
            Surface(enabled = aktiv, onClick = {
                if (eintrag.gruppe != null) gruppe = eintrag.gruppe else bau.waehlen(option, ziel, basis)
            }, modifier = Modifier.offset(links, oben).size(breite, hoehe)
                .testTag("bauoption:${eintrag.gruppe ?: option.werkzeug.name}"),
                shape = RoundedCornerShape(if (gross) 18.dp else 26.dp), color = Tannengruen,
                border = BorderStroke(1.dp, Gold), shadowElevation = 4.dp, contentColor = Elfenbein) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    option.icon()?.let { Image(painterResource(it), eintrag.titel, Modifier.size(32.dp)) }
                    if (gross) {
                        Text(if (option.werkzeug == SpielKartenWerkzeug.KANTE_ENTFERNEN) "Abriss · 60 %" else eintrag.titel, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                            fontWeight = FontWeight.Bold)
                        val kosten = option.auftrag?.kosten
                        when {
                            eintrag.gruppe != null -> Text("${optionen.count { it.gruppe() == eintrag.gruppe }} Optionen ›",
                                style = MaterialTheme.typography.labelSmall, color = Gold)
                            option.werkzeug == SpielKartenWerkzeug.KANTE_ENTFERNEN ->
                                Text("+${option.auftrag?.erloes?.zuMarkString()}", style = MaterialTheme.typography.labelSmall, color = Gold)
                            kosten == null -> Unit
                            kosten.isEmpty() -> Text("Kostenfrei", style = MaterialTheme.typography.labelSmall, color = Gold)
                            else -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                kosten.forEach { (art, anzahl) ->
                                    Image(painterResource(art.rohstoffIconPfad()), art.bauName(), Modifier.size(17.dp))
                                    Text(anzahl.toString(), style = MaterialTheme.typography.labelMedium, color = Gold)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (gruppe != null) Surface(onClick = { gruppe = null },
            modifier = Modifier.offset(x - 20.dp, y + minOf(18.dp, ry - hoehe / 2 - 42.dp)).size(40.dp).semantics {
                contentDescription = "Zurück zu den Baugruppen"
            }, shape = RoundedCornerShape(24.dp), color = Tannengruen.copy(alpha = .78f),
            border = BorderStroke(1.dp, Gold), contentColor = Elfenbein) {
            Box(contentAlignment = Alignment.Center) {
                Symbol(Zeichen.Zurueck)
            }
        }
    }
}
