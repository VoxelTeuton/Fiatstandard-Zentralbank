package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Exportierte GLBs: X = Längsachse, Y = Höhe, Ursprung = Bodenmitte. */
enum class SpielbrettModellAsset(val datei: String, val breite: Float, val tiefe: Float, val hoehe: Float) {
    HAUPTBAHNHOF("hauptbahnhof.glb", 1.500000f, 1.235000f, 1.220000f),
    BAHNHOF("bahnhof.glb", 1.500000f, 1.235000f, 0.700000f),
    GROSSBAHNHOF("grossbahnhof.glb", 1.500000f, 1.235000f, 1.200000f),
    SPIEL_BAHNHOF("spiel_bahnhof.glb", 1.35f, 0.77f, 0.70f),
    SPIEL_GROSSBAHNHOF("spiel_grossbahnhof.glb", 1.35f, 0.77f, 1.20f),
    SPIEL_HAUPTBAHNHOF("spiel_hauptbahnhof.glb", 1.35f, 0.77f, 1.22f),
    HALLE_01("halle_01.glb", 1.069343f, 1.010000f, 0.486000f),
    HALLE_03("halle_03.glb", 1.069343f, 1.171328f, 0.486000f),
    HALLE_05("halle_05.glb", 1.154114f, 1.171328f, 0.486000f),
    HALLE_07("halle_07.glb", 1.154114f, 1.171328f, 0.486000f),
    HALLE_09("halle_09.glb", 1.264000f, 1.010000f, 0.486000f),
    HALLE_11("halle_11.glb", 1.264000f, 1.171328f, 0.486000f),
    HALLE_13("halle_13.glb", 1.264000f, 1.171328f, 0.486000f),
    HALLE_15("halle_15.glb", 1.264000f, 1.171328f, 0.486000f),
    HALLE_21("halle_21.glb", 1.154114f, 1.332656f, 0.486000f),
    HALLE_23("halle_23.glb", 1.154114f, 1.332656f, 0.486000f),
    HALLE_27("halle_27.glb", 1.264000f, 1.332656f, 0.486000f),
    HALLE_31("halle_31.glb", 1.264000f, 1.332656f, 0.486000f),
    HALLE_63("halle_63.glb", 1.264000f, 1.332656f, 0.486000f),
    HALLE_KUPPEL("halle_kuppel.glb", 0.360000f, 0.414000f, 0.190000f),
    HALLE_UHRTURM("halle_uhrturm.glb", 0.299813f, 0.299813f, 0.422000f),
    SPEICHER_00("speicher_00.glb", 0.850437f, 0.982000f, 0.499000f),
    SPEICHER_01("speicher_01.glb", 0.921218f, 0.982000f, 0.499000f),
    SPEICHER_03("speicher_03.glb", 0.921218f, 1.029549f, 0.499000f),
    SPEICHER_05("speicher_05.glb", 0.932793f, 1.029549f, 0.499000f),
    SPEICHER_07("speicher_07.glb", 0.932793f, 1.029549f, 0.499000f),
    SPEICHER_09("speicher_09.glb", 0.992000f, 0.982000f, 0.499000f),
    SPEICHER_11("speicher_11.glb", 0.992000f, 1.029549f, 0.499000f),
    SPEICHER_13("speicher_13.glb", 0.992000f, 1.029549f, 0.499000f),
    SPEICHER_15("speicher_15.glb", 0.992000f, 1.029549f, 0.499000f),
    SPEICHER_21("speicher_21.glb", 0.932793f, 1.077097f, 0.499000f),
    SPEICHER_23("speicher_23.glb", 0.932793f, 1.077097f, 0.499000f),
    SPEICHER_27("speicher_27.glb", 0.992000f, 1.077097f, 0.499000f),
    SPEICHER_31("speicher_31.glb", 0.992000f, 1.077097f, 0.499000f),
    SPEICHER_63("speicher_63.glb", 0.992000f, 1.077097f, 0.499000f),
    HAFEN_STEG("hafen_steg.glb", 0.707000f, 0.262500f, 0.422000f),
    HAFEN_STEG_RECHTS("hafen_steg_rechts.glb", 0.707000f, 0.262500f, 0.422000f),
    HAFEN_KRANKAI("hafen_krankai.glb", 0.707000f, 0.450000f, 0.987358f),
    HAFEN_KRANKAI_RECHTS("hafen_krankai_rechts.glb", 0.707000f, 0.450000f, 0.987358f),
    HAFEN_FEUER("hafen_feuer.glb", 0.273904f, 0.288000f, 0.759000f),
    HAFEN("hafen.glb", 1.385000f, 1.230000f, 0.885000f),
    GROSSHAFEN("grosshafen.glb", 1.385000f, 1.230000f, 0.885000f),
    EISENBAHNLINIE("eisenbahnlinie.glb", 1.400000f, 0.420000f, 0.117500f),
    DAMPFLOK("dampflok.glb", .504f, .18f, .21f),
    KOHLEWAGEN("kohlewagen.glb", .384f, .167f, .148f),
    HOLZWAGEN("holzwagen.glb", .384f, .16f, .159f),
    GUETERWAGEN("gueterwagen.glb", .384f, .17f, .178f),
    FRACHTSCHIFF("frachtschiff.glb", 1.664000f, 0.576427f, 0.660000f),
    GESCHAEFTSBANK("geschaeftsbank.glb", 1.34f, 1.07f, 1.332f),
    GESCHAEFTSBANK_EINE_ANLEIHE("geschaeftsbank_eine_anleihe.glb", 1.34f, 1.07f, 1.332f),
    GESCHAEFTSBANK_ZWEI_ANLEIHEN("geschaeftsbank_zwei_anleihen.glb", 1.34f, 1.07f, 1.332f),
    GESCHAEFTSBANK_VIELE_ANLEIHEN("geschaeftsbank_viele_anleihen.glb", 1.34f, 1.07f, 1.332f),
    ZENTRALBANK("zentralbank.glb", 1.94f, 1.53f, 1.895f),
    VIEHHOF("viehhof.glb", 1.207500f, 0.847500f, 0.531000f),
    ANGLER("angler.glb", 1.160952f, 0.765000f, 0.636507f),
    METZGER("metzger.glb", 1.22f, 0.94f, 0.92f),
    FELD("feld.glb", 1.220000f, 0.930000f, 0.328500f),
    WINDMUEHLE("windmuehle.glb", 1.174345f, 0.970000f, 1.437172f),
    BAECKER("baecker.glb", 1.280000f, 0.950882f, 0.975000f),
    ZIEGELBRENNER("ziegelbrenner.glb", 1.195000f, 0.770000f, 0.920000f),
    LEHMINE("lehmine.glb", 1.226418f, 0.932035f, 0.500000f),
    SCHREINER("schreiner.glb", 1.280521f, 0.96f, 0.7704f),
    FOERSTER("foerster.glb", 1.100000f, 0.903988f, 0.702000f),
    BOHRINSEL("bohrinsel.glb", 1.020000f, 0.840000f, 1.277500f),
    BOHRTURM("bohrturm.glb", 0.730000f, 0.650000f, 1.115000f),
    RAFFINERIE("raffinerie.glb", 1.180000f, 0.780000f, 1.030000f),
    SYNTHETIK_RAFFINERIE("synthetik_raffinerie.glb", 1.180000f, 0.790000f, 1.030000f),
    KOHLEMINE("kohlemine.glb", 1.226418f, 0.932035f, 0.500000f),
    STAHLFABRIK("stahlfabrik.glb", 1.165000f, 0.775000f, 0.920000f),
    EISENMINE("eisenmine.glb", 1.226418f, 0.932035f, 0.500000f),
    LAGER("lager.glb", 1.36f, 1.02f, 0.712f),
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
    SPIEL_GELAENDE_EBENE("spiel_gelaende_ebene.glb", 1.290000f, 1.489564f, 0.080000f),
    SPIEL_GELAENDE_WALD("spiel_gelaende_wald.glb", 1.290000f, 1.489564f, 0.624000f),
    SPIEL_GELAENDE_GEBIRGE("spiel_gelaende_gebirge.glb", 1.290000f, 1.489564f, 0.580000f),
    SPIEL_GELAENDE_WUESTE("spiel_gelaende_wueste.glb", 1.290000f, 1.489564f, 0.240000f),
    SPIEL_GELAENDE_SUMPF("spiel_gelaende_sumpf.glb", 1.290000f, 1.489564f, 0.300000f),
    VORKOMMEN_WASSEROEL("vorkommen_wasseroel.glb", 0.418465f, 0.440000f, 0.290000f),
    VORKOMMEN_ROHOEL("vorkommen_rohoel.glb", 0.680000f, 0.680000f, 0.230000f),
    VORKOMMEN_EISENERZ("vorkommen_eisenerz.glb", 0.765000f, 0.670000f, 0.420000f),
    VORKOMMEN_KOHLE("vorkommen_kohle.glb", 0.707984f, 0.641402f, 0.320000f),
    VORKOMMEN_LEHM("vorkommen_lehm.glb", 0.756480f, 0.768150f, 0.230000f),
    ROHSTOFF_NAHRUNG("rohstoff_nahrung.glb", 1.01f, 1.01f, 0.50f),
    ROHSTOFF_FLEISCH("rohstoff_fleisch.glb", 0.896526f, 0.792111f, 0.367f),
    ROHSTOFF_WOLLE("rohstoff_wolle.glb", 1.053370f, 0.943179f, 0.946f),
    ROHSTOFF_FISCH("rohstoff_fisch.glb", 1.262862f, 0.350026f, 0.638571f),
    ROHSTOFF_WEIZEN("rohstoff_weizen.glb", 0.832513f, 0.240000f, 0.994726f),
    ROHSTOFF_MEHL("rohstoff_mehl.glb", 0.915718f, 0.803145f, 0.821000f),
    ROHSTOFF_LEHM("rohstoff_lehm.glb", 0.80f, 0.80f, 0.774f),
    ROHSTOFF_ZIEGEL("rohstoff_ziegel.glb", 0.94f, 0.78f, 0.609f),
    ROHSTOFF_BRETTER("rohstoff_bretter.glb", 1.202f, 0.65f, 0.5345f),
    ROHSTOFF_STAMM("rohstoff_stamm.glb", 0.90f, 0.604f, 0.575f),
    ROHSTOFF_ROHOEL("rohstoff_rohoel.glb", 0.904f, 0.774515f, 0.859f),
    ROHSTOFF_SCHWEROEL("rohstoff_schweroel.glb", 0.904f, 0.774515f, 0.859f),
    ROHSTOFF_DIESEL("rohstoff_diesel.glb", 0.904f, 0.774515f, 0.859f),
    ROHSTOFF_KOHLE("rohstoff_kohle.glb", 0.895f, 0.785f, 0.70f),
    ROHSTOFF_STAHL("rohstoff_stahl.glb", 0.94f, 0.78f, 0.609f),
    ROHSTOFF_EISEN("rohstoff_eisen.glb", 0.895f, 0.785f, 0.70f),
    KATALOG_MARK("katalog_mark.glb", 0.21f, 0.142f, 0.217f),
    KATALOG_ANLEIHE("katalog_anleihe.glb", 0.82f, 1.1f, 0.0835f);

    val assetPfad: String get() = "spielbrett/$datei"
    val istVorkommen: Boolean get() = name.startsWith("VORKOMMEN_")
    val istOelvorkommen: Boolean get() = this == VORKOMMEN_ROHOEL || this == VORKOMMEN_WASSEROEL

    internal fun fuerDarstellung(spielDarstellung: Boolean): SpielbrettModellAsset =
        if (spielDarstellung && name.startsWith("GELAENDE_") && this != GELAENDE_WASSER) {
            valueOf("SPIEL_$name")
        } else this

    /** Nur auf dem Brett übernimmt das Gleisnetz die Zufahrten der Katalogmodelle. */
    internal fun ohneFestesGleis(): SpielbrettModellAsset = when (this) {
        BAHNHOF -> SPIEL_BAHNHOF
        GROSSBAHNHOF -> SPIEL_GROSSBAHNHOF
        HAUPTBAHNHOF -> SPIEL_HAUPTBAHNHOF
        else -> this
    }

    companion object {
        // Die vorhandenen Modelle behalten die Kennungen aus der Blender-Sammlung.
        fun fuerBauteil(typ: BauteilTyp): SpielbrettModellAsset =
            if (typ == BauteilTyp.ACKERBAU) FELD else valueOf(typ.name)
        fun fuerRohstoff(rohstoff: Rohstoff): SpielbrettModellAsset =
            if (rohstoff == Rohstoff.GETREIDE) ROHSTOFF_WEIZEN else valueOf("ROHSTOFF_${rohstoff.name}")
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
