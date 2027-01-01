// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MaskFilter

/*
 * Everything Skia draws the same way on a computer and on an iPhone: pictures, blurs, Liquid Glass, glyph and stroke
 * outlines. Both source sets compile this very file, so what is designed on one looks the same on the other.
 */

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = try {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
} catch (e: Throwable) {
    null
}

// Skia draws runtime shaders and blurs on a plain bitmap too
actual fun renderAccelerated(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap? = null

actual fun sketch(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): () -> ImageBitmap {
    val recorder = org.jetbrains.skia.PictureRecorder()
    draw(recorder.beginRecording(org.jetbrains.skia.Rect.makeWH(width.toFloat(), height.toFloat())).asComposeCanvas())
    val picture = recorder.finishRecordingAsPicture()
    return {
        val out = ImageBitmap(width, height)
        val canvas = org.jetbrains.skia.Canvas(out.asSkiaBitmap())
        canvas.drawPicture(picture)
        canvas.close(); picture.close()
        out
    }
}

actual fun encodePng(bitmap: ImageBitmap): ByteArray {
    val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    return image.encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)
}


actual fun applyBlur(paint: Paint, radius: Float): Boolean {
    if (radius > 0.5f) {
        paint.asFrameworkPaint().maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, radius / 2f)
    }
    return true
}


actual fun drawNativeShadow(
    canvas: androidx.compose.ui.graphics.Canvas,
    path: androidx.compose.ui.graphics.Path,
    color: androidx.compose.ui.graphics.Color,
    blur: Float,
    dx: Float,
    dy: Float,
): Boolean = false // Skia mask filter blur is used instead (see applyBlur)


/** A recording of what is behind a layer, kept while it stays the same (see [BackdropSlot]). */
private class Recorded(val key: Any, val r: org.jetbrains.skia.Rect, val picture: org.jetbrains.skia.Picture) {
    /** The finished lens over [picture], kept as long as the glass looks the same. */
    var lens: Lens? = null
    /** The same blurred, for a background blur. */
    var frost: Lens? = null
    fun close() { lens?.close(); lens = null; frost?.close(); frost = null; picture.close() }
}

/**
 * Glass ready to paint: the frosted backdrop as a shader and the lens over it. Skia keeps the blurred pixels of a picture
 * shader by the picture's identity, so holding on to these is what keeps still glass from being blurred again every frame.
 */
private class Lens(val look: FloatArray, val mask: GlassMask?, val shader: org.jetbrains.skia.Shader, private val parts: List<org.jetbrains.skia.impl.Managed>) {
    fun close() { shader.close(); parts.forEach { it.close() } }
}

/** Every number of the glass, to tell whether it still looks the same. */
private fun GlassSpec.numbers(): FloatArray = floatArrayOf(
    maskX, maskY, centerX, centerY, cos, sin, bevel, refraction, dispersion, lightX, lightY, light, frost, maskSX, maskSY,
    chromatic, saturation, highlight, rimWidth, glow,
) + (rrect ?: FloatArray(0)) + (plane ?: FloatArray(0))

private val PLANE_ROWS = listOf("toA", "toB", "toC", "backA", "backB", "backC")
private const val KEPT = 1500

/** How many backdrops were painted anew since the start (the tests watch it: still glass must not add to it). */
internal var backdropsPainted = 0
    private set
private val recordings = LinkedHashMap<String, Recorded>()

private fun androidx.compose.ui.graphics.drawscope.DrawScope.record(r: org.jetbrains.skia.Rect, content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): org.jetbrains.skia.Picture {
    val recorder = org.jetbrains.skia.PictureRecorder()
    val rc = recorder.beginRecording(r)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, rc.asComposeCanvas(), size) { content() }
    return recorder.finishRecordingAsPicture()
}

/** What is behind, as a picture: the kept one for [slot] if nothing changed, else recorded now (and kept when there's a slot). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.behindPicture(slot: BackdropSlot?, tag: String, r: org.jetbrains.skia.Rect, content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): Pair<org.jetbrains.skia.Picture, Boolean> {
    if (slot == null) return record(r, content) to false
    val id = tag + slot.id
    // (the one just used goes to the end of the line: what hasn't been asked for longest is dropped first)
    recordings.remove(id)?.let {
        if (it.r == r && it.key == slot.key) { recordings[id] = it; return it.picture to true }
        it.close()
    }
    val pic = record(r, content)
    backdropsPainted++
    recordings[id] = Recorded(slot.key, r, pic)
    while (recordings.size > KEPT) {
        val k = recordings.keys.first()
        recordings.remove(k)?.close()
    }
    return pic to true
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlurredLayer(
    bounds: androidx.compose.ui.geometry.Rect,
    radius: Float,
    pixelScale: Float,
    slot: BackdropSlot?,
    clampEdges: Boolean,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    val sigma = (radius / 2f).coerceAtLeast(0.01f)
    val pad = if (clampEdges) 0f else radius * 1.5f + 2f
    val r = org.jetbrains.skia.Rect.makeLTRB(bounds.left - pad, bounds.top - pad, bounds.right + pad, bounds.bottom + pad)
    // Still from one frame to the next: its blurred pixels are kept, the way those behind glass are, instead of being blurred for every frame
    if (slot != null && clampEdges && sigma * pixelScale > 1.2f && r.width * pixelScale < 4000f && r.height * pixelScale < 4000f) {
        val (raw, kept) = behindPicture(slot, "blur:", r, content)
        val home = recordings["blur:" + slot.id]
        val had = home?.frost?.takeIf { it.look[0] == sigma }
        val frost = had ?: run {
            val recorder = org.jetbrains.skia.PictureRecorder()
            val rc = recorder.beginRecording(r)
            org.jetbrains.skia.Paint().let { p -> p.imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(sigma, sigma, org.jetbrains.skia.FilterTileMode.CLAMP); rc.saveLayer(r, p); p.close() }
            rc.drawPicture(raw)
            rc.restore()
            val picture = recorder.finishRecordingAsPicture()
            Lens(floatArrayOf(sigma), null, picture.makeShader(org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.Matrix33.makeTranslate(r.left, r.top), null), listOf(picture))
                .also { if (home != null) { home.frost?.close(); home.frost = it } }
        }
        drawIntoCanvas { c -> val p = org.jetbrains.skia.Paint(); p.shader = frost.shader; c.nativeCanvas.drawRect(r, p); p.close() }
        if (home == null) frost.close()
        if (!kept) raw.close()
        return true
    }
    drawIntoCanvas { c ->
        val sk = c.nativeCanvas
        val paint = org.jetbrains.skia.Paint().apply {
            imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(sigma, sigma, if (clampEdges) org.jetbrains.skia.FilterTileMode.CLAMP else org.jetbrains.skia.FilterTileMode.DECAL)
        }
        sk.saveLayer(r, paint)
        if (slot == null) content()
        else {
            val (pic, kept) = behindPicture(slot, "blur:", r, content)
            sk.drawPicture(pic)
            if (!kept) pic.close()
        }
        sk.restore()
        paint.close()
    }
    return true
}


actual fun fontFromBytes(key: String, bytes: ByteArray, weight: Int, italic: Boolean, variable: Boolean): androidx.compose.ui.text.font.Font? = runCatching {
    val w = androidx.compose.ui.text.font.FontWeight(weight.coerceIn(1, 1000))
    val style = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal
    if (variable) androidx.compose.ui.text.platform.Font(
        identity = "$key-${w.weight}", data = bytes, weight = w, style = style,
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w.weight)),
    )
    else androidx.compose.ui.text.platform.Font(identity = key, data = bytes, weight = w, style = style)
}.getOrNull()


private val glyphResolver by lazy { androidx.compose.ui.text.font.createFontFamilyResolver() }

actual fun textRunPath(
    text: String, family: FontFamily?, weight: Int, italic: Boolean, size: Float, letterSpacing: Float,
): androidx.compose.ui.graphics.Path? = runCatching {
    val style = org.jetbrains.skia.FontStyle(weight.coerceIn(100, 900), 5, if (italic) org.jetbrains.skia.FontSlant.ITALIC else org.jetbrains.skia.FontSlant.UPRIGHT)
    val resolved = runCatching {
        glyphResolver.resolve(
            family ?: FontFamily.Default, FontWeight(weight.coerceIn(1, 1000)),
            if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
        ).value
    }.getOrNull()
    val tf = (resolved as? androidx.compose.ui.text.platform.FontLoadResult)?.typeface
        ?: org.jetbrains.skia.FontMgr.default.matchFamilyStyle("Roboto", style)
        ?: org.jetbrains.skia.FontMgr.default.matchFamilyStyle(null, style)
        ?: return@runCatching null
    // (a weight the font doesn't reach is made on the canvas by thickening: here as well)
    val font = org.jetbrains.skia.Font(tf, size).apply { if (weight >= 600 && weight - tf.fontStyle.weight >= 200) isEmboldened = true }
    val out = org.jetbrains.skia.Path()
    var x = 0f
    /** A stretch of the words in one font, its letters as close as the font says. */
    fun run(part: String, f: org.jetbrains.skia.Font) {
        val line = org.jetbrains.skia.TextLine.make(part, f)
        val paths = f.getPaths(line.glyphs); val at = line.positions
        for (i in paths.indices) paths[i]?.let { out.addPath(it, x + at[i * 2] + i * letterSpacing, 0f, false) }
        x += line.width + line.glyphs.size * letterSpacing
    }
    // Letters the font doesn't have come from another one, as on the screen
    var i = 0
    while (i < text.length) {
        fun codeAt(k: Int) = if (text[k].isHighSurrogate() && k + 1 < text.length) 0x10000 + ((text[k].code - 0xD800) shl 10) + (text[k + 1].code - 0xDC00) else text[k].code
        fun strange(k: Int) = !text[k].isWhitespace() && tf.getUTF32Glyph(codeAt(k)) == 0.toShort()
        val away = strange(i); var j = i
        while (j < text.length && strange(j) == away) j += if (codeAt(j) > 0xFFFF) 2 else 1
        val part = text.substring(i, j.coerceAtMost(text.length))
        val other = if (away) org.jetbrains.skia.FontMgr.default.matchFamilyStyleCharacter(null, style, null, codeAt(i)) else null
        run(part, if (other != null) org.jetbrains.skia.Font(other, size) else font)
        i = j
    }
    out.asComposePath()
}.getOrNull()

actual fun strokeOutline(path: androidx.compose.ui.graphics.Path, width: Float, cap: Int, join: Int): androidx.compose.ui.graphics.Path? = runCatching {
    val paint = org.jetbrains.skia.Paint().apply {
        mode = org.jetbrains.skia.PaintMode.STROKE
        strokeWidth = width
        strokeCap = when (cap) { 1 -> org.jetbrains.skia.PaintStrokeCap.ROUND; 2 -> org.jetbrains.skia.PaintStrokeCap.SQUARE; else -> org.jetbrains.skia.PaintStrokeCap.BUTT }
        strokeJoin = when (join) { 1 -> org.jetbrains.skia.PaintStrokeJoin.ROUND; 2 -> org.jetbrains.skia.PaintStrokeJoin.BEVEL; else -> org.jetbrains.skia.PaintStrokeJoin.MITER }
    }
    org.jetbrains.skia.PathUtils.fillPathWithPaint(path.asSkiaPath(), paint).takeIf { !it.isEmpty }?.asComposePath()
}.getOrNull()


actual fun imageFromArgb(width: Int, height: Int, pixels: IntArray): androidx.compose.ui.graphics.ImageBitmap? = runCatching<androidx.compose.ui.graphics.ImageBitmap> {
    val bytes = ByteArray(pixels.size * 4)
    for (i in pixels.indices) {
        val p = pixels[i]
        bytes[i * 4] = p.toByte()
        bytes[i * 4 + 1] = (p shr 8).toByte()
        bytes[i * 4 + 2] = (p shr 16).toByte()
        bytes[i * 4 + 3] = (p ushr 24).toByte()
    }
    val info = org.jetbrains.skia.ImageInfo(width, height, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.UNPREMUL)
    val img = org.jetbrains.skia.Image.makeRaster(info, bytes, width * 4)
    img.toComposeImageBitmap()
}.getOrNull()

actual fun readPixelsArgb(bitmap: androidx.compose.ui.graphics.ImageBitmap, out: IntArray, x: Int, y: Int, w: Int, h: Int) {
    bitmap.readPixels(out, x, y, w, h)
}

private val glassEffect: org.jetbrains.skia.RuntimeEffect? by lazy {
    runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(GLASS_SHADER) }
        .onFailure { println("Glass shader: ${it.message}") }.getOrNull()
}
private val glassRRectEffect: org.jetbrains.skia.RuntimeEffect? by lazy {
    runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(GLASS_RRECT_SHADER) }
        .onFailure { println("Glass shader: ${it.message}") }.getOrNull()
}

private val glassPlaneEffect: org.jetbrains.skia.RuntimeEffect? by lazy {
    runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(GLASS_PLANE_SHADER) }.onFailure { println("Glass shader: ${it.message}") }.getOrNull()
}
private val glassRRectPlaneEffect: org.jetbrains.skia.RuntimeEffect? by lazy {
    runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(GLASS_RRECT_PLANE_SHADER) }.onFailure { println("Glass shader: ${it.message}") }.getOrNull()
}

private fun GlassMask.skiaImage(): org.jetbrains.skia.Image {
    (native as? org.jetbrains.skia.Image)?.let { return it }
    val bytes = ByteArray(w * h * 4)
    for (i in 0 until w * h) {
        val v = argb[i]
        bytes[i * 4] = (v shr 16).toByte()
        bytes[i * 4 + 1] = (v shr 8).toByte()
        bytes[i * 4 + 2] = v.toByte()
        bytes[i * 4 + 3] = (v ushr 24).toByte()
    }
    val info = org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE)
    return Image.makeRaster(info, bytes, w * 4).also { native = it }
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassLayer(
    region: androidx.compose.ui.geometry.Rect,
    glass: GlassSpec,
    pixelScale: Float,
    slot: BackdropSlot?,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    val effect = glassEffect ?: return false
    val g = glass
    val pad = g.frost * 1.5f + 2f
    val r = org.jetbrains.skia.Rect.makeLTRB(region.left - pad, region.top - pad, region.right + pad, region.bottom + pad)
    // What is behind, recorded in world coordinates (kept while it doesn't change), then frosted
    val (raw, kept) = behindPicture(slot, "glass:", r, content)
    val home = if (slot != null) recordings["glass:" + slot.id] else null
    val look = g.numbers()
    fun paint(shader: org.jetbrains.skia.Shader) = drawIntoCanvas { c ->
        val paint = org.jetbrains.skia.Paint()
        paint.shader = shader
        c.nativeCanvas.drawRect(org.jetbrains.skia.Rect.makeLTRB(region.left, region.top, region.right, region.bottom), paint)
        paint.close()
    }
    home?.lens?.let { if (it.mask === g.mask && it.look.contentEquals(look)) { paint(it.shader); return true } }
    val recorder = org.jetbrains.skia.PictureRecorder()
    val rc = recorder.beginRecording(r)
    if (g.frost > 0.5f) {
        val sigma = g.frost / 2f
        rc.saveLayer(r, org.jetbrains.skia.Paint().apply { imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(sigma, sigma, org.jetbrains.skia.FilterTileMode.CLAMP) })
    }
    rc.drawPicture(raw)
    if (g.frost > 0.5f) rc.restore()
    val picture = recorder.finishRecordingAsPicture()
    if (!kept) raw.close()
    // A picture shader puts its tile (the recording's bounds) at (0, 0): move it back to where it was recorded.
    // (Passing the tile rectangle explicitly paints nothing on this Skia.)
    val behind = picture.makeShader(org.jetbrains.skia.FilterTileMode.DECAL, org.jetbrains.skia.FilterTileMode.DECAL, org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.Matrix33.makeTranslate(r.left, r.top), null)
    val rr = g.rrect
    val m = g.mask
    val maskShader = if (rr == null && m != null) m.skiaImage().makeShader(org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.SamplingMode.LINEAR, null) else null
    val b = org.jetbrains.skia.RuntimeShaderBuilder(
        if (g.plane != null) ((if (rr != null) glassRRectPlaneEffect else glassPlaneEffect) ?: return false)
        else if (rr != null) (glassRRectEffect ?: return false) else effect,
    )
    g.plane?.let { p -> PLANE_ROWS.forEachIndexed { i, name -> b.uniform(name, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]) } }
    b.uniform("coordScale", 1f)
    b.uniform("coordOffset", 0f, 0f)
    b.uniform("center", g.centerX, g.centerY)
    b.uniform("rot", g.cos, g.sin)
    if (rr != null) {
        b.uniform("halfSize", rr[0], rr[1])
        b.uniform("cornerRadii", rr[2], rr[3], rr[4], rr[5])
        b.uniform("refractionHeight", g.bevel)
        b.uniform("refractionAmount", g.refraction)
        b.uniform("chromaticAberration", g.chromatic)
        b.uniform("saturation", g.saturation)
        b.uniform("lightDir", g.lightX, g.lightY)
        b.uniform("lightAmount", g.light)
    } else {
        b.uniform("maskOrigin", g.maskX, g.maskY)
        b.uniform("maskScale", g.maskSX, g.maskSY)
        b.uniform("bevel", g.bevel)
        b.uniform("refraction", g.refraction)
        b.uniform("dispersion", g.dispersion)
        b.uniform("lightDir", g.lightX, g.lightY)
        b.uniform("lightAmount", g.light)
        b.child("mask", maskShader!!)
    }
    b.uniform("highlight", g.highlight)
    b.uniform("rimWidth", g.rimWidth)
    b.uniform("glow", g.glow)
    b.child("content", behind)
    val lens = b.makeShader(null)
    paint(lens)
    b.close()
    val made = Lens(look, g.mask, lens, listOfNotNull(behind, maskShader, picture))
    if (home != null) { home.lens?.close(); home.lens = made } else made.close()
    return true
}

actual val meshSupported: Boolean = true

actual fun drawMesh(canvas: androidx.compose.ui.graphics.Canvas, pos: FloatArray, tex: FloatArray?, colors: IntArray, indices: ShortArray, picture: MeshPicture?, replace: Boolean) {
    val paint = org.jetbrains.skia.Paint()
    paint.color = -1
    paint.isAntiAlias = false
    if (replace) paint.blendMode = org.jetbrains.skia.BlendMode.SRC
    if (picture != null) paint.shader = picture.shader
    canvas.nativeCanvas.drawVertices(org.jetbrains.skia.VertexMode.TRIANGLES, pos, colors, tex ?: pos, indices, org.jetbrains.skia.BlendMode.MODULATE, paint)
    // (what has been recorded holds on to all it needs by itself)
    paint.close()
}

actual class MeshPicture actual constructor(bitmap: ImageBitmap) {
    private val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    internal val shader = image.makeShader(org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.SamplingMode.LINEAR)
    /** Its pixels aren't seen by the garbage collector: a video would fill the memory long before it came round. */
    actual fun close() { shader.close(); image.close() }
}

actual fun encodeJpeg(bitmap: ImageBitmap, quality: Int): ByteArray =
    Image.makeFromBitmap(bitmap.asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, quality)?.bytes ?: ByteArray(0)

actual fun freshFontResolver(): androidx.compose.ui.text.font.FontFamily.Resolver = androidx.compose.ui.text.font.createFontFamilyResolver()

/** Skia paints a layer's drawing list anew for every frame, with letters, outlines and what is behind glass kept from the last one: there is nothing to gain by a picture of it. */
actual fun androidx.compose.ui.Modifier.stillPicture(margin: Float, heavy: () -> Boolean, at: () -> Moved): androidx.compose.ui.Modifier = graphicsLayer {
    val m = at()
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
    scaleX = m.k; scaleY = m.k; translationX = m.x; translationY = m.y
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFadingBlur(
    bounds: androidx.compose.ui.geometry.Rect, radius: Float, levels: FloatArray, from: androidx.compose.ui.geometry.Offset, to: androidx.compose.ui.geometry.Offset, pixelScale: Float,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean = false

actual class PicturePress actual constructor(width: Int, height: Int) {
    private val picture = ImageBitmap(width, height)
    private val canvas = org.jetbrains.skia.Canvas(picture.asSkiaBitmap())
    actual fun draw(f: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap {
        canvas.restoreToCount(1); canvas.resetMatrix(); canvas.clear(0)
        f(canvas.asComposeCanvas())
        picture.asSkiaBitmap().notifyPixelsChanged()
        return picture
    }
    actual fun close() { canvas.close() }
}
