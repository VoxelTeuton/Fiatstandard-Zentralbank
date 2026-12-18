package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.protokoll.AktionAusfuehrenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.AktionErgebnisDto
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichSpeichernAnfrageDto
import de.teutonstudio.zentralbank.protokoll.ErlaubteAktionenDto
import de.teutonstudio.zentralbank.protokoll.FehlerAntwortDto
import de.teutonstudio.zentralbank.protokoll.SpielBeitretenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto
import de.teutonstudio.zentralbank.protokoll.SpielSitzungDto
import de.teutonstudio.zentralbank.protokoll.SpielerAnmeldungDto
import java.net.URLEncoder
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class WlanEndpunkt(
    val host: String,
    val port: Int,
    val spielId: Long,
    val name: String = "$host:$port",
) {
    val basisUrl: String
        get() {
            val urlHost = if (':' in host && !host.startsWith("[")) "[$host]" else host
            return "http://$urlHost:$port"
        }
}

class WlanSpielClient(
    private val endpunkt: WlanEndpunkt,
) {
    private val json = Json {
        classDiscriminator = "art"
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    suspend fun beitreten(spielerName: String, passwort: String = ""): SpielSitzungDto =
        beitreten(listOf(SpielerAnmeldungDto(spielerName, passwort)), spielerName)

    suspend fun beitreten(
        anmeldungen: List<SpielerAnmeldungDto>,
        betrachteterSpieler: String = anmeldungen.firstOrNull()?.spielerName.orEmpty(),
    ): SpielSitzungDto =
        withContext(Dispatchers.IO) {
            post(
                pfad = "/api/v1/games/${endpunkt.spielId}/join",
                inhalt = json.encodeToString(
                    SpielBeitretenAnfrageDto(
                        anmeldungen = anmeldungen,
                        betrachteterSpieler = betrachteterSpieler,
                    ),
                ),
            )
        }

    suspend fun beobachten(token: String, spieler: String? = null): SpielBeobachtungAntwortDto = withContext(Dispatchers.IO) {
        get("/api/v1/games/${endpunkt.spielId}/observation${beobachtungsQuery(spieler)}", token)
    }

    suspend fun erlaubteAktionen(token: String, spieler: String? = null, bewegungenAlsAuswahl: Boolean = false): ErlaubteAktionenDto = withContext(Dispatchers.IO) {
        val query = spielerQuery(spieler)
        val auswahl = if (bewegungenAlsAuswahl) (if (query.isEmpty()) "?" else "&") + "bewegungen=auswahl" else ""
        get("/api/v1/games/${endpunkt.spielId}/actions$query$auswahl", token)
    }

    suspend fun bewegungsZiele(token: String, spieler: String?, ids: Set<String>, revision: Long,
        mitReichweite: Boolean = false,
        kostenziel: KartenKante? = null,
    ): ErlaubteAktionenDto = withContext(Dispatchers.IO) {
        val query = spielerQuery(spieler)
        // Ältere Hosts ignorieren die Zusatzparameter und erhalten dieselbe Anfrage wie bisher.
        val zusatz = buildString {
            if (mitReichweite || kostenziel != null) {
                append(if (query.isEmpty()) "?reichweite=1" else "&reichweite=1")
                if (kostenziel != null) append("&kostenziel=" + URLEncoder.encode(json.encodeToString(kostenziel), "UTF-8"))
            }
        }
        post("/api/v1/games/${endpunkt.spielId}/movement-options$query$zusatz",
            json.encodeToString(de.teutonstudio.zentralbank.protokoll.BewegungsZieleAnfrageDto(einheitenIds = ids.sorted(), expectedRevision = revision)), token)
    }

    suspend fun lagerbericht(
        token: String, spieler: String?, anfrage: de.teutonstudio.zentralbank.protokoll.LagerberichtAnfrageDto,
    ): de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht = withContext(Dispatchers.IO) {
        post("/api/v1/games/${endpunkt.spielId}/warehouse-quote${spielerQuery(spieler)}", json.encodeToString(anfrage), token)
    }

    suspend fun arbeitsbereichLaden(token: String, spieler: String? = null): ArbeitsbereichAntwortDto =
        withContext(Dispatchers.IO) {
            get("/api/v1/games/${endpunkt.spielId}/workspace${spielerQuery(spieler)}", token)
        }

    suspend fun arbeitsbereichSpeichern(
        token: String,
        spieler: String? = null,
        anfrage: ArbeitsbereichSpeichernAnfrageDto,
    ): ArbeitsbereichAntwortDto = withContext(Dispatchers.IO) {
        put(
            pfad = "/api/v1/games/${endpunkt.spielId}/workspace${spielerQuery(spieler)}",
            inhalt = json.encodeToString(anfrage),
            token = token,
        )
    }

    suspend fun planAendern(token: String, spieler: String, anfrage: de.teutonstudio.zentralbank.protokoll.PlanAendernAnfrageDto): SpielBeobachtungAntwortDto = withContext(Dispatchers.IO) {
        put("/api/v1/games/${endpunkt.spielId}/plan${beobachtungsQuery(spieler)}", json.encodeToString(anfrage), token)
    }

    suspend fun planAlternativen(token: String, spieler: String, id: String): de.teutonstudio.zentralbank.protokoll.PlanAlternativenDto = withContext(Dispatchers.IO) {
        get("/api/v1/games/${endpunkt.spielId}/plan${spielerQuery(spieler)}&eintrag=${URLEncoder.encode(id, Charsets.UTF_8.name())}", token)
    }

    private fun spielerQuery(spieler: String?): String = spieler
        ?.takeIf(String::isNotBlank)
        ?.let { "?spieler=${URLEncoder.encode(it, Charsets.UTF_8.name())}" }
        .orEmpty()

    private fun beobachtungsQuery(spieler: String?): String =
        spielerQuery(spieler).let { if (it.isEmpty()) "?" else "$it&" } + "rohstoffPlan=1&planVerlauf=1&rundenwerte=1&zwischenpreise=1&bankdetails=1&militaer=1&kapital=1&lagerplan=1"

    suspend fun aktionAusfuehren(
        token: String,
        anfrage: AktionAusfuehrenAnfrageDto,
    ): AktionErgebnisDto = withContext(Dispatchers.IO) {
        post(
            pfad = "/api/v1/games/${endpunkt.spielId}/actions",
            inhalt = json.encodeToString(anfrage),
            token = token,
        )
    }

    private inline fun <reified T> get(pfad: String, token: String): T =
        sende("GET", pfad, token = token)

    private inline fun <reified T> post(pfad: String, inhalt: String, token: String? = null): T =
        sende("POST", pfad, inhalt, token)

    private inline fun <reified T> put(pfad: String, inhalt: String, token: String? = null): T =
        sende("PUT", pfad, inhalt, token)

    private inline fun <reified T> sende(
        methode: String,
        pfad: String,
        inhalt: String = "",
        token: String? = null,
    ): T {
        if (endpunkt.host.startsWith("bt:")) {
            val kopf = token?.let { mapOf("Authorization" to "Bearer $it") }.orEmpty()
            val antwort = BluetoothSpiel.anfragen(endpunkt.host, NetzwerkAnfrage(methode, pfad, kopf, inhalt))
            if (antwort.status !in 200..299) {
                val grund = runCatching { json.decodeFromString<FehlerAntwortDto>(antwort.inhalt).meldung }.getOrNull()
                throw IOException(grund ?: "Bluetooth-Anfrage abgelehnt (${antwort.status}).")
            }
            return json.decodeFromString(antwort.inhalt)
        }
        val verbindung = (URL(endpunkt.basisUrl + pfad).openConnection() as HttpURLConnection).apply {
            requestMethod = methode
            connectTimeout = 5_000
            readTimeout = 8_000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Encoding", "gzip")
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (inhalt.isNotEmpty()) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(inhalt.toByteArray(Charsets.UTF_8)) }
            }
        }
        try {
            val status = verbindung.responseCode
            val text = verbindung.leseWlanAntwort(status)
            if (status !in 200..299) {
                val fehler = runCatching { json.decodeFromString<FehlerAntwortDto>(text) }.getOrNull()
                throw IOException(fehler?.meldung ?: "WLAN-Anfrage wurde mit HTTP $status abgelehnt.")
            }
            return json.decodeFromString(text)
        } finally {
            verbindung.disconnect()
        }
    }
}
