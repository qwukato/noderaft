package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.Node
import app.maket.model.NodeType
import kotlin.math.PI

/*
 * Motion that runs on its own in Play mode, as in a real app: M3 Expressive loading indicators turn
 * while their shape morphs from one to the next, and wavy progress indicators' waves travel.
 */

/** Whether anything on [nodes] moves by itself (so Play mode keeps a clock running). */
fun hasLiveMotion(nodes: List<Node>): Boolean = nodes.any { it.visible && (it.libKey == "p-loading" || (it.libKey == "p-progress" && wavyProgress(it))) }

private fun wavyProgress(n: Node): Boolean = ((ParamProgress.defaults + n.libProps)["wavy"]) == "true"

/** The shapes a loading indicator morphs through: sides and how deep the points go (1 = round). */
private val MORPH = listOf(
    10 to 0.72f, // soft burst
    9 to 0.80f, // cookie
    5 to 0.81f, // pentagon (a 5-point star whose inner points sit on the edges)
    8 to 0.84f, // sunny
    4 to 0.70f, // four-leaf
    7 to 0.82f, // cookie 7
)

/** Seconds per shape: it eases out of one, through round, into the next. */
private const val SHAPE_TIME = 0.65f

/** [nodes] at [clock] seconds: loading shapes turned and morphed, waves moved along. */
fun liveMotion(nodes: List<Node>, clock: Float): List<Node> {
    val loaders = nodes.filter { it.visible && it.libKey == "p-loading" }.map { it.id }.toSet()
    val waves = nodes.filter { it.visible && it.libKey == "p-progress" && wavyProgress(it) }
    if (loaders.isEmpty() && waves.isEmpty()) return nodes
    // New wave geometry for each wavy indicator, built at the current phase
    val waveGeo = HashMap<String, Node>()
    val phase = (clock * 2f * PI.toFloat() * 0.9f) % (2f * PI.toFloat())
    for (r in waves) {
        val built = ParamProgress.build(Offset(r.x, r.y), r.libProps + ("_phase" to phase.toString()))
        val ind = built.firstOrNull { it.name == "Indicator" } ?: continue
        val cur = nodes.firstOrNull { it.parentId == r.id && it.name == "Indicator" } ?: continue
        waveGeo[cur.id] = ind
    }
    // Morph: which shape, and how far through the round-in-between it is
    val seg = (clock / SHAPE_TIME).toInt()
    val f = (clock / SHAPE_TIME) - seg
    val a = MORPH[seg % MORPH.size]
    val b = MORPH[(seg + 1) % MORPH.size]
    val ease = { x: Float -> x * x * (3f - 2f * x) }
    // First half: swell from shape a to round; second half: settle from round into shape b
    val (sides, ratio) = if (f < 0.5f) a.first to (a.second + (0.97f - a.second) * ease(f * 2f))
    else b.first to (0.97f + (b.second - 0.97f) * ease((f - 0.5f) * 2f))
    return nodes.map { n ->
        when {
            n.parentId in loaders && n.name == "Shape" -> {
                val d = minOf(n.w, n.h).let { if (n.type == NodeType.RECT) maxOf(n.w, n.h) else it }
                val cx = n.x + n.w / 2f
                val cy = n.y + n.h / 2f
                n.copy(
                    type = NodeType.STAR, x = cx - d / 2f, y = cy - d / 2f, w = d, h = d,
                    sides = sides, innerRatio = ratio, cornerRadius = d * 0.09f, innerCorner = d * 0.07f,
                    rotation = (clock * 220f) % 360f,
                )
            }
            n.id in waveGeo -> {
                // Built at the indicator's own position, so its geometry drops straight in
                val g = waveGeo.getValue(n.id)
                n.copy(x = g.x, y = g.y, w = g.w, h = g.h, points = g.points)
            }
            else -> n
        }
    }
}
