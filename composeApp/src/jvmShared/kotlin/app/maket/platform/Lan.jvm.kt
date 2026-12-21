// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException

/*
 * The Wi-Fi link between Noderaft on a phone and on a computer. While the "Phone ⇄ Computer" sheet is open,
 * the app answers a UDP "who's there?" on the local network and serves a tiny TCP protocol:
 *   request  = UTF command, Int body length (-1 = none), body bytes
 *   response = Int length (-1 = nothing), bytes
 * Nothing runs while the sheet is closed.
 */

private const val DISCOVERY_PORT = 47820
private const val ASK = "NODERAFT?"
const val LAN_PORT = 47821

actual object Lan {
    private val instance = java.util.UUID.randomUUID().toString().take(8)
    @Volatile private var server: ServerSocket? = null
    @Volatile private var udp: DatagramSocket? = null
    @Volatile private var host: LanHost? = null
    @Volatile private var name = "Noderaft"

    actual fun start(deviceName: String, handler: LanHost) {
        host = handler
        name = deviceName.replace('!', ' ')
        if (server != null) return
        // A fixed port lets a device be reached by its address when broadcasts don't get through
        val ss = runCatching { ServerSocket(LAN_PORT) }.getOrNull() ?: runCatching { ServerSocket(0) }.getOrNull() ?: return
        server = ss
        Thread {
            while (!ss.isClosed) {
                val c = runCatching { ss.accept() }.getOrNull() ?: continue
                Thread { runCatching { serve(c) }; runCatching { c.close() } }.apply { isDaemon = true }.start()
            }
        }.apply { isDaemon = true; this.name = "noderaft-lan" }.start()
        val us = runCatching {
            DatagramSocket(null).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(DISCOVERY_PORT)) }
        }.getOrNull()
        udp = us
        if (us != null) Thread {
            val buf = ByteArray(256)
            while (!us.isClosed) {
                val p = DatagramPacket(buf, buf.size)
                if (runCatching { us.receive(p) }.isFailure) continue
                val msg = String(p.data, 0, p.length, Charsets.UTF_8)
                if (msg.startsWith(ASK) && !msg.endsWith("!$instance")) {
                    val reply = "NODERAFT!$instance!${ss.localPort}!$name".toByteArray(Charsets.UTF_8)
                    runCatching { us.send(DatagramPacket(reply, reply.size, p.address, p.port)) }
                }
            }
        }.apply { isDaemon = true; this.name = "noderaft-lan-udp" }.start()
    }

    /** This device's IPv4 addresses on the local network, Wi-Fi first. */
    actual fun addresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .sortedBy { n -> val d = (n.displayName + n.name).lowercase(); if ("wlan" in d || "wi-fi" in d || "wifi" in d || "wireless" in d) 0 else if ("vmware" in d || "virtual" in d || "vbox" in d || "hyper-v" in d) 2 else 1 }
            .flatMap { ni -> ni.interfaceAddresses.mapNotNull { a -> (a.address as? java.net.Inet4Address)?.takeIf { it.isSiteLocalAddress }?.hostAddress } }
            .distinct()
    }.getOrDefault(emptyList())

    actual val port: Int get() = server?.localPort ?: LAN_PORT

    actual fun stop() {
        runCatching { server?.close() }
        runCatching { udp?.close() }
        server = null
        udp = null
        host = null
    }

    private fun serve(c: Socket) {
        c.soTimeout = 15000
        val input = DataInputStream(c.getInputStream().buffered())
        val out = DataOutputStream(c.getOutputStream().buffered())
        val cmd = input.readUTF()
        val len = input.readInt()
        val body = if (len >= 0) ByteArray(len).also { input.readFully(it) }.toString(Charsets.UTF_8) else null
        val h = host
        val answer = if (h == null) null else runBlocking { runCatching { h.handle(cmd, body) }.getOrNull() }
        if (answer == null) out.writeInt(-1) else {
            val bytes = answer.toByteArray(Charsets.UTF_8)
            out.writeInt(bytes.size)
            out.write(bytes)
        }
        out.flush()
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val out = mutableListOf<InetAddress>(InetAddress.getByName("255.255.255.255"))
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback }.forEach { ni ->
                ni.interfaceAddresses.mapNotNull { it.broadcast }.forEach { out += it }
            }
        }
        return out.distinct()
    }

    actual suspend fun discover(timeoutMs: Int): List<LanPeer> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, LanPeer>()
        runCatching {
            DatagramSocket().use { s ->
                s.broadcast = true
                s.soTimeout = 250
                val ask = "$ASK!$instance".toByteArray(Charsets.UTF_8)
                val end = System.currentTimeMillis() + timeoutMs
                var nextSend = 0L
                var swept = false
                val buf = ByteArray(256)
                while (System.currentTimeMillis() < end) {
                    if (System.currentTimeMillis() >= nextSend) {
                        broadcastAddresses().forEach { a -> runCatching { s.send(DatagramPacket(ask, ask.size, a, DISCOVERY_PORT)) } }
                        // Some routers drop broadcasts between Wi-Fi clients: also knock on every address of the /24
                        if (!swept) {
                            swept = true
                            addresses().take(2).forEach { mine ->
                                val pre = mine.substringBeforeLast('.')
                                for (i in 1..254) {
                                    val a = "$pre.$i"
                                    if (a != mine) runCatching { s.send(DatagramPacket(ask, ask.size, InetAddress.getByName(a), DISCOVERY_PORT)) }
                                }
                            }
                        }
                        nextSend = System.currentTimeMillis() + 400
                    }
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (_: SocketTimeoutException) { continue }
                    val parts = String(p.data, 0, p.length, Charsets.UTF_8).split('!', limit = 4)
                    if (parts.size == 4 && parts[0] == "NODERAFT" && parts[1] != instance) {
                        val port = parts[2].toIntOrNull() ?: continue
                        found[parts[1]] = LanPeer(parts[1], parts[3], p.address.hostAddress ?: continue, port)
                    }
                }
            }
        }
        found.values.toList()
    }

    actual suspend fun request(peer: LanPeer, cmd: String, body: String?): String? = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(peer.address, peer.port), 4000)
                s.soTimeout = 20000
                val out = DataOutputStream(s.getOutputStream().buffered())
                out.writeUTF(cmd)
                if (body == null) out.writeInt(-1) else {
                    val b = body.toByteArray(Charsets.UTF_8)
                    out.writeInt(b.size)
                    out.write(b)
                }
                out.flush()
                val input = DataInputStream(s.getInputStream().buffered())
                val len = input.readInt()
                if (len < 0) null else ByteArray(len).also { input.readFully(it) }.toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }
}
