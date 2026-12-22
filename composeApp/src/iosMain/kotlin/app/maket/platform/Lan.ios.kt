// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.maket.platform

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocPointerTo
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.AF_INET
import platform.posix.EINPROGRESS
import platform.posix.F_GETFL
import platform.posix.F_SETFL
import platform.posix.O_NONBLOCK
import platform.posix.POLLIN
import platform.posix.POLLOUT
import platform.posix.SOCK_DGRAM
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_BROADCAST
import platform.posix.SO_ERROR
import platform.posix.SO_NOSIGPIPE
import platform.posix.SO_RCVTIMEO
import platform.posix.SO_REUSEADDR
import platform.posix.SO_SNDTIMEO
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.connect
import platform.posix.errno
import platform.posix.fcntl
import platform.posix.getsockname
import platform.posix.getsockopt
import platform.posix.listen
import platform.posix.memset
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.recv
import platform.posix.recvfrom
import platform.posix.send
import platform.posix.sendto
import platform.posix.setsockopt
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar
import platform.posix.timeval
import kotlin.concurrent.Volatile
import kotlin.random.Random

/*
 * The Wi-Fi link on an iPhone, speaking exactly what Android and computers speak (see Lan.jvm.kt): UDP "who's there?"
 * on 47820 and the small TCP protocol on 47821. iOS lets only apps with a special permission from Apple send to a whole
 * network at once, so the question goes to every address of the network one by one; answers and files are plain
 * connections, which the user allows once ("find devices on your local network").
 */

private const val DISCOVERY_PORT = 47820
private const val ASK = "NODERAFT?"
private const val LAN_PORT = 47821

/** An IPv4 address as the socket calls keep it (its first byte first). */
private fun ipOf(text: String): UInt? {
    val p = text.trim().split('.').mapNotNull { it.toIntOrNull()?.takeIf { v -> v in 0..255 } }
    return if (p.size != 4) null else (p[0] or (p[1] shl 8) or (p[2] shl 16) or (p[3] shl 24)).toUInt()
}
private fun textOf(ip: UInt): String = (0..3).joinToString(".") { ((ip shr (it * 8)) and 0xFFu).toString() }
private fun swapped(port: Int): UShort = (((port and 0xFF) shl 8) or ((port shr 8) and 0xFF)).toUShort()

private fun MemScope.address(ip: UInt, port: Int): CPointer<sockaddr> {
    val a = alloc<sockaddr_in>()
    memset(a.ptr, 0, sizeOf<sockaddr_in>().convert())
    a.sin_len = sizeOf<sockaddr_in>().convert()
    a.sin_family = AF_INET.convert()
    a.sin_port = swapped(port)
    a.sin_addr.s_addr = ip
    return a.ptr.reinterpret()
}
private val addressSize get() = sizeOf<sockaddr_in>()

private fun flag(fd: Int, name: Int) = memScoped {
    val on = alloc<kotlinx.cinterop.IntVar>().apply { value = 1 }
    setsockopt(fd, SOL_SOCKET, name, on.ptr, sizeOf<kotlinx.cinterop.IntVar>().convert())
}
private fun patience(fd: Int, seconds: Int) = memScoped {
    val t = alloc<timeval>().apply { tv_sec = seconds.convert(); tv_usec = 0 }
    setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, t.ptr, sizeOf<timeval>().convert())
    setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, t.ptr, sizeOf<timeval>().convert())
}

/** Waits until the socket has something ([out]: takes something); 1 = it does, 0 = time is up, -1 = it is gone. */
private fun wait(fd: Int, ms: Int, out: Boolean = false): Int = memScoped {
    val p = alloc<pollfd>()
    val what = (if (out) POLLOUT else POLLIN).toShort()
    p.fd = fd; p.events = what; p.revents = 0
    val r = poll(p.ptr, 1u, ms)
    if (r == 0) 0 else if (r > 0 && (p.revents.toInt() and what.toInt()) != 0) 1 else -1
}

private fun readFully(fd: Int, n: Int): ByteArray? {
    val out = ByteArray(n)
    var at = 0
    while (at < n) {
        val got = out.usePinned { recv(fd, it.addressOf(at), (n - at).convert(), 0) }.toInt()
        if (got <= 0) return null
        at += got
    }
    return out
}
private fun readInt(fd: Int): Int? = readFully(fd, 4)?.let { b -> (0..3).fold(0) { a, i -> (a shl 8) or (b[i].toInt() and 0xFF) } }
private fun intBytes(v: Int) = ByteArray(4) { (v shr (24 - it * 8)).toByte() }

private fun writeAll(fd: Int, b: ByteArray): Boolean {
    var at = 0
    while (at < b.size) {
        val put = b.usePinned { send(fd, it.addressOf(at), (b.size - at).convert(), 0) }.toInt()
        if (put <= 0) return false
        at += put
    }
    return true
}

actual object Lan {
    private val instance = Random.nextBytes(4).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    @Volatile private var host: LanHost? = null
    @Volatile private var name = "Noderaft"
    @Volatile private var bound = LAN_PORT
    private var scope: CoroutineScope? = null

    actual val port: Int get() = bound

    actual fun start(deviceName: String, handler: LanHost) {
        host = handler
        name = deviceName.replace('!', ' ')
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        // Coming back from the background iOS may have taken the sockets away: each loop then opens its own anew
        s.launch { while (isActive) { answerRequests(s); delay(300) } }
        s.launch { while (isActive) { answerQuestions(); delay(300) } }
    }

    actual fun stop() {
        scope?.cancel()
        scope = null
        host = null
    }

    private suspend fun answerRequests(s: CoroutineScope) {
        val fd = socket(AF_INET, SOCK_STREAM, 0)
        if (fd < 0) return
        try {
            flag(fd, SO_REUSEADDR)
            memScoped {
                // A fixed port lets a device be reached by its address when it isn't found by itself
                if (bind(fd, address(0u, LAN_PORT), addressSize.convert()) != 0 && bind(fd, address(0u, 0), addressSize.convert()) != 0) return
                val a = alloc<sockaddr_in>(); val l = alloc<socklen_tVar>().apply { value = addressSize.convert() }
                if (getsockname(fd, a.ptr.reinterpret(), l.ptr) == 0) bound = swapped(a.sin_port.toInt()).toInt()
            }
            if (listen(fd, 8) != 0) return
            while (s.isActive) {
                when (wait(fd, 400)) {
                    0 -> continue
                    -1 -> return
                }
                val c = accept(fd, null, null)
                if (c < 0) return
                s.launch { try { serve(c) } finally { close(c) } }
            }
        } finally { close(fd) }
    }

    private suspend fun serve(c: Int) {
        flag(c, SO_NOSIGPIPE)
        patience(c, 15)
        // Java's writeUTF: two bytes of length, then the text (commands are plain ASCII)
        val head = readFully(c, 2) ?: return
        val cmd = readFully(c, ((head[0].toInt() and 0xFF) shl 8) or (head[1].toInt() and 0xFF))?.decodeToString() ?: return
        val len = readInt(c) ?: return
        val body = if (len >= 0) (readFully(c, len) ?: return).decodeToString() else null
        val answer = runCatching { host?.handle(cmd, body) }.getOrNull()?.encodeToByteArray()
        if (answer == null) writeAll(c, intBytes(-1)) else { writeAll(c, intBytes(answer.size)); writeAll(c, answer) }
    }

    private suspend fun answerQuestions() {
        val fd = socket(AF_INET, SOCK_DGRAM, 0)
        if (fd < 0) return
        val job = kotlinx.coroutines.currentCoroutineContext()[Job]
        try {
            flag(fd, SO_REUSEADDR)
            memScoped { if (bind(fd, address(0u, DISCOVERY_PORT), addressSize.convert()) != 0) return }
            while (job?.isActive != false) {
                when (wait(fd, 400)) {
                    0 -> continue
                    -1 -> return
                }
                val (msg, ip, from) = receive(fd) ?: return
                if (msg.startsWith(ASK) && !msg.endsWith("!$instance")) say(fd, "NODERAFT!$instance!$bound!$name", ip, from)
            }
        } finally { close(fd) }
    }

    private fun receive(fd: Int): Triple<String, UInt, Int>? = memScoped {
        val buf = ByteArray(512)
        val a = alloc<sockaddr_in>(); val l = alloc<socklen_tVar>().apply { value = addressSize.convert() }
        val n = buf.usePinned { recvfrom(fd, it.addressOf(0), buf.size.convert(), 0, a.ptr.reinterpret(), l.ptr) }.toInt()
        if (n <= 0) null else Triple(buf.decodeToString(0, n), a.sin_addr.s_addr, swapped(a.sin_port.toInt()).toInt())
    }

    private fun say(fd: Int, text: String, ip: UInt, port: Int) = memScoped {
        val b = text.encodeToByteArray()
        b.usePinned { sendto(fd, it.addressOf(0), b.size.convert(), 0, address(ip, port), addressSize.convert()) }
    }

    /** This device's IPv4 addresses on the local network, Wi-Fi first (never the mobile network's or a VPN's). */
    actual fun addresses(): List<String> = memScoped {
        val list = allocPointerTo<ifaddrs>()
        if (getifaddrs(list.ptr) != 0) return emptyList()
        val found = mutableListOf<Pair<String, String>>()
        var p = list.value
        while (p != null) {
            val i = p.pointed
            val face = i.ifa_name?.toKString().orEmpty()
            val a = i.ifa_addr
            if (a != null && a.pointed.sa_family.toInt() == AF_INET && (face.startsWith("en") || face.startsWith("bridge"))) {
                val ip = textOf(a.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr)
                if (ip.startsWith("192.168.") || ip.startsWith("10.") || Regex("172\\.(1[6-9]|2\\d|3[01])\\..*").matches(ip)) found += face to ip
            }
            p = i.ifa_next
        }
        freeifaddrs(list.value)
        found.sortedBy { if (it.first == "en0") 0 else if (it.first.startsWith("en")) 1 else 2 }.map { it.second }.distinct()
    }

    actual suspend fun discover(timeoutMs: Int): List<LanPeer> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, LanPeer>()
        val fd = socket(AF_INET, SOCK_DGRAM, 0)
        if (fd < 0) return@withContext emptyList()
        try {
            flag(fd, SO_BROADCAST)
            val ask = "$ASK!$instance"
            val end = nowMillis() + timeoutMs
            var nextAsk = 0L
            val mine = addresses().take(2)
            while (nowMillis() < end && isActive) {
                if (nowMillis() >= nextAsk) {
                    // (works only in copies signed with Apple's multicast permission; costs nothing to try)
                    say(fd, ask, 0xFFFFFFFFu, DISCOVERY_PORT)
                    if (nextAsk == 0L) for (own in mine) {
                        val net = own.substringBeforeLast('.')
                        for (i in 1..254) {
                            val a = "$net.$i"
                            if (a != own) ipOf(a)?.let { say(fd, ask, it, DISCOVERY_PORT) }
                        }
                    }
                    nextAsk = nowMillis() + 400
                }
                if (wait(fd, 150) != 1) continue
                val (msg, ip, _) = receive(fd) ?: continue
                val parts = msg.split('!', limit = 4)
                if (parts.size == 4 && parts[0] == "NODERAFT" && parts[1] != instance) {
                    val port = parts[2].toIntOrNull() ?: continue
                    found[parts[1]] = LanPeer(parts[1], parts[3], textOf(ip), port)
                }
            }
        } finally { close(fd) }
        found.values.toList()
    }

    actual suspend fun request(peer: LanPeer, cmd: String, body: String?): String? = withContext(Dispatchers.IO) {
        val ip = ipOf(peer.address) ?: return@withContext null
        val fd = socket(AF_INET, SOCK_STREAM, 0)
        if (fd < 0) return@withContext null
        try {
            flag(fd, SO_NOSIGPIPE)
            if (!reach(fd, ip, peer.port, 4000)) return@withContext null
            patience(fd, 20)
            val c = cmd.encodeToByteArray()
            val b = body?.encodeToByteArray()
            if (!writeAll(fd, byteArrayOf((c.size shr 8).toByte(), c.size.toByte()) + c + intBytes(b?.size ?: -1))) return@withContext null
            if (b != null && !writeAll(fd, b)) return@withContext null
            val len = readInt(fd) ?: return@withContext null
            if (len < 0) null else readFully(fd, len)?.decodeToString()
        } finally { close(fd) }
    }

    /** Connects, but doesn't wait longer than [ms] for a device that isn't there. */
    private fun reach(fd: Int, ip: UInt, port: Int, ms: Int): Boolean = memScoped {
        val flags = fcntl(fd, F_GETFL, 0)
        fcntl(fd, F_SETFL, flags or O_NONBLOCK)
        if (connect(fd, address(ip, port), addressSize.convert()) != 0) {
            if (errno != EINPROGRESS || wait(fd, ms, out = true) != 1) return false
            val e = alloc<kotlinx.cinterop.IntVar>().apply { value = 0 }
            val l = alloc<socklen_tVar>().apply { value = sizeOf<kotlinx.cinterop.IntVar>().convert() }
            if (getsockopt(fd, SOL_SOCKET, SO_ERROR, e.ptr, l.ptr) != 0 || e.value != 0) return false
        }
        fcntl(fd, F_SETFL, flags)
        true
    }
}
