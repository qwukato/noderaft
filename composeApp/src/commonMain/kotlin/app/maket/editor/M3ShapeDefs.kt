// SPDX-License-Identifier: GPL-3.0-only AND Apache-2.0
// Modifications Copyright (C) 2026 qwukato and the Noderaft contributors (GPL-3.0-only).
// Based on androidx.compose.material3 MaterialShapes, Copyright The Android Open Source Project (Apache-2.0).
/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * The shape definitions below are taken from androidx.compose.material3.MaterialShapes (material3 1.5.0),
 * the source of the Material 3 Expressive shape set.
 */
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon

import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The Material 3 Expressive shapes exactly as Google defines them (androidx MaterialShapes). */
object M3ShapeDefs {
        private val cornerRound15 = CornerRounding(radius = .15f)
        private val cornerRound20 = CornerRounding(radius = .2f)
        private val cornerRound30 = CornerRounding(radius = .3f)
        private val cornerRound50 = CornerRounding(radius = .5f)
        private val cornerRound100 = CornerRounding(radius = 1f)

        private val rotateNeg45 = Matrix().apply { rotateZ(-45f) }
        private val rotateNeg90 = Matrix().apply { rotateZ(-90f) }
        private val rotateNeg135 = Matrix().apply { rotateZ(-135f) }

    private fun RoundedPolygon.transformed(matrix: Matrix): RoundedPolygon = transformed { x, y ->
        val p = matrix.map(Offset(x, y))
        androidx.collection.FloatFloatPair(p.x, p.y)
    }

        fun circle(numVertices: Int = 10): RoundedPolygon {
            return RoundedPolygon.circle(numVertices = numVertices)
        }

        fun square(): RoundedPolygon {
            return RoundedPolygon.rectangle(width = 1f, height = 1f, rounding = cornerRound30)
        }

        fun slanted(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.926f, 0.970f), CornerRounding(0.189f, 0.811f)),
                    PointNRound(Offset(-0.021f, 0.967f), CornerRounding(0.187f, 0.057f)),
                ),
                2,
            )
        }

        fun arch(): RoundedPolygon {
            return RoundedPolygon(
                    numVertices = 4,
                    perVertexRounding =
                        listOf(cornerRound100, cornerRound100, cornerRound20, cornerRound20),
                )
                .transformed(rotateNeg135)
        }

        fun fan(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(1.004f, 1.000f), CornerRounding(0.148f, 0.417f)),
                    PointNRound(Offset(0.000f, 1.000f), CornerRounding(0.151f)),
                    PointNRound(Offset(0.000f, -0.003f), CornerRounding(0.148f)),
                    PointNRound(Offset(0.978f, 0.020f), CornerRounding(0.803f)),
                ),
                1,
            )
        }

        fun arrow(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 0.892f), CornerRounding(0.313f)),
                    PointNRound(Offset(-0.216f, 1.050f), CornerRounding(0.207f)),
                    PointNRound(Offset(0.499f, -0.160f), CornerRounding(0.215f, 1.000f)),
                    PointNRound(Offset(1.225f, 1.060f), CornerRounding(0.211f)),
                ),
                1,
            )
        }

        fun semiCircle(): RoundedPolygon {
            return RoundedPolygon.rectangle(
                width = 1.6f,
                height = 1f,
                perVertexRounding =
                    listOf(cornerRound20, cornerRound20, cornerRound100, cornerRound100),
            )
        }

        fun oval(): RoundedPolygon {
            val m = Matrix().apply { scale(1f, 0.64f) }
            return RoundedPolygon.circle().transformed(m).transformed(rotateNeg45)
        }

        fun pill(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.961f, 0.039f), CornerRounding(0.426f)),
                    PointNRound(Offset(1.001f, 0.428f)),
                    PointNRound(Offset(1.000f, 0.609f), CornerRounding(1.000f)),
                ),
                reps = 2,
                mirroring = true,
            )
        }

        fun triangle(): RoundedPolygon {
            return RoundedPolygon(numVertices = 3, rounding = cornerRound20)
                .transformed(rotateNeg90)
        }

        fun diamond(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 1.096f), CornerRounding(0.151f, 0.524f)),
                    PointNRound(Offset(0.040f, 0.500f), CornerRounding(0.159f)),
                ),
                2,
            )
        }

        fun clamShell(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.171f, 0.841f), CornerRounding(0.159f)),
                    PointNRound(Offset(-0.020f, 0.500f), CornerRounding(0.140f)),
                    PointNRound(Offset(0.170f, 0.159f), CornerRounding(0.159f)),
                ),
                2,
            )
        }

        fun pentagon(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, -0.009f), CornerRounding(0.172f)),
                    PointNRound(Offset(1.030f, 0.365f), CornerRounding(0.164f)),
                    PointNRound(Offset(0.828f, 0.970f), CornerRounding(0.169f)),
                ),
                reps = 1,
                mirroring = true,
            )
        }

        fun gem(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.499f, 1.023f), CornerRounding(0.241f, 0.778f)),
                    PointNRound(Offset(-0.005f, 0.792f), CornerRounding(0.208f)),
                    PointNRound(Offset(0.073f, 0.258f), CornerRounding(0.228f)),
                    PointNRound(Offset(0.433f, -0.000f), CornerRounding(0.491f)),
                ),
                1,
                mirroring = true,
            )
        }

        fun sunny(): RoundedPolygon {
            return RoundedPolygon.star(
                numVerticesPerRadius = 8,
                innerRadius = .8f,
                rounding = cornerRound15,
            )
        }

        fun verySunny(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 1.080f), CornerRounding(0.085f)),
                    PointNRound(Offset(0.358f, 0.843f), CornerRounding(0.085f)),
                ),
                8,
            )
        }

        fun cookie4(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(1.237f, 1.236f), CornerRounding(0.258f)),
                    PointNRound(Offset(0.500f, 0.918f), CornerRounding(0.233f)),
                ),
                4,
            )
        }

        fun cookie6(): RoundedPolygon {
            // 6-point cookie
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.723f, 0.884f), CornerRounding(0.394f)),
                    PointNRound(Offset(0.500f, 1.099f), CornerRounding(0.398f)),
                ),
                6,
            )
        }

        fun cookie7(): RoundedPolygon {
            // 7-point cookie
            return RoundedPolygon.star(
                    numVerticesPerRadius = 7,
                    innerRadius = .75f,
                    rounding = cornerRound50,
                )
                .transformed(rotateNeg90)
        }

        fun cookie9(): RoundedPolygon {
            return RoundedPolygon.star(
                    numVerticesPerRadius = 9,
                    innerRadius = .8f,
                    rounding = cornerRound50,
                )
                .transformed(rotateNeg90)
        }

        fun cookie12(): RoundedPolygon {
            return RoundedPolygon.star(
                    numVerticesPerRadius = 12,
                    innerRadius = .8f,
                    rounding = cornerRound50,
                )
                .transformed(rotateNeg90)
        }

        fun ghostish(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 0f), CornerRounding(1.000f)),
                    PointNRound(Offset(1f, 0f), CornerRounding(1.000f)),
                    PointNRound(Offset(1f, 1.140f), CornerRounding(0.254f, 0.106f)),
                    PointNRound(Offset(0.575f, 0.906f), CornerRounding(0.253f)),
                ),
                reps = 1,
                mirroring = true,
            )
        }

        fun clover4(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 0.074f)),
                    PointNRound(Offset(0.725f, -0.099f), CornerRounding(0.476f)),
                ),
                reps = 4,
                mirroring = true,
            )
        }

        fun clover8(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 0.036f)),
                    PointNRound(Offset(0.758f, -0.101f), CornerRounding(0.209f)),
                ),
                reps = 8,
            )
        }

        fun burst(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, -0.006f), CornerRounding(0.006f)),
                    PointNRound(Offset(0.592f, 0.158f), CornerRounding(0.006f)),
                ),
                reps = 12,
            )
        }

        fun softBurst(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.193f, 0.277f), CornerRounding(0.053f)),
                    PointNRound(Offset(0.176f, 0.055f), CornerRounding(0.053f)),
                ),
                reps = 10,
            )
        }

        fun boom(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.457f, 0.296f), CornerRounding(0.007f)),
                    PointNRound(Offset(0.500f, -0.051f), CornerRounding(0.007f)),
                ),
                reps = 15,
            )
        }

        fun softBoom(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.733f, 0.454f)),
                    PointNRound(Offset(0.839f, 0.437f), CornerRounding(0.532f)),
                    PointNRound(Offset(0.949f, 0.449f), CornerRounding(0.439f, 1.000f)),
                    PointNRound(Offset(0.998f, 0.478f), CornerRounding(0.174f)),
                ),
                reps = 16,
                mirroring = true,
            )
        }

        fun flower(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.370f, 0.187f)),
                    PointNRound(Offset(0.416f, 0.049f), CornerRounding(0.381f)),
                    PointNRound(Offset(0.479f, 0.001f), CornerRounding(0.095f)),
                ),
                reps = 8,
                mirroring = true,
            )
        }

        fun puffy(): RoundedPolygon {
            val m = Matrix().apply { scale(1f, 0.742f) }
            return customPolygon(
                    listOf(
                        PointNRound(Offset(0.500f, 0.053f)),
                        PointNRound(Offset(0.545f, -0.040f), CornerRounding(0.405f)),
                        PointNRound(Offset(0.670f, -0.035f), CornerRounding(0.426f)),
                        PointNRound(Offset(0.717f, 0.066f), CornerRounding(0.574f)),
                        PointNRound(Offset(0.722f, 0.128f)),
                        PointNRound(Offset(0.777f, 0.002f), CornerRounding(0.360f)),
                        PointNRound(Offset(0.914f, 0.149f), CornerRounding(0.660f)),
                        PointNRound(Offset(0.926f, 0.289f), CornerRounding(0.660f)),
                        PointNRound(Offset(0.881f, 0.346f)),
                        PointNRound(Offset(0.940f, 0.344f), CornerRounding(0.126f)),
                        PointNRound(Offset(1.003f, 0.437f), CornerRounding(0.255f)),
                    ),
                    reps = 2,
                    mirroring = true,
                )
                .transformed(m)
        }

        fun puffyDiamond(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.870f, 0.130f), CornerRounding(0.146f)),
                    PointNRound(Offset(0.818f, 0.357f)),
                    PointNRound(Offset(1.000f, 0.332f), CornerRounding(0.853f)),
                ),
                reps = 4,
                mirroring = true,
            )
        }

        @Suppress("ListIterator", "PrimitiveInCollection")
        fun pixelCircle(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 0.000f)),
                    PointNRound(Offset(0.704f, 0.000f)),
                    PointNRound(Offset(0.704f, 0.065f)),
                    PointNRound(Offset(0.843f, 0.065f)),
                    PointNRound(Offset(0.843f, 0.148f)),
                    PointNRound(Offset(0.926f, 0.148f)),
                    PointNRound(Offset(0.926f, 0.296f)),
                    PointNRound(Offset(1.000f, 0.296f)),
                ),
                reps = 2,
                mirroring = true,
            )
        }

        @Suppress("ListIterator", "PrimitiveInCollection")
        fun pixelTriangle(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.110f, 0.500f)),
                    PointNRound(Offset(0.113f, 0.000f)),
                    PointNRound(Offset(0.287f, 0.000f)),
                    PointNRound(Offset(0.287f, 0.087f)),
                    PointNRound(Offset(0.421f, 0.087f)),
                    PointNRound(Offset(0.421f, 0.170f)),
                    PointNRound(Offset(0.560f, 0.170f)),
                    PointNRound(Offset(0.560f, 0.265f)),
                    PointNRound(Offset(0.674f, 0.265f)),
                    PointNRound(Offset(0.675f, 0.344f)),
                    PointNRound(Offset(0.789f, 0.344f)),
                    PointNRound(Offset(0.789f, 0.439f)),
                    PointNRound(Offset(0.888f, 0.439f)),
                ),
                reps = 1,
                mirroring = true,
            )
        }

        fun bun(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.796f, 0.500f)),
                    PointNRound(Offset(0.853f, 0.518f), CornerRounding(1f)),
                    PointNRound(Offset(0.992f, 0.631f), CornerRounding(1f)),
                    PointNRound(Offset(0.968f, 1.000f), CornerRounding(1f)),
                ),
                reps = 2,
                mirroring = true,
            )
        }

        fun heart(): RoundedPolygon {
            return customPolygon(
                listOf(
                    PointNRound(Offset(0.500f, 0.268f), CornerRounding(0.016f)),
                    PointNRound(Offset(0.792f, -0.066f), CornerRounding(0.958f)),
                    PointNRound(Offset(1.064f, 0.276f), CornerRounding(1.000f)),
                    PointNRound(Offset(0.501f, 0.946f), CornerRounding(0.129f)),
                ),
                reps = 1,
                mirroring = true,
            )
        }

        private data class PointNRound(
            val o: Offset,
            val r: CornerRounding = CornerRounding.Unrounded,
        )

        @Suppress("PrimitiveInCollection")
        private fun doRepeat(
            points: List<PointNRound>,
            reps: Int,
            center: Offset,
            mirroring: Boolean,
        ) =
            if (mirroring) {
                buildList {
                    val angles = points.map { (it.o - center).angleDegrees() }
                    val distances = points.map { (it.o - center).getDistance() }
                    val actualReps = reps * 2
                    val sectionAngle = 360f / actualReps
                    repeat(actualReps) {
                        points.indices.forEach { index ->
                            val i = if (it % 2 == 0) index else points.lastIndex - index
                            if (i > 0 || it % 2 == 0) {
                                val a =
                                    (sectionAngle * it +
                                            if (it % 2 == 0) angles[i]
                                            else sectionAngle - angles[i] + 2 * angles[0])
                                        .toRadians()
                                val finalPoint = Offset(cos(a), sin(a)) * distances[i] + center
                                add(PointNRound(finalPoint, points[i].r))
                            }
                        }
                    }
                }
            } else {
                points.size.let { np ->
                    (0 until np * reps).map {
                        val point = points[it % np].o.rotateDegrees((it / np) * 360f / reps, center)
                        PointNRound(point, points[it % np].r)
                    }
                }
            }

        private fun Offset.rotateDegrees(angle: Float, center: Offset = Offset.Zero) =
            (angle.toRadians()).let { a ->
                val off = this - center
                Offset(off.x * cos(a) - off.y * sin(a), off.x * sin(a) + off.y * cos(a)) + center
            }

        private fun Float.toRadians(): Float {
            return this / 360f * 2 * PI.toFloat()
        }

        private fun Offset.angleDegrees() = atan2(y, x) * 180f / PI.toFloat()

        private fun customPolygon(
            pnr: List<PointNRound>,
            reps: Int,
            center: Offset = Offset(0.5f, 0.5f),
            mirroring: Boolean = false,
        ): RoundedPolygon {
            val actualPoints = doRepeat(pnr, reps, center, mirroring)
            return RoundedPolygon(
                vertices =
                    FloatArray(actualPoints.size * 2) { ix ->
                        actualPoints[ix / 2].o.let { if (ix % 2 == 0) it.x else it.y }
                    },
                perVertexRounding = buildList { for (p in actualPoints) add(p.r) },
                centerX = center.x,
                centerY = center.y,
            )
        }
}

/** The polygon as a path in its (normalized) 0..1 box. */
fun RoundedPolygon.toUnitPath(): Path {
    val path = Path()
    val cs = cubics
    if (cs.isEmpty()) return path
    path.moveTo(cs[0].anchor0X, cs[0].anchor0Y)
    for (c in cs) path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    path.close()
    return path
}
