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
import kotlin.math.cos
import kotlin.math.sin

class SpielbrettModellAssetTest {
    private val sammlung = File("../../assets/3d/spielbrett")

    @Test
    fun katalogDecktAlleExportiertenKartentypenMitPassendenMassenAb() {
        val manifest = Json.parseToJsonElement(File(sammlung, "manifest.json").readText()).jsonObject
        val kartenAssets = manifest.getValue("assets").jsonArray.filter {
            it.jsonObject.getValue("category").jsonPrimitive.content != "Rohstoff"
        }
        assertEquals(34, SpielbrettModellAsset.entries.size)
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
        BauteilTyp.entries.forEach { assertEquals(it.name, SpielbrettModellAsset.fuerBauteil(it).name) }
        GelaendeTyp.entries.forEach { assertEquals("GELAENDE_${it.name}", SpielbrettModellAsset.fuerGelaende(it).name) }
        VorkommensArt.entries.forEach { assertEquals("VORKOMMEN_${it.name}", SpielbrettModellAsset.fuerVorkommen(it).name) }
        SpielObjektForm.entries.forEach { assertNotNull(SpielbrettModellAsset.fuerForm(it)) }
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
                id = "modelle", name = "Modelle", hexagon = KartenHexagon(radius = 5),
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
