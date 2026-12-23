// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathIterator
import androidx.compose.ui.graphics.PathSegment
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos

/** One piece of a path; [points] starts with the point the piece starts from, as in [PathSegment]. */
class PathPiece(val type: PathSegment.Type, val points: FloatArray)

/**
 * The path piece by piece, without conics: circles and round corners come as cubic curves. (Compose offers to hand
 * conics over as quadratics, but where it draws with Skia it doesn't convert them, and a circle comes out as a soft square.)
 */
fun Path.pieces(): Iterator<PathPiece> {
    val src = iterator(PathIterator.ConicEvaluation.AsConic, 0.1f)
    return object : Iterator<PathPiece> {
        override fun hasNext() = src.hasNext()
        override fun next(): PathPiece {
            val s = src.next()
            val q = s.points
            // (with Skia a conic calls itself quadratic, and only its weight tells)
            val conic = s.type == PathSegment.Type.Conic || s.type == PathSegment.Type.Quadratic && s.weight > 0f
            if (!conic) return PathPiece(s.type, q)
            // An arc's weight is the cosine of half its turn; a platform that loses it gives 1
            val lost = s.weight <= 0f || abs(s.weight - 1f) < 0.001f
            var turn = abs(atan2(q[5] - q[3], q[4] - q[2]) - atan2(q[3] - q[1], q[2] - q[0]))
            if (turn > PI.toFloat()) turn = 2f * PI.toFloat() - turn
            val w = if (lost) cos(turn / 2f) else s.weight
            val k = 4f / 3f * w / (1f + w)
            return PathPiece(PathSegment.Type.Cubic, floatArrayOf(
                q[0], q[1], q[0] + (q[2] - q[0]) * k, q[1] + (q[3] - q[1]) * k,
                q[4] + (q[2] - q[4]) * k, q[5] + (q[3] - q[5]) * k, q[4], q[5],
            ))
        }
    }
}
