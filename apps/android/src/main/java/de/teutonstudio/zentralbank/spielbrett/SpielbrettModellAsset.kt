package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Exportierte GLBs: X = Längsachse, Y = Höhe, Ursprung = Bodenmitte. */
enum class SpielbrettModellAsset(val datei: String, val breite: Float, val tiefe: Float, val hoehe: Float) {
    HAUPTBAHNHOF("hauptbahnhof.glb", 1.500000f, 1.235000f, 1.220000f),
    BAHNHOF("bahnhof.glb", 1.500000f, 1.235000f, 0.700000f),
    GROSSBAHNHOF("grossbahnhof.glb", 1.500000f, 1.235000f, 1.200000f),
    HAFEN("hafen.glb", 1.385000f, 1.230000f, 0.885000f),
    GROSSHAFEN("grosshafen.glb", 1.385000f, 1.230000f, 0.885000f),
    EISENBAHNLINIE("eisenbahnlinie.glb", 1.400000f, 0.420000f, 0.117500f),
    FRACHTSCHIFF("frachtschiff.glb", 1.664000f, 0.576427f, 0.660000f),
    GESCHAEFTSBANK("geschaeftsbank.glb", 1.100000f, 0.850000f, 0.920000f),
    VIEHHOF("viehhof.glb", 1.207500f, 0.847500f, 0.531000f),
    ANGLER("angler.glb", 1.160952f, 0.765000f, 0.636507f),
    ZIEGELBRENNER("ziegelbrenner.glb", 1.195000f, 0.770000f, 0.920000f),
    LEHMINE("lehmine.glb", 1.226418f, 0.932035f, 0.500000f),
    FOERSTER("foerster.glb", 1.100000f, 0.903988f, 0.702000f),
    BOHRTURM("bohrturm.glb", 0.730000f, 0.650000f, 1.115000f),
    RAFFINERIE("raffinerie.glb", 1.180000f, 0.780000f, 1.030000f),
    SYNTHETIK_RAFFINERIE("synthetik_raffinerie.glb", 1.180000f, 0.790000f, 1.030000f),
    KOHLEMINE("kohlemine.glb", 1.226418f, 0.932035f, 0.500000f),
    STAHLFABRIK("stahlfabrik.glb", 1.165000f, 0.775000f, 0.920000f),
    EISENMINE("eisenmine.glb", 1.226418f, 0.932035f, 0.500000f),
    PANZER("panzer.glb", 1.185000f, 0.670000f, 0.565000f),
    KRIEGSSCHIFF("kriegsschiff.glb", 1.664000f, 0.576427f, 0.760000f),
    ABBAUEINHEIT("abbaueinheit.glb", 0.905000f, 0.500000f, 0.722868f),
    MARKIERUNG("markierung.glb", 0.720000f, 0.720000f, 0.690000f),
    TEICH("teich.glb", 1.740000f, 1.506884f, 0.091000f),
    GELAENDE_EBENE("gelaende_ebene.glb", 1.290000f, 1.489564f, 0.080000f),
    GELAENDE_WALD("gelaende_wald.glb", 1.290000f, 1.489564f, 0.624000f),
    GELAENDE_GEBIRGE("gelaende_gebirge.glb", 1.290000f, 1.489564f, 0.580000f),
    GELAENDE_WUESTE("gelaende_wueste.glb", 1.290000f, 1.489564f, 0.240000f),
    GELAENDE_SUMPF("gelaende_sumpf.glb", 1.290000f, 1.489564f, 0.300000f),
    GELAENDE_WASSER("gelaende_wasser.glb", 1.290000f, 1.489564f, 0.080000f),
    VORKOMMEN_ROHOEL("vorkommen_rohoel.glb", 0.680000f, 0.680000f, 0.230000f),
    VORKOMMEN_EISENERZ("vorkommen_eisenerz.glb", 0.707984f, 0.641402f, 0.320000f),
    VORKOMMEN_KOHLE("vorkommen_kohle.glb", 0.707984f, 0.641402f, 0.320000f),
    VORKOMMEN_LEHM("vorkommen_lehm.glb", 0.707984f, 0.641402f, 0.320000f);

    val assetPfad: String get() = "spielbrett/$datei"
    val istVorkommen: Boolean get() = name.startsWith("VORKOMMEN_")

    companion object {
        fun fuerBauteil(typ: BauteilTyp): SpielbrettModellAsset = valueOf(typ.name)
        fun fuerGelaende(typ: GelaendeTyp): SpielbrettModellAsset = valueOf("GELAENDE_${typ.name}")
        fun fuerVorkommen(typ: VorkommensArt): SpielbrettModellAsset = valueOf("VORKOMMEN_${typ.name}")
        fun fuerForm(form: SpielObjektForm): SpielbrettModellAsset = when (form) {
            SpielObjektForm.SCHIENE -> EISENBAHNLINIE
            else -> valueOf(form.name)
        }
    }
}

/** GLB-Gelände zeigt mit der Spitze nach +X; die Karte verwendet +/-Z. */
internal fun gelaendeModellDrehung(ausrichtung: DreieckAusrichtung): Float =
    if (ausrichtung == DreieckAusrichtung.OBEN) 90f else -90f

internal val gelaendeModellSkalierung: Float get() = GRUNDDREIECK_HOEHE / 1.29f
internal const val MODELL_BODEN_DICKE = 0.08f
