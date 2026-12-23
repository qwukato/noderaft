// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

/**
 * The shape of a glass layer, baked once per geometry: for every mask pixel
 * R = how deep inside the rim it is (0 at the edge, 255 past the bevel), G/B = the bend: which way and how far
 * what is behind is pulled (xy · 0.5 + 0.5, 1 = the full refraction, pointing inward).
 * Pixels are opaque ARGB; [px] world units per pixel; ([originX], [originY]) is pixel (0, 0) relative to the layer's top left.
 */
class GlassMask(val w: Int, val h: Int, val argb: IntArray, val px: Float, val originX: Float, val originY: Float) {
    /** The platform's own copy (bitmap / image), made on first use. */
    var native: Any? = null
}

/** Everything the glass shader needs for one layer. Coordinates are world units. */
class GlassSpec(
    /** The baked shape (any outline); null for a rounded rectangle, which [rrect] describes exactly. */
    val mask: GlassMask?,
    /** World position of mask pixel (0, 0) before rotation. */
    val maskX: Float,
    val maskY: Float,
    val centerX: Float,
    val centerY: Float,
    /** cos / sin of the layer's rotation. */
    val cos: Float,
    val sin: Float,
    /** Width of the bent rim. */
    val bevel: Float,
    /** Largest shift of what is seen through the rim. */
    val refraction: Float,
    /** 0..1 */
    val dispersion: Float,
    /** Unit vector toward the light. */
    val lightX: Float,
    val lightY: Float,
    /** 0..1 */
    val light: Float,
    /** Blur radius of what is behind (same units as background blur). */
    val frost: Float,
    /** Mask pixels per world unit, per axis (a mask stretched over a layer that is changing size). */
    val maskSX: Float = 1f / (mask?.px ?: 1f),
    val maskSY: Float = 1f / (mask?.px ?: 1f),
    /**
     * A rounded rectangle (capsule, circle): half width, half height, then the corner radii (top left, top right,
     * bottom right, bottom left). Drawn with [GLASS_RRECT_SHADER]: an exact edge, nothing baked.
     */
    val rrect: FloatArray? = null,
    /** Kyant0's chromatic aberration (0 = none, 1 = as in AndroidLiquidGlass). */
    val chromatic: Float = 0f,
    /** Saturation of what is seen through (AndroidLiquidGlass's vibrancy is 1.5). */
    val saturation: Float = 1f,
    /** Rim highlight: line strength (1 = default), line width (1 = default) and soft glow (1 = default). */
    val highlight: Float = 1f,
    val rimWidth: Float = 1f,
    val glow: Float = 1f,
    /**
     * Glass on a layer turned in 3D: screen (world units) → the layer's own plane from its centre, then the way back, each a
     * 3 × 3 homography row by row. The lens is worked out on the plane, so it leans, narrows and shines with the layer.
     */
    val plane: FloatArray? = null,
)

private const val PLANE_HEAD = """
uniform float3 toA;
uniform float3 toB;
uniform float3 toC;
uniform float3 backA;
uniform float3 backB;
uniform float3 backC;

float2 onPlane(float2 w) {
    float3 p = float3(w, 1.0);
    return float2(dot(toA, p), dot(toB, p)) / dot(toC, p);
}

float2 onScreen(float2 c) {
    float3 p = float3(c, 1.0);
    return float2(dot(backA, p), dot(backB, p)) / max(dot(backC, p), 0.02);
}
"""

private fun String.swap(what: String, with: String): String { check(contains(what)) { "glass shader: $what" }; return replace(what, with) }

/** [GLASS_RRECT_SHADER] on a plane turned in space. */
val GLASS_RRECT_PLANE_SHADER: String by lazy {
    GLASS_RRECT_SHADER.swap("uniform shader content;\n", "uniform shader content;\n" + PLANE_HEAD)
        .swap("float2 c = float2(dw.x * rot.x + dw.y * rot.y, -dw.x * rot.y + dw.y * rot.x);", "float2 c = onPlane(w);")
        .swap("float2 refracted = w + toWorld(d * grad);", "float2 refracted = onScreen(c + d * grad);")
        .swap("toWorld(d * grad * intensity)", "(onScreen(c + d * grad * intensity) - w)")
}

/** [GLASS_SHADER] on a plane turned in space. */
val GLASS_PLANE_SHADER: String by lazy {
    GLASS_SHADER.swap("uniform shader content;\n", "uniform shader content;\n" + PLANE_HEAD)
        .swap("float2 l = float2(d.x * rot.x + d.y * rot.y, -d.x * rot.y + d.y * rot.x) + center;", "float2 c0 = onPlane(w);\n    float2 l = c0 + center;")
        .swap("float2 v = float2(vl.x * rot.x - vl.y * rot.y, vl.x * rot.y + vl.y * rot.x);", "float2 v = vl;")
        .swap("float2 disp = v * refraction;", "float2 disp = onScreen(c0 + v * refraction) - w;")
}

/**
 * Liquid Glass of a rounded rectangle, ported from Kyant0/AndroidLiquidGlass (Copyright 2025 Kyant, Apache License 2.0,
 * http://www.apache.org/licenses/LICENSE-2.0): the rounded-rect SDF, its smoothed gradient, the circle-map lens, the
 * seven-sample chromatic aberration and the two-sided highlight — in world units, for a layer that may be rotated.
 * `coord * coordScale + coordOffset` turns the shader's own coordinates into world units.
 */
const val GLASS_RRECT_SHADER = """
uniform shader content;
uniform float coordScale;
uniform float2 coordOffset;
uniform float2 center;
uniform float2 rot;
uniform float2 halfSize;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float chromaticAberration;
uniform float saturation;
uniform float2 lightDir;
uniform float lightAmount;
uniform float highlight;
uniform float rimWidth;
uniform float glow;

float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 hs, float radius) {
    float2 cornerCoord = abs(coord) - (hs - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 hs, float radius) {
    float2 cornerCoord = abs(coord) - (hs - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 sampleAt(float2 w) {
    return content.eval((w - coordOffset) / coordScale);
}

float2 toWorld(float2 v) {
    return float2(v.x * rot.x - v.y * rot.y, v.x * rot.y + v.y * rot.x);
}

half4 main(float2 coord) {
    float2 w = coord * coordScale + coordOffset;
    float2 dw = w - center;
    float2 c = float2(dw.x * rot.x + dw.y * rot.y, -dw.x * rot.y + dw.y * rot.x);
    float radius = radiusAt(c, cornerRadii);
    float sd = sdRoundedRect(c, halfSize, radius);
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 g0 = gradSdRoundedRect(c, halfSize, gradRadius);
    half4 color;
    if (-sd >= refractionHeight || refractionAmount <= 0.0) {
        color = sampleAt(w);
    } else {
        float s = min(sd, 0.0);
        float d = circleMap(1.0 - -s / refractionHeight) * -refractionAmount;
        float2 grad = normalize(g0);
        float2 refracted = w + toWorld(d * grad);
        if (chromaticAberration > 0.001) {
            float intensity = chromaticAberration * ((c.x * c.y) / (halfSize.x * halfSize.y));
            float2 dispersed = toWorld(d * grad * intensity);
            color = half4(0.0);
            half4 red = sampleAt(refracted + dispersed);
            color.r += red.r / 3.5;
            color.a += red.a / 7.0;
            half4 orange = sampleAt(refracted + dispersed * (2.0 / 3.0));
            color.r += orange.r / 3.5;
            color.g += orange.g / 7.0;
            color.a += orange.a / 7.0;
            half4 yellow = sampleAt(refracted + dispersed * (1.0 / 3.0));
            color.r += yellow.r / 3.5;
            color.g += yellow.g / 3.5;
            color.a += yellow.a / 7.0;
            half4 green = sampleAt(refracted);
            color.g += green.g / 3.5;
            color.a += green.a / 7.0;
            half4 cyan = sampleAt(refracted - dispersed * (1.0 / 3.0));
            color.g += cyan.g / 3.5;
            color.b += cyan.b / 3.0;
            color.a += cyan.a / 7.0;
            half4 blue = sampleAt(refracted - dispersed * (2.0 / 3.0));
            color.b += blue.b / 3.0;
            color.a += blue.a / 7.0;
            half4 purple = sampleAt(refracted - dispersed);
            color.r += purple.r / 7.0;
            color.b += purple.b / 3.0;
            color.a += purple.a / 7.0;
        } else {
            color = sampleAt(refracted);
        }
    }
    // Vibrancy (a saturation matrix with Rec. 709 luma, as AndroidLiquidGlass's colour controls)
    if (saturation != 1.0) {
        half luma = dot(color.rgb, half3(0.213, 0.715, 0.072));
        color.rgb = clamp(mix(half3(luma), color.rgb, half(saturation)), half3(0.0), half3(color.a));
    }
    // Highlight.Default: a half-point line inside the edge, white at 50 %, lit by |grad · light|, added (Plus)
    float rw = 0.5 * rimWidth;
    float cover = 1.0 - smoothstep(rw - 0.25, rw + 0.25, -sd);
    // The soft glow inside the rim, added on top of the default look when it is turned up
    float soft = exp(-max(-sd, 0.0) / (refractionHeight * 0.3 + 1.0));
    float h = lightAmount * abs(dot(g0, lightDir)) * (0.5 * highlight * cover + 0.25 * max(glow - 1.0, 0.0) * soft);
    return half4(min(color.rgb + half3(h), half3(1.0)), min(color.a + h, 1.0));
}
"""

/**
 * Liquid Glass, after Figma's Glass effect (and Kyant0/AndroidLiquidGlass's lens): the rim works like a lens and bends
 * what is behind inward, splitting colours a little; light catches the rim on the side facing it and, softer, opposite.
 * Valid AGSL and SkSL. `coord * coordScale + coordOffset` turns the shader's own coordinates into world units.
 */
const val GLASS_SHADER = """
uniform shader content;
uniform shader mask;
uniform float coordScale;
uniform float2 coordOffset;
uniform float2 center;
uniform float2 rot;
uniform float2 maskOrigin;
uniform float2 maskScale;
uniform float bevel;
uniform float refraction;
uniform float dispersion;
uniform float2 lightDir;
uniform float lightAmount;
uniform float highlight;
uniform float rimWidth;
uniform float glow;

half4 sampleAt(float2 w) {
    return content.eval((w - coordOffset) / coordScale);
}

half4 main(float2 coord) {
    float2 w = coord * coordScale + coordOffset;
    float2 d = w - center;
    float2 l = float2(d.x * rot.x + d.y * rot.y, -d.x * rot.y + d.y * rot.x) + center;
    half4 m = mask.eval((l - maskOrigin) * maskScale);
    float t = m.r;
    // The bend, baked per pixel: inward, smooth across the middle of any shape
    float2 vl = float2(m.g, m.b) * 2.0 - 1.0;
    float2 v = float2(vl.x * rot.x - vl.y * rot.y, vl.x * rot.y + vl.y * rot.x);
    float2 disp = v * refraction;
    half4 c;
    if (dispersion > 0.001) {
        float2 k = disp * (0.5 * dispersion);
        // A rainbow fringe, never a smear: the split stays within a few pixels
        float kl = length(k);
        if (kl > 8.0 * dispersion) k = k * (8.0 * dispersion / kl);
        half4 s0 = sampleAt(w + disp - k);
        half4 s1 = sampleAt(w + disp - k * 0.5);
        half4 s2 = sampleAt(w + disp);
        half4 s3 = sampleAt(w + disp + k * 0.5);
        half4 s4 = sampleAt(w + disp + k);
        c = half4(
            s2.r * 0.25 + s3.r * 0.35 + s4.r * 0.40,
            s1.g * 0.30 + s2.g * 0.40 + s3.g * 0.30,
            s0.b * 0.40 + s1.b * 0.35 + s2.b * 0.25,
            (s0.a + s1.a + s2.a + s3.a + s4.a) * 0.2
        );
    } else {
        c = sampleAt(w + disp);
    }
    // Liquid Glass brightens and saturates what it shows a little (vibrancy)
    half luma = dot(c.rgb, half3(0.299, 0.587, 0.114));
    c.rgb = clamp(mix(half3(luma), c.rgb, half(1.18)) + half(0.025) * c.a, half3(0.0), half3(c.a));
    // Light on the rim: a crisp line all round, brightest facing the light, a softer echo opposite
    float vlen = length(v);
    float2 n = vlen > 0.02 ? -v / vlen : float2(0.0);
    float k2 = dot(n, lightDir);
    float facing = 0.28 + 0.72 * pow(max(k2, 0.0), 1.4) + 0.45 * pow(max(-k2, 0.0), 1.4);
    float dist = t * bevel;
    float line = exp(-dist / (0.85 * rimWidth));
    float soft = exp(-dist / (min(bevel, 16.0) * 0.28 + 0.5));
    float h = clamp(lightAmount * facing * (line * 0.75 * highlight + soft * 0.16 * glow), 0.0, 1.0);
    return half4(c.rgb * (1.0 - h) + h, c.a * (1.0 - h) + h);
}
"""
