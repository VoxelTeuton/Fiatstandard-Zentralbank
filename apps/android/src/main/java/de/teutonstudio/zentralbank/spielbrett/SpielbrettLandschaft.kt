package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.random.Random

/** Unabhängig von Kartenradius, Kameraposition, Reihenfolge und Bebauung. */
internal fun DreieckPosition.feldZufall() = Random(((zeile.toLong() shl 32) + spalte) * 2 + ausrichtung.ordinal)

internal enum class Motiv {
    TANNE, LAUBBAUM, BUSCH, GRAS, SCHILF, TUEMPEL, DUENE, TROCKENGRAS,
}

internal data class Landschaftsdetail(
    val feld: DreieckPosition,
    val motiv: Motiv,
    val ort: BrettPunkt,
    val radius: Float,
    val hoehe: Float,
    val winkel: Float,
    val farbton: Int,
    val absenkung: Float = 0f,
)

private val bodentoene = mapOf(
    SpielbrettModellAsset.GELAENDE_WALD to listOf(0xFF427A43, 0xFF518546, 0xFF397645),
    SpielbrettModellAsset.GELAENDE_EBENE to listOf(0xFF92B960, 0xFFA3C66A, 0xFF8BB763),
    SpielbrettModellAsset.GELAENDE_SUMPF to listOf(0xFF617D48, 0xFF718C4E, 0xFF6D8145),
    SpielbrettModellAsset.GELAENDE_WUESTE to listOf(0xFFDBB570, 0xFFE6C07D, 0xFFD8AC63),
    SpielbrettModellAsset.GELAENDE_GEBIRGE to listOf(0xFF85817B, 0xFF777975, 0xFF77787F),
)

/** Nur wenige Materialvarianten je Boden, damit gleichfarbige Dreiecke ein Mesh teilen. */
internal fun DreieckAuflage.mitBodenton(): DreieckAuflage {
    val toene = bodentoene[typ.modellAsset] ?: return this
    return copy(typ = typ.copy(farbe = Color(toene.random(position.feldZufall()))))
}

private fun Random.baum(feld: DreieckPosition, ort: BrettPunkt, laub: Boolean, hoehe: Float, absenkung: Float = 0f) =
    Landschaftsdetail(
        feld, if (laub) Motiv.LAUBBAUM else Motiv.TANNE, ort, hoehe * (if (laub) .34f else .28f),
        hoehe, nextFloat() * (2 * PI).toFloat(), nextInt(4), absenkung,
    )

/** Die beiden Dreiecke belegen abwechselnd fünf Plätze an der gemeinsamen Kante. */
private fun MutableList<Landschaftsdetail>.waldUebergaenge(
    dreieck: GrundDreieck, wald: Set<KartenFeld>, laubanteil: Float, zufall: Random,
) {
    val position = dreieck.position
    val feld = position.zuKartenFeld()
    val unten = position.ausrichtung == DreieckAusrichtung.UNTEN
    feld.kanten().forEachIndexed { index, kante ->
        // Eine neue Waldkante darf den Bewuchs der übrigen Kanten nicht verschieben.
        val samen = zufall.nextInt()
        if (angrenzendeFelder(kante).none { it != feld && it in wald }) return@forEachIndexed
        val rand = Random(samen)
        val a = dreieck.ecken[index]
        val entlang = dreieck.ecken[(index + 1) % 3] - a
        val nachInnen = entlang.einheit().quer()
        for (platz in (if (unten) 1 else 2)..5 step 2) {
            val anteil = platz / 6f + (rand.nextFloat() - .5f) * .04f
            val abstand = .035f + rand.nextFloat() * .06f
            val ort = a + entlang * anteil + nachInnen * abstand
            val absenkung = GELAENDE_BEVEL_HOEHE * (1f - abstand / GELAENDE_BEVEL_BREITE)
            add(rand.baum(position, ort, rand.nextFloat() < laubanteil, .48f + rand.nextFloat() * .29f, absenkung))
        }
    }
    // Jede Rasterecke ist genau einmal die erste Ecke eines nach unten weisenden Dreiecks.
    if (unten && angrenzendeFelder(feld.ecken().first()).all { it in wald }) {
        add(zufall.baum(position, dreieck.ecken.first(), zufall.nextFloat() < laubanteil,
            .59f + zufall.nextFloat() * .22f, GELAENDE_BEVEL_HOEHE))
    }
}

internal fun SpielbrettGeometrie.landschaftsdetails(auflagen: List<DreieckAuflage>) = buildList {
    val wald = auflagen.asSequence()
        .filter { it.ebene == AuflagenEbene.LAND && it.typ.modellAsset == SpielbrettModellAsset.GELAENDE_WALD }
        .mapTo(hashSetOf()) { it.position.zuKartenFeld() }
    for ((position, typ, ebene) in auflagen) {
        if (ebene != AuflagenEbene.LAND || typ.modellAsset !in bodentoene || typ.relief == DreieckRelief.GEBIRGE) continue
        val dreieck = dreieck(position)
        val mitte = dreieck.mittelpunkt
        val zufall = position.feldZufall()
        fun zwischen(min: Float, max: Float) = min + zufall.nextFloat() * (max - min)
        fun detail(motiv: Motiv, ort: BrettPunkt, radius: Float, hoehe: Float) {
            add(Landschaftsdetail(position, motiv, ort, radius, hoehe, zwischen(0f, (2 * PI).toFloat()), zufall.nextInt(4)))
        }
        // Der Grundbewuchs bleibt auf der ebenen Deckfläche.
        val richtungen = dreieck.ecken.map { (it - mitte).einheit() }
        fun amRand(richtung: BrettPunkt, abstand: Float) =
            mitte + richtung * abstand + richtung.quer() * zwischen(-.075f, .075f)
        when (typ.modellAsset) {
            SpielbrettModellAsset.GELAENDE_WALD -> {
                val laubanteil = zwischen(.08f, .82f)
                fun waldbaum(ort: BrettPunkt, hoehe: Float) =
                    add(zufall.baum(position, ort, zufall.nextFloat() < laubanteil, hoehe))

                // Hohe Kronen im Inneren, kleinere Bäume bis zu den drei Spitzen.
                waldbaum(mitte + richtungen.random(zufall) * zwischen(.02f, .08f), zwischen(.64f, .86f))
                val jungwuchs = zufall.nextInt(3)
                richtungen.forEachIndexed { index, richtung ->
                    waldbaum(amRand(richtung, zwischen(.33f, .42f)), zwischen(.46f, .72f))
                    if (index == jungwuchs) waldbaum(amRand(richtung, .68f), zwischen(.24f, .33f))
                    else waldbaum(amRand(richtung, zwischen(.62f, .69f)), zwischen(.31f, .49f))

                    // Die Lücken an der gegenüberliegenden Kante erhalten Baumgruppen oder Unterholz.
                    val quer = richtung.quer() * (if (zufall.nextBoolean()) 1f else -1f)
                    fun amSaum(seite: Float) =
                        mitte - richtung * zwischen(.33f, .39f) + quer * (seite * zwischen(.10f, .17f))
                    waldbaum(amSaum(1f), zwischen(.38f, .58f))
                    if (zufall.nextInt(3) == 0) detail(Motiv.BUSCH, amSaum(-1f), zwischen(.08f, .13f), zwischen(.12f, .21f))
                    else waldbaum(amSaum(-1f), zwischen(.29f, .51f))
                }
                waldUebergaenge(dreieck, wald, laubanteil, zufall)
            }
            SpielbrettModellAsset.GELAENDE_EBENE -> {
                val saum = richtungen.random(zufall)
                if (zufall.nextInt(8) == 0) add(zufall.baum(position, amRand(saum, .48f), true, zwischen(.32f, .48f)))
                else if (zufall.nextBoolean()) detail(Motiv.BUSCH, amRand(saum, .49f), .12f, zwischen(.10f, .20f))
                repeat(zufall.nextInt(1, 4)) {
                    detail(Motiv.GRAS, amRand(richtungen[it], zwischen(.08f, .41f)), .09f, zwischen(.09f, .16f))
                }
            }
            SpielbrettModellAsset.GELAENDE_SUMPF -> {
                val ufer = richtungen.random(zufall)
                detail(Motiv.TUEMPEL, mitte + ufer * .11f, zwischen(.19f, .35f), .012f)
                if (zufall.nextBoolean()) detail(Motiv.TUEMPEL, mitte - ufer * .25f, .13f, .009f)
                for (richtung in richtungen) {
                    detail(Motiv.SCHILF, amRand(richtung, zwischen(.22f, .52f)), .11f, zwischen(.18f, .34f))
                }
            }
            SpielbrettModellAsset.GELAENDE_WUESTE -> {
                val kamm = richtungen.random(zufall)
                detail(Motiv.DUENE, mitte + kamm * .08f, zwischen(.26f, .38f), zwischen(.11f, .25f))
                if (zufall.nextBoolean()) detail(Motiv.DUENE, amRand(kamm, -.26f), .14f, .09f)
                detail(Motiv.TROCKENGRAS, amRand(kamm, .56f), .10f, zwischen(.09f, .18f))
            }
            else -> Unit
        }
    }
}

/** Kreise für Baukörper, Strecken mit Breite für Gleise und Bahnsteige. */
internal data class Bauflaeche(val anfang: BrettPunkt, val radius: Float, val ende: BrettPunkt = anfang) {
    fun belegt(detail: Landschaftsdetail): Boolean {
        // Bei etwa 34° Kameraneigung projiziert sich die Höhe über der Schiene
        // auf die 1,5-fache Strecke am Boden. Der Korridor bleibt beim Drehen stabil.
        val freiraum = if (anfang == ende) {
            detail.radius + maxOf(.025f, detail.hoehe * .44f)
        } else {
            val ueberSchiene = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + detail.hoehe - GLEIS_OBERKANTE
            maxOf(detail.radius + .025f, ueberSchiene * 1.5f)
        }
        val abstand = radius + freiraum
        return quadratischerAbstandZuStrecke(detail.ort, anfang, ende) < abstand * abstand
    }
}

internal data class FeldPlatz(val ort: BrettPunkt, val drehung: Float = 0f)

/** Leichter Versatz in Richtung einer Dreiecksecke. Der gegenüberliegende
 * Bereich bleibt für das Rohstoffsymbol frei, auch bei ausgeblendeter Rohstoffebene. */
internal fun GrundDreieck.platz(typ: SpielObjektTyp, bebaut: Boolean = false): FeldPlatz {
    val vorkommen = typ.modellAsset?.istVorkommen == true
    val gebaeude = typ.form == SpielObjektForm.GESCHAEFTSBANK ||
        (typ.form == SpielObjektForm.ABBAUEINHEIT && typ.modellAsset != SpielbrettModellAsset.BOHRINSEL)
    if (!gebaeude && !(bebaut && vorkommen)) return FeldPlatz(mittelpunkt)

    val zufall = position.feldZufall()
    val ecke = zufall.nextInt(3)
    if (vorkommen) {
        // Das Symbol rückt in eine andere Ecke, weg von Anlage und Gleisen.
        val frei = (ecke + 1 + zufall.nextInt(2)) % 3
        return FeldPlatz(mittelpunkt + (ecken[frei] - mittelpunkt) * .41f)
    }
    val richtung = ecken[ecke] - mittelpunkt
    val laengs = .055f + zufall.nextFloat() * .065f
    val quer = (zufall.nextFloat() - .5f) * .055f
    return FeldPlatz(mittelpunkt + richtung * laengs + richtung.quer() * quer, zufall.nextFloat() * 360f)
}

internal const val ZENTRALBANK_RADIUS = AUFLAGEN_RADIUS / 2f - GELAENDE_BEVEL_BREITE

/** Schmale Feldsäume bleiben unter Gebäuden und Gleisen. Wasser wird nie umrandet. */
internal fun SpielbrettGeometrie.gebaeudekanten(
    land: Set<DreieckPosition>,
    bebaut: Set<DreieckPosition>,
    ecken: List<EckObjektAuflage>,
    zentralbank: GrundDreieck?,
): GelaendeMeshDaten? {
    val felder = bebaut.toMutableSet()
    zentralbank?.let { felder.add(it.position) }
    for ((ecke, typ) in ecken) {
        if (typ.form == SpielObjektForm.MARKIERUNG) continue
        angrenzendeFelder(ecke).mapTo(felder) { it.zu3DPosition() }
    }
    val saum = Bergflaechen()
    fun oben(p: BrettPunkt) = GelaendeMeshVektor(p.x, OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + .008f, p.z)
    for (feld in felder) {
        if (feld !in land) continue
        val dreieck = dreieck(feld)
        val innen = dreieck.eingerueckteEcken(.036f)
        for (i in 0..2) {
            val j = (i + 1) % 3
            saum.dreieck(oben(dreieck.ecken[i]), oben(dreieck.ecken[j]), oben(innen[i]))
            saum.dreieck(oben(innen[i]), oben(dreieck.ecken[j]), oben(innen[j]))
        }
    }
    return saum.baueOderNull()
}

internal fun List<Landschaftsdetail>.ausserhalbVon(bauflaechen: Map<DreieckPosition, List<Bauflaeche>>) =
    filterNot { detail -> bauflaechen[detail.feld]?.any { it.belegt(detail) } == true }

/** Nur die betroffenen Dreiecke prüfen. Eine Auswahlmarkierung verändert die Landschaft nicht. */
internal fun SpielbrettGeometrie.bauflaechen(
    objekte: SpielbrettObjektDarstellung,
    bebaut: Set<DreieckPosition>,
    zentralbank: GrundDreieck?,
    gleisplan: Gleisplan,
): Map<DreieckPosition, List<Bauflaeche>> {
    val flaechen = mutableMapOf<DreieckPosition, MutableList<Bauflaeche>>()
    fun sperre(feld: DreieckPosition, flaeche: Bauflaeche) {
        flaechen.getOrPut(feld) { mutableListOf() }.add(flaeche)
    }
    // Auch ein gemeinsamer Eckbaum kann neben einem versetzten Vorkommen stehen.
    fun sperreMitNachbarn(feld: DreieckPosition, flaeche: Bauflaeche) {
        val umfeld = feld.zuKartenFeld().ecken().flatMapTo(hashSetOf()) { angrenzendeFelder(it) }
        for (nachbar in umfeld) sperre(nachbar.zu3DPosition(), flaeche)
    }
    zentralbank?.let { sperreMitNachbarn(it.position, Bauflaeche(it.mittelpunkt, ZENTRALBANK_RADIUS)) }
    for ((feld, typ) in objekte.felder) {
        val vorkommen = typ.modellAsset?.istVorkommen == true
        if (!vorkommen && typ.form == SpielObjektForm.MARKIERUNG) continue
        val ort = dreieck(feld).platz(typ, feld in bebaut).ort
        val radius = typ.feldAbmessungen().radius
        val asset = typ.modellAsset
        val umriss = if (asset == null) radius else
            hypot(asset.breite, asset.tiefe) / 2f * asset.massstabFuerGrundflaeche(typ.feldGrundflaechenDurchmesser(radius))
        val flaeche = Bauflaeche(ort, if (vorkommen) umriss else maxOf(umriss, radius * 1.2f))
        sperreMitNachbarn(feld, flaeche)
    }
    for ((ecke, typ) in objekte.ecken) {
        if (typ.form == SpielObjektForm.MARKIERUNG) continue
        val station = gleisplan.stationen[ecke]
        val halle = station?.halle
        val radius = if (halle == null) typ.eckAbmessungen().radius * 1.34f
            else hypot(halle.modell.breite, halle.modell.tiefe) * halle.massstab / 2f
        val flaeche = Bauflaeche(requireNotNull(punkt(ecke)), radius)
        for (feld in angrenzendeFelder(ecke)) sperre(feld.zu3DPosition(), flaeche)
    }
    for ((kante, strecke) in gleisplan.strecken) {
        // Am Gleisende können auch Bäume jenseits der beiden direkten Nachbarfelder davorstehen.
        val felder = (angrenzendeFelder(kante.anfang) + angrenzendeFelder(kante.ende)).distinct().map { it.zu3DPosition() }
        for (i in 1 until strecke.punkte.size) {
            val bett = Bauflaeche(strecke.punkte[i - 1].ort, GLEIS_HALBBREITE, strecke.punkte[i].ort)
            for (feld in felder) sperre(feld, bett)
        }
    }
    return flaechen
}
