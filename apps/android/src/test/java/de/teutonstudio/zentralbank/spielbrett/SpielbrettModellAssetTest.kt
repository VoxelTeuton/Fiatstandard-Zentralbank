package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

class SpielbrettModellAssetTest {
    private val sammlung = File("../../assets/3d/spielbrett")

    @Test
    fun katalogDecktAlleExportiertenKartentypenMitPassendenMassenAb() {
        val manifest = Json.parseToJsonElement(File(sammlung, "manifest.json").readText()).jsonObject
        val spielManifest = Json.parseToJsonElement(File(sammlung, "spiel_gelaende_manifest.json").readText()).jsonObject
        val offshoreManifest = Json.parseToJsonElement(File(sammlung, "offshore_manifest.json").readText()).jsonObject
        val lagerManifest = Json.parseToJsonElement(File(sammlung, "lager_manifest.json").readText()).jsonObject
        val katalogManifest = Json.parseToJsonElement(File(sammlung, "katalog_manifest.json").readText()).jsonObject
        val empfang = Json.parseToJsonElement(File(sammlung, "empfangsgebaeude_manifest.json").readText()).jsonObject
        val hallen = Json.parseToJsonElement(File(sammlung, "bahnhofshallen_manifest.json").readText()).jsonObject
        val haefen = Json.parseToJsonElement(File(sammlung, "hafenanlagen_manifest.json").readText()).jsonObject
        val zug = Json.parseToJsonElement(File(sammlung, "dampfzug_manifest.json").readText()).jsonObject
        val kartenAssets = zug.getValue("assets").jsonArray + haefen.getValue("assets").jsonArray +
            empfang.getValue("assets").jsonArray + hallen.getValue("assets").jsonArray +
            manifest.getValue("assets").jsonArray + spielManifest.getValue("assets").jsonArray +
            offshoreManifest.getValue("assets").jsonArray + lagerManifest.getValue("assets").jsonArray +
            katalogManifest.getValue("assets").jsonArray
        assertEquals(kartenAssets.size, SpielbrettModellAsset.entries.size)
        assertEquals(kartenAssets.map { it.jsonObject.getValue("id").jsonPrimitive.content }.toSet(),
            SpielbrettModellAsset.entries.map { it.name }.toSet())
        kartenAssets.forEach { eintrag ->
            val obj = eintrag.jsonObject
            val asset = SpielbrettModellAsset.valueOf(obj.getValue("id").jsonPrimitive.content)
            assertTrue(asset.assetPfad, File(sammlung, "glb/${asset.datei}").isFile)
            val masse = obj.getValue("dimensions_blender").jsonArray.map { it.jsonPrimitive.float }
            listOf(asset.breite, asset.tiefe, asset.hoehe).zip(masse).forEach { (ist, soll) ->
                assertEquals(asset.name, soll, ist, 0.00001f)
            }
        }
        BauteilTyp.entries.forEach {
            assertEquals(if (it == BauteilTyp.ACKERBAU) "FELD" else it.name, SpielbrettModellAsset.fuerBauteil(it).name)
        }
        Rohstoff.entries.forEach {
            val name = if (it == Rohstoff.GETREIDE) "WEIZEN" else it.name
            assertEquals("ROHSTOFF_$name", SpielbrettModellAsset.fuerRohstoff(it).name)
        }
        GelaendeTyp.entries.forEach { assertEquals("GELAENDE_${it.name}", SpielbrettModellAsset.fuerGelaende(it).name) }
        VorkommensArt.entries.forEach { assertEquals("VORKOMMEN_${it.name}", SpielbrettModellAsset.fuerVorkommen(it).name) }
        SpielObjektForm.entries.forEach { assertNotNull(SpielbrettModellAsset.fuerForm(it)) }
    }

    @Test
    fun empfangsgebaeudeBehaltenDenBaukoerperOhneDasFesteKataloggleis() {
        for (typ in listOf(BauteilTyp.BAHNHOF, BauteilTyp.GROSSBAHNHOF, BauteilTyp.HAUPTBAHNHOF)) {
            val katalog = SpielbrettModellAsset.fuerBauteil(typ)
            val spiel = katalog.ohneFestesGleis()
            assertNotEquals(katalog, spiel)
            fun punkte(asset: SpielbrettModellAsset): Set<List<Int>> {
                val glb = GlbLeser(File(sammlung, "glb/${asset.datei}"))
                return glb.meshes.flatMap { mesh ->
                    mesh.getValue("primitives").jsonArray.flatMap { primitive ->
                        val position = primitive.jsonObject.getValue("attributes").jsonObject.getValue("POSITION")
                        glb.vektoren(position.jsonPrimitive.int)
                    }
                }.filter { asset == spiel || it.z < 0.38f }
                    .map { p -> listOf(p.x, p.y, p.z).map { Math.round(it * 10000f) } }.toSet()
            }
            // Im Katalog beginnt die erste Schwelle bei +0,39 m, der Sockel endet bei +0,345 m.
            assertEquals(typ.name, punkte(katalog), punkte(spiel))
        }
    }

    @Test
    fun exportierteDreieckseckenPassenInBeidenOrientierungenExaktInsRaster() {
        // Die echten GLB-Positionsdaten prüfen, nicht nur angenommene Bounding-Box-Maße.
        val bytes = File(sammlung, "glb/gelaende_ebene.glb").readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLaenge = buffer.getInt(12)
        val gltf = Json.parseToJsonElement(bytes.copyOfRange(20, 20 + jsonLaenge).decodeToString()).jsonObject
        val positionAccessor = gltf.getValue("accessors").jsonArray[0].jsonObject
        val view = gltf.getValue("bufferViews").jsonArray[positionAccessor.getValue("bufferView").jsonPrimitive.int].jsonObject
        val offset = 28 + jsonLaenge + (view["byteOffset"]?.jsonPrimitive?.int ?: 0) +
            (positionAccessor["byteOffset"]?.jsonPrimitive?.int ?: 0)
        val vertices = (0 until positionAccessor.getValue("count").jsonPrimitive.int).map { index ->
            BrettPunkt(buffer.getFloat(offset + index * 12), buffer.getFloat(offset + index * 12 + 8))
        }.distinct()
        for (ausrichtung in DreieckAusrichtung.entries) {
            val dreieck = grundDreieck(DreieckPosition(0, 0, ausrichtung), BrettPunkt(0f, 0f))
            val winkel = Math.toRadians(gelaendeModellDrehung(ausrichtung).toDouble())
            val transformiert = vertices.map { punkt ->
                BrettPunkt(
                    dreieck.mittelpunkt.x + (punkt.x * cos(winkel) + punkt.z * sin(winkel)).toFloat() * gelaendeModellSkalierung,
                    dreieck.mittelpunkt.z + (-punkt.x * sin(winkel) + punkt.z * cos(winkel)).toFloat() * gelaendeModellSkalierung,
                )
            }
            dreieck.ecken.forEach { ecke -> assertTrue("$ausrichtung: $ecke", transformiert.any {
                abs(it.x - ecke.x) < 0.00001f && abs(it.z - ecke.z) < 0.00001f
            }) }
        }
    }

    @Test
    fun sockelSchliesstDieLandseitenBisZurGlbUnterkante() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
        val typ = DreieckTyp("Ebene", androidx.compose.ui.graphics.Color.Green)
        val unterkante = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE - MODELL_BODEN_DICKE * gelaendeModellSkalierung
        val mesh = erstelleAbgeschraegteGelaendeMeshes(geometrie,
            listOf(DreieckAuflage(geometrie.dreiecke.first().position, typ)),
            oberkante = unterkante + 0.001f, bevelHoehe = 0f).getValue(typ)
        assertEquals(OBERFLAECHEN_ABSTAND, mesh.ecken.minOf { it.position.y }, 0.00001f)
        assertEquals(unterkante + 0.001f, mesh.ecken.maxOf { it.position.y }, 0.00001f)
        assertTrue(mesh.ecken.all { it.position.y < OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE })
        assertTrue(mesh.ecken.all { it.normale.x.isFinite() && it.normale.y.isFinite() && it.normale.z.isFinite() })
    }

    @Test
    fun spielGlbsUndErsatzgeometrieHabenExaktDasselbeWasserfugenProfil() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
        for (gelaende in GelaendeTyp.entries) {
            val original = SpielbrettModellAsset.fuerGelaende(gelaende)
            val spiel = original.fuerDarstellung(true)
            assertNotEquals(original, spiel)
            assertEquals(original, original.fuerDarstellung(false))
            val glb = GlbLeser(File(sammlung, "glb/${spiel.datei}"))
            val boden = glb.meshes.single { it.getValue("name").jsonPrimitive.content == "Wasserfugen_Boden" }
            val primitive = boden.getValue("primitives").jsonArray.single().jsonObject
            val attribute = primitive.getValue("attributes").jsonObject
            val positionen = glb.vektoren(attribute.getValue("POSITION").jsonPrimitive.int)
            val normalen = glb.vektoren(attribute.getValue("NORMAL").jsonPrimitive.int)
            val oberflaeche = positionen.filterIndexed { index, _ -> normalen[index].y > 0f }
            for (ausrichtung in DreieckAusrichtung.entries) {
                val dreieck = geometrie.dreiecke.first { it.position.ausrichtung == ausrichtung }
                val winkel = Math.toRadians(gelaendeModellDrehung(ausrichtung).toDouble())
                val transformiert = oberflaeche.map { p -> GelaendeMeshVektor(
                    dreieck.mittelpunkt.x + (p.x * cos(winkel) + p.z * sin(winkel)).toFloat() * gelaendeModellSkalierung,
                    OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + (p.y - MODELL_BODEN_DICKE) * gelaendeModellSkalierung,
                    dreieck.mittelpunkt.z + (-p.x * sin(winkel) + p.z * cos(winkel)).toFloat() * gelaendeModellSkalierung,
                ) }
                val typ = DreieckTyp("Test", androidx.compose.ui.graphics.Color.Green)
                val ersatz = erstelleAbgeschraegteGelaendeMeshes(geometrie,
                    listOf(DreieckAuflage(dreieck.position, typ))).getValue(typ).ecken.filter { it.normale.y > 0f }.map { it.position }
                fun gleich(a: GelaendeMeshVektor, b: GelaendeMeshVektor) =
                    abs(a.x - b.x) < .00001f && abs(a.y - b.y) < .00001f && abs(a.z - b.z) < .00001f
                assertTrue("$spiel $ausrichtung: GLB passt zur Ersatzoberfläche", transformiert.all { a -> ersatz.any { gleich(a, it) } })
                assertTrue("$spiel $ausrichtung: Ersatzoberfläche passt zum GLB", ersatz.all { a -> transformiert.any { gleich(a, it) } })
            }
        }
    }

    @Test
    fun spielVariantenErhaltenAlleDekorationspunkteUndMaterialfarben() {
        fun schluessel(p: GelaendeMeshVektor) = listOf(p.x, p.y, p.z).map { Math.round(it * 100000f) }
        for (gelaende in GelaendeTyp.entries) {
            val original = SpielbrettModellAsset.fuerGelaende(gelaende)
            val vorher = GlbLeser(File(sammlung, "glb/${original.datei}"))
            val nachher = GlbLeser(File(sammlung, "glb/${original.fuerDarstellung(true).datei}"))
            fun punkte(glb: GlbLeser, spiel: Boolean) = glb.meshes
                .filter { !spiel || it.getValue("name").jsonPrimitive.content != "Wasserfugen_Boden" }
                .flatMap { mesh -> mesh.getValue("primitives").jsonArray.flatMap { primitive ->
                    glb.vektoren(primitive.jsonObject.getValue("attributes").jsonObject.getValue("POSITION").jsonPrimitive.int)
                } }.filter { spiel || abs(kotlin.math.hypot(it.x, it.z) - .86f) > .00001f || it.y > .08001f }
                .map(::schluessel).toSet()
            assertEquals(original.name, punkte(vorher, false), punkte(nachher, true))
            fun farben(glb: GlbLeser) = glb.json.getValue("materials").jsonArray.associate {
                it.jsonObject.getValue("name").jsonPrimitive.content to it.jsonObject.getValue("pbrMetallicRoughness")
            }
            assertEquals(original.name, farben(vorher), farben(nachher))
        }
    }

    @Test
    fun jedeGleishalleHatNurAnDenBelegtenKantenFreieTore() {
        val hallen = SpielbrettModellAsset.entries.filter { it.name.removePrefix("HALLE_").toIntOrNull() != null }
        assertEquals(13, hallen.size)
        val speicher = SpielbrettModellAsset.entries.filter { it.name.startsWith("SPEICHER_") }
        assertEquals(14, speicher.size)
        for (halle in hallen + speicher) {
            val maske = halle.name.substringAfter('_').toInt()
            val modell = GlbLeser(File(sammlung, "glb/${halle.datei}"))
            val dreiecke = modell.dreiecke()
            for (seite in 0..5) {
                val winkel = Math.toRadians(seite * 60.0)
                val c = cos(winkel).toFloat()
                val s = sin(winkel).toFloat()
                // Dreiecke quer zur Zufahrt projizieren, nur die vordere Gebäudehälfte prüfen.
                // Selbst beim kleinsten Maßstab 0,9 muss das Gleisbett von +/-0,14 m frei sein.
                fun versperrt(quer: Float, y: Float) = dreiecke.any { dreieck ->
                    if (dreieck.all { it.x * c - it.z * s < 0.20f }) return@any false
                    fun seiteVon(a: GelaendeMeshVektor, b: GelaendeMeshVektor): Float {
                        val ax = a.x * s + a.z * c
                        val bx = b.x * s + b.z * c
                        return (bx - ax) * (y - a.y) - (b.y - a.y) * (quer - ax)
                    }
                    val (a, b, d) = dreieck
                    val u = seiteVon(a, b)
                    val v = seiteVon(b, d)
                    val w = seiteVon(d, a)
                    abs(u + v + w) > 0.0000001f && (minOf(u, v, w) >= 0f || maxOf(u, v, w) <= 0f)
                }
                val wand = maske and (1 shl seite) == 0
                for (y in listOf(0.018f, 0.085f, 0.19f)) {
                    for (quer in listOf(-0.156f, -0.075f, 0f, 0.075f, 0.156f)) {
                        assertEquals("$halle Seite $seite bei $quer/$y", wand, versperrt(quer, y))
                    }
                }
                assertTrue("$halle ohne Torsturz", versperrt(0f, 0.336f))
            }
        }
    }

    private fun lichtpunkte(asset: SpielbrettModellAsset): List<GelaendeMeshVektor> {
        val modell = GlbLeser(File(sammlung, "glb/${asset.datei}"))
        val materialien = modell.json.getValue("materials").jsonArray
        val glas = modell.meshes.single().getValue("primitives").jsonArray.single {
            val index = it.jsonObject.getValue("material").jsonPrimitive.int
            materialien[index].jsonObject.getValue("name").jsonPrimitive.content == "Licht"
        }.jsonObject
        return modell.vektoren(glas.getValue("attributes").jsonObject.getValue("POSITION").jsonPrimitive.int)
    }

    @Test fun panzerrohrEndetAmStartDerSchussbahn() {
        val glb = GlbLeser(File(sammlung, "glb/panzer.glb"))
        val turm = glb.json.getValue("nodes").jsonArray.map { it.jsonObject }
            .single { it.getValue("name").jsonPrimitive.content == "Panzerturm" }
        val pivot = turm.getValue("translation").jsonArray.map { it.jsonPrimitive.float }
        assertEquals(TURM_X, pivot[0], .0001f)
        assertEquals(TURM_Y, pivot[1], .0001f)
        assertEquals(0f, pivot[2], .0001f)
        val mesh = glb.meshes[turm.getValue("mesh").jsonPrimitive.int]
        val punkte = mesh.getValue("primitives").jsonArray.flatMap {
            glb.vektoren(it.jsonObject.getValue("attributes").jsonObject.getValue("POSITION").jsonPrimitive.int)
        }
        assertEquals(ROHR_LAENGE, punkte.maxOf { it.x }, .0001f)
        val muendung = punkte.filter { abs(it.x - ROHR_LAENGE) < .0001f }
        assertEquals(ROHR_HOEHE, pivot[1] + muendung.map { it.y }.average().toFloat(), .0001f)
        assertEquals(0f, muendung.map { it.z }.average().toFloat(), .0001f)
    }

    @Test fun loklichtBeginntMittigAnDerVorderseiteDerLaterne() {
        val punkte = lichtpunkte(SpielbrettModellAsset.DAMPFLOK)
        assertEquals(punkte.maxOf { it.x }, LOKLICHT_FRONT, .00001f)
        assertEquals((punkte.minOf { it.y } + punkte.maxOf { it.y }) / 2f, LOKLICHT_HOEHE, .00001f)
        assertEquals(0f, (punkte.minOf { it.z } + punkte.maxOf { it.z }) / 2f, .00001f)
    }

    @Test fun untererLichtkegelBleibtBeiJederDrehungUeberBeidenKraenen() {
        val punkte = lichtpunkte(SpielbrettModellAsset.HAFEN_FEUER)
        assertEquals((punkte.minOf { it.y } + punkte.maxOf { it.y }) / 2f, HAFENLICHT_GLASHOEHE, .00001f)

        val dach = SpielbrettModellAsset.entries.filter { it.name.startsWith("SPEICHER_") }.minOf { it.hoehe }
        val quelle = dach + HAFENLICHT_GLASHOEHE - HAFENLICHT_VORSPRUNG * HAFENLICHT_GEFAELLE
        val gefaelle = tan(atan(HAFENLICHT_GEFAELLE) + HAFENLICHT_AUSSENWINKEL)
        val kante = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(2, 0))
        for (rechts in listOf(false, true)) for (kurz in listOf(false, true)) {
            val kai = Hafenkai(kante, BrettPunkt(1f, 0f), rechts, kran = true, kurz = kurz)
            // Bei voller Drehung bestimmt allein die Entfernung zur Turmachse die tiefste Strahlhöhe.
            val abstand = GlbLeser(File(sammlung, "glb/${kai.modell.datei}")).dreiecke().flatten().minOf { p ->
                val radius = hypot(p.x * kai.laengsfaktor + kai.modellVersatz.x, p.z + kai.modellVersatz.z)
                quelle - (radius - HAFENLICHT_VORSPRUNG) * gefaelle - p.y
            }
            assertTrue("${kai.modell}, kurz=$kurz, Abstand zum Licht $abstand", abstand > .03f)
        }
    }

    @Test fun echteKaikantenLassenDemFrachterPlatzBisUnterBeideAusleger() {
        val schiff = SpielbrettModellAsset.FRACHTSCHIFF
        val rumpf = GlbLeser(File(sammlung, "glb/${schiff.datei}")).dreiecke().flatten()
        val faktor = FRACHTER_LAENGE / schiff.breite
        val halbeBreite = rumpf.maxOf { abs(it.z) } * faktor
        val hoehe = rumpf.maxOf { it.y } * faktor + WASSER_DREIECK_HOEHE - (OBJEKT_BASIS_HOEHE - .012f)
        for (rechts in listOf(false, true)) for (kran in listOf(false, true)) {
            val kai = Hafenkai(KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(2, 0)),
                BrettPunkt(1f, 0f), rechts, kran)
            val dreiecke = GlbLeser(File(sammlung, "glb/${kai.modell.datei}")).dreiecke()
            val punkte = dreiecke.flatten()
            for (steg in listOf(kai, kai.copy(kurz = true))) {
                val kopf = punkte.maxOf { it.x } * steg.laengsfaktor + steg.modellVersatz.x
                assertTrue(steg.liegeabstand - halbeBreite > kopf)
                assertTrue(steg.liegeabstand - rumpf.maxOf { abs(it.x) } * faktor > .5f)
            }
            assertTrue(punkte.minOf { it.y } + OBJEKT_BASIS_HOEHE - .012f < WASSER_DREIECK_HOEHE)
            assertTrue(punkte.maxOf { it.x } < GRUNDDREIECK_SEITENLAENGE / 2f)
            val seite = if (rechts) 1f else -1f
            // Auch Dreiecke mit einer hochliegenden Spitze müssen den Korridor freihalten.
            for (flaeche in dreiecke) {
                assertTrue("${kai.modell} ragt in die Fahrspur", flaeche.all { it.y > hoehe } ||
                    flaeche.all { it.z * seite > halbeBreite })
                assertTrue("${kai.modell} ragt in die Nachbarspur",
                    flaeche.all { it.x * .8660254f - it.z * seite * .5f > halbeBreite })
            }
            val abstand = punkte.filter { it.y < hoehe }.minOf { it.z * seite } - halbeBreite
            assertTrue("Abstand am Fender $abstand", abstand in 0.005f..0.025f)
            assertEquals(kran, punkte.any { abs(it.z) < .02f && it.y > hoehe })
        }
    }

    private class GlbLeser(datei: File) {
        private val bytes = datei.readBytes()
        private val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        private val jsonLaenge = buffer.getInt(12)
        val json = Json.parseToJsonElement(bytes.copyOfRange(20, 20 + jsonLaenge).decodeToString()).jsonObject
        val meshes = json.getValue("meshes").jsonArray.map { it.jsonObject }
        fun dreiecke(): List<List<GelaendeMeshVektor>> = meshes.flatMap { mesh ->
            mesh.getValue("primitives").jsonArray.flatMap { eintrag ->
                val primitive = eintrag.jsonObject
                val punkte = vektoren(primitive.getValue("attributes").jsonObject.getValue("POSITION").jsonPrimitive.int)
                val index = primitive.getValue("indices").jsonPrimitive.int
                val accessor = json.getValue("accessors").jsonArray[index].jsonObject
                val view = json.getValue("bufferViews").jsonArray[accessor.getValue("bufferView").jsonPrimitive.int].jsonObject
                val start = 28 + jsonLaenge + (view["byteOffset"]?.jsonPrimitive?.int ?: 0) +
                    (accessor["byteOffset"]?.jsonPrimitive?.int ?: 0)
                val typ = accessor.getValue("componentType").jsonPrimitive.int
                List(accessor.getValue("count").jsonPrimitive.int) { i ->
                    punkte[when (typ) {
                        5121 -> buffer.get(start + i).toInt() and 255
                        5123 -> buffer.getShort(start + 2 * i).toInt() and 65535
                        5125 -> buffer.getInt(start + 4 * i)
                        else -> error("Unbekannter Indextyp $typ")
                    }]
                }.chunked(3)
            }
        }

        fun vektoren(index: Int): List<GelaendeMeshVektor> {
            val accessor = json.getValue("accessors").jsonArray[index].jsonObject
            val view = json.getValue("bufferViews").jsonArray[accessor.getValue("bufferView").jsonPrimitive.int].jsonObject
            val offset = 28 + jsonLaenge + (view["byteOffset"]?.jsonPrimitive?.int ?: 0) +
                (accessor["byteOffset"]?.jsonPrimitive?.int ?: 0)
            val schritt = view["byteStride"]?.jsonPrimitive?.int ?: 12
            return (0 until accessor.getValue("count").jsonPrimitive.int).map { vertex ->
                val start = offset + vertex * schritt
                GelaendeMeshVektor(buffer.getFloat(start), buffer.getFloat(start + 4), buffer.getFloat(start + 8))
            }
        }
    }

    @Test
    fun wirtschaftsmodelleUndVorkommenSindInBeidenZuordnungswegenIdentisch() {
        val spieler = SpielerId("modell-test")
        val teich = Spezialfeld(SpezialfeldTyp.TEICH, KartenEcke(6, 4))
        val wirtschaft = BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION }
        wirtschaft.forEach { bauteil ->
            // Für die Darstellung genügt ein gültiges Testfeld; Bauvoraussetzungen prüft die Engine.
            val vorkommen = when (bauteil) {
                BauteilTyp.BOHRTURM -> VorkommensArt.ROHOEL
                BauteilTyp.KOHLEMINE -> VorkommensArt.KOHLE
                BauteilTyp.EISENMINE -> VorkommensArt.EISENERZ
                BauteilTyp.LEHMINE -> VorkommensArt.LEHM
                else -> null
            }
            val feld = if (bauteil == BauteilTyp.ANGLER) teich.positionen.first() else KartenDreieck(0, 0, DreieckHaelfte.OBEN)
            val terrain = when {
                bauteil == BauteilTyp.FOERSTER -> GelaendeTyp.WALD
                vorkommen != null && vorkommen != VorkommensArt.ROHOEL -> GelaendeTyp.GEBIRGE
                else -> GelaendeTyp.EBENE
            }
            val karte = Spielkarte(
                id = "modelle", name = "Modelle", nahrungskette = true, hexagon = KartenHexagon(radius = 5),
                gelaendefelder = if (bauteil == BauteilTyp.ANGLER) teich.positionen.map { Landfeld(it, GelaendeTyp.EBENE) } else listOf(Landfeld(feld, terrain)),
                spezialfelder = if (bauteil == BauteilTyp.ANGLER) listOf(teich) else emptyList(),
                vorkommen = vorkommen?.let { listOf(RohstoffVorkommen(feld, it)) }.orEmpty(),
                belegung = KartenBelegung(felder = listOf(FeldBelegung(feld,
                    if (bauteil == BauteilTyp.GESCHAEFTSBANK) FeldAnlage.Geschaeftsbank else FeldAnlage.Wirtschaftsregion(bauteil)))),
            )
            val beobachtung = requireNotNull(BeobachtungsAuswertung.fuerSpieler(
                SpielZustand(spieler = listOf(Spieler(spieler, "Test")), karte = karte), spieler,
            ).karte)
            val lokal = karte.zu3DModell()
            val remote = beobachtung.zu3DModell()
            assertEquals(lokal.feldObjekte.map { it.typ.modellAsset }, remote.feldObjekte.map { it.typ.modellAsset })
            assertEquals(SpielbrettModellAsset.fuerBauteil(bauteil), lokal.feldObjekte.last().typ.modellAsset)
            assertEquals(lokal.auflagen.map { it.typ.modellAsset }, remote.auflagen.map { it.typ.modellAsset })
            // Neue Beobachtungen behalten Vorkommen beim Transport; alte Daten ohne das Feld lesbar.
            val json = Json.encodeToString(beobachtung)
            assertEquals(beobachtung, Json.decodeFromString<de.teutonstudio.zentralbank.fachlogik.beobachtung.KartenBeobachtung>(json))
            val alt = Json.parseToJsonElement(json).jsonObject.filterKeys { it != "vorkommen" }
            assertTrue(Json.decodeFromString<de.teutonstudio.zentralbank.fachlogik.beobachtung.KartenBeobachtung>(JsonObject(alt).toString()).vorkommen.isEmpty())
        }
    }
}
