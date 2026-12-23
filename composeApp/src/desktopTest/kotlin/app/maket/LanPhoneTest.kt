// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.data.Repository
import app.maket.model.Document
import app.maket.model.DocumentMeta
import app.maket.platform.Lan
import app.maket.platform.LanHost
import app.maket.platform.LanPeer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The computer's side of the Wi-Fi link against a phone that is really there: run with -Pphone=<its address>. */
class LanPhoneTest {
    private val metas = ListSerializer(DocumentMeta.serializer())

    @Test
    fun phone() {
        val address = System.getProperty("phone") ?: return
        runBlocking {
            val peer = LanPeer("ip", "phone", address, 47821)
            val before = Repository.json.decodeFromString(metas, assertNotNull(Lan.request(peer, "LIST"), "the phone doesn't answer"))
            assertTrue(before.isNotEmpty(), "the phone has its example design")
            // A design from the phone
            val got = Repository.json.decodeFromString(Document.serializer(), assertNotNull(Lan.request(peer, "GET", before[0].id)))
            assertEquals(before[0].name, got.name)
            assertTrue(got.pages.isNotEmpty())
            // One of ours to the phone, and back unchanged
            val mine = LegacyExample.document(1L).copy(id = "from-computer", name = "С компьютера — «проверка»", updatedAt = 5L)
            assertEquals("OK", Lan.request(peer, "PUT", "Компьютер\n" + Repository.json.encodeToString(Document.serializer(), mine)))
            val back = Repository.json.decodeFromString(Document.serializer(), assertNotNull(Lan.request(peer, "GET", "from-computer")))
            assertEquals(mine, back)
            val after = Repository.json.decodeFromString(metas, assertNotNull(Lan.request(peer, "LIST")))
            assertTrue(after.any { it.id == "from-computer" })
            assertNull(Lan.request(peer, "GET", "no-such-file"))
            // A second one with a video, glass and 3D (the film travels inside it): it stays on the phone as its newest file, for pictures
            java.io.File(app.maket.data.VideoStore.path(TestClip.NAME)).apply { parentFile.mkdirs(); writeBytes(TestClip.bytes) }
            val film = app.maket.data.VideoStore.packed(TestClip.document().copy(createdAt = 1L, updatedAt = 4_102_444_800_000L))
            assertEquals("OK", Lan.request(peer, "PUT", "Компьютер\n" + Repository.json.encodeToString(Document.serializer(), film)))
            // The phone also finds devices by itself: it asks every address of its network
            println("Found by asking around: " + Lan.discover(2500).joinToString { "${it.name} ${it.address}:${it.port}" })
        }
    }

    /** Both ends on this computer: what one device says, the other hears. */
    @Test
    fun self() = runBlocking {
        // With a phone in the simulator the port here is taken by the phone's own app
        if (System.getProperty("phone") != null) return@runBlocking
        val big = "Дизайн ".repeat(60_000)
        Lan.start("Test", object : LanHost { override suspend fun handle(cmd: String, body: String?): String? = if (cmd == "ECHO") body else null })
        try {
            delay(300)
            val peer = LanPeer("x", "me", "127.0.0.1", Lan.port)
            assertEquals(big, Lan.request(peer, "ECHO", big))
            assertNull(Lan.request(peer, "WHAT"))
        } finally { Lan.stop() }
    }
}
