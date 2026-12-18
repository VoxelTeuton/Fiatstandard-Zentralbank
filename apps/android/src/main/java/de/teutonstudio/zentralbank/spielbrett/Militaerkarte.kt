package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.planung.GeplanteBewegung
import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.auswertung.MilitaerAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.MilitaerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.erhalteSpielerFarbe

/** Lokale und übertragene Beobachtungen verwenden denselben Zeichenweg. */
class MilitaerLage private constructor(
    private val spieler: List<SpielerId>,
    internal val kriege: Collection<Konflikt>,
    internal val belagerungen: List<Belagerung>,
    internal val runde: Int,
    quelle: () -> MilitaerBeobachtung?,
) {
    internal val daten by lazy(quelle)

    internal fun farbe(id: SpielerId): Color =
        erhalteSpielerFarbe(daten?.farben?.get(id)?.ordinal ?: spieler.indexOf(id))

    companion object {
        fun lokal(stand: SpielZustand, karte: Spielkarte) =
            MilitaerLage(stand.spieler.map { it.id }, stand.konflikte, stand.belagerungen, stand.rundenzähler) {
                MilitaerAuswertung.fuerKarte(stand, karte)
            }

        fun beobachtet(sicht: SpielBeobachtung) =
            MilitaerLage(sicht.spieler.map { it.id }, sicht.kriege, sicht.belagerungen, sicht.runde) { sicht.militaer }
    }
}

internal enum class PfadModus { MILITAER, HANDELSNETZ, WIRTSCHAFT, HAFENAUSWAHL }

internal enum class LinienArt(val hoehe: Float, val pfeil: Boolean = false) {
    GRENZE(AUFLAGEN_HOEHE + OBERFLAECHEN_ABSTAND), GLEIS(GLEIS_OBERKANTE), SEEWEG(WASSER_DREIECK_HOEHE),
    HAFENAUSWAHL(WASSER_DREIECK_HOEHE), LANDZUG(OBJEKT_BASIS_HOEHE, true), SEEZUG(WASSER_DREIECK_HOEHE, true),
}

internal data class MilitaerLinie(
    val art: LinienArt,
    val farbe: Color,
    val punkte: List<BrettPunkt>,
    val blockiert: Boolean = false,
    val spur: Float = 0f,
)

internal data class Standort(val ort: BrettPunkt, val hoehe: Float, val radius: Float, val truppenfarbe: Color?)

internal data class Militaerkarte(
    val linien: List<MilitaerLinie>,
    val schraffur: List<List<BrettPunkt>>,
    val standorte: List<Standort>,
)

internal fun militaerkarte(
    modell: Spielbrett3DModell,
    geometrie: SpielbrettGeometrie,
    plan: Gleisplan,
    lage: MilitaerLage?,
    bewegungen: List<GeplanteBewegung> = emptyList(),
    modus: PfadModus = PfadModus.MILITAER,
    hafen: KartenEcke? = null,
): Militaerkarte {
    val daten = lage?.daten
    val linien = mutableListOf<MilitaerLinie>()
    val schraffur = mutableListOf<List<BrettPunkt>>()
    if (modus == PfadModus.MILITAER && lage != null) {
        for (front in frontverlaeufe(modell, lage.kriege, lage.runde, daten)) {
            val rand = mutableMapOf<KartenKante, List<BrettPunkt>>()
            for ((id, kanten) in front.grenzen.groupBy { it.spieler }) {
                val pfade = grenzlinien(geometrie, kanten)
                val farbe = lage.farbe(id)
                for (kante in kanten) {
                    val punkte = pfade.getValue(kante.kante)
                    linien += MilitaerLinie(LinienArt.GRENZE, farbe, punkte)
                    if (!kante.kontakt) rand[kante.kante] = punkte
                }
            }
            schraffur += frontSchraffur(geometrie, front.niemandsland, rand)
        }
    }
    val mitGleisen = modus == PfadModus.MILITAER || modus == PfadModus.HANDELSNETZ
    val anschluesse = if (mitGleisen) daten?.schienen.orEmpty().associateBy { it.kante } else emptyMap()
    if (mitGleisen) for (objekt in modell.kantenObjekte) {
        if (objekt.typ.form != SpielObjektForm.SCHIENE) continue
        val gleis = plan.strecken[objekt.position] ?: continue
        val punkte = gleis.punkte.map { it.ort }
        val netz = anschluesse[objekt.position]
        if (objekt.typ.zustand == ObjektDarstellungsZustand.ZERSTOERT || lage == null || netz == null || netz.spieler.isEmpty()) {
            linien += MilitaerLinie(LinienArt.GLEIS, objekt.typ.farbe, punkte)
        } else {
            netz.spieler.forEachIndexed { index, id ->
                linien += MilitaerLinie(LinienArt.GLEIS, lage.farbe(id), punkte, id in netz.blockiertFuer,
                    index - (netz.spieler.size - 1) / 2f)
            }
        }
    }
    linien += frachtlinien(modell, geometrie, plan, lage, modus, hafen)
    if (modus == PfadModus.MILITAER && lage != null) for (bewegung in bewegungen) {
        val art = if (bewegung.typ == KriegsEinheitTyp.PANZER) LinienArt.LANDZUG else LinienArt.SEEZUG
        val punkte = (listOf(bewegung.start) + bewegung.weg).mapNotNull { kante ->
            val start = geometrie.punkt(kante.anfang) ?: return@mapNotNull null
            val ende = geometrie.punkt(kante.ende) ?: return@mapNotNull null
            (start + ende) * .5f
        }
        if (punkte.size == bewegung.weg.size + 1 && punkte.size > 1) {
            linien += MilitaerLinie(art, lage.farbe(bewegung.spieler), punkte)
        }
    }
    val standorte = plan.stationen.values.mapTo(mutableListOf()) {
        Standort(it.mitte, OBJEKT_BASIS_HOEHE, it.radius, null)
    }
    for (feld in modell.feldObjekte) {
        if (feld.typ.modellAsset == SpielbrettModellAsset.BOHRINSEL) {
            standorte += Standort(geometrie.dreieck(feld.position).mittelpunkt, WASSER_DREIECK_HOEHE, .32f, null)
        }
    }
    for (gruppe in modell.kantenObjekte) {
        val hoehe = when (gruppe.typ.form) {
            SpielObjektForm.PANZER -> OBJEKT_BASIS_HOEHE
            SpielObjektForm.KRIEGSSCHIFF -> WASSER_DREIECK_HOEHE
            else -> continue
        }
        val a = geometrie.punkt(gruppe.position.anfang) ?: continue
        val b = geometrie.punkt(gruppe.position.ende) ?: continue
        // Auch im Handelsnetz Platz für die Modelle lassen, dort aber keine Truppen markieren.
        val farbe = if (modus != PfadModus.MILITAER) null else
            gruppe.typ.spieler.singleOrNull()?.let { lage?.farbe(SpielerId(it)) } ?: gruppe.typ.farbe
        standorte += Standort((a + b) * .5f, hoehe, .41f, farbe)
    }
    return Militaerkarte(linien, schraffur, standorte)
}

private fun frachtlinien(
    modell: Spielbrett3DModell,
    geometrie: SpielbrettGeometrie,
    plan: Gleisplan,
    lage: MilitaerLage?,
    modus: PfadModus,
    hafen: KartenEcke?,
): List<MilitaerLinie> = buildList {
    // Ölaufträge existieren auch zwischen zwei Abholungen. Das animierte Schiff nicht doppelt zählen.
    val weitere = modell.weitereFrachtpfade
    val ids = weitere.mapNotNullTo(hashSetOf()) { it.id }
    val schiffe = modell.kantenObjekte.asSequence().filterNot { it.objektId in ids }.mapNotNull { it.frachtpfad() }
    val routen = (schiffe + weitere).filter { pfad ->
        when (modus) {
            PfadModus.MILITAER -> pfad.insel == null || pfad.amHafen(hafen)
            PfadModus.HAFENAUSWAHL -> pfad.amHafen(hafen)
            else -> true
        }
    }
    // Auf einem gemeinsamen Abschnitt hat die Hafenauswahl Vorrang, danach eine offene Route.
    fun gesperrt(pfad: Frachtpfad) = pfad.blockiert || pfad.id in lage?.daten?.inaktiveSeewege.orEmpty()
    val gezeichnet = hashSetOf<KartenKante>()
    val anleger = hashSetOf<Pair<KartenEcke, DreieckPosition>>()
    for (route in routen.sortedWith(compareBy({ !it.amHafen(hafen) }, { gesperrt(it) }, { it.id }))) {
        val gewaehlt = route.amHafen(hafen)
        val art = if (gewaehlt) LinienArt.HAFENAUSWAHL else LinienArt.SEEWEG
        val blockiert = gesperrt(route)
        val farbe = when {
            gewaehlt && blockiert -> Color(0xFFFF6559)
            route.insel != null -> route.farbe
            gewaehlt -> Color(0xFF63DDE1)
            else -> route.besitzer?.let { lage?.farbe(it) } ?: route.farbe
        }
        for (kante in route.kanten) {
            if (!gezeichnet.add(kante)) continue
            val punkte = plan.seewege.getValue(kante)
            add(MilitaerLinie(art, farbe, punkte.map { it.ort }, blockiert))
        }
        if (route.insel != null && anleger.add(route.ziel to route.insel)) {
            val ende = geometrie.punkt(route.ziel) ?: continue
            add(MilitaerLinie(art, farbe, listOf(ende, geometrie.dreieck(route.insel).mittelpunkt), blockiert))
        }
    }
}

/** Eine Ecke mit zwei Nachbarn liegt auf einer durchgehenden Front. Drei Mittelungen
 * unterdrücken das Gittermuster, Enden und Verzweigungen bleiben an ihrem Ort. */
internal fun grenzlinien(
    geometrie: SpielbrettGeometrie,
    kanten: List<FrontKante>,
): Map<KartenKante, List<BrettPunkt>> {
    val anschluss = mutableMapOf<KartenEcke, MutableList<FrontKante>>()
    fun ort(ecke: KartenEcke) = requireNotNull(geometrie.punkt(ecke))
    fun FrontKante.gegenueber(ecke: KartenEcke) = if (kante.anfang == ecke) kante.ende else kante.anfang
    val versatz = kanten.associateWith { rand ->
        val (a, b) = rand.kante
        anschluss.getOrPut(a) { mutableListOf() } += rand
        anschluss.getOrPut(b) { mutableListOf() } += rand
        val mitte = (ort(a) + ort(b)) * .5f
        val innen = geometrie.dreieck(rand.innen.zu3DPosition()).mittelpunkt
        (innen - mitte) * if (rand.kontakt) .21f else .045f
    }
    var punkte = anschluss.keys.associateWith(::ort)
    repeat(3) {
        punkte = anschluss.mapValues { (ecke, arme) ->
            val p = punkte.getValue(ecke)
            if (arme.size != 2) p else {
                val a = punkte.getValue(arme[0].gegenueber(ecke))
                val b = punkte.getValue(arme[1].gegenueber(ecke))
                p * .5f + (a + b) * .25f
            }
        }
    }
    val knoten = anschluss.mapValues { (ecke, arme) ->
        val p = ort(ecke)
        val delta = punkte.getValue(ecke) - p
        // Auch sehr kleine eingeschlossene Gebiete müssen sichtbar bleiben.
        val grenze = GRUNDDREIECK_SEITENLAENGE * .42f
        val mitte = p + delta * (grenze / maxOf(grenze, kotlin.math.hypot(delta.x, delta.z)))
        val abstand = when (arme.size) {
            1 -> versatz.getValue(arme[0])
            2 -> (versatz.getValue(arme[0]) + versatz.getValue(arme[1])) * .5f
            else -> BrettPunkt(0f, 0f)
        }
        mitte + abstand
    }
    // Die Bögen treffen einander tangential in der Mitte zweier geglätteter Stützpunkte.
    fun halb(rand: FrontKante, ecke: KartenEcke, mitMitte: Boolean): List<BrettPunkt> {
        val p = knoten.getValue(ecke)
        val nachbar = anschluss.getValue(ecke).singleOrNull { it != rand } ?: return listOf(p)
        val q = (p + knoten.getValue(nachbar.gegenueber(ecke))) * .5f
        val r = (p + knoten.getValue(rand.gegenueber(ecke))) * .5f
        val schritte = if (mitMitte) 4 else 3
        return (0..schritte).map { i ->
            val t = .5f + i / 8f
            val u = 1f - t
            (q * (u * u) + r * (t * t)) + p * (2 * t * u)
        }
    }
    return kanten.associate { rand ->
        val (a, b) = rand.kante
        rand.kante to (halb(rand, a, mitMitte = true) + halb(rand, b, mitMitte = false).asReversed())
    }
}

/** Nur den äußeren Rand und die Löcher nachzeichnen. Die Orientierung der Dreiecke
 * bleibt erhalten, damit die Schraffur an beiden geglätteten Linien endet. */
internal fun frontSchraffur(
    geometrie: SpielbrettGeometrie,
    felder: Set<KartenFeld>,
    rand: Map<KartenKante, List<BrettPunkt>>,
): List<List<BrettPunkt>> = buildList {
    val weiter = mutableMapOf<KartenEcke, MutableList<KartenEcke>>()
    for (feld in felder) {
        val ecken = feld.ecken()
        for ((i, kante) in feld.kanten().withIndex()) {
            if (angrenzendeFelder(kante).all { it in felder }) continue
            weiter.getOrPut(ecken[i]) { mutableListOf() } += ecken[(i + 1) % 3]
        }
    }
    while (weiter.isNotEmpty()) {
        val start = weiter.keys.first()
        val kontur = mutableListOf<BrettPunkt>()
        var von = start
        do {
            val wege = weiter.getValue(von)
            val bis = wege.removeLast()
            if (wege.isEmpty()) weiter.remove(von)
            val kante = KartenKante.zwischen(von, bis)
            val linie = rand[kante]
            if (linie != null) {
                kontur += if (von == kante.anfang) linie else linie.asReversed()
            } else {
                kontur += requireNotNull(geometrie.punkt(von))
                kontur += requireNotNull(geometrie.punkt(bis))
            }
            von = bis
        } while (von != start)
        add(kontur)
    }
}
