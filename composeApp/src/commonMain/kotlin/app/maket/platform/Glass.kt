package app.maket.platform

/**
 * The shape of a glass layer, baked once per geometry: for every mask pixel
 * R = how deep inside the rim it is (0 at the edge, 255 past the bevel), G/B = the outward normal (xy · 0.5 + 0.5).
 * Pixels are opaque ARGB; [px] world units per pixel; ([originX], [originY]) is pixel (0, 0) relative to the layer's top left.
 */
class GlassMask(val w: Int, val h: Int, val argb: IntArray, val px: Float, val originX: Float, val originY: Float) {
    /** The platform's own copy (bitmap / image), made on first use. */
    var native: Any? = null
}

/** Everything the glass shader needs for one layer. Coordinates are world units. */
class GlassSpec(
    val mask: GlassMask,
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
)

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
uniform float maskScale;
uniform float bevel;
uniform float refraction;
uniform float dispersion;
uniform float2 lightDir;
uniform float lightAmount;

half4 sampleAt(float2 w) {
    return content.eval((w - coordOffset) / coordScale);
}

half4 main(float2 coord) {
    float2 w = coord * coordScale + coordOffset;
    float2 d = w - center;
    float2 l = float2(d.x * rot.x + d.y * rot.y, -d.x * rot.y + d.y * rot.x) + center;
    half4 m = mask.eval((l - maskOrigin) * maskScale);
    float t = m.r;
    float2 nl = float2(m.g, m.b) * 2.0 - 1.0;
    float2 n = float2(nl.x * rot.x - nl.y * rot.y, nl.x * rot.y + nl.y * rot.x);
    float e = 1.0 - t;
    float bend = 1.0 - sqrt(max(0.0, 1.0 - e * e));
    float2 disp = -n * (refraction * bend);
    half4 c;
    if (dispersion > 0.001) {
        // Colours split along the bend, at most ~12 px apart even through a strong lens
        float dl = length(disp);
        float2 k = disp * (dispersion * min(0.45, 12.0 / max(dl, 0.001)));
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
    float dist = t * bevel;
    float nlen = length(n);
    float k2 = nlen > 0.001 ? dot(n / nlen, lightDir) : 0.0;
    float facing = pow(max(k2, 0.0), 1.6) + 0.55 * pow(max(-k2, 0.0), 1.6);
    float edge = exp(-dist / 1.1) * 0.85 + exp(-dist / (bevel * 0.35 + 0.5)) * 0.35;
    float h = clamp(lightAmount * min(nlen, 1.0) * (facing * edge + bend * 0.08), 0.0, 1.0);
    return half4(c.rgb * (1.0 - h) + h, c.a * (1.0 - h) + h);
}
"""
