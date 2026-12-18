package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellAsset as Modell
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Standbild fürs Hauptmenü. Die Koordinaten gehen mit Blender-Z als Höhe in die Szene. */
private fun BrettPunkt.xyz(hoehe: Float) = listOf(x, -z, hoehe)

@Serializable
private data class Instanz(val datei: String, val ort: List<Float>, val winkel: Float, val faktor: Float)

@Serializable
private data class Oberflaeche(
    val punkte: List<List<Float>>, val indizes: List<Int>,
    val farbe: List<Float>, val metallisch: Float, val rauheit: Float,
)

@Serializable
private data class Szene(
    val modelle: List<Instanz>, val meshes: List<Oberflaeche>, val wasserhoehe: Float,
    val sockel: List<List<Float>>,
)

private fun kuestenland(): Spielbrett3DModell {
    val karte = KartenHexagon(radius = 7)
    val land = karte.felder().filter { it.zeile <= 0 }.map { feld ->
        // X-Koordinate der Feldmitte im Dreiecksgitter.
        val x = feld.ecken().sumOf { it.x } / 3
        val typ = when (feld.zeile) {
            0 -> if (x in -7..-4 || x in 2..6) GelaendeTyp.WALD else GelaendeTyp.EBENE
            -1 -> if (x in -5..-3 || x == 0 || x >= 4) GelaendeTyp.WALD else GelaendeTyp.EBENE
            else -> if (x in -6..-2) GelaendeTyp.GEBIRGE else GelaendeTyp.WALD
        }
        GelaendeFeld(feld, typ)
    }
    val spieler = SpielerId("Küstenland")
    val bahnhof = KartenEcke(0, 0)
    val hafen = KartenEcke(-3, 2)
    val bergbahnhof = KartenEcke(-3, -2)
    val ziel = KartenEcke(7, 2)
    fun linie(vararg ecken: KartenEcke) = ecken.toList().zipWithNext { a, b ->
        KantenBelegung(KartenKante.zwischen(a, b), erbautVon = spieler)
    }
    val belegung = KartenBelegung(
        ecken = listOf(
            EckBelegung(bahnhof, EckGebaeudeTyp.HAUPTBAHNHOF, spieler),
            EckBelegung(bergbahnhof, EckGebaeudeTyp.GROSSBAHNHOF, spieler),
            EckBelegung(hafen, EckGebaeudeTyp.GROSSHAFEN, spieler),
            EckBelegung(ziel, EckGebaeudeTyp.HAFEN, spieler),
        ),
        kanten = linie(KartenEcke(7, -2), KartenEcke(5, -2), KartenEcke(3, -2),
            KartenEcke(2, 0), bahnhof, KartenEcke(-2, 0), hafen) +
            linie(bahnhof, KartenEcke(-1, -2), bergbahnhof, KartenEcke(-5, -2),
                KartenEcke(-7, -2), KartenEcke(-9, -2), KartenEcke(-11, -2)),
        felder = listOf(
            FeldBelegung(KartenFeld(-1, -1, DreieckHaelfte.UNTEN), FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)),
            FeldBelegung(KartenFeld(-1, 1, DreieckHaelfte.UNTEN), FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)),
        ),
        seewege = listOf(SeewegBelegung("Küste", hafen, ziel, spieler, FrachtRichtung.A_NACH_B)),
    )
    return Spielkarte(id = "kueste", name = "Küstenland", hexagon = karte,
        gelaendefelder = land, belegung = belegung).zu3DModell()
}

fun main(args: Array<String>) {
    val karte = kuestenland()
    val brett = berechneSpielbrettGeometrie(karte.hexagon)
    val objekte = karte.objektDarstellung()
    val land = karte.auflagen
    // Im Titelbild hat das Schotterbett eine feste Farbe, unabhängig vom Spieler.
    val kanten = objekte.kanten.map {
        if (it.typ.form == SpielObjektForm.SCHIENE) it.copy(typ = it.typ.copy(farbe = Color(0xFF586569))) else it
    }
    val plan = brett.gleisplan(kanten, objekte.ecken, land)
    val modelle = mutableListOf<Instanz>()
    val sockel = mutableListOf<List<Float>>()
    fun modell(asset: Modell, ort: BrettPunkt, hoehe: Float, winkel: Float = 0f, faktor: Float = 1f) {
        modelle += Instanz(asset.datei, ort.xyz(hoehe), winkel, faktor)
    }

    for (station in plan.stationen.values) {
        val halle = requireNotNull(station.halle)
        val ort = station.mitte
        modell(halle.modell, ort, halle.boden, halle.drehung, halle.massstab)
        halle.aufsatz?.let {
            modell(it, ort, halle.boden + halle.modell.hoehe * halle.massstab, halle.drehung, halle.massstab)
        }
        station.kais.forEach { modell(it.modell, ort, halle.boden, it.drehung) }
        sockel += ort.xyz(halle.boden) + (station.radius + .04f)
    }
    val schiff = objekte.kanten.single { it.typ.form == SpielObjektForm.FRACHTSCHIFF }
    val frachter = requireNotNull(schiff.frachtschifffahrt(brett, plan)).position(0f)
    modell(Modell.FRACHTSCHIFF, frachter.ort, WASSER_DREIECK_HOEHE,
        frachter.drehung, FRACHTER_LAENGE / Modell.FRACHTSCHIFF.breite)

    // Ein vorbeifahrender Frachter im Vordergrund, entlang der Küste.
    modell(Modell.FRACHTSCHIFF, BrettPunkt(-1.05f, 2.98f), WASSER_DREIECK_HOEHE, faktor = .64f)
    for ((feld, typ) in objekte.felder) {
        val asset = requireNotNull(typ.modellAsset)
        val durchmesser = typ.feldGrundflaechenDurchmesser(typ.feldAbmessungen().radius)
        modell(asset, brett.dreieck(feld).mittelpunkt, OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE,
            faktor = asset.massstabFuerGrundflaeche(durchmesser))
    }

    val meshes = mutableListOf<Oberflaeche>()
    fun mesh(daten: GelaendeMeshDaten, material: Gleismaterial) {
        val farbe = material.farbe
        meshes += Oberflaeche(daten.ecken.map { (p) -> listOf(p.x, -p.z, p.y) }, daten.indizes,
            listOf(farbe.red, farbe.green, farbe.blue), material.metallisch, material.rauheit)
    }
    plan.meshes().forEach { (material, daten) -> mesh(daten, material) }
    erstelleAbgeschraegteGelaendeMeshes(brett, land.map { it.mitBodenton() }).forEach { (typ, daten) ->
        mesh(daten, Gleismaterial(typ.farbe, typ.metallisch, typ.rauheit))
    }
    val bebaut = objekte.felder.map { it.position }.toSet()
    val flaechen = brett.bauflaechen(objekte, bebaut, null, plan)
    brett.landschaftsdetails(land).ausserhalbVon(flaechen).vegetationsMeshes().forEach { (farbe, daten) ->
        // Cycles berechnet eigene Schatten, die transparenten Baumschatten entfallen.
        if (farbe.alpha == 1f) mesh(daten, Gleismaterial(farbe, 0f, .92f))
    }
    val berge = land.filter { it.typ.relief == DreieckRelief.GEBIRGE && it.position !in bebaut }
    val gebirge = requireNotNull(erstelleGebirgsMesh(brett, berge, plan.strecken.keys, plan.stationen.keys))
    mesh(gebirge.fels, Gleismaterial(berge.first().typ.farbe))
    gebirge.schiefer?.let { mesh(it, Gleismaterial(Color(0xFF5C626A))) }
    gebirge.schnee?.let { mesh(it, Gleismaterial(Color(0xFFE6F4FA))) }
    mesh(requireNotNull(erstelleWasserMesh(brett, land)), Gleismaterial(Color(0xFF279DB0), rauheit = .32f))
    File(args.single()).writeText(Json.encodeToString(Szene(modelle, meshes, WASSER_DREIECK_HOEHE, sockel)))
}
