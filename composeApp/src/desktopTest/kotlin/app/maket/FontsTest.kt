// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.FontFile
import app.maket.editor.FontRegistry
import app.maket.editor.FontSource
import app.maket.editor.IosFonts
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Added fonts: named by what is inside the file, each a family of its own, and iOS texts stay whole. */
class FontsTest {
    /** The smallest thing that calls itself a font: a name table, a weight, and (asked for) a weight axis. */
    private fun font(family: String, style: String, weight: Int, axis: IntRange? = null, salt: Int = 0): ByteArray {
        fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
        fun u32(v: Int) = u16(v ushr 16) + u16(v and 0xFFFF)
        val f = family.toByteArray(Charsets.UTF_16BE); val s = style.toByteArray(Charsets.UTF_16BE)
        fun rec(id: Int, len: Int, off: Int) = u16(3) + u16(1) + u16(0x409) + u16(id) + u16(len) + u16(off)
        val name = u16(0) + u16(2) + u16(6 + 24) + rec(16, f.size, 0) + rec(17, s.size, f.size) + f + s
        val os2 = u16(4) + u16(0) + u16(weight) + ByteArray(72) + u32(salt)
        val tables = arrayListOf("name" to name, "OS/2" to os2)
        if (axis != null) tables += "fvar" to u16(1) + u16(0) + u16(16) + u16(2) + u16(1) + u16(20) + u16(0) + u16(0) + "wght".toByteArray() + u32(axis.first shl 16) + u32(400 shl 16) + u32(axis.last shl 16) + u32(0)
        var at = 12 + tables.size * 16
        var head = byteArrayOf(0, 1, 0, 0) + u16(tables.size) + ByteArray(6)
        var body = ByteArray(0)
        tables.forEach { (t, b) -> val pad = b + ByteArray((4 - b.size % 4) % 4); head += t.toByteArray() + u32(0) + u32(at) + u32(b.size); at += pad.size; body += pad }
        return head + body
    }

    private val made = ArrayList<String>()
    private fun add(file: String, bytes: ByteArray) = FontRegistry.import(file, bytes).also { made += it }

    @AfterTest
    fun clean() = made.distinct().forEach { FontRegistry.remove(it) }

    @Test
    fun theFileSaysItsName() {
        val real = javaClass.getResourceAsStream("/fonts/GoogleSans-SemiBold.ttf")!!.readBytes()
        val i = assertNotNull(FontFile.read(real))
        println("bundled: ${i.family} / ${i.style} ${i.weight} ${i.variable}")
        assertEquals(600, i.weight)
        val v = assertNotNull(FontFile.read(font("Rail Sans", "Regular", 400, 100..900)))
        assertEquals(100..900, v.variable)
        assertEquals(null, FontFile.read(ByteArray(40)))
    }

    @Test
    fun everyFontIsAFamilyOfItsOwn() {
        assertEquals(listOf("Nr Alpha"), add("font.ttf", font("Nr Alpha", "Regular", 400)))
        // The same file name, another font inside: beside it, not over it
        assertEquals(listOf("Nr Beta"), add("font.ttf", font("Nr Beta", "Regular", 400)))
        // The bold of a family joins it
        assertEquals(listOf("Nr Alpha"), add("whatever.otf", font("Nr Alpha", "Bold", 700)))
        assertEquals(listOf(400, 700), FontRegistry.weights("Nr Alpha"))
        // The same name and style, other contents: a second family
        assertEquals(listOf("Nr Alpha 2"), add("font.ttf", font("Nr Alpha", "Regular", 400, salt = 7)))
        // Again the very same file: nothing new
        assertEquals(listOf("Nr Beta"), add("copy.ttf", font("Nr Beta", "Regular", 400)))
        // A name in Russian is a name
        assertEquals(listOf("Нр Гамма"), add("a.ttf", font("Нр Гамма", "Regular", 400)))
        assertTrue(listOf("Nr Alpha", "Nr Beta", "Nr Alpha 2", "Нр Гамма").all { it in FontRegistry.names && FontRegistry.source(it) == FontSource.FILE })
        // The newest on top
        assertEquals("Нр Гамма", FontRegistry.names.first())
    }

    @Test
    fun oneIosStyleDoesntTakeOverIos() {
        val sf = IosFonts.face("SF Pro")!!
        if (IosFonts.hasApple(sf)) return
        assertEquals(listOf("SF Pro Display"), add("SF-Pro-Display-Black.otf", font("SF Pro Display", "Black", 900)))
        assertFalse(IosFonts.usesOwn(sf))
        // It is there as itself
        assertNotNull(FontRegistry.family("SF Pro Display"))
        assertTrue("SF Pro Display" in FontRegistry.names)
        // With a regular and a bold it can carry a whole interface
        add("a.otf", font("SF Pro Display", "Regular", 400)); add("b.otf", font("SF Pro Display", "Bold", 700))
        assertTrue(IosFonts.usesOwn(sf))
        // …and the user has the last word
        IosFonts.choose(sf, false)
        assertFalse(IosFonts.usesOwn(sf))
    }

    @Test
    fun aVariableFontHasAllItsWeights() {
        assertEquals(listOf("SF Pro"), add("SF-Pro.ttf", font("SF Pro", "Regular", 400, 1..1000)))
        assertEquals((100..900 step 100).toList(), FontRegistry.weights("SF Pro"))
        assertTrue(IosFonts.usesOwn(IosFonts.face("SF Pro")!!))
    }
}
