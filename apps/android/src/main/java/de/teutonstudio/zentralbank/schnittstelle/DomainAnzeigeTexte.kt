package de.teutonstudio.zentralbank.schnittstelle

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Wirtschaftsregionen

// str bleibt der Schlüssel älterer Spielstände.
val Bauteil.anzeigeText: String get() = if (this == Wirtschaftsregionen.ANGLER) "fischer" else str

val BauteilTyp.anzeigeText: String get() = when (this) {
    BauteilTyp.HAUPTBAHNHOF -> "hauptbahnhof"
    BauteilTyp.EISENBAHNLINIE -> "eisenbahnlinie"
    BauteilTyp.FRACHTSCHIFF -> "frachtschiff"
    BauteilTyp.BAHNHOF -> "bahnhof"
    BauteilTyp.GROSSBAHNHOF -> "grossbahnhof"
    BauteilTyp.HAFEN -> "hafen"
    BauteilTyp.GROSSHAFEN -> "grosshafen"
    BauteilTyp.GESCHAEFTSBANK -> "geschaeftsbank"
    BauteilTyp.VIEHHOF -> "viehhof"
    BauteilTyp.ANGLER -> "fischer"
    BauteilTyp.METZGER -> "metzger"
    BauteilTyp.ACKERBAU -> "ackerbau"
    BauteilTyp.WINDMUEHLE -> "windmühle"
    BauteilTyp.BAECKER -> "bäcker"
    BauteilTyp.ZIEGELBRENNER -> "ziegelbrenner"
    BauteilTyp.LEHMINE -> "lehmmine"
    BauteilTyp.FOERSTER -> "foerster"
    BauteilTyp.SCHREINER -> "schreiner"
    BauteilTyp.BOHRTURM -> "bohrturm"
    BauteilTyp.RAFFINERIE -> "raffinerie"
    BauteilTyp.SYNTHETIK_RAFFINERIE -> "synthetik raffinerie"
    BauteilTyp.KOHLEMINE -> "kohlemine"
    BauteilTyp.STAHLFABRIK -> "stahlfabrik"
    BauteilTyp.EISENMINE -> "eisenmine"
    BauteilTyp.LAGER -> "lager"
}
