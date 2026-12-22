// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

/*
 * Every device the app knows, once: its screen in points, how round it is, what is cut out of it and how thick the
 * border around it is. Frame sizes, the device in Play mode and the mockups are all made from this list.
 */

enum class DeviceKind { IPHONE, ANDROID, TABLET, COMPUTER, WATCH }

/** What is missing from a screen. Sizes and places are in points of that screen. */
sealed interface Cut {
    data object None : Cut
    /** A black pill [top] below the edge, in the middle. */
    data class Pill(val w: Float, val h: Float, val top: Float) : Cut
    /** A round camera with its centre at [x] of the width and [y] points from the top. */
    data class Hole(val d: Float, val y: Float, val x: Float = 0.5f) : Cut
    /** A notch hanging from the top edge, rounded at its lower corners. */
    data class Notch(val w: Float, val h: Float, val r: Float) : Cut
    /** The camera sits in the border: above the screen, or beside it (tablets held sideways). */
    data class Border(val side: Boolean) : Cut
}

/** Where a folding screen bends. */
enum class Fold { NONE, ACROSS, ALONG }

class DeviceSpec(
    /** Kept in files (a page's prototype device): never rename. */
    val id: String,
    val name: String,
    val w: Float,
    val h: Float,
    val kind: DeviceKind,
    /** Screen corners, clockwise from the top left. */
    val radii: List<Float>,
    /** The dark border and the body's own edge around it. */
    val black: Float,
    val metal: Float = 5f,
    val cut: Cut = Cut.None,
    val fold: Fold = Fold.NONE,
    /** Bars above and below the screen (a phone with a round button). */
    val bars: Float = 0f,
) {
    constructor(id: String, name: String, w: Float, h: Float, kind: DeviceKind, radius: Float, black: Float, metal: Float = 5f, cut: Cut = Cut.None, fold: Fold = Fold.NONE, bars: Float = 0f) :
        this(id, name, w, h, kind, List(4) { radius }, black, metal, cut, fold, bars)

    val en: String get() = name
    val ru: String get() = name
    val phone: Boolean get() = kind == DeviceKind.IPHONE || kind == DeviceKind.ANDROID || kind == DeviceKind.WATCH
    /** Everything around the screen on each side. */
    val border: Float get() = black + metal
    /** The same as a share of the screen's width. */
    val bezel: Float get() = border / w
    /** Above and below the screen, as a share of its width. */
    val bezelY: Float get() = (border + bars) / w
    /** The largest corner, as a share of the screen's width. */
    val corner: Float get() = radii.max() / w
    /** iOS eases its corners into the sides. */
    val smooth: Float get() = if (kind == DeviceKind.IPHONE || kind == DeviceKind.WATCH) 0.6f else 0f

    companion object {
        const val AUTO = "auto"
        val entries: List<DeviceSpec> get() = Devices
        val WATCH: DeviceSpec by lazy { Devices.first { it.kind == DeviceKind.WATCH } }
        fun of(id: String): DeviceSpec? = Devices.firstOrNull { it.id == id }
        fun named(name: String): DeviceSpec? = Devices.firstOrNull { it.name == name }
        /** The device whose screen is [w] × [h] (a point or two either way), if any; one called [name] first. */
        fun matching(w: Float, h: Float, name: String = ""): DeviceSpec? {
            val same = Devices.filter { kotlin.math.abs(it.w - w) <= 2f && kotlin.math.abs(it.h - h) <= 2f }
            return same.firstOrNull { it.name == name } ?: same.firstOrNull()
        }
    }
}

/** Devices for Play mode (Figma's prototype device): "auto" picks the one whose screen is the size of the frame. */
typealias PlayDevice = DeviceSpec

val Devices: List<DeviceSpec> = run {
    val ios = DeviceKind.IPHONE; val droid = DeviceKind.ANDROID; val tab = DeviceKind.TABLET; val pc = DeviceKind.COMPUTER
    val island = Cut.Pill(125f, 37f, 14f)
    val small = Cut.Pill(82f, 37f, 14f)
    listOf(
        DeviceSpec("iphone17pro", "iPhone 17 Pro", 402f, 874f, ios, 62f, 11f, cut = island),
        DeviceSpec("iphone17promax", "iPhone 17 Pro Max", 440f, 956f, ios, 62f, 11f, cut = island),
        DeviceSpec("iphone18pro", "iPhone 18 Pro", 402f, 874f, ios, 62f, 11f, cut = small),
        DeviceSpec("iphone18promax", "iPhone 18 Pro Max", 440f, 956f, ios, 62f, 11f, cut = small),
        // Closed: the spine is on the left, so those corners are nearly square; the camera is in the corner
        DeviceSpec("iphoneduo", "iPhone Duo", 466f, 678f, ios, listOf(8f, 59f, 59f, 8f), 15f, cut = Cut.Hole(37f, 41f, 424f / 466f)),
        DeviceSpec("iphoneduoopen", "iPhone Duo (open)", 669f, 951f, ios, 55f, 15f, fold = Fold.ACROSS),
        DeviceSpec("iphone17", "iPhone 17", 402f, 874f, ios, 62f, 12f, cut = island),
        DeviceSpec("iphoneair", "iPhone Air", 420f, 912f, ios, 62f, 11f, 4.5f, cut = island),
        DeviceSpec("iphone", "iPhone 16", 393f, 852f, ios, 55f, 14f, cut = Cut.Pill(125f, 37f, 11f)),
        DeviceSpec("iphone16plus", "iPhone 16 Plus", 430f, 932f, ios, 55f, 14f, cut = Cut.Pill(125f, 37f, 11f)),
        DeviceSpec("iphone16promax", "iPhone 16 Pro Max", 440f, 956f, ios, 62f, 11f, cut = island),
        DeviceSpec("iphone16e", "iPhone 16e", 390f, 844f, ios, 47f, 16f, cut = Cut.Notch(162f, 33f, 20f)),
        DeviceSpec("iphonese", "iPhone SE", 375f, 667f, ios, 0f, 23f, bars = 82f),

        DeviceSpec("phone", "Android Compact", 412f, 917f, droid, 43f, 12f, cut = Cut.Hole(24f, 28f)),
        DeviceSpec("androidsmall", "Android Small", 360f, 800f, droid, 36f, 12f, cut = Cut.Hole(22f, 24f)),
        DeviceSpec("pixel9", "Pixel 9", 412f, 923f, droid, 44f, 16f, cut = Cut.Hole(26f, 30f)),
        DeviceSpec("pixel10", "Pixel 10", 412f, 923f, droid, 44f, 16f, cut = Cut.Hole(26f, 30f)),
        DeviceSpec("pixel10pro", "Pixel 10 Pro", 427f, 952f, droid, 46f, 14f, cut = Cut.Hole(27f, 31f)),
        DeviceSpec("pixel9proxl", "Pixel 9 Pro XL", 448f, 998f, droid, 46f, 14f, cut = Cut.Hole(27f, 31f)),
        DeviceSpec("pixel10profold", "Pixel 10 Pro Fold (open)", 852f, 883f, droid, 34f, 20f, cut = Cut.Hole(24f, 32f, 0.95f), fold = Fold.ALONG),
        DeviceSpec("galaxys25", "Galaxy S25", 360f, 780f, droid, 38f, 8f, 4.5f, cut = Cut.Hole(18f, 21f)),
        DeviceSpec("galaxys26", "Galaxy S26", 360f, 780f, droid, 38f, 8f, 4.5f, cut = Cut.Hole(18f, 21f)),
        DeviceSpec("galaxys26plus", "Galaxy S26+", 384f, 832f, droid, 40f, 8f, 4.5f, cut = Cut.Hole(18f, 21f)),
        DeviceSpec("galaxys25ultra", "Galaxy S25 Ultra", 412f, 891f, droid, 24f, 8f, 4f, cut = Cut.Hole(17f, 21f)),
        DeviceSpec("galaxys26ultra", "Galaxy S26 Ultra", 412f, 891f, droid, 32f, 8f, 4f, cut = Cut.Hole(17f, 21f)),
        DeviceSpec("galaxyzflip8", "Galaxy Z Flip8", 360f, 840f, droid, 38f, 12f, 4f, cut = Cut.Hole(17f, 21f), fold = Fold.ACROSS),
        DeviceSpec("galaxyzfold8ultra", "Galaxy Z Fold8 Ultra (open)", 752f, 835f, droid, 22f, 15f, 4f, cut = Cut.Hole(18f, 24f, 0.75f), fold = Fold.ALONG),
        DeviceSpec("galaxyzfold8cover", "Galaxy Z Fold8 Ultra (cover)", 360f, 840f, droid, listOf(12f, 24f, 24f, 12f), 10f, 4f, cut = Cut.Hole(18f, 22f)),

        DeviceSpec("ipadmini", "iPad mini", 744f, 1133f, tab, 22f, 52f, cut = Cut.Border(false)),
        DeviceSpec("ipadair11", "iPad Air 11\"", 820f, 1180f, tab, 18f, 48f, cut = Cut.Border(true)),
        DeviceSpec("ipadpro11", "iPad Pro 11\"", 834f, 1210f, tab, 18f, 38f, cut = Cut.Border(true)),
        DeviceSpec("ipadpro13", "iPad Pro 13\"", 1032f, 1376f, tab, 18f, 38f, cut = Cut.Border(true)),
        DeviceSpec("tablet", "Android Tablet", 800f, 1280f, tab, 20f, 36f, cut = Cut.Border(true)),

        DeviceSpec("macbookair", "MacBook Air", 1280f, 832f, pc, listOf(10f, 10f, 0f, 0f), 20f, 3f, cut = Cut.Notch(180f, 32f, 8f)),
        DeviceSpec("macbookpro14", "MacBook Pro 14\"", 1512f, 982f, pc, listOf(10f, 10f, 0f, 0f), 18f, 3f, cut = Cut.Notch(185f, 32f, 8f)),
        DeviceSpec("desktop", "Desktop 16:10", 1440f, 900f, pc, 4f, 14f, 3f),
        DeviceSpec("desktop1440", "Desktop", 1440f, 1024f, pc, 4f, 14f, 3f),
        DeviceSpec("desktophd", "Desktop HD", 1920f, 1080f, pc, 4f, 16f, 3f),

        DeviceSpec("watch46", "Apple Watch 46 mm", 208f, 248f, DeviceKind.WATCH, 52f, 10f, 8f),
    )
}

/** Whether a computer stands on a keyboard rather than on a foot. */
val DeviceSpec.laptop: Boolean get() = kind == DeviceKind.COMPUTER && cut is Cut.Notch
