package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Bohrinsel
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.bauKosten
import de.teutonstudio.zentralbank.fachlogik.modell.benoetigtesVorkommen
import de.teutonstudio.zentralbank.fachlogik.modell.gruppenBewegungsKosten
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellAsset

internal enum class KatalogBereich(val titel: String) {
    WIRTSCHAFT("Wirtschaft"),
    INFRASTRUKTUR("Infrastruktur"),
    MILITAER("Militär"),
    ROHSTOFFE("Rohstoffe"),
}

internal enum class KatalogPiktogramm {
    BAHNHOF, FISCH, PANZER, KRIEGSSCHIFF, BELAGERUNG, TRENNUNG, MARK, ANLEIHE,
}

internal data class KatalogAngabe(val titel: String, val text: String)

internal enum class KatalogRohstoffArt { BAU, FIX, VARIABEL, FIXER_ERTRAG, VARIABLER_ERTRAG }

internal data class KatalogRohstoffe(val art: KatalogRohstoffArt, val titel: String, val mengen: Map<Rohstoff, Int>)

internal data class KatalogEintrag(
    val id: String,
    val titel: String,
    val beschreibung: String,
    val symbol: Int? = null,
    val piktogramm: KatalogPiktogramm? = null,
    val modell: SpielbrettModellAsset? = null,
    val kurzTitel: String = titel,
    val rohstoffe: List<KatalogRohstoffe> = emptyList(),
    val angaben: List<KatalogAngabe> = emptyList(),
    val szenario: KatalogSzenario? = null,
    val verlinkbar: Boolean = true,
)

private fun wirtschaftseinheit(typ: BauteilTyp, titel: String, beschreibung: String): KatalogEintrag {
    val standort = when (typ) {
        BauteilTyp.VIEHHOF -> "Ebene"
        BauteilTyp.ANGLER -> "Teichfeld"
        BauteilTyp.FOERSTER -> "Wald"
        else -> typ.benoetigtesVorkommen?.let { "Landfeld mit passendem Vorkommen (${it.anzeigeName})" }
            ?: "Geeignetes Landfeld"
    }
    val verarbeitung = typ.produktionsArt == ProduktionsArt.VERARBEITUNG
    val ertragArt = if (verarbeitung) KatalogRohstoffArt.VARIABLER_ERTRAG else KatalogRohstoffArt.FIXER_ERTRAG
    val ertragTitel = if (verarbeitung) "Ertrag je Lauf" else "Grundertrag"
    val betrieb = when (typ.produktionsArt) {
        ProduktionsArt.ABBAU -> "Der zuständige Verwaltungsstandort bestimmt den Faktor für den Grundertrag."
        ProduktionsArt.VERARBEITUNG ->
            "Verarbeitung ist im Prozug möglich, sobald der Verwaltungsstandort versorgt ist. Sein Produktionsfaktor gibt die maximale Zahl der Läufe vor."
        ProduktionsArt.KEINE -> null
    }
    return KatalogEintrag(
        id = typ.name,
        titel = titel,
        beschreibung = beschreibung,
        symbol = typ.bauteilIconPfadOderNull(),
        modell = SpielbrettModellAsset.fuerBauteil(typ),
        rohstoffe = buildList {
            add(KatalogRohstoffe(KatalogRohstoffArt.BAU, "Baukosten", typ.kosten))
            if (typ.verbrauch.isNotEmpty()) add(KatalogRohstoffe(KatalogRohstoffArt.VARIABEL, "Einsatz je Lauf", typ.verbrauch))
            if (typ.ertrag.isNotEmpty()) add(KatalogRohstoffe(ertragArt, ertragTitel, typ.ertrag))
        },
        angaben = buildList {
            add(KatalogAngabe("Bauplatz", standort))
            if (betrieb != null) add(KatalogAngabe("Betrieb", betrieb))
        },
    )
}

private val wirtschaft = listOf(
    wirtschaftseinheit(BauteilTyp.GESCHAEFTSBANK, "Geschäftsbank",
        "Die Geschäftsbank kauft und hält eine vom Spieler ausgegebene Anleihe. Für den Kauf nimmt sie einen Kredit bei der Zentralbank auf. Jede Geschäftsbank hat einen Anleiheplatz.").let { bank ->
        bank.copy(angaben = bank.angaben + KatalogAngabe("Bankmodelle",
            "Im ersten Drittel der Laufzeit zeigt die Bank Stufe 3, im zweiten Stufe 2 und im letzten Stufe 1. Nach der Tilgung zeigt sie Stufe 0."))
    },
    wirtschaftseinheit(BauteilTyp.VIEHHOF, "Viehhof", "Erzeugt Nahrung zur Versorgung von Verwaltungsstandorten."),
    wirtschaftseinheit(BauteilTyp.ANGLER, "Fischer", "Gewinnt Nahrung aus einem Teich."),
    wirtschaftseinheit(BauteilTyp.FOERSTER, "Förster", "Gewinnt Holz für Gebäude und Schienen."),
    wirtschaftseinheit(BauteilTyp.LEHMINE, "Lehmmine", "Baut Lehm für den Ziegelbrenner ab."),
    wirtschaftseinheit(BauteilTyp.ZIEGELBRENNER, "Ziegelbrenner", "Verarbeitet Lehm zu Ziegeln für den Bau."),
    wirtschaftseinheit(BauteilTyp.KOHLEMINE, "Kohlemine", "Liefert Kohle zur Versorgung von Bahnhöfen und für die Verarbeitung."),
    wirtschaftseinheit(BauteilTyp.EISENMINE, "Eisenmine", "Gewinnt Eisen für die Stahlfabrik."),
    wirtschaftseinheit(BauteilTyp.LAGER, "Lager", "Fasst 40 Rohstoffeinheiten. Ein erreichbarer Bahnhof oder Hafen verbindet das Lager mit dem Reich."),
    wirtschaftseinheit(BauteilTyp.STAHLFABRIK, "Stahlfabrik", "Verarbeitet Eisen und Kohle zu Stahl für Infrastruktur und Einheiten."),
    wirtschaftseinheit(BauteilTyp.BOHRTURM, "Bohrturm", "Fördert Rohöl an Land für die Raffinerie."),
    wirtschaftseinheit(BauteilTyp.RAFFINERIE, "Raffinerie", "Verarbeitet Rohöl zu Diesel und Schweröl."),
    wirtschaftseinheit(BauteilTyp.SYNTHETIK_RAFFINERIE, "Synthetik-Raffinerie", "Gewinnt Diesel und Schweröl aus Kohle."),
    KatalogEintrag(
        id = "BOHRINSEL",
        titel = "Bohrinsel",
        beschreibung = "Fördert zu Beginn des eigenen Prozugs Rohöl. Eigene Bohrinseln mit einer gemeinsamen Feldkante bilden eine Gruppe. Ein Frachter bringt das Rohöl der ganzen Gruppe zu einem eigenen Hafen.",
        symbol = R.drawable.wirtschaftseinheit_bohrinsel,
        modell = SpielbrettModellAsset.BOHRINSEL,
        rohstoffe = listOf(
            KatalogRohstoffe(KatalogRohstoffArt.BAU, "Baukosten", BauteilTyp.BOHRTURM.kosten),
            KatalogRohstoffe(KatalogRohstoffArt.FIXER_ERTRAG, "Ertrag je Prozug", mapOf(Rohstoff.ROHOEL to Bohrinsel.ROHOEL_JE_PROZUG)),
        ),
        angaben = listOf(
            KatalogAngabe("Bauplatz", "Freies Wasserölvorkommen in einer Partie mit Zonenwirtschaft."),
            KatalogAngabe("Ölauftrag", "Pro Gruppe ist ein Frachter nötig. Er kann je Prozug insgesamt bis zu fünf Rohöl laden. Ein eingesetztes Handelsschiff pausiert seine Hafenverbindung während der Abholung. Ein eigener Ölfrachter braucht einen freien Liegeplatz am Zielhafen."),
        ),
    ),
)

private fun verwaltungsstandort(
    typ: EckGebaeudeTyp,
    titel: String,
    beschreibung: String,
    bau: String,
    aufwertung: Boolean = false,
): KatalogEintrag {
    val bauteil = BauteilTyp.valueOf(typ.name)
    val erweiterungen = typ.einzugsRadius - 1
    val einzug = when (erweiterungen) {
        0 -> "Angrenzende Landdreiecke."
        1 -> "Angrenzende Landdreiecke plus eine Erweiterung über gemeinsame Feldkanten."
        else -> "Angrenzende Landdreiecke plus $erweiterungen Erweiterungen über gemeinsame Feldkanten."
    }
    return KatalogEintrag(
        id = typ.name,
        titel = titel,
        beschreibung = beschreibung,
        symbol = bauteil.bauteilIconPfadOderNull(),
        modell = SpielbrettModellAsset.fuerBauteil(bauteil),
        rohstoffe = buildList {
            if (bauteil.kosten.isNotEmpty()) {
                add(KatalogRohstoffe(KatalogRohstoffArt.BAU, if (aufwertung) "Aufwertungskosten" else "Baukosten", bauteil.kosten))
            }
            add(KatalogRohstoffe(KatalogRohstoffArt.FIX, "Versorgung je Prozug", bauteil.verbrauch))
        },
        angaben = buildList {
            add(KatalogAngabe(if (aufwertung) "Aufwertung" else "Bauplatz", bau))
            add(KatalogAngabe("Einzugsgebiet", einzug))
            add(KatalogAngabe("Produktionsfaktor", "×${typ.einzugsRadius}"))
            add(KatalogAngabe("Schienenrichtungen", "Bis zu ${typ.maximaleSchienenrichtungen}"))
            if (typ.frachterLiegeplaetze > 0) {
                add(KatalogAngabe("Frachterliegeplätze", typ.frachterLiegeplaetze.toString()))
            }
        },
    )
}

private val infrastruktur = listOf(
    verwaltungsstandort(EckGebaeudeTyp.BAHNHOF, "Bahnhof",
        "Erschließt die umliegenden Wirtschaftsanlagen und bindet sie über das Transportnetz an den Hauptbahnhof an.",
        "Freie Ecke mit einer anliegenden intakten Schiene. Der Mindestabstand zu anderen Verwaltungsgebäuden beträgt drei Kartenkanten."),
    verwaltungsstandort(EckGebaeudeTyp.GROSSBAHNHOF, "Großbahnhof",
        "Erschließt mehr Landfelder und erlaubt mehr Produktionsläufe als ein Bahnhof.",
        "Werte einen eigenen intakten Bahnhof auf.", aufwertung = true),
    verwaltungsstandort(EckGebaeudeTyp.HAUPTBAHNHOF, "Hauptbahnhof",
        "Ausgangspunkt des Aufbaus und Ziel des eigenen Transportnetzes.",
        "Einmal pro Spieler in Runde 0 kostenfrei. Die Ecke muss an sechs Landfelder grenzen."),
    verwaltungsstandort(EckGebaeudeTyp.HAFEN, "Hafen",
        "Verknüpft Land- und Seewege. Ein freier, an den Hauptbahnhof angeschlossener Hafen eröffnet den Außenhandel.",
        "Freie Ecke mit intakter Schiene, mindestens zwei angrenzenden Landfeldern und zwei Wasserfeldern. Zu anderen Verwaltungsgebäuden sind drei Kartenkanten Abstand erforderlich."),
    verwaltungsstandort(EckGebaeudeTyp.GROSSHAFEN, "Großhafen",
        "Erschließt mehr Landfelder und bietet einen zweiten Frachterliegeplatz.",
        "Werte einen eigenen intakten Hafen auf.", aufwertung = true),
    KatalogEintrag(
        id = BauteilTyp.EISENBAHNLINIE.name,
        titel = "Schienen",
        beschreibung = "Intakte Schienen verbinden Verwaltungsstandorte auf dem Land und können in beide Richtungen befahren werden.",
        symbol = BauteilTyp.EISENBAHNLINIE.bauteilIconPfadOderNull(),
        modell = SpielbrettModellAsset.fuerBauteil(BauteilTyp.EISENBAHNLINIE),
        rohstoffe = listOf(KatalogRohstoffe(KatalogRohstoffArt.BAU, "Baukosten", BauteilTyp.EISENBAHNLINIE.kosten)),
        angaben = listOf(
            KatalogAngabe("Bauplatz", "Freie Kante zwischen zwei Landfeldern mit zulässigem Anschluss an das Netz."),
            KatalogAngabe("Anschluss", "An einer unbebauten Ecke sind bis zu zwei Schienenrichtungen möglich. Bei Verwaltungsstandorten gilt die jeweilige Obergrenze."),
            KatalogAngabe("Blockade", "Feindliche Panzer sperren besetzte Schienen für den Transport. Ein freier Umweg kann den Anschluss erhalten."),
        ),
    ),
    KatalogEintrag(
        id = BauteilTyp.FRACHTSCHIFF.name,
        titel = "Handelsschiff (Frachtschiff)",
        kurzTitel = "Handelsschiff",
        beschreibung = "Verbindet zwei eigene Häfen über Wasser. Die gewählte Richtung legt fest, in welche Richtung Waren über diese Verbindung zum Hauptbahnhof gelangen können.",
        symbol = BauteilTyp.FRACHTSCHIFF.bauteilIconPfadOderNull(),
        modell = SpielbrettModellAsset.fuerBauteil(BauteilTyp.FRACHTSCHIFF),
        rohstoffe = listOf(KatalogRohstoffe(KatalogRohstoffArt.BAU, "Baukosten", BauteilTyp.FRACHTSCHIFF.kosten)),
        angaben = listOf(
            KatalogAngabe("Einrichtung", "Zwei eigene intakte Häfen mit freien Liegeplätzen und einem Wasserweg."),
            KatalogAngabe("Betrieb", "Blockierte, zerstörte oder verlorene Endhäfen setzen die Verbindung aus. Der Frachter bleibt auf der Karte und fährt wieder, sobald beide Endhäfen geeignet und frei sind."),
        ),
    ),
)

private val kampf = KatalogAngabe("Kampf", "Treffen gleichartige feindliche Einheiten auf derselben Kante aufeinander, entscheidet die Anzahl. Bei Gleichstand verlieren beide Seiten alle beteiligten Einheiten. Bei einem Vorsprung von eins bleibt eine Einheit übrig, bei zwei bleiben drei, ab drei bleibt die stärkere Seite vollständig erhalten.")

private val panzer = KriegsEinheitTyp.PANZER
private val kriegsschiff = KriegsEinheitTyp.KRIEGSSCHIFF

private val militaer = listOf(
    KatalogEintrag(
        id = panzer.name,
        titel = "Panzer",
        beschreibung = "Bewegt sich im Epizug von Kante zu Kante an Land. Besetzt er im Krieg eine gegnerische Schiene, unterbricht er dort den Transport.",
        piktogramm = KatalogPiktogramm.PANZER,
        modell = SpielbrettModellAsset.PANZER,
        rohstoffe = listOf(
            KatalogRohstoffe(KatalogRohstoffArt.BAU, "Baukosten", panzer.bauKosten()),
            KatalogRohstoffe(KatalogRohstoffArt.VARIABEL, "Treibstoff je Kante im übrigen Gelände",
                mapOf(panzer.bewegungsRohstoff to panzer.grundkostenJeKante())),
        ),
        angaben = listOf(
            KatalogAngabe("Bauplatz", "Intakte Schiene an einem eigenen intakten Bahnhof, Großbahnhof oder Hauptbahnhof."),
            KatalogAngabe("Diesel je Zielkante",
                "${panzer.grundkostenJeKante(intakteSchiene = true)} auf intakten Schienen, ${panzer.grundkostenJeKante()} im übrigen Gelände, ${panzer.grundkostenJeKante(amGebirge = true)} am Gebirge."),
            KatalogAngabe("Gruppenbewegung",
                "Auf jeder gemeinsam befahrenen Kante kostet der erste Panzer den Grundpreis. Jeder weitere kostet einen Diesel weniger als der Grundpreis. Zwei Panzer im Gelände kosten zusammen ${gruppenBewegungsKosten(2, panzer.grundkostenJeKante())} Diesel."),
            kampf,
        ),
    ),
    KatalogEintrag(
        id = kriegsschiff.name,
        titel = "Kriegsschiff",
        beschreibung = "Bewegt sich im Epizug auf Seekanten und sperrt im Krieg gegnerische Hafenzugänge an seiner Kante. Es kann auch Ölabholungen blockieren oder Rohöl von einer benachbarten feindlichen Bohrinsel erbeuten.",
        piktogramm = KatalogPiktogramm.KRIEGSSCHIFF,
        modell = SpielbrettModellAsset.KRIEGSSCHIFF,
        rohstoffe = listOf(
            KatalogRohstoffe(KatalogRohstoffArt.BAU, "Baukosten", kriegsschiff.bauKosten()),
            KatalogRohstoffe(KatalogRohstoffArt.VARIABEL, "Treibstoff je Seekante",
                mapOf(kriegsschiff.bewegungsRohstoff to kriegsschiff.grundkostenJeKante())),
        ),
        angaben = listOf(
            KatalogAngabe("Bauplatz", "Seekante an einem eigenen intakten Hafen oder Großhafen."),
            KatalogAngabe("Schweröl je Zielkante", "${kriegsschiff.grundkostenJeKante()} je einzeln bewegtem Schiff. Eine gemeinsam bewegte Gruppe zahlt insgesamt ${gruppenBewegungsKosten(2, kriegsschiff.grundkostenJeKante())} Schweröl pro Seekante."),
            kampf,
        ),
    ),
    KatalogEintrag(
        id = "BELAGERUNG",
        titel = "Belagerung",
        beschreibung = "Sobald feindliche Panzer alle direkt angeschlossenen Schienen besetzen, ist der Verwaltungsstandort belagert. Der Standort erhält keine laufende Versorgung oder normale Auszahlung. Sein rechnerischer Abbauertrag wird je voller Runde gesammelt.",
        piktogramm = KatalogPiktogramm.BELAGERUNG,
        angaben = listOf(
            KatalogAngabe("Volle Runden",
                "Bahnhof und Hafen ${EckGebaeudeTyp.BAHNHOF.belagerungsRunden} · Großbahnhof und Großhafen ${EckGebaeudeTyp.GROSSBAHNHOF.belagerungsRunden} · Hauptbahnhof ${EckGebaeudeTyp.HAUPTBAHNHOF.belagerungsRunden}"),
            KatalogAngabe("Auflösung", "Eine freie Schiene beendet die Belagerung sofort. Bei durchgehender Belagerung entsteht nach Ablauf eine neutrale Ruine."),
            KatalogAngabe("Belagerungsbestand", "Bei Erfolg erhält ihn der Spieler mit den meisten beteiligten Panzern. Bei Gleichstand behält der bisher Führende den Vorrang."),
            KatalogAngabe("Hauptbahnhof", "Ein zerstörter Hauptbahnhof führt zum Ausscheiden des Spielers und zur Siegprüfung."),
        ),
        szenario = KatalogSzenario.BELAGERUNG,
    ),
    KatalogEintrag(
        id = "WIRTSCHAFTSTRENNUNG",
        titel = "Wirtschaftstrennung",
        kurzTitel = "Zonentrennung",
        beschreibung = "Verliert eine intakte Zone alle nutzbaren Wege zum Hauptbahnhof, wirtschaftet sie in Partien mit Zonenwirtschaft aus ihrem eigenen Lager. Ein nutzbarer Umweg hält sie angeschlossen.",
        piktogramm = KatalogPiktogramm.TRENNUNG,
        angaben = listOf(
            KatalogAngabe("Örtlicher Betrieb", "Die Zone deckt den Bedarf aus ihrem Ertrag und ihrem lokalen Lager. Ist ihr Verwaltungsstandort versorgt, kann sie mit eigenen Beständen weiterverarbeiten."),
            KatalogAngabe("Wiederanschluss", "Der Lagerbestand fließt zu Beginn des nächsten eigenen Prozugs ins Reichslager, wenn der Anschluss dann besteht."),
        ),
        szenario = KatalogSzenario.WIRTSCHAFTSTRENNUNG,
    ),
)

private val rohstoffBeschreibungen = mapOf(
    Rohstoff.NAHRUNG to "Versorgt Verwaltungsstandorte im Prozug. Viehhöfe und Fischer liefern Nahrung.",
    Rohstoff.LEHM to "Lehmminen fördern Lehm aus einem Vorkommen. Ziegelbrenner verarbeiten ihn zu Ziegeln.",
    Rohstoff.ZIEGEL to "Ziegelbrenner stellen Ziegel aus Lehm her. Ziegel werden für Gebäude und Infrastruktur benötigt.",
    Rohstoff.HOLZ to "Förster gewinnen Holz im Wald. Holz wird unter anderem für Schienen und Gebäude benötigt.",
    Rohstoff.ROHOEL to "Bohrtürme und Bohrinseln fördern Rohöl. Raffinerien verarbeiten es zu Diesel und Schweröl.",
    Rohstoff.SCHWEROEL to "Raffinerien und Synthetik-Raffinerien erzeugen Schweröl. Es dient als Treibstoff für Kriegsschiffe.",
    Rohstoff.DIESEL to "Raffinerien und Synthetik-Raffinerien erzeugen Diesel. Panzer verbrauchen ihn bei der Bewegung.",
    Rohstoff.KOHLE to "Kohleminen liefern Kohle für die Versorgung und die Verarbeitung in Stahlfabriken und Synthetik-Raffinerien.",
    Rohstoff.STAHL to "Stahlfabriken erzeugen Stahl aus Eisen und Kohle. Stahl wird für Infrastruktur und Einheiten benötigt.",
    Rohstoff.EISEN to "Eisenminen gewinnen Eisen aus Eisenerz. Stahlfabriken verarbeiten es zusammen mit Kohle zu Stahl.",
)

private val rohstoffe = Rohstoff.entries.map { rohstoff ->
    KatalogEintrag(
        id = rohstoff.name,
        titel = rohstoff.zuRohstoffe().str.replaceFirstChar(Char::uppercase),
        beschreibung = rohstoffBeschreibungen.getValue(rohstoff),
        symbol = rohstoff.rohstoffIconPfad(),
        modell = SpielbrettModellAsset.fuerRohstoff(rohstoff),
    )
}

internal fun KatalogBereich.eintraege(): List<KatalogEintrag> = when (this) {
    KatalogBereich.WIRTSCHAFT -> wirtschaft
    KatalogBereich.INFRASTRUKTUR -> infrastruktur
    KatalogBereich.MILITAER -> militaer
    KatalogBereich.ROHSTOFFE -> rohstoffe
}

internal data class KatalogZiel(val bereich: KatalogBereich, val eintrag: KatalogEintrag)

private val gebaeudeKatalogziele = listOf(KatalogBereich.WIRTSCHAFT, KatalogBereich.INFRASTRUKTUR)
    .flatMap { bereich -> bereich.eintraege().map { KatalogZiel(bereich, it) } }

internal val BauteilTyp.katalogTitel: String
    get() = gebaeudeKatalogziele.first { it.eintrag.id == name }.eintrag.titel

internal fun gebaeudeKatalogziel(modell: SpielbrettModellAsset?, name: String): KatalogZiel? =
    gebaeudeKatalogziele.firstOrNull { modell != null && it.eintrag.modell == modell }
        ?: gebaeudeKatalogziele.firstOrNull { it.eintrag.titel.equals(name, ignoreCase = true) }

internal data class KatalogGraph(
    val verbrauch: List<KatalogZiel> = emptyList(),
    val ertrag: List<KatalogZiel> = emptyList(),
    val produzenten: List<KatalogZiel> = emptyList(),
    val nutzer: List<KatalogZiel> = emptyList(),
)

internal data class KatalogKnotenGruppe(val ziele: List<KatalogZiel>, val titel: String = ziele.first().eintrag.kurzTitel) {
    val gemeinsam = ziele.distinct()
}

internal fun List<KatalogZiel>.alsKnotengruppen(mitte: KatalogZiel): List<KatalogKnotenGruppe> {
    val bahnhoefe = setOf(EckGebaeudeTyp.BAHNHOF.name, EckGebaeudeTyp.GROSSBAHNHOF.name)
    val haefen = setOf(EckGebaeudeTyp.HAFEN.name, EckGebaeudeTyp.GROSSHAFEN.name)
    val ids = map { it.eintrag.id }.toSet()
    val paare = listOf("Bahnhöfe" to bahnhoefe, "Häfen" to haefen)
        .filter { (_, paar) -> mitte.eintrag.id !in paar && ids.containsAll(paar) }
    return groupBy { ziel -> paare.firstOrNull { (_, paar) -> ziel.eintrag.id in paar }?.first ?: ziel.eintrag.id }
        .map { (gruppe, ziele) ->
            val titel = paare.firstOrNull { it.first == gruppe }?.first ?: ziele.first().eintrag.kurzTitel
            KatalogKnotenGruppe(ziele, titel)
        }
}

internal enum class KatalogGraphArt(
    val titel: String,
    val verbrauchArt: KatalogRohstoffArt? = null,
    val produktionsArt: KatalogRohstoffArt? = null,
) {
    BAUKOSTEN("Baukosten", KatalogRohstoffArt.BAU),
    WIRTSCHAFTSABLAUF("Wirtschaftsablauf"),
    NUTZUNGSKOSTEN("Nutzungskosten"),
    FIXKOSTEN("Fixkosten", KatalogRohstoffArt.FIX, KatalogRohstoffArt.FIXER_ERTRAG),
    VARIABLE_KOSTEN("Variable Kosten", KatalogRohstoffArt.VARIABEL, KatalogRohstoffArt.VARIABLER_ERTRAG),
}

internal val KatalogZiel.istGeschaeftsbank: Boolean get() = eintrag.id == BauteilTyp.GESCHAEFTSBANK.name

internal data class KatalogGraphAbschnitt(
    val id: String,
    val titel: String,
    val graph: KatalogGraph,
    val hinweis: String? = null,
)

internal fun KatalogZiel.graphAbschnitte(): List<KatalogGraphAbschnitt> {
    fun abschnitt(art: KatalogGraphArt) = KatalogGraphAbschnitt(art.name, art.titel, graph(art))

    val bau = KatalogGraphArt.BAUKOSTEN
    val wirtschaft = KatalogGraphArt.WIRTSCHAFTSABLAUF
    val nutzung = KatalogGraphArt.NUTZUNGSKOSTEN
    return when {
        bereich == KatalogBereich.ROHSTOFFE ->
            listOf(KatalogGraphArt.FIXKOSTEN, KatalogGraphArt.VARIABLE_KOSTEN, bau).map(::abschnitt)
        istGeschaeftsbank -> listOf(abschnitt(bau)) + KatalogBankPhase.entries.map { phase ->
            KatalogGraphAbschnitt(phase.name, "${wirtschaft.titel} · ${phase.titel}", graph(wirtschaft, bankPhase = phase),
                phase.hinweis)
        }
        eintrag.id == panzer.name -> listOf(abschnitt(bau)) + KatalogPanzerGelaende.entries.map { gelaende ->
            KatalogGraphAbschnitt(gelaende.name, "${nutzung.titel} · ${gelaende.titel}", graph(nutzung, gelaende = gelaende))
        }
        bereich == KatalogBereich.MILITAER -> listOf(abschnitt(bau), abschnitt(nutzung))
        else -> listOf(abschnitt(bau), abschnitt(wirtschaft))
    }.filter { (_, _, graph) ->
        graph.produzenten.isNotEmpty() || graph.nutzer.isNotEmpty() ||
            graph.verbrauch.isNotEmpty() || graph.ertrag.isNotEmpty()
    }
}

internal enum class KatalogBankPhase(val titel: String, val hinweis: String) {
    AUSGABE("Ausgabe", "Die Geschäftsbank zahlt dem Spieler den Kaufpreis in Mark. Die Zentralbank finanziert den Kauf mit einem Kredit an die Geschäftsbank."),
    TILGUNG("Tilgung", "Während der Laufzeit zahlt der Spieler Zinsen an die Geschäftsbank. Mit der Tilgung erlischt die Anleihe und der Platz wird frei."),
    NEUVERSCHULDUNG("Neuverschuldung", "Eine neue Anleihe mit höherem Nennwert löst die alte bei derselben Geschäftsbank ab. Das geht auch bei Fälligkeit und wenn alle Bankplätze belegt sind. Der Spieler erhält die Differenz in Mark."),
}

internal enum class KatalogPanzerGelaende(val titel: String, val diesel: Int) {
    SCHIENE("Intakte Schiene", panzer.grundkostenJeKante(intakteSchiene = true)),
    GELAENDE("Übriges Gelände", panzer.grundkostenJeKante()),
    GEBIRGE("Gebirge", panzer.grundkostenJeKante(amGebirge = true)),
}

private val mark = KatalogZiel(KatalogBereich.WIRTSCHAFT, KatalogEintrag(
    id = "MARK", titel = "Mark", beschreibung = "",
    piktogramm = KatalogPiktogramm.MARK, modell = SpielbrettModellAsset.KATALOG_MARK, verlinkbar = false,
))

private val anleihe = KatalogZiel(KatalogBereich.WIRTSCHAFT, KatalogEintrag(
    id = "ANLEIHE", titel = "Anleihe", beschreibung = "",
    piktogramm = KatalogPiktogramm.ANLEIHE, modell = SpielbrettModellAsset.KATALOG_ANLEIHE, verlinkbar = false,
))

private val erloscheneAnleihe = anleihe.copy(eintrag = anleihe.eintrag.copy(
    id = "ANLEIHE_ERLOSCHEN", titel = "Anleihe erlischt", kurzTitel = "Anleihe erlischt",
))

internal val rohstoffZiele = rohstoffe.associate { Rohstoff.valueOf(it.id) to KatalogZiel(KatalogBereich.ROHSTOFFE, it) }

internal fun KatalogZiel.graph(
    art: KatalogGraphArt,
    bankPhase: KatalogBankPhase = KatalogBankPhase.AUSGABE,
    gelaende: KatalogPanzerGelaende = KatalogPanzerGelaende.GELAENDE,
): KatalogGraph {
    if (bereich == KatalogBereich.ROHSTOFFE) {
        val rohstoff = Rohstoff.valueOf(eintrag.id)
        val produzenten = mutableListOf<KatalogZiel>()
        val nutzer = mutableListOf<KatalogZiel>()
        for (option in KatalogBereich.entries.filter { it != KatalogBereich.ROHSTOFFE }) {
            for (kandidat in option.eintraege()) {
                val rohstoffGruppen = kandidat.rohstoffe.filter { it.mengen.getOrDefault(rohstoff, 0) > 0 }
                if (rohstoffGruppen.any { it.art == art.produktionsArt }) produzenten += KatalogZiel(option, kandidat)
                if (rohstoffGruppen.any { it.art == art.verbrauchArt }) nutzer += KatalogZiel(option, kandidat)
            }
        }
        return KatalogGraph(produzenten = produzenten, nutzer = nutzer)
    }

    fun knoten(vararg arten: KatalogRohstoffArt) = eintrag.rohstoffe.filter { it.art in arten }.flatMap { gruppe ->
        gruppe.mengen.flatMap { (rohstoff, menge) -> List(menge) { rohstoffZiele.getValue(rohstoff) } }
    }
    if (art == KatalogGraphArt.BAUKOSTEN) return KatalogGraph(verbrauch = knoten(KatalogRohstoffArt.BAU))
    if (istGeschaeftsbank) {
        return when (bankPhase) {
            KatalogBankPhase.AUSGABE -> KatalogGraph(verbrauch = listOf(anleihe), ertrag = listOf(mark))
            KatalogBankPhase.TILGUNG -> KatalogGraph(verbrauch = listOf(mark), ertrag = listOf(erloscheneAnleihe))
            KatalogBankPhase.NEUVERSCHULDUNG -> KatalogGraph(verbrauch = listOf(anleihe), ertrag = listOf(
                mark.copy(eintrag = mark.eintrag.copy(titel = "Überschuss in Mark", kurzTitel = "Überschuss")),
            ))
        }
    }
    if (eintrag.id == panzer.name) {
        return KatalogGraph(verbrauch = List(gelaende.diesel) { rohstoffZiele.getValue(panzer.bewegungsRohstoff) })
    }
    return KatalogGraph(
        verbrauch = knoten(KatalogRohstoffArt.FIX, KatalogRohstoffArt.VARIABEL),
        ertrag = knoten(KatalogRohstoffArt.FIXER_ERTRAG, KatalogRohstoffArt.VARIABLER_ERTRAG),
    )
}

internal fun KatalogEintrag.passtZu(suche: String): Boolean {
    val begriff = suche.trim()
    return begriff.isEmpty() || titel.contains(begriff, ignoreCase = true) ||
        beschreibung.contains(begriff, ignoreCase = true) ||
        angaben.any { it.titel.contains(begriff, true) || it.text.contains(begriff, true) }
}
