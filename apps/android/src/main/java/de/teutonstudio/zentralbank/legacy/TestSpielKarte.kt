package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal data class Testreich(
    val schienenweg: List<KartenEcke>,
    val endbahnhof: EckGebaeudeTyp,
    val wirtschaft: List<BauteilTyp>,
)

internal val testreiche = listOf(
    Testreich(listOf(KartenEcke(-56, -16), KartenEcke(-57, -14), KartenEcke(-58, -12), KartenEcke(-59, -10), KartenEcke(-58, -8)),
        EckGebaeudeTyp.HAFEN, listOf(BauteilTyp.KOHLEMINE, BauteilTyp.FOERSTER, BauteilTyp.SCHREINER, BauteilTyp.ZIEGELBRENNER)),
    Testreich(listOf(KartenEcke(-7, -14), KartenEcke(-9, -14), KartenEcke(-11, -14), KartenEcke(-13, -14), KartenEcke(-14, -16)),
        EckGebaeudeTyp.BAHNHOF, listOf(BauteilTyp.ACKERBAU, BauteilTyp.WINDMUEHLE, BauteilTyp.BAECKER,
            BauteilTyp.KOHLEMINE, BauteilTyp.EISENMINE, BauteilTyp.STAHLFABRIK)),
    Testreich(listOf(KartenEcke(-56, 8), KartenEcke(-58, 8), KartenEcke(-59, 6), KartenEcke(-60, 4)),
        EckGebaeudeTyp.BAHNHOF, listOf(BauteilTyp.BOHRTURM, BauteilTyp.RAFFINERIE)),
    Testreich(listOf(KartenEcke(19, 10), KartenEcke(20, 8), KartenEcke(21, 6), KartenEcke(23, 6), KartenEcke(25, 6), KartenEcke(27, 6)),
        EckGebaeudeTyp.HAFEN, listOf(BauteilTyp.LEHMINE, BauteilTyp.ZIEGELBRENNER)),
    Testreich(listOf(KartenEcke(-43, 50), KartenEcke(-45, 50), KartenEcke(-47, 50), KartenEcke(-49, 50)),
        EckGebaeudeTyp.BAHNHOF, listOf(BauteilTyp.FOERSTER, BauteilTyp.SYNTHETIK_RAFFINERIE)),
    Testreich(listOf(KartenEcke(41, -18), KartenEcke(40, -16), KartenEcke(39, -14), KartenEcke(40, -12)),
        EckGebaeudeTyp.HAFEN, listOf(BauteilTyp.FOERSTER, BauteilTyp.ZIEGELBRENNER)),
    Testreich(listOf(KartenEcke(18, -32), KartenEcke(17, -34), KartenEcke(16, -36), KartenEcke(15, -38)),
        EckGebaeudeTyp.BAHNHOF, listOf(BauteilTyp.FOERSTER, BauteilTyp.SYNTHETIK_RAFFINERIE)),
)

private fun baueTestSpielKarte(): Spielkarte {
    val vorlage = KartenRessourcen.vorlage("eurasien-afrika-5-kontinental.json")
    val karte = vorlage.alsSpielkarte("testspiel-eurasien-afrika-5-kontinental").copy(nahrungskette = true)
    val ecken = mutableListOf<EckBelegung>()
    val kanten = mutableListOf<KantenBelegung>()
    val felder = mutableListOf<FeldBelegung>()
    val belegt = hashSetOf<KartenFeld>()
    for ((name, reich) in testSpielerNamen.zip(testreiche)) {
        val spieler = SpielerId(name)
        val hauptbahnhof = reich.schienenweg.first()
        val bahnhof = reich.schienenweg.last()
        ecken += EckBelegung(hauptbahnhof, EckGebaeudeTyp.HAUPTBAHNHOF, spieler, gebautInRunde = 0)
        ecken += EckBelegung(bahnhof, reich.endbahnhof, spieler, gebautInRunde = 0)
        kanten += reich.schienenweg.zipWithNext { a, b ->
            KantenBelegung(KartenKante.zwischen(a, b), gebautInRunde = 0, erbautVon = spieler)
        }
        val einzugsgebiet = KartenAuswertung.felderImEinzugsgebiet(karte, hauptbahnhof, EckGebaeudeTyp.HAUPTBAHNHOF.einzugsRadius) +
            KartenAuswertung.felderImEinzugsgebiet(karte, bahnhof, reich.endbahnhof.einzugsRadius)
        for (typ in listOf(BauteilTyp.VIEHHOF) + reich.wirtschaft + BauteilTyp.GESCHAEFTSBANK) {
            val anlage = if (typ == BauteilTyp.GESCHAEFTSBANK) FeldAnlage.Geschaeftsbank else FeldAnlage.Wirtschaftsregion(typ)
            val feld = einzugsgebiet.firstOrNull {
                it !in belegt && runCatching { karte.pruefeFeldAnlage(it, anlage) }.isSuccess
            } ?: error("Im Testreich von $name fehlt ein Standort für ${typ.name}.")
            belegt += feld
            felder += FeldBelegung(feld, anlage, gebautInRunde = 0)
        }
    }
    return karte.copy(
        name = "Testspiel – ${vorlage.name}",
        belegung = KartenBelegung(ecken = ecken, kanten = kanten, felder = felder),
    )
}

internal val testSpielKarte by lazy(::baueTestSpielKarte)
