@file:Suppress("MissingPermission")
package de.teutonstudio.zentralbank.netzwerk

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.bluetooth.BluetoothManager
import java.io.*
import java.util.UUID
import java.util.concurrent.*
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val dienstId = UUID.fromString("cb2ef8dc-b852-4500-9eba-927ac84ac1d7")
private val fristen = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
private const val ANFRAGE = 2 * 1024 * 1024
private const val ANTWORT = 32 * 1024 * 1024

private fun BluetoothSocket.sende(text: String, limit: Int) {
    val daten = text.toByteArray()
    require(daten.size <= limit) { "Bluetooth-Nachricht zu groß." }
    val puffer = ByteArrayOutputStream()
    GZIPOutputStream(puffer).use { it.write(daten) }
    val ausgabe = DataOutputStream(BufferedOutputStream(outputStream))
    ausgabe.writeInt(puffer.size())
    puffer.writeTo(ausgabe)
    ausgabe.flush()
}

private fun BluetoothSocket.lese(limit: Int): String {
    val eingabe = DataInputStream(inputStream)
    val laenge = eingabe.readInt()
    require(laenge in 1..limit + 65536) { "Ungültige Bluetooth-Nachricht." }
    val komprimiert = ByteArray(laenge)
    eingabe.readFully(komprimiert)
    return GZIPInputStream(komprimiert.inputStream()).use { strom ->
        val puffer = ByteArrayOutputStream()
        val block = ByteArray(8192)
        while (true) {
            val n = strom.read(block)
            if (n < 0) break
            require(puffer.size() + n <= limit)
            puffer.write(block, 0, n)
        }
        puffer.toString("UTF-8")
    }
}

private inline fun <T> BluetoothSocket.mitFrist(block: BluetoothSocket.() -> T): T = use {
    val zeitlimit = fristen.schedule({ runCatching { close() } }, 30, TimeUnit.SECONDS)
    try { block() } finally { zeitlimit.cancel(false) }
}

/** Derselbe Router wie im WLAN, über einen authentifizierten RFCOMM-Dienst. */
class BluetoothSpielHost(adapter: BluetoothAdapter, private val router: (NetzwerkAnfrage) -> NetzwerkAntwort) : Closeable {
    private val server = adapter.listenUsingRfcommWithServiceRecord("Fiatstandard", dienstId)
    private val offen = ConcurrentHashMap.newKeySet<BluetoothSocket>()
    private val pool = Executors.newFixedThreadPool(7)
    @Volatile private var beendet = false

    init {
        kotlin.concurrent.thread(name = "Fiatstandard-Bluetooth") {
            while (!beendet) {
                val socket = try { server.accept() } catch (_: IOException) { break }
                synchronized(this@BluetoothSpielHost) {
                    if (beendet || offen.size >= 7) socket.close()
                    else {
                        offen += socket
                        pool.execute {
                            try {
                                socket.mitFrist {
                                    val anfrage = Json.decodeFromString<NetzwerkAnfrage>(lese(ANFRAGE))
                                    sende(Json.encodeToString(router(anfrage)), ANTWORT)
                                    inputStream.read() // Empfang vor dem Schließen bestätigen lassen.
                                }
                            } catch (_: IOException) {
                                // Eine unterbrochene Verbindung beendet nicht die Lobby.
                            } catch (_: IllegalArgumentException) {
                                // Ungültige Nachricht verwerfen.
                            } finally { offen -= socket }
                        }
                    }
                }
            }
        }
    }

    @Synchronized override fun close() {
        beendet = true
        runCatching { server.close() }
        offen.forEach { runCatching { it.close() } }
        pool.shutdownNow()
    }
}

object BluetoothSpiel {
    fun adapter(context: Context): BluetoothAdapter = requireNotNull(
        context.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }
    ) { "Bitte Bluetooth einschalten." }

    fun geraete(context: Context): List<Pair<String, String>> =
        adapter(context).bondedDevices.map { (it.name ?: "Tablet") to "bt:${it.address}" }.sortedBy { it.first }

    @Suppress("DEPRECATION")
    @Synchronized fun anfragen(host: String, anfrage: NetzwerkAnfrage): NetzwerkAntwort {
        val adapter = requireNotNull(BluetoothAdapter.getDefaultAdapter())
        val ziel = adapter.bondedDevices.singleOrNull { host == "bt:${it.address}" }
            ?: error("Bitte zuerst beide Tablets in Android koppeln.")
        return ziel.createRfcommSocketToServiceRecord(dienstId).mitFrist {
            connect()
            sende(Json.encodeToString(anfrage), ANFRAGE)
            val antwort = Json.decodeFromString<NetzwerkAntwort>(lese(ANTWORT))
            outputStream.write(1)
            outputStream.flush()
            antwort
        }
    }
}
