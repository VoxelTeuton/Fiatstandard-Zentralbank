package de.teutonstudio.zentralbank.netzwerk

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WlanHttpKompressionTest {
    @Test fun gzipWirdNurMitPositiverExpliziterQualitaetVerwendet() {
        listOf("gzip", "GZIP", "br, gzip; q=0.5", "gzip;q=1.0").forEach {
            assertTrue(it, erlaubtWlanGzip(it))
        }
        listOf("", "identity", "*", "br", "x-gzip", "gzip;q=0", "gzip;q=0,*;q=1",
            "gzip;q=-1", "gzip;q=2", "gzip;q=NaN", "gzip;q=kaputt", "gzip;q=", "gzip;q=0,gzip").forEach {
            assertFalse(it, erlaubtWlanGzip(it))
        }
    }

    @Test fun spielUndLobbyClientLesenGzipUndAlteUnkomprimierteFehler() = runBlocking {
        val meldung = "Änderung abgelehnt: Größe überschritten."
        val json = "{\"code\":\"konflikt\",\"meldung\":\"$meldung\"}".toByteArray(Charsets.UTF_8)
        for (gzip in listOf(false, true)) for (lobby in listOf(false, true)) {
            ServerSocket(0).use { server ->
                server.soTimeout = 8000
                val arbeiter = Executors.newSingleThreadExecutor()
                try {
                    val antwort = arbeiter.submit<List<String>> {
                        server.accept().use { socket ->
                            socket.soTimeout = 8000
                            val leser = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                            val kopf = generateSequence { leser.readLine()?.takeIf { it.isNotEmpty() } }.toList()
                            val bytes = if (gzip) ByteArrayOutputStream().let { puffer ->
                                GZIPOutputStream(puffer).use { it.write(json) }
                                puffer.toByteArray()
                            } else json
                            val header = "HTTP/1.1 409 Conflict\r\nContent-Type: application/json\r\n" +
                                "Content-Length: ${bytes.size}\r\nConnection: close\r\n" +
                                (if (gzip) "Content-Encoding: gzip\r\n" else "") + "\r\n"
                            socket.getOutputStream().write(header.toByteArray(Charsets.ISO_8859_1))
                            socket.getOutputStream().write(bytes)
                            kopf
                        }
                    }
                    val fehler = runCatching {
                        if (lobby) WlanLobbyClient(WlanLobbyEndpunkt("127.0.0.1", server.localPort, "test")).lesen()
                        else WlanSpielClient(WlanEndpunkt("127.0.0.1", server.localPort, 7)).beobachten("token")
                    }.exceptionOrNull()
                    assertTrue("gzip=$gzip lobby=$lobby: $fehler", fehler is IOException)
                    assertEquals(meldung, fehler?.message)
                    assertTrue(antwort.get(10, TimeUnit.SECONDS).any { it.equals("Accept-Encoding: gzip", true) })
                } finally { arbeiter.shutdownNow() }
            }
        }
    }
}
