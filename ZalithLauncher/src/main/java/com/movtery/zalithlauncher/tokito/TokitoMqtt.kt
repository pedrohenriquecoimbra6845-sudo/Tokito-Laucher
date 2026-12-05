/*
 * Tokito Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.tokito

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Plag Launcher: a very small MQTT 3.1.1 client (TLS, QoS 0, no login). It is only what the chat needs: connect,
 * subscribe, publish and keep the connection alive. It is written here because nothing bigger is needed for this.
 *
 * [connect] blocks until the service accepts the connection (call it away from the main thread). After that a
 * reader thread gives each message to [onMessage] and calls [onClosed] once, when the connection ends.
 */
class TokitoMqtt(
    private val host: String,
    private val port: Int,
    private val clientId: String,
    private val onMessage: (topic: String, payload: ByteArray) -> Unit,
    private val onClosed: () -> Unit
) {
    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: OutputStream? = null
    private val writeLock = Any()

    @Volatile
    private var closed = false

    @Volatile
    private var lastSendMs = 0L
    private var nextPacketId = 1

    /** Opens the connection. Throws [IOException] when the service cannot be reached or does not accept it. */
    fun connect() {
        val raw = Socket()
        try {
            raw.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(raw, host, port, true) as SSLSocket
            val params = ssl.sslParameters
            //the name in the certificate has to be the name of the service (without this the check is skipped)
            params.endpointIdentificationAlgorithm = "HTTPS"
            ssl.sslParameters = params
            ssl.soTimeout = CONNECT_TIMEOUT_MS
            ssl.startHandshake()
            socket = ssl
            val inp = DataInputStream(ssl.inputStream.buffered())
            input = inp
            output = ssl.outputStream

            val body = ByteArrayOutputStream()
            body.write(utf("MQTT"))
            body.write(4) //protocol level 3.1.1
            body.write(0x02) //clean session
            body.write(KEEP_ALIVE_S shr 8)
            body.write(KEEP_ALIVE_S and 0xFF)
            body.write(utf(clientId))
            send(0x10, body.toByteArray())

            val first = inp.readUnsignedByte()
            val length = readLength(inp)
            val data = ByteArray(length)
            inp.readFully(data)
            if ((first shr 4) != 2 || data.size < 2 || data[1].toInt() != 0) {
                throw IOException("The service did not accept the connection")
            }
            ssl.soTimeout = PING_EVERY_MS
        } catch (e: Throwable) {
            closeNow()
            try {
                raw.close()
            } catch (ignored: Throwable) {
            }
            throw if (e is IOException) e else IOException(e.message, e)
        }
        val reader = Thread({ readLoop() }, "plag-chat-reader")
        reader.isDaemon = true
        reader.start()
    }

    fun subscribe(topic: String) {
        val id = synchronized(this) { nextPacketId++ and 0xFFFF }.coerceAtLeast(1)
        val body = ByteArrayOutputStream()
        body.write(id shr 8)
        body.write(id and 0xFF)
        body.write(utf(topic))
        body.write(0) //QoS 0
        send(0x82, body.toByteArray())
    }

    fun publish(topic: String, payload: ByteArray) {
        val body = ByteArrayOutputStream(payload.size + topic.length + 4)
        body.write(utf(topic))
        body.write(payload)
        send(0x30, body.toByteArray())
    }

    fun close() {
        try {
            send(0xE0, ByteArray(0))
        } catch (ignored: Throwable) {
        }
        closeNow()
    }

    private fun closeNow() {
        closed = true
        try {
            socket?.close()
        } catch (ignored: Throwable) {
        }
    }

    private fun ping() = send(0xC0, ByteArray(0))

    private fun readLoop() {
        try {
            val inp = input ?: return
            var silent = 0
            while (!closed) {
                val first = try {
                    inp.readUnsignedByte()
                } catch (e: SocketTimeoutException) {
                    silent++
                    if (silent >= 3) throw IOException("The service stopped answering")
                    ping()
                    continue
                }
                silent = 0
                val length = readLength(inp)
                val data = ByteArray(length)
                inp.readFully(data)
                if ((first shr 4) == 3) handlePublish(first, data)
                //keep alive: the service drops a connection that stays silent for a minute and a half
                if (System.currentTimeMillis() - lastSendMs > PING_EVERY_MS) ping()
            }
        } catch (e: Throwable) {
            //the connection ended: the caller decides if it connects again
        } finally {
            closeNow()
            onClosed()
        }
    }

    private fun handlePublish(first: Int, data: ByteArray) {
        if (data.size < 2) return
        val topicLength = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
        var pos = 2 + topicLength
        if (pos > data.size) return
        val topic = String(data, 2, topicLength, Charsets.UTF_8)
        //QoS 1 and 2 have a packet id here (the chat only uses QoS 0)
        if (((first shr 1) and 3) > 0) pos += 2
        if (pos > data.size) return
        try {
            onMessage(topic, data.copyOfRange(pos, data.size))
        } catch (e: Throwable) {
            //one bad message never closes the connection
        }
    }

    private fun send(header: Int, body: ByteArray) {
        val frame = ByteArrayOutputStream(body.size + 5)
        frame.write(header)
        var rest = body.size
        do {
            var digit = rest % 128
            rest /= 128
            if (rest > 0) digit = digit or 128
            frame.write(digit)
        } while (rest > 0)
        frame.write(body)
        synchronized(writeLock) {
            val out = output ?: throw IOException("The connection is closed")
            out.write(frame.toByteArray())
            out.flush()
            lastSendMs = System.currentTimeMillis()
        }
    }

    private fun readLength(inp: DataInputStream): Int {
        var multiplier = 1
        var value = 0
        while (true) {
            val digit = inp.readUnsignedByte()
            value += (digit and 127) * multiplier
            if ((digit and 128) == 0) break
            multiplier *= 128
            if (multiplier > 128 * 128 * 128) throw IOException("Bad packet length")
        }
        if (value > MAX_PACKET) throw IOException("The packet is too big")
        return value
    }

    /** A text of MQTT: two bytes with the size, then the UTF-8 bytes */
    private fun utf(text: String): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return byteArrayOf((bytes.size shr 8).toByte(), bytes.size.toByte()) + bytes
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val KEEP_ALIVE_S = 60
        const val PING_EVERY_MS = 25_000
        const val MAX_PACKET = 2_000_000
    }
}
