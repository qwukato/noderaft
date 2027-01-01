// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.EditorState
import app.maket.mcp.Mcp
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.plugins.PluginAround
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The MCP server as an AI's program meets it: over HTTP, with the real engine behind. */
class McpTest {
    private fun post(url: String, body: String, origin: String? = null): Pair<Int, String> {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toByteArray()) }
        return c.responseCode to runCatching { c.inputStream.readBytes().decodeToString() }.getOrDefault("")
    }
    private fun ask(method: String, params: JsonObject? = null): JsonObject {
        val (code, text) = post(Mcp.address!!, buildJsonObject { put("jsonrpc", "2.0"); put("id", 7); put("method", method); params?.let { put("params", it) } }.toString())
        assertEquals(200, code, text); val o = Json.parseToJsonElement(text).jsonObject; assertEquals("7", o["id"]!!.jsonPrimitive.content); return o
    }
    private fun call(tool: String, vararg a: Pair<String, String>) = ask("tools/call", buildJsonObject { put("name", tool); putJsonObject("arguments") { a.forEach { put(it.first, it.second) } } })["result"]!!.jsonObject
    private fun JsonObject.words() = this["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content

    @After fun end() { Mcp.stop(); Mcp.state = null }

    @Test
    fun anAiLooksAndDraws() {
        val s = EditorState(Document("d", "Design", listOf(Page("p", "P", nodes = listOf(Node("a", NodeType.RECT, "Box", null, 0f, 0f, 100f, 60f, fills = listOf(Fill(0xFF2E7D45))))))))
        s.canvasSize = androidx.compose.ui.geometry.Size(1000f, 1000f); s.measurer = app.maket.editor.measurerApart()
        s.plugins.around = PluginAround(onScreen = { f -> java.awt.EventQueue.invokeAndWait { f() } })
        Mcp.state = s; Mcp.start("k3y"); assertNotNull(Mcp.address)
        assertEquals("noderaft", ask("initialize", buildJsonObject { put("protocolVersion", "2025-06-18") })["result"]!!.jsonObject["serverInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals(202, post(Mcp.address!!, """{"jsonrpc":"2.0","method":"notifications/initialized"}""").first)
        assertEquals(6, ask("tools/list")["result"]!!.jsonObject["tools"]!!.jsonArray.size)
        val look = Json.parseToJsonElement(call("get_design").words()).jsonObject
        val box = look["layers"]!!.jsonArray[0].jsonObject; assertEquals("Box", box["name"]!!.jsonPrimitive.content); assertEquals("#2e7d45", box["fills"]!!.jsonArray[0].jsonPrimitive.content); assertEquals("a", box["id"]!!.jsonPrimitive.content)
        val made = call("run_code", "code" to "await figma.loadFontAsync({family:'Inter',style:'Regular'}); const t = figma.createText(); t.characters = 'Привет \"мир\"'; t.x = 200; console.log('note'); return t").words()
        assertTrue("\"type\": \"TEXT\"" in made && "note" in made, made)
        val t = s.page.nodes.first { it.type == NodeType.TEXT }; assertEquals("Привет \"мир\"", t.text); assertTrue(t.id in made)
        s.undo(); assertEquals(1, s.page.nodes.size)
        val pic = call("get_screenshot", "id" to "a")["content"]!!.jsonArray[0].jsonObject
        val img = javax.imageio.ImageIO.read(java.util.Base64.getDecoder().decode(pic["data"]!!.jsonPrimitive.content).inputStream()); assertEquals(100, img.width); assertEquals(0xFF2E7D45.toInt(), img.getRGB(50, 30))
        assertTrue("background" in call("get_code", "id" to "a", "format" to "css").words()); assertTrue("<svg" in call("get_code", "id" to "a", "format" to "svg").words()); assertTrue("<" in call("get_code", "id" to "a", "format" to "html").words())
        for (bad in listOf("return nope.x", "this is not code")) { val r = call("run_code", "code" to bad); assertEquals(JsonPrimitive(true), r["isError"], r.toString()) }
    }

    @Test
    fun anAiAnimates() {
        val s = EditorState(Document("d", "Design", listOf(Page("p", "P", nodes = listOf(
            Node("f", NodeType.FRAME, "Screen", null, 0f, 0f, 200f, 100f, fills = listOf(Fill(0xFFFFFFFF))), Node("a", NodeType.RECT, "Box", "f", 0f, 0f, 20f, 20f, fills = listOf(Fill(0xFFFF0000))), Node("o", NodeType.RECT, "Loose", null, 400f, 0f, 20f, 20f))))))
        s.canvasSize = androidx.compose.ui.geometry.Size(1000f, 1000f); s.measurer = app.maket.editor.measurerApart()
        s.plugins.around = PluginAround(onScreen = { f -> java.awt.EventQueue.invokeAndWait { f() } }); Mcp.state = s; Mcp.start("k3y")
        fun motion(json: String) = ask("tools/call", buildJsonObject { put("name", "set_motion"); put("arguments", Json.parseToJsonElement(json)) })["result"]!!.jsonObject
        val said = motion("""{"id":"a","timeline":{"loop":"pingpong"},"keys":{"move":[{"t":0,"value":[0,0],"ease":"linear"},{"t":3000,"value":[150,0],"ease":"linear"}],"fill/0":[{"t":0,"value":"#FF0000"},{"t":3000,"value":"#0000FF","ease":"hold"}],"scale":[{"t":0,"value":1}]},"animations":[{"look":"fade","phase":"out","start":2800,"length":200}]}""").words()
        assertTrue("3000 ms" in said, said)
        val n = s.page.nodes.first { it.id == "a" }; val f = s.page.nodes.first { it.id == "f" }
        assertEquals(app.maket.model.MotionLoop.PINGPONG, f.timeline!!.loop); assertEquals(3000f, f.timeline!!.length); assertEquals(listOf(1f, 1f), n.motion!!.tracks.first { it.prop == "scale" }.keys[0].at.v); assertEquals(1, n.motion!!.clips.size)
        val seen = Json.parseToJsonElement(call("get_motion", "id" to "f").words()).jsonObject
        assertEquals("f", seen["onTimelineOf"]!!.jsonPrimitive.content); assertEquals("#0000FF", seen["layers"]!!.jsonArray[0].jsonObject["keys"]!!.jsonObject["fill/0"]!!.jsonArray[1].jsonObject["value"]!!.jsonPrimitive.content)
        fun pixel(time: Int, x: Int): Int { val r = ask("tools/call", buildJsonObject { put("name", "get_screenshot"); putJsonObject("arguments") { put("id", "f"); put("time", time) } })["result"]!!.jsonObject; return javax.imageio.ImageIO.read(java.util.Base64.getDecoder().decode(r["content"]!!.jsonArray[0].jsonObject["data"]!!.jsonPrimitive.content).inputStream()).getRGB(x, 10) and 0xFFFFFF }
        assertEquals(0xFF0000, pixel(0, 10)); assertEquals(0xFF0000, pixel(1500, 85)); assertEquals(0xFFFFFF, pixel(1500, 10))
        // Wrong words are told, and nothing is changed by them
        val was = s.page.nodes
        for (bad in listOf("""{"id":"o","keys":{}}""", """{"id":"a","keys":{"nope":[]}}""", """{"id":"a","animations":[{"look":"nope"}]}""", """{"id":"a","keys":{"opacity":[{"t":0,"value":"red"}]}}""", """{"id":"f","keys":{"move":[{"t":0,"value":[1,1]}]}}""")) assertEquals(JsonPrimitive(true), motion(bad)["isError"], bad)
        assertEquals(was, s.page.nodes)
        motion("""{"id":"a","keys":{"move":[]},"animations":[]}"""); assertTrue(s.page.nodes.first { it.id == "a" }.motion!!.let { m -> m.clips.isEmpty() && m.tracks.none { it.prop == "move" } && m.tracks.size == 2 })
        s.undo(); assertEquals(was, s.page.nodes)
    }

    @Test
    fun strangersAreNotLetIn() {
        Mcp.start("k3y"); val at = Mcp.address!!
        assertEquals(404, post(at.replace("k3y", "other"), """{"jsonrpc":"2.0","id":1,"method":"ping"}""").first)
        assertEquals(200, post(at, """{"jsonrpc":"2.0","id":1,"method":"ping"}""").first)
        // (a web page of somebody's)
        java.net.Socket("127.0.0.1", URI(at).port).use { c -> val b = """{"jsonrpc":"2.0","id":1,"method":"ping"}"""; c.getOutputStream().write("POST /mcp/k3y HTTP/1.1\r\nHost: x\r\nOrigin: https://evil.example\r\nContent-Length: ${b.length}\r\nConnection: close\r\n\r\n$b".toByteArray()); assertTrue(" 404 " in c.getInputStream().readBytes().decodeToString()) }
        assertTrue("No design" in call("get_design").words())
    }
}
