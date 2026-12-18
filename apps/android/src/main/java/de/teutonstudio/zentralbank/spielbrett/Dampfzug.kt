package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import io.github.sceneview.SceneScope
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

private val wagenarten = listOf(SpielbrettModellAsset.HOLZWAGEN, SpielbrettModellAsset.KOHLEWAGEN,
    SpielbrettModellAsset.GUETERWAGEN)
internal val zugmodelle = wagenarten + SpielbrettModellAsset.DAMPFLOK
internal const val HALLENKERN = .30f

/** Der Weg beginnt und endet in der Hallenmitte. Jedes Fahrzeug wird erst
 * entfernt, wenn es vollständig im blickdichten Hallenkern liegt. */
internal class Dampfzug(
    val spur: Fahrspur,
    val fahrzeuge: List<SpielbrettModellAsset>,
    pause: Float,
) {
    val tempo = .735f // Bretteinheiten pro Sekunde, unabhängig von Linie und Wagenzahl
    private val rueckstand = FloatArray(fahrzeuge.size).apply {
        for (i in 1 until size) this[i] = this[i - 1] + (fahrzeuge[i - 1].breite + fahrzeuge[i].breite) / 2
    }
    val fahrzeit = (spur.laenge + rueckstand.last()) / tempo
    val dauer = fahrzeit + pause

    fun frontlichtImFreien(zeit: Float): Boolean {
        val front = zeit * tempo + LOKLICHT_FRONT
        return front >= HALLENKERN && front <= spur.laenge - HALLENKERN
    }

    fun position(index: Int, zeit: Float): Gleispunkt? {
        val s = zeit * tempo - rueckstand[index]
        if (s < 0f || s > spur.laenge) return null
        // Im Tor gerade fahren. Draußen richten sich beide Achsen nach dem Gleis.
        val achse = if (index == 0) .155f else .105f
        if (s < achse || s > spur.laenge - achse) return spur.punkt(s)
        val hinten = spur.punkt(s - achse).ort
        val vorne = spur.punkt(s + achse).ort
        return Gleispunkt((hinten + vorne) * .5f, (vorne - hinten).einheit())
    }
}

internal class Zuglinie(
    val route: List<KartenEcke>,
    val fahrten: List<Dampfzug>,
    val versatz: Float,
) {
    val dauer = fahrten.sumOf { it.dauer.toDouble() }.toFloat()
}

/** Die Gleise selbst können in der Halle vor der Mitte enden oder bereits
 * abbiegen. Für die Einfahrt verlängern wir die Torachse gerade bis zur Mitte. */
private fun Gleisplan.zugspur(route: List<KartenEcke>): Fahrspur {
    val start = stationen.getValue(route.first())
    val ziel = stationen.getValue(route.last())
    val abfahrt = start.anschluesse.getValue(KartenKante.zwischen(route[0], route[1]))
    val ankunft = ziel.anschluesse.getValue(KartenKante.zwischen(route.last(), route[route.lastIndex - 1])).umgekehrt()
    fun Gleispunkt.vorTor(tor: Gleispunkt): Boolean {
        val d = ort - tor.ort
        return d.x * tor.tangente.x + d.z * tor.tangente.z > .0001f
    }
    return Fahrspur(buildList {
        add(abfahrt.copy(ort = start.mitte))
        add(abfahrt)
        for (i in 1..route.lastIndex) {
            val kante = KartenKante.zwischen(route[i - 1], route[i])
            val punkte = strecken.getValue(kante).punkte
            val teil = if (kante.anfang == route[i - 1]) punkte else punkte.asReversed().map { it.umgekehrt() }
            for (p in teil) {
                if (i == 1 && !p.vorTor(abfahrt)) continue
                if (i == route.lastIndex && !p.vorTor(ankunft.umgekehrt())) continue
                if (p.ort != last().ort) add(p)
            }
        }
        add(ankunft)
        add(ankunft.copy(ort = ziel.mitte))
    })
}

/** Die nächste erreichbare Halle beendet die Fahrt. Ein Rundkurs darf
 * über ein anderes Tor zur Ausgangshalle zurückführen. */
internal fun Gleisplan.zuglinien(zufall: Random = Random.Default): List<Zuglinie> {
    val nachbarn = mutableMapOf<KartenEcke, MutableList<KartenEcke>>()
    for ((kante, gleis) in strecken) {
        if (!gleis.befahrbar) continue
        val (a, b) = kante
        nachbarn.getOrPut(a) { mutableListOf() }.add(b)
        nachbarn.getOrPut(b) { mutableListOf() }.add(a)
    }
    val belegt = mutableSetOf<KartenEcke>()
    val benutzt = mutableSetOf<KartenKante>()
    fun suche(start: KartenEcke, erster: KartenEcke): List<KartenEcke>? {
        val vorgaenger = mutableMapOf(erster to start)
        val offen = ArrayDeque<KartenEcke>()
        offen.add(erster)
        while (offen.isNotEmpty()) {
            val ort = offen.removeFirst()
            if (ort in stationen) {
                val weg = mutableListOf(ort)
                do { weg.add(vorgaenger.getValue(weg.last())) } while (weg.last() != start)
                return weg.asReversed()
            }
            for (ziel in nachbarn.getValue(ort).shuffled(zufall)) {
                if (ziel == vorgaenger[ort] || ziel in belegt || ziel in vorgaenger ||
                    KartenKante.zwischen(ort, ziel) in benutzt) continue
                vorgaenger[ziel] = ort
                offen.add(ziel)
            }
        }
        return null
    }

    val linien = mutableListOf<Zuglinie>()
    val laengen = (3..7).shuffled(zufall)
    for (start in stationen.keys.shuffled(zufall)) {
        for (erster in nachbarn[start].orEmpty().shuffled(zufall)) {
            if (erster in belegt || KartenKante.zwischen(start, erster) in benutzt) continue
            val route = suche(start, erster) ?: continue
            // Verschiedene Hallentore dürfen parallel verkehren, freie Weichen nicht.
            belegt.addAll(route.drop(1).dropLast(1))
            benutzt.addAll(route.zipWithNext(KartenKante::zwischen))
            val hin = zugspur(route)
            val rueck = Fahrspur(hin.punkte.asReversed().map { it.umgekehrt() })
            val fahrten = List(laengen.size) { i ->
                val anzahl = laengen[(i + linien.size) % laengen.size]
                val fahrzeuge = listOf(SpielbrettModellAsset.DAMPFLOK) + List(anzahl) { wagenarten.random(zufall) }
                Dampfzug(if (i == 0 || zufall.nextBoolean()) hin else rueck, fahrzeuge,
                    pause = 1f + zufall.nextFloat() * 2f)
            }
            linien.add(Zuglinie(route, fahrten, fahrten.first().fahrzeit * (.25f + zufall.nextFloat() * .5f)))
            if (linien.size == laengen.size) return linien
        }
    }
    return linien
}

@Composable
internal fun SceneScope.Zugverkehr(
    linien: List<Zuglinie>, plan: Gleisplan, modelle: SpielbrettModelle, materialien: SpielbrettMaterialien,
    dunkelheit: Float,
) {
    val endpunkte = remember(linien) {
        linien.flatMap { listOf(it.route.first(), it.route.last()) }.distinct()
    }
    if (!zugmodelle.all(modelle::verfuegbar) ||
        !endpunkte.all { modelle.verfuegbar(plan.stationen.getValue(it).halle?.modell) }) return

    val innen = materialien.unbeleuchtet(Color(0xFF17191D))
    for (ecke in endpunkte) key("halleninneres", ecke) {
        val ort = plan.stationen.getValue(ecke).mitte
        // Unter dem Dach verbirgt der dunkle Innenraum die Fahrzeuge auch beim Blick durchs Tor.
        CylinderNode(radius = HALLENKERN, height = .294f, sideCount = 16, materialInstance = innen,
            position = Position(ort.x, GLEIS_OBERKANTE + .076f, ort.z))
    }
    for (linie in linien) key(linie) { ZuglinieNode(linie, modelle, materialien, dunkelheit) }
}

@Composable
private fun SceneScope.ZuglinieNode(
    linie: Zuglinie, modelle: SpielbrettModelle, materialien: SpielbrettMaterialien, dunkelheit: Float,
) {
    val animation = rememberInfiniteTransition(label = "Dampfzug")
    val phase = animation.animateFloat(0f, linie.dauer, infiniteRepeatable(
        tween((linie.dauer * 1000).roundToInt(), easing = LinearEasing)), label = "Fahrzeit")
    var zeit = (phase.value + linie.versatz) % linie.dauer
    for (zug in linie.fahrten) {
        if (zeit < zug.dauer) {
            if (zeit < zug.fahrzeit) DampfzugNode(zug, zeit, modelle, materialien, dunkelheit)
            break
        }
        zeit -= zug.dauer
    }
}

@Composable
private fun SceneScope.DampfzugNode(
    zug: Dampfzug, zeit: Float, modelle: SpielbrettModelle, materialien: SpielbrettMaterialien,
    dunkelheit: Float,
) {
    zug.fahrzeuge.forEachIndexed { i, asset ->
        val punkt = zug.position(i, zeit) ?: return@forEachIndexed
        val (ort, v) = punkt
        key(i) {
            val kurs = Rotation(y = Math.toDegrees(atan2(-v.z, v.x).toDouble()).toFloat())
            val sichtbar = SpielbrettModellNode(modelle, asset, Position(ort.x, GLEIS_OBERKANTE, ort.z), kurs)
            if (sichtbar && asset == SpielbrettModellAsset.DAMPFLOK &&
                dunkelheit > 0f && zug.frontlichtImFreien(zeit)) {
                Lokscheinwerfer(punkt, kurs, modelle.licht, dunkelheit)
            }
        }
    }

    // Keine neuen Dampfwolken unter dem Dach. Bereits ausgestoßener Dampf steigt weiter auf.
    val dampf = materialien.landschaft(Color(0xBBDDE3DF))
    repeat(4) { i ->
        val alter = zeit % .29f + i * .29f
        val ausstoss = zeit - alter
        val s = ausstoss * zug.tempo + .12f
        if (s < .7f || s > zug.spur.laenge - .7f) return@repeat
        val t = alter / 1.16f
        val schlot = zug.position(0, ausstoss)?.versetzt(.12f, 0f) ?: return@repeat
        val radius = (.018f + .105f * t) * min(1f, (1f - t) * 2.5f)
        SphereNode(radius = 1f, stacks = 5, slices = 7, materialInstance = dampf,
            position = Position(schlot.x + .05f * t, GLEIS_OBERKANTE + .218f + .36f * t, schlot.z),
            scale = Scale(radius))
    }
}
