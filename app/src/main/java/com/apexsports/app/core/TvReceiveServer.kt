package com.apexsports.app.core

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Lightweight local-network pairing receiver matching [TvTransferManager.sendToTv].
 * Zero extra dependencies, runs only while the "Receive from phone" screen is open,
 * and stops cleanly when dismissed (ideal for low-RAM Android TV boxes).
 */
class TvReceiveServer(
    private val port: Int = DEFAULT_PORT
) {
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var running = false

    val pairingCode: String = (100000 + SecureRandom().nextInt(900000)).toString()

    fun getLocalIpAddress(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return@runCatching addr.hostAddress ?: continue
                    }
                }
            }
            "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    val listenAddress: String
        get() = "http://${getLocalIpAddress()}:$port"

    suspend fun awaitSingleTransfer(
        onPayloadReceived: suspend (TvTransferPayload) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        stop()
        running = true
        runCatching {
            val server = ServerSocket(port).apply { soTimeout = 180_000 }
            serverSocket = server
            while (running) {
                val socket = server.accept()
                socket.use { s ->
                    val handled = handleClient(s, onPayloadReceived)
                    if (handled) return@runCatching "Configuration imported from phone!"
                }
            }
            throw IllegalStateException("Pairing cancelled.")
        }.also { stop() }
    }

    private suspend fun handleClient(
        socket: Socket,
        onPayloadReceived: suspend (TvTransferPayload) -> Unit
    ): Boolean {
        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
        val requestLine = reader.readLine() ?: return false
        var contentLength = 0
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
        }
        if (!requestLine.contains("/api/pair/transfer") || contentLength <= 0 || contentLength > 512_000) {
            writeResponse(socket, 400, """{"error":"bad request"}""")
            return false
        }
        val buf = CharArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val r = reader.read(buf, read, contentLength - read)
            if (r < 0) break
            read += r
        }
        val body = String(buf, 0, read)
        return runCatching {
            val jsonObj = NetworkModule.json.parseToJsonElement(body).jsonObject
            val iv = Base64.decode(jsonObj["iv"]!!.jsonPrimitive.content, Base64.NO_WRAP)
            val data = Base64.decode(jsonObj["data"]!!.jsonPrimitive.content, Base64.NO_WRAP)
            val keyBytes = MessageDigest.getInstance("SHA-256")
                .digest(pairingCode.toByteArray(Charsets.UTF_8))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(data), Charsets.UTF_8)
            val payload = NetworkModule.json.decodeFromString<TvTransferPayload>(plain)
            onPayloadReceived(payload)
            writeResponse(socket, 200, """{"ok":true}""")
            true
        }.getOrElse {
            writeResponse(socket, 403, """{"error":"decrypt failed"}""")
            false
        }
    }

    private fun writeResponse(socket: Socket, code: Int, body: String) {
        runCatching {
            val out = socket.getOutputStream()
            val bytes = body.toByteArray(Charsets.UTF_8)
            val status = if (code == 200) "OK" else "Error"
            val header = "HTTP/1.1 $code $status\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            out.write(header.toByteArray(Charsets.UTF_8))
            out.write(bytes)
            out.flush()
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    companion object {
        const val DEFAULT_PORT = 8765
    }
}
