package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenVersorgung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenVerbindung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ZonenwirtschaftTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val engine = StandardSpielEngine(automatischenProzugBeginnen = false)

    @Test
    fun einFrachterTeiltSeineKapazitaetZwischenBenachbartenInseln() {
        val a = aufbau()
        val karte = requireNotNull(a.zustand.karte)
        val nachbar = a.insel.kanten().flatMap(::angrenzendeFelder).first {
            it != a.insel && karte.enthaeltFeld(it) && it !in karte.landNachPosition &&
                OffshoreRegelwerk.wasserweg(karte, a.nord, it) != null
        }
        val basis = a.zustand.copy(
            bankUndOffshoreRegelnAktiv = true,
            karte = karte.copy(vorkommen = karte.vorkommen + RohstoffVorkommen(nachbar, VorkommensArt.WASSEROEL)),
            bohrinseln = listOf(Bohrinsel(a.insel, anna, 1), Bohrinsel(nachbar, anna, 1)),
        )
        assertEquals(basis.bohrinseln.bohrinselgruppen()[a.insel], basis.bohrinseln.bohrinselgruppen()[nachbar])
        assertEquals(listOf(nachbar), listOf(Bohrinsel(a.insel, anna), Bohrinsel(nachbar, bert))
            .bohrinselgruppen()[nachbar])

        val ergebnis = engine.anwenden(basis, SpielAktion.ProzugBeginnen(1)).getOrThrow()
        val abholungen = ergebnis.zustand.zugStatus!!.prozug.oelabholungen
        assertEquals(setOf(a.insel, nachbar), abholungen.map { it.auftrag.insel }.toSet())
        assertEquals(setOf(FRACHTER), abholungen.map { it.auftrag.schiff }.toSet())
        assertEquals(4, abholungen.sumOf { it.menge })
        assertEquals(ergebnis.zustand, SpielAblauf(basis, ergebnis.ereignisse).zustand)

        val lagerVoll = basis.copy(bohrinseln = basis.bohrinseln.map { it.copy(rohoel = 3) })
        val voll = schritt(lagerVoll, SpielAktion.ProzugBeginnen(1))
        assertEquals(5, voll.zugStatus!!.prozug.oelabholungen.sumOf { it.menge })
        assertEquals(3, voll.bohrinseln.sumOf { it.rohoel })

        val altauftrag = basis.oelauftraege.single()
        val alt = basis.copy(bankUndOffshoreRegelnAktiv = false,
            oelauftraege = listOf(altauftrag, altauftrag.copy(schiff = "zweiter-frachter", insel = nachbar, eigenerFrachter = true)))
        val umgestellt = SpielAblauf(alt, listOf(de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.BankUndOffshoreRegelnAktiviert)).zustand
        val pausiert = schritt(umgestellt, SpielAktion.ProzugBeginnen(1))
        assertTrue(pausiert.zugStatus!!.prozug.oelabholungen.isEmpty())
        assertEquals(4, pausiert.bohrinseln.sumOf { it.rohoel })
    }

    @Test
    fun verbindungsinselBrauchtVorherEineEntscheidungUeberDieAuftraege() {
        val a = aufbau()
        val karte = requireNotNull(a.zustand.karte)
        val freiesWasser = karte.hexagon.felder().filter { it !in karte.landNachPosition }.toSet()
        fun nachbarn(feld: KartenFeld) = feld.kanten().flatMap(::angrenzendeFelder)
            .filter { it != feld && it in freiesWasser }
        val verbindung = nachbarn(a.insel).first { mitte ->
            nachbarn(mitte).any { it != a.insel && it !in nachbarn(a.insel) }
        }
        val zweite = nachbarn(verbindung).first { it != a.insel && it !in nachbarn(a.insel) }
        val start = a.zustand.copy(
            bankUndOffshoreRegelnAktiv = true,
            karte = karte.copy(vorkommen = karte.vorkommen +
                listOf(verbindung, zweite).map { RohstoffVorkommen(it, VorkommensArt.WASSEROEL) }),
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            bohrinseln = a.zustand.bohrinseln + Bohrinsel(zweite, anna),
            oelauftraege = a.zustand.oelauftraege + Oelauftrag("zweiter-frachter", anna, zweite, a.nord, true),
        )
        val bau = SpielAktion.Offshore.BohrinselBauen(anna, verbindung)
        assertTrue(engine.pruefe(start, bau).exceptionOrNull()?.message.orEmpty().contains("überzähligen Ölaufträge"))
        assertTrue(verbindung in WirtschaftsAuswertung.fuerSpieler(start, anna)!!.bohrinselBausperren)

        val mitEinemAuftrag = schritt(start, SpielAktion.Offshore.OelauftragEntfernen(anna, zweite))
        val gebaut = schritt(mitEinemAuftrag, bau)
        assertEquals(3, gebaut.bohrinseln.bohrinselgruppen().getValue(verbindung).size)
        assertEquals(FRACHTER, gebaut.oelauftraege.single().schiff)
        assertTrue(SpielAktion.Offshore.OelauftragEntfernen(anna, zweite) in
            AktionsAuswertung.wirtschaftsAktionen(gebaut, anna))
    }

    @Test
    fun frachterTrenntZielhafenVorBuchungAbUndKehrtAmZugendeZurueck() {
        val aufbau = aufbau()
        val a = aufbau.zustand
        val ergebnis = engine.anwenden(a, SpielAktion.ProzugBeginnen(1)).getOrThrow()
        val z = ergebnis.zustand
        val prozug = z.zugStatus!!.prozug
        assertEquals(setOf(aufbau.nord), prozug.abgetrennteStandorte)
        assertEquals(5, prozug.oelabholungen.single().menge)
        assertEquals(4, z.bohrinseln.single().rohoel)
        assertEquals(5, z.zonenBestand(anna, aufbau.nord)[Rohstoff.ROHOEL])
        assertEquals(20, rohstoff(z, anna, Rohstoff.ROHOEL))
        assertEquals(z, SpielAblauf(a, ergebnis.ereignisse).zustand)
        assertEquals(z, Json.decodeFromString(SpielZustand.serializer(), Json.encodeToString(SpielZustand.serializer(), z)))

        val wirtschaft = WirtschaftsAuswertung.fuerSpieler(z, anna)!!
        assertEquals(HandelswegZustand.OELABHOLUNG, wirtschaft.handelswege.first { it.id == FRACHTER }.zustand)
        val nord = wirtschaft.aktuell.zonen.single { it.standort == aufbau.nord }
        assertEquals(ZonenVerbindung.ABGETRENNT, nord.zustand)
        assertTrue(nord.versorgungOptional)
        assertEquals(ZonenVersorgung.UNTERVERSORGT, nord.versorgung)
        assertEquals("Frachter holt Rohöl", nord.grund)
        assertFalse(engine.anwenden(z, SpielAktion.VerwaltungsstandortVersorgen(1, aufbau.nord)).isSuccess)
        val epizug = abschliessen(z)
        assertEquals(HandelswegZustand.OELABHOLUNG,
            WirtschaftsAuswertung.fuerSpieler(epizug, anna)!!.handelswege.first { it.id == FRACHTER }.zustand)
        val folge = schritt(epizug, SpielAktion.ZugBeenden)
        assertEquals(HandelswegZustand.OFFEN,
            WirtschaftsAuswertung.fuerSpieler(folge, anna)!!.handelswege.first { it.id == FRACHTER }.zustand)
        assertEquals(5, folge.zonenBestand(anna, aufbau.nord)[Rohstoff.ROHOEL])
    }

    @Test
    fun ausweichfrachterErhaeltAnschlussUndLagerWirdGenauEinmalUebertragen() {
        val a = aufbau(ausweichroute = true)
        val lager = ZonenLager(anna, a.nord, mapOf(Rohstoff.ROHOEL to 3))
        val z = schritt(a.zustand.copy(zonenLager = listOf(lager)), SpielAktion.ProzugBeginnen(1))
        assertTrue(z.zugStatus!!.prozug.abgetrennteStandorte.isEmpty())
        assertEquals(28, rohstoff(z, anna, Rohstoff.ROHOEL))
        assertEquals(listOf(lager), z.zugStatus.prozug.uebertrageneZonenlager)
        assertTrue(z.zonenLager.isEmpty())
        assertFalse(engine.anwenden(z, SpielAktion.ProzugBeginnen(1)).isSuccess)
        assertEquals(ZonenVerbindung.ANGESCHLOSSEN,
            WirtschaftsAuswertung.fuerSpieler(z, anna)!!.aktuell.zonen.single { it.standort == a.nord }.zustand)
    }

    @Test
    fun getrennteZoneVerarbeitetAusEigenemLagerUndDecktRestbedarfNurDort() {
        val a = aufbau()
        val lager = ZonenLager(anna, a.nord, mapOf(Rohstoff.SCHWEROEL to 1, Rohstoff.KOHLE to 1))
        val z = schritt(a.zustand.copy(zonenLager = listOf(lager)), SpielAktion.ProzugBeginnen(1))
        val pflicht = z.zugStatus!!.prozug.verwaltungsVerpflichtungen.single { it.id.ecke == a.nord }
        assertEquals(mapOf(Rohstoff.NAHRUNG to 1), pflicht.eigenversorgung)
        assertEquals(mapOf(Rohstoff.SCHWEROEL to 1, Rohstoff.KOHLE to 1), pflicht.bedarf)
        val versorgt = schritt(z, SpielAktion.VerwaltungsstandortVersorgen(1, a.nord))
        assertEquals(20, rohstoff(versorgt, anna, Rohstoff.SCHWEROEL))
        val verarbeitung = SpielAktion.VerarbeitungAusfuehren(1, a.raffinerie)
        assertTrue(verarbeitung in AktionsAuswertung.wirtschaftsAktionen(versorgt, anna))
        val verarbeitet = schritt(versorgt, verarbeitung)
        assertEquals(mapOf(Rohstoff.ROHOEL to 3, Rohstoff.DIESEL to 2, Rohstoff.SCHWEROEL to 1),
            verarbeitet.zonenBestand(anna, a.nord))
        assertEquals(20, rohstoff(verarbeitet, anna, Rohstoff.DIESEL))
        assertFalse(engine.anwenden(verarbeitet, verarbeitung).isSuccess)
    }

    @Test
    fun gesperrteOelrouteBelaesstFrachterInHafenverbindungUndInselLagerIstPluenderbar() {
        val a = aufbau()
        val karte = a.zustand.karte!!
        val auftrag = a.zustand.oelauftraege.single()
        val weg = OffshoreRegelwerk.wasserweg(karte, auftrag.hafen, a.insel)!!
        val kante = a.insel.kanten().first { kandidat ->
            angrenzendeFelder(kandidat).any { karte.enthaeltFeld(it) && it !in karte.landNachPosition } &&
                karte.belegung.seewege.none { it.hafenA in listOf(kandidat.anfang, kandidat.ende) ||
                    it.hafenB in listOf(kandidat.anfang, kandidat.ende) }
        }
        assertTrue(weg.isNotEmpty())
        val kriegsschiff = KriegsEinheitBelegung("Patrouille", KriegsEinheitTyp.KRIEGSSCHIFF, bert, ort = KartenOrt.Kante(kante))
        val konflikt = setOf(Konflikt(bert, anna))
        val mitKrieg = a.zustand.copy(konflikte = konflikt,
            karte = karte.copy(belegung = karte.belegung.copy(kriegseinheiten = listOf(kriegsschiff))))
        val z = schritt(mitKrieg, SpielAktion.ProzugBeginnen(1))
        assertTrue(z.zugStatus!!.prozug.oelabholungen.isEmpty())
        assertTrue(z.zugStatus.prozug.abgetrennteStandorte.isEmpty())
        assertEquals(9, z.bohrinseln.single().rohoel)
        val wirtschaft = WirtschaftsAuswertung.fuerSpieler(z, anna)!!
        assertEquals(HandelswegZustand.OFFEN, wirtschaft.handelswege.first { it.id == FRACHTER }.zustand)
        assertEquals(HandelswegZustand.BLOCKIERT, wirtschaft.handelswege.first { it.id != FRACHTER }.zustand)

        val bertAmZug = z.copy(aktiverSpieler = bert, zugStatus = ZugStatus(2, bert, ZugPhase.Epizug,
            ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val ueberfall = SpielAktion.Offshore.BohrinselUeberfallen(bert, a.insel, kriegsschiff.id)
        assertFalse(engine.anwenden(bertAmZug.copy(konflikte = emptySet()), ueberfall).isSuccess)
        val ausgefuehrt = engine.anwenden(bertAmZug, ueberfall).getOrThrow()
        assertEquals(9, rohstoff(ausgefuehrt.zustand, bert, Rohstoff.ROHOEL))
        assertEquals(0, ausgefuehrt.zustand.bohrinseln.single().rohoel)
        assertEquals(ausgefuehrt.zustand, SpielAblauf(bertAmZug, ausgefuehrt.ereignisse).zustand)
        assertFalse(engine.anwenden(ausgefuehrt.zustand, ueberfall).isSuccess)
    }

    @Test
    fun vorhandeneSpielstaendeBehaltenDieReichsverwaltung() {
        val a = aufbau()
        val karte = requireNotNull(a.zustand.karte)
        val alt = a.zustand.copy(zonenwirtschaftAktiv = false, bohrinseln = emptyList(), oelauftraege = emptyList(),
            karte = karte.copy(belegung = karte.belegung.copy(seewege = emptyList())))
        val altJson = Json.encodeToString(SpielZustand.serializer(), alt)
        assertFalse(altJson.contains("zonenwirtschaftAktiv"))
        val geladen = Json.decodeFromString(SpielZustand.serializer(), altJson)
        val z = schritt(geladen, SpielAktion.ProzugBeginnen(1))
        assertTrue(z.zugStatus!!.prozug.abgetrennteStandorte.isEmpty())
        assertTrue(z.zonenLager.isEmpty())
        assertEquals(20, rohstoff(z, anna, Rohstoff.ROHOEL))
        val nord = WirtschaftsAuswertung.fuerSpieler(z, anna)!!.aktuell.zonen.single { it.standort == a.nord }
        assertEquals(ZonenVerbindung.ABGETRENNT, nord.zustand)
        assertFalse(nord.versorgungOptional)
        val json = Json { encodeDefaults = true }
        assertEquals(nord, json.decodeFromString<ZonenBeobachtung>(json.encodeToString(nord)))
        assertFalse(json.encodeToString(nord.copy(versorgungOptional = true)).contains("versorgungOptional"))
    }

    @Test
    fun inselUndEigenerFrachterWerdenUeberOffshoreAktionenGebaut() {
        val a = aufbau()
        val karte = a.zustand.karte!!
        val epizug = a.zustand.copy(
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            karte = karte.copy(belegung = karte.belegung.copy(seewege = emptyList())),
            oelauftraege = emptyList(), bohrinseln = emptyList(),
        )
        val bau = SpielAktion.Offshore.BohrinselBauen(anna, a.insel)
        assertTrue(bau in AktionsAuswertung.wirtschaftsAktionen(epizug, anna))
        val gebaut = schritt(epizug, bau)
        assertEquals(17, rohstoff(gebaut, anna, Rohstoff.BRETTER))
        val auftrag = SpielAktion.Offshore.OelauftragSetzen(anna, a.insel, a.nord)
        val ergebnis = schritt(gebaut, auftrag)
        assertTrue(ergebnis.oelauftraege.single().eigenerFrachter)
        assertEquals(18, rohstoff(ergebnis, anna, Rohstoff.STAHL))
        assertFalse(engine.anwenden(gebaut, bau).isSuccess)
    }

    @Test
    fun gerichteteSeerouteUndSchieneWerdenGetrenntBerechnet() {
        val aufbau = aufbau()
        val basis = aufbau.zustand
        val karte = requireNotNull(basis.karte)
        val haupt = karte.belegung.ecken.single { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }.position
        val depot = LagerGebaeude(aufbau.raffinerie, aufbau.nord, anna, rohstoffe(Rohstoff.KOHLE to 10))
        val start = basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(felder = karte.belegung.felder.map {
                if (it.position == depot.feld) it.copy(anlage = FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)) else it
            })),
            lagerwirtschaft = Lagerwirtschaft(hauptbestaende = mapOf(anna to mapOf(Rohstoff.KOHLE to 5), bert to emptyMap()),
                gebaeude = listOf(depot)),
            marktpreise = mapOf(Rohstoff.KOHLE to Geld.mark(10)),
            oelauftraege = emptyList(),
        )
        val mengen = rohstoffe(Rohstoff.KOHLE to 10)
        val von = KartenOrt.Feld(depot.feld)
        val nach = KartenOrt.Ecke(haupt)
        val auswertung = de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
        val bericht = auswertung.verlagerung(start, anna, von, nach, mengen).getOrThrow()
        assertEquals(1, bericht.schienen)
        assertEquals(1, bericht.frachter)
        assertEquals(Geld.cent(110), bericht.gebuehr)
        assertTrue(auswertung.verlagerung(start, anna, nach, von, rohstoffe(Rohstoff.KOHLE to 1)).isFailure)
    }

    @Test
    fun schwerölAusEigenerRaffinerieZaehltVorDerHafenversorgung() {
        val a = aufbau()
        val basis = a.zustand
        val karte = requireNotNull(basis.karte)
        val nordfelder = angrenzendeFelder(a.nord).filter(karte::enthaeltFeld)
        val schonBelegt = karte.belegung.felder.map { it.position }.toSet()
        val bohrtuerme = nordfelder.filterNot(schonBelegt::contains).take(2)
        assertEquals(2, bohrtuerme.size)
        val szenario = basis.copy(
            karte = karte.copy(formatVersion = 3, vorkommen = emptyList(),
                gelaendefelder = (karte.gelaendefelder + bohrtuerme.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
                    .distinctBy(GelaendeFeld::position),
                belegung = karte.belegung.copy(
                    ecken = karte.belegung.ecken.map {
                        if (it.position == a.nord) it.copy(typ = EckGebaeudeTyp.GROSSHAFEN) else it
                    },
                    seewege = emptyList(),
                    felder = karte.belegung.felder + bohrtuerme.map {
                        FeldBelegung(it, FeldAnlage.Wirtschaftsregion(BauteilTyp.BOHRTURM))
                    },
                )),
            lagerwirtschaft = Lagerwirtschaft(),
            oelauftraege = emptyList(),
            bohrinseln = emptyList(),
        )
        val stand = schritt(szenario, SpielAktion.ProzugBeginnen(1))
        val prozug = requireNotNull(stand.zugStatus).prozug
        assertEquals(2, prozug.produktionsBuchungen.single { it.standort.feld == a.raffinerie }.laeufe)
        assertFalse(VerwaltungsVerpflichtungId(1, a.nord) in prozug.versorgteStandorte)
        val zone = WirtschaftsAuswertung.fuerSpieler(stand, anna)!!.aktuell.zonen.single { it.standort == a.nord }
        assertFalse(zone.eigenversorgung)
        assertEquals(mapOf(Rohstoff.KOHLE to 2), zone.laufenderFehlbedarf)
        assertFalse(engine.anwenden(stand, SpielAktion.VerarbeitungAusfuehren(1, a.raffinerie)).isSuccess)
    }

    @Test
    fun ueberschussMitOffenemHafenWirdZumBestehendenExportpreisVerkauft() {
        val a = aufbau()
        val basis = a.zustand
        val hauptbestand = rohstoffe(Rohstoff.KOHLE to 80, Rohstoff.BRETTER to 2)
        val start = basis.copy(
            lagerwirtschaft = Lagerwirtschaft(),
            spieler = basis.spieler.map { if (it.id == anna) it.copy(rohstoffe = hauptbestand) else it },
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(10)),
            oelauftraege = emptyList(),
            zugStatus = ZugStatus(1, anna, ZugPhase.Prozug, ProzugStatus(begonnen = true)),
        )
        val mengen = rohstoffe(Rohstoff.BRETTER to 2)
        val export = SpielAktion.LagerAktion.UeberschussBehandeln(anna, null, mengen, emptyMap())
        assertFalse(engine.anwenden(start, export.copy(exportieren = emptyMap(), entsorgen = mengen)).isSuccess)
        val preis = de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung.gesamtpreis(
            start, anna, Rohstoff.BRETTER, 2, de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT,
        )
        val danach = schritt(start, export)
        assertEquals(preis, danach.spieler.first().geldkonto)
        assertEquals(preis, danach.aussenhandelsHistorie.single().geldNachRohstoff[Rohstoff.BRETTER])
        assertEquals(80, schritt(danach, SpielAktion.ProzugAbschliessen(1)).spieler.first().rohstoffe.values.sum())
    }

    @Test
    fun physischesLagerUeberbruecktAbgetrenntenHafenOhneReichsvorrat() {
        val a = aufbau()
        val basis = a.zustand
        val karte = requireNotNull(basis.karte)
        val zentral = rohstoffe(Rohstoff.NAHRUNG to 9, Rohstoff.KOHLE to 9)
        val depot = LagerGebaeude(a.raffinerie, a.nord, anna, rohstoffe(Rohstoff.SCHWEROEL to 1, Rohstoff.KOHLE to 1))
        val start = basis.copy(
            lagerwirtschaft = Lagerwirtschaft(gebaeude = listOf(depot)),
            spieler = basis.spieler.map { if (it.id == anna) it.copy(rohstoffe = zentral) else it },
            oelauftraege = emptyList(),
            karte = karte.copy(belegung = karte.belegung.copy(seewege = emptyList(),
                felder = karte.belegung.felder.map {
                    if (it.position == depot.feld) it.copy(anlage = FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)) else it
                })),
        )
        val prozug = schritt(start, SpielAktion.ProzugBeginnen(1))
        assertTrue(a.nord in requireNotNull(prozug.zugStatus).prozug.abgetrennteStandorte)
        assertEquals(ZonenVersorgung.DECKBAR, WirtschaftsAuswertung.fuerSpieler(prozug, anna)!!
            .aktuell.zonen.single { it.standort == a.nord }.versorgung)
        val versorgt = schritt(prozug, SpielAktion.VerwaltungsstandortVersorgen(1, a.nord))
        assertFalse(Rohstoff.SCHWEROEL in versorgt.lagerwirtschaft!!.gebaeude.single().bestand)
        assertFalse(Rohstoff.SCHWEROEL in versorgt.spieler.first().rohstoffe)
    }

    @Test
    fun wiederangeschlosseneZoneUebergibtProzugertragAnDieReichslager() {
        val a = aufbau()
        val karte = requireNotNull(a.zustand.karte)
        val getrennt = a.zustand.copy(
            lagerwirtschaft = Lagerwirtschaft(),
            oelauftraege = emptyList(),
            karte = karte.copy(belegung = karte.belegung.copy(seewege = emptyList())),
        )
        val prozug = schritt(getrennt, SpielAktion.ProzugBeginnen(1))
        val ertrag = rohstoffe(Rohstoff.BRETTER to 2)
        val gepuffert = LagerRegelwerk.bucheLokal(prozug, anna, a.nord, ertrag, 1)
        val holzImReich = rohstoff(gepuffert, anna, Rohstoff.BRETTER)
        val verbunden = LagerRegelwerk.netzAbgleichen(gepuffert, gepuffert.copy(karte = karte))
        assertFalse(a.nord in requireNotNull(verbunden.zugStatus).prozug.abgetrennteStandorte)
        assertTrue(verbunden.zonenBestand(anna, a.nord).isEmpty())
        assertEquals(holzImReich + 2, rohstoff(verbunden, anna, Rohstoff.BRETTER))
    }

    private fun abschliessen(start: SpielZustand): SpielZustand {
        var stand = start
        start.zugStatus!!.prozug.verwaltungsVerpflichtungen.filter {
            it.id.ecke !in start.zugStatus.prozug.abgetrennteStandorte && it.id !in start.zugStatus.prozug.versorgteStandorte
        }.forEach { stand = schritt(stand, SpielAktion.VerwaltungsstandortVersorgen(1, it.id.ecke)) }
        assertTrue(ProzugAuswertung.plan(stand, mitVarianten = false)!!.kannErfolgreichAbschliessen)
        return schritt(stand, SpielAktion.ProzugAbschliessen(1))
    }

    private fun schritt(z: SpielZustand, aktion: SpielAktion) = engine.anwenden(z, aktion).getOrThrow().zustand
    private fun rohstoff(z: SpielZustand, spieler: SpielerId, rohstoff: Rohstoff) =
        z.spieler.single { it.id == spieler }.rohstoffe.getOrDefault(rohstoff, 0)

    private data class Aufbau(val zustand: SpielZustand, val nord: KartenEcke, val insel: KartenFeld, val raffinerie: KartenFeld)

    private fun aufbau(ausweichroute: Boolean = false): Aufbau {
        val wasser = Spielkarte(id = "test-see", name = "Testsee", hexagon = KartenHexagon(radius = 5))
        val nord = KartenEcke(0, 0)
        val west = KartenEcke(4, 0)
        val hauptbahnhof = KartenEcke(6, 0)
        val gleis = KartenKante.zwischen(west, hauptbahnhof)
        val landWest = angrenzendeFelder(gleis).filter(wasser::enthaeltFeld)
        val landNord = angrenzendeFelder(nord).filter(wasser::enthaeltFeld)
            .sortedBy { it.ecken().sumOf { ecke -> ecke.x } }.take(2)
        val basis = wasser.copy(gelaendefelder = (landNord + landWest).distinct().map { GelaendeFeld(it, GelaendeTyp.EBENE) })
        val insel = wasser.hexagon.felder().first { feld ->
            feld !in basis.landNachPosition &&
                feld.ecken().none { it == nord || it == west } &&
                feld.kanten().any { kandidat -> angrenzendeFelder(kandidat).any {
                    basis.enthaeltFeld(it) && it !in basis.landNachPosition
                } } &&
                OffshoreRegelwerk.wasserweg(basis, nord, feld)?.isNotEmpty() == true
        }
        val typ = if (ausweichroute) EckGebaeudeTyp.GROSSHAFEN else EckGebaeudeTyp.HAFEN
        val seeweg = SeewegBelegung(FRACHTER, nord, west, anna, FrachtRichtung.A_NACH_B)
        val schiffe = if (ausweichroute) listOf(seeweg, seeweg.copy(id = "seeweg-2")) else listOf(seeweg)
        val karte = basis.copy(vorkommen = listOf(RohstoffVorkommen(insel, VorkommensArt.WASSEROEL)),
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(nord, typ, anna), EckBelegung(west, typ, anna),
                    EckBelegung(hauptbahnhof, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                kanten = listOf(KantenBelegung(gleis)),
                seewege = schiffe,
                felder = listOf(
                    FeldBelegung(landNord.first(), FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)),
                    FeldBelegung(landNord.last(), FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE)),
                ),
            ))
        val z = SpielZustand(
            zonenwirtschaftAktiv = true, karte = karte,
            spieler = listOf(Spieler(anna, "Anna", rohstoffe = Rohstoff.entries.associateWith { 20 }), Spieler(bert, "Bert")),
            bohrinseln = listOf(Bohrinsel(insel, anna, rohoel = 8)),
            oelauftraege = listOf(Oelauftrag(FRACHTER, anna, insel, nord, eigenerFrachter = false)),
            naechsteSeewegNummer = 3,
        )
        return Aufbau(z, nord, insel, landNord.last())
    }

    private companion object {
        const val FRACHTER = "seeweg-1"
    }
}
