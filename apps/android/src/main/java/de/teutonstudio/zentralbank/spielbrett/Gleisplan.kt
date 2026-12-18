package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.istBrueckenkante
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal operator fun BrettPunkt.plus(b: BrettPunkt) = BrettPunkt(x + b.x, z + b.z)
internal operator fun BrettPunkt.minus(b: BrettPunkt) = BrettPunkt(x - b.x, z - b.z)
internal operator fun BrettPunkt.times(f: Float) = BrettPunkt(x * f, z * f)
internal fun BrettPunkt.einheit() = this * (1f / hypot(x, z))
internal fun BrettPunkt.quer() = BrettPunkt(-z, x)
private infix fun BrettPunkt.mal(b: BrettPunkt) = x * b.x + z * b.z

internal data class Gleispunkt(val ort: BrettPunkt, val tangente: BrettPunkt) {
    fun versetzt(laengs: Float, quer: Float) = ort + tangente * laengs + tangente.quer() * quer
    fun umgekehrt() = Gleispunkt(ort, tangente * -1f)
}

/** Eine Halle je Drehklasse. Die sechs Bits laufen ab +X in Richtung -Z (Blender +Y). */
internal data class Gleishalle(
    val modell: SpielbrettModellAsset,
    val drehung: Float,
    val massstab: Float,
    val aufsatz: SpielbrettModellAsset?,
    val torAbstand: Float,
) {
    val boden = OBJEKT_BASIS_HOEHE - 0.012f
}

private fun gleishalle(form: SpielObjektForm, achsen: List<BrettPunkt>): Gleishalle? {
    val hafen = form == SpielObjektForm.HAFEN || form == SpielObjektForm.GROSSHAFEN
    if (!hafen && achsen.isEmpty()) return null
    val (massstab, aufsatz) = when (form) {
        SpielObjektForm.HAFEN -> 1f to null
        SpielObjektForm.GROSSHAFEN -> 1f to SpielbrettModellAsset.HAFEN_FEUER
        SpielObjektForm.BAHNHOF -> 0.90f to null
        SpielObjektForm.GROSSBAHNHOF -> 1f to SpielbrettModellAsset.HALLE_KUPPEL
        SpielObjektForm.HAUPTBAHNHOF -> 1.07f to SpielbrettModellAsset.HALLE_UHRTURM
        else -> return null
    }
    val maske = achsen.fold(0) { bits, v ->
        val sektor = (atan2(-v.z, v.x) * 3 / PI).roundToInt().mod(6)
        bits or (1 shl sektor)
    }
    // Nur drehen, nie spiegeln. Auch asymmetrische Dreiergruppen bleiben seitenrichtig.
    fun gedreht(i: Int) = ((maske shr i) or (maske shl (6 - i))) and 63
    val schritte = (0..5).minBy(::gedreht)
    val reihe = if (hafen) "SPEICHER_" else "HALLE_"
    val modell = SpielbrettModellAsset.valueOf(reihe + gedreht(schritte).toString().padStart(2, '0'))
    return Gleishalle(modell, schritte * 60f, massstab, aufsatz, if (hafen) 0.40f else 0.60f * massstab)
}

internal data class Gleisstation(
    val mitte: BrettPunkt,
    val farbe: Color,
    val hafen: Boolean,
    val radius: Float,
    val kais: List<Hafenkai>,
    val anschluesse: Map<KartenKante, Gleispunkt>,
    val halle: Gleishalle?,
)

/** +X des Modells liegt genau auf der Fahrspur, der Steg seitlich daneben. */
internal data class Hafenkai(
    val kante: KartenKante,
    val richtung: BrettPunkt,
    val rechts: Boolean,
    val kran: Boolean,
    val anBruecke: Boolean = false,
    val kurz: Boolean = false,
) {
    val modell = when {
        kran && rechts -> SpielbrettModellAsset.HAFEN_KRANKAI_RECHTS
        kran -> SpielbrettModellAsset.HAFEN_KRANKAI
        rechts -> SpielbrettModellAsset.HAFEN_STEG_RECHTS
        else -> SpielbrettModellAsset.HAFEN_STEG
    }
    val drehung = Math.toDegrees(atan2(-richtung.z, richtung.x).toDouble()).toFloat()
    private val seite = richtung.quer() * (if (rechts) 1f else -1f)
    // Bei gegenüberliegenden Stegen bleibt am Stegkopf Platz zum Vorbeifahren.
    // Die Wurzel des GLB bei X = 0,413 bleibt dabei an der Hafenhalle.
    val laengsfaktor = if (kurz) .35f else 1f
    private val anfang = .413f * (1f - laengsfaktor)
    val modellVersatz = seite * (if (anBruecke) .055f else 0f) + richtung * anfang
    val versatz = seite * (.27f + if (anBruecke) .055f else 0f)
    val kranPosition = anfang + laengsfaktor * (if (rechts) .848f else .701f)
    val kopf = anfang + laengsfaktor * 1.12f
    val liegeabstand = kopf + .22f
}

private fun SpielbrettGeometrie.hafenKais(
    ecke: KartenEcke,
    land: Set<DreieckPosition>,
    seewege: Set<KartenKante>,
    bruecken: Set<KartenKante>,
    haefen: Set<KartenEcke>,
    gross: Boolean,
): List<Hafenkai> {
    val mitte = requireNotNull(punkt(ecke))
    val wasser = angrenzendeFelder(ecke).filter {
        val position = it.zu3DPosition()
        position !in land && enthaelt(position)
    }
    // Nur doppelt vorkommende Kanten liegen wie in Spielkarte.wasserKanten()
    // zwischen zwei Wasserfeldern innerhalb der Karte.
    val kanten = wasser.associateWith { it.kanten().filter { k -> k.anfang == ecke || k.ende == ecke } }
    val nachbarn = kanten.values.flatten().groupingBy { it }.eachCount()
    val stege = kanten.mapNotNull { (feld, grenzen) ->
        val zumFeld = dreieck(feld.zu3DPosition()).mittelpunkt - mitte
        // Durch die einheitliche Seitenwahl erhält jede Fahrspur mindestens
        // einen Steg. Am Ende der Bucht flankieren zwei Stege dieselbe Spur.
        grenzen.filter { nachbarn[it] == 2 }.map { k ->
            val ziel = if (k.anfang == ecke) k.ende else k.anfang
            val richtung = (requireNotNull(punkt(ziel)) - mitte).einheit()
            Hafenkai(k, richtung, rechts = (richtung.quer() mal zumFeld) > 0f, kran = false,
                anBruecke = k in bruecken, kurz = k in seewege && (ziel in haefen || k in bruecken))
        }.maxByOrNull { it.rechts }
    }
    // Erst tatsächlich genutzte Routen ausstatten, dann die übrigen
    // Fahrspuren. Zwei Kräne teilen sich nur bei einer Zufahrt die Kante.
    // Ein Kranausleger über der Fahrspur würde in das Brückenfachwerk ragen.
    val sortiert = stege.filterNot { it.anBruecke }.sortedByDescending { it.kante in seewege }
    val einzeln = sortiert.distinctBy { it.kante }
    val kraene = (einzeln + (sortiert - einzeln.toSet())).take(if (gross) 2 else 1)
    return stege.map { it.copy(kran = it in kraene) }
}

internal data class Gleisstrecke(
    val farbe: Color,
    val punkte: List<Gleispunkt>,
    val brueckenmitte: Gleispunkt? = null,
    val einfarbig: Boolean = false,
    val befahrbar: Boolean = true,
)
internal data class Gleisplan(
    val strecken: Map<KartenKante, Gleisstrecke>,
    val stationen: Map<KartenEcke, Gleisstation>,
    val seewege: Map<KartenKante, List<Gleispunkt>> = emptyMap(),
) {
    fun seewegPunkte(route: List<KartenKante>, start: KartenEcke): List<Gleispunkt> = buildList {
        var ecke = start
        for (kante in route) {
            val punkte = seewege[kante] ?: return emptyList()
            val vorwaerts = kante.anfang == ecke
            val gerichtet = if (vorwaerts) punkte else punkte.asReversed().map { it.umgekehrt() }
            addAll(if (isEmpty()) gerichtet else gerichtet.drop(1))
            ecke = if (vorwaerts) kante.ende else kante.anfang
        }
    }
}

internal fun SpielbrettGeometrie.gleisplan(modell: Spielbrett3DModell) =
    gleisplan(modell.kantenObjekte, modell.eckObjekte, modell.auflagen, modell.weitereFrachtpfade)

private fun Set<KartenKante>.anschluesse(): Map<KartenEcke, List<KartenEcke>> {
    val nachbarn = mutableMapOf<KartenEcke, MutableList<KartenEcke>>()
    for ((a, b) in this) {
        nachbarn.getOrPut(a) { mutableListOf() }.add(b)
        nachbarn.getOrPut(b) { mutableListOf() }.add(a)
    }
    return nachbarn
}

/** Nur sichtbare Gleise belegen einen Anschluss, keine Markierungen, Truppen oder Seewege. */
internal fun SpielbrettGeometrie.gleisplan(
    kanten: List<KantenObjektAuflage>,
    ecken: List<EckObjektAuflage>,
    auflagen: List<DreieckAuflage>,
    weitereFrachtpfade: List<Frachtpfad> = emptyList(),
): Gleisplan {
    val schienen = kanten.filter { it.typ.form == SpielObjektForm.SCHIENE }.associateBy { it.position }
    val nachbarn = schienen.keys.anschluesse()
    fun ort(ecke: KartenEcke) = requireNotNull(punkt(ecke))
    val land by lazy {
        auflagen.filter { it.ebene == AuflagenEbene.LAND }.mapTo(hashSetOf()) { it.position }
    }
    val bruecken = schienen.keys.filterTo(hashSetOf()) { kante ->
        kante.istBrueckenkante({ enthaelt(it.zu3DPosition()) }, { it.zu3DPosition() in land })
    }
    val seewege = buildSet {
        for (schiff in kanten) if (schiff.typ.form == SpielObjektForm.FRACHTSCHIFF) {
            addAll(schiff.bewegungsRoute.ifEmpty { listOf(schiff.position) })
        }
        for (pfad in weitereFrachtpfade) addAll(pfad.kanten)
    }
    val haefen = ecken.filter { it.typ.form == SpielObjektForm.HAFEN || it.typ.form == SpielObjektForm.GROSSHAFEN }
        .mapTo(hashSetOf()) { it.position }
    val stationen = buildMap {
        for ((ecke, typ) in ecken) {
            val hafen = when (typ.form) {
                SpielObjektForm.HAFEN, SpielObjektForm.GROSSHAFEN -> true
                SpielObjektForm.BAHNHOF, SpielObjektForm.GROSSBAHNHOF, SpielObjektForm.HAUPTBAHNHOF -> false
                else -> continue
            }
            val mitte = ort(ecke)
            val ziele = nachbarn[ecke].orEmpty().sorted()
            val richtungen = ziele.associate { ziel ->
                KartenKante.zwischen(ecke, ziel) to (ort(ziel) - mitte).einheit()
            }
            val achsen = richtungen.values.toList()
            val halle = gleishalle(typ.form, achsen)
            val radius = when {
                hafen -> 0.46f
                halle != null -> 0.465f * halle.massstab
                else -> typ.eckAbmessungen().radius * 1.16f
            }
            val anschluesse = richtungen.mapValues { (_, richtung) ->
                Gleispunkt(mitte + richtung * requireNotNull(halle).torAbstand, richtung)
            }
            // Alte Karten mit einer ungültigen Küste behalten ihre Halle,
            // erhalten aber keine Kaianlagen an isolierten Feldern.
            val kais = if (hafen && KartenAuswertung.istHafenstandort(ecke) { it.zu3DPosition() in land }) {
                hafenKais(ecke, land, seewege, bruecken, haefen, typ.form == SpielObjektForm.GROSSHAFEN)
            } else emptyList()
            put(ecke, Gleisstation(mitte, typ.farbe, hafen, radius, kais, anschluesse, halle))
        }
    }

    val gleise = netzlinien(schienen.keys, nachbarn, stationen, bruecken)
    val endpunkte = haefen + weitereFrachtpfade.map { it.ziel }
    val wasser = netzlinien(seewege, seewege.anschluesse(), endpunkte = endpunkte)
    return Gleisplan(schienen.mapValues { (kante, objekt) ->
        val (a, b) = kante
        val brueckenmitte = if (kante in bruecken) {
            Gleispunkt((ort(a) + ort(b)) * .5f, (ort(b) - ort(a)).einheit())
        } else null
        Gleisstrecke(objekt.typ.farbe, gleise.getValue(kante), brueckenmitte, objekt.einfarbigesGleis,
            befahrbar = objekt.typ.zustand != ObjektDarstellungsZustand.ZERSTOERT &&
                objekt.typ.zustand != ObjektDarstellungsZustand.VERLASSEN)
    }, stationen, wasser)
}

/** Eine Mittellinie je Kante, auch bei Gegenverkehr. Abzweige treffen sich am selben Punkt. */
private fun SpielbrettGeometrie.netzlinien(
    kanten: Set<KartenKante>,
    nachbarn: Map<KartenEcke, List<KartenEcke>>,
    stationen: Map<KartenEcke, Gleisstation> = emptyMap(),
    bruecken: Set<KartenKante> = emptySet(),
    endpunkte: Set<KartenEcke> = emptySet(),
): Map<KartenKante, List<Gleispunkt>> {
    fun ort(ecke: KartenEcke) = requireNotNull(punkt(ecke))
    // Beide Kanten erhalten je eine Hälfte desselben Bogens. So bleiben auch bei
    // unterschiedlichen Besitzerfarben der Querschnitt und die Tangente exakt gleich.
    val enden = mutableMapOf<Pair<KartenEcke, KartenEcke>, List<Gleispunkt>>()
    for ((ecke, ziele) in nachbarn) {
        val mitte = ort(ecke)
        val station = stationen[ecke]
        val halle = station?.halle
        if (ziele.size == 2 && ecke !in endpunkte) {
            val (a, b) = ziele.sorted()
            // Bei zwei Toren liegt der komplette Bogen im Inneren der Halle.
            val abstand = when {
                halle != null -> 0.35f * halle.massstab
                // Die Kurve endet vor dem ersten Brückenpfeiler.
                ziele.any { KartenKante.zwischen(ecke, it) in bruecken } -> 0.50f
                else -> GRUNDDREIECK_SEITENLAENGE * 0.30f
            }
            val bogen = bezierBogen(ort(a), mitte, ort(b), abstand)
            if (bogen.isNotEmpty()) {
                val halb = bogen.size / 2
                enden[ecke to a] = bogen.take(halb + 1).asReversed().map { it.umgekehrt() }
                enden[ecke to b] = bogen.drop(halb)
                continue
            }
        }
        for (ziel in ziele) {
            val tor = station?.anschluesse?.get(KartenKante.zwischen(ecke, ziel))
            val ende = if (tor == null) {
                Gleispunkt(mitte, (ort(ziel) - mitte).einheit())
            } else {
                // Kopfgleis bis hinter die Mitte, Durchfahrt bis zur gemeinsamen Naht.
                // Bei mehreren Armen genug Platz zwischen benachbarten Schwellen lassen.
                val innen = when (ziele.size) {
                    1 -> -0.18f
                    2 -> 0f
                    else -> 0.25f
                }
                Gleispunkt(mitte + tor.tangente * innen, tor.tangente)
            }
            enden[ecke to ziel] = listOf(ende)
        }
    }
    return kanten.associateWith { (a, b) ->
        enden.getValue(a to b) + enden.getValue(b to a).asReversed().map { it.umgekehrt() }
    }
}

/** Kubische Kreisbogen-Näherung mit tangentialem Übergang zum geraden Teil jeder Kante. */
internal fun bezierBogen(a: BrettPunkt, ecke: BrettPunkt, b: BrettPunkt, abstand: Float): List<Gleispunkt> {
    val ein = (ecke - a).einheit()
    val aus = (b - ecke).einheit()
    val cosWinkel = (ein mal aus).coerceIn(-1f, 1f)
    if (cosWinkel > 0.999f) return emptyList()
    val cosHalb = sqrt((1f + cosWinkel) / 2f)
    val hebel = abstand * 4f / 3f * cosHalb / (1f + cosHalb)
    val p0 = ecke - ein * abstand
    val p1 = p0 + ein * hebel
    val p3 = ecke + aus * abstand
    val p2 = p3 - aus * hebel
    return bezierKurve(p0, p1, p2, p3, if (cosWinkel < 0f) 10 else 6)
}

internal fun bezierKurve(p0: BrettPunkt, p1: BrettPunkt, p2: BrettPunkt, p3: BrettPunkt, schritte: Int): List<Gleispunkt> {
    return List(schritte + 1) { i ->
        val t = i.toFloat() / schritte
        val u = 1f - t
        val ort = p0 * (u * u * u) + p1 * (3 * u * u * t) + p2 * (3 * u * t * t) + p3 * (t * t * t)
        val tangente = (p1 - p0) * (u * u) + (p2 - p1) * (2 * u * t) + (p3 - p2) * (t * t)
        Gleispunkt(ort, tangente.einheit())
    }
}
