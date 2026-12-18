package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class SpielbrettObjektDarstellungTest {
    private val typ = SpielObjektTyp("Anlage", Color.Red, SpielObjektForm.HAUPTBAHNHOF,
        infos = listOf(SpielObjektInfoEintrag("Stand", "vorher")), spieler = setOf("Anna"))
    private val ecke = KartenEcke(0, 0)
    private val kante = KartenKante(ecke, KartenEcke(1, 1))
    private val modell = Spielbrett3DModell(KartenHexagon(),
        eckObjekte = listOf(EckObjektAuflage(ecke, typ)),
        kantenObjekte = listOf(KantenObjektAuflage(kante, typ, "Route", listOf("T1", "T2"), listOf(kante), ecke)),
        feldObjekte = listOf(FeldObjektAuflage(DreieckPosition(0, 0, DreieckAusrichtung.OBEN), typ)))

    @Test
    fun `Infotext und Rohstoffmengen veraendern die native Objektdarstellung nicht`() {
        val neu = typ.copy(infos = listOf(SpielObjektInfoEintrag("Produktion", "nachher", mapOf(Rohstoff.BRETTER to 10000))))
        val revision = modell.copy(eckObjekte = modell.eckObjekte.map { it.copy(typ = neu) },
            kantenObjekte = modell.kantenObjekte.map { it.copy(typ = neu) },
            feldObjekte = modell.feldObjekte.map { it.copy(typ = neu) })
        assertEquals(modell.objektDarstellung(), revision.objektDarstellung())
        assertEquals("nachher", revision.feldObjekte.single().typ.infos.single().wert)
        assertEquals("vorher", modell.feldObjekte.single().typ.infos.single().wert)
        assertEquals(10000, revision.eckObjekte.single().typ.infos.single().rohstoffMengen?.get(Rohstoff.BRETTER))
    }

    @Test
    fun `Darstellung und Bewegungsdaten bleiben aenderungswirksam`() {
        val vorher = modell.objektDarstellung()
        listOf(typ.copy(name = "Andere Anlage"), typ.copy(farbe = Color.Blue),
            typ.copy(form = SpielObjektForm.BAHNHOF), typ.copy(zustand = ObjektDarstellungsZustand.ZERSTOERT),
            typ.copy(istVerwaltungsstandort = true), typ.copy(spieler = emptySet()),
            typ.copy(modellAsset = null)).forEach { geaendert ->
            assertNotEquals(vorher, modell.copy(feldObjekte = listOf(modell.feldObjekte.single().copy(typ = geaendert))).objektDarstellung())
        }
        assertNotEquals(vorher, modell.copy(eckObjekte = listOf(modell.eckObjekte.single().copy(position = KartenEcke(2, 0)))).objektDarstellung())
        val route = modell.kantenObjekte.single()
        listOf(route.copy(objektId = "andere Route"), route.copy(objektIds = listOf("T2")),
            route.copy(bewegungsRoute = emptyList()), route.copy(routenStart = kante.ende)).forEach { geaendert ->
            assertNotEquals(vorher, modell.copy(kantenObjekte = listOf(geaendert)).objektDarstellung())
        }
    }
}
