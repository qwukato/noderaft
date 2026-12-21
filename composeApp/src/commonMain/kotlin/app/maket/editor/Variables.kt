// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.ColorVar
import app.maket.model.VarMode
import app.maket.model.newId
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr

// Figma's colour variables: named colours with a value per mode (Light / Dark…). Fills and strokes bound to one
// follow it; a frame set to a mode switches everything inside it.

private fun EditorState.modesOrDefault(): List<VarMode> =
    document.varModes.ifEmpty { listOf(VarMode(newId(), tr("Light", "Светлая")), VarMode(newId(), tr("Dark", "Тёмная"))) }

/** A new variable with [color] in every mode; returns its id. */
fun EditorState.addColorVar(color: Long, name: String? = null): String {
    val modes = modesOrDefault()
    var base = name ?: tr("Color", "Цвет")
    var i = document.colorVars.size + 1
    var nm = if (name != null) base else "$base $i"
    while (document.colorVars.any { it.name == nm }) nm = "$base ${++i}"
    val v = ColorVar(newId(), nm, modes.associate { it.id to color })
    commitDocument(document.copy(varModes = modes, colorVars = document.colorVars + v))
    Haptics.play(Haptic.CONFIRM)
    return v.id
}

fun EditorState.setVarValue(varId: String, modeId: String, color: Long) =
    commitDocument(document.copy(colorVars = document.colorVars.map { if (it.id == varId) it.copy(values = it.values + (modeId to color)) else it }), "var-$varId-$modeId")

fun EditorState.renameVar(varId: String, name: String) {
    if (name.isBlank()) return
    commitDocument(document.copy(colorVars = document.colorVars.map { if (it.id == varId) it.copy(name = name.trim()) else it }), "var-name-$varId")
}

/** Removes a variable; layers bound to it keep their colour, unbound. */
fun EditorState.deleteVar(varId: String) {
    val doc = document
    commitDocument(doc.copy(
        colorVars = doc.colorVars.filterNot { it.id == varId },
        pages = doc.pages.map { p ->
            p.copy(nodes = p.nodes.map { n ->
                if (n.fills.none { it.varId == varId } && n.strokes.none { it.varId == varId }) n
                else n.copy(fills = n.fills.map { if (it.varId == varId) it.copy(varId = null) else it }, strokes = n.strokes.map { if (it.varId == varId) it.copy(varId = null) else it })
            })
        },
    ))
}

/** A new mode, starting with the first mode's values. */
fun EditorState.addVarMode() {
    val modes = modesOrDefault()
    val m = VarMode(newId(), tr("Mode", "Режим") + " ${modes.size + 1}")
    commitDocument(document.copy(varModes = modes + m, colorVars = document.colorVars.map { v -> v.copy(values = v.values + (m.id to (v.values[modes.first().id] ?: 0xFF000000))) }))
}

fun EditorState.renameVarMode(modeId: String, name: String) {
    if (name.isBlank()) return
    commitDocument(document.copy(varModes = document.varModes.map { if (it.id == modeId) it.copy(name = name.trim()) else it }), "mode-name-$modeId")
}

/** Removes a mode (never the last); frames set to it fall back to the default. */
fun EditorState.deleteVarMode(modeId: String) {
    if (document.varModes.size <= 1) return
    val doc = document
    commitDocument(doc.copy(
        varModes = doc.varModes.filterNot { it.id == modeId },
        colorVars = doc.colorVars.map { it.copy(values = it.values - modeId) },
        pages = doc.pages.map { p -> p.copy(nodes = p.nodes.map { if (it.varMode == modeId) it.copy(varMode = null) else it }) },
    ))
}

/** Binds fill [index] of the selection to variable [varId] (null = unbind, keeping the colour). */
fun EditorState.bindFillVar(index: Int, varId: String?) {
    val v = document.colorVars.firstOrNull { it.id == varId }
    val first = document.varModes.firstOrNull()?.id
    updateSelected { n ->
        n.copy(fills = n.fills.mapIndexed { i, f -> if (i == index) f.copy(varId = varId, color = v?.values?.get(first) ?: f.color) else f })
    }
    Haptics.play(Haptic.TICK)
}

fun EditorState.bindStrokeVar(index: Int, varId: String?) {
    val v = document.colorVars.firstOrNull { it.id == varId }
    val first = document.varModes.firstOrNull()?.id
    updateSelected { n ->
        n.copy(strokes = n.strokes.mapIndexed { i, s -> if (i == index) s.copy(varId = varId, color = v?.values?.get(first) ?: s.color) else s })
    }
    Haptics.play(Haptic.TICK)
}

/** Sets the variable mode of frame [id] (null = from the frame around it). */
fun EditorState.setFrameMode(id: String, modeId: String?) {
    updateNode(id) { it.copy(varMode = modeId) }
    Haptics.play(Haptic.TICK)
}
