// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.icons

import androidx.compose.material.icons.Icons as MI
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.outlined.AlignHorizontalLeft
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BlurLinear
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BorderInner
import androidx.compose.material.icons.outlined.ChangeHistory
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.HighlightAlt
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Interests
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.JoinFull
import androidx.compose.material.icons.outlined.JoinInner
import androidx.compose.material.icons.outlined.JoinLeft
import androidx.compose.material.icons.outlined.JoinRight
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material.icons.outlined.LineWeight
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Polyline
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.ui.graphics.vector.ImageVector

/** The app's interface icons: Google's Material icons (outlined), named by what they stand for in Noderaft. */
object MaketIcons {
    val Move: ImageVector get() = MI.Outlined.NearMe
    val Hand: ImageVector get() = MI.Outlined.PanTool
    val Frame: ImageVector get() = MI.Outlined.Tag
    val Rectangle: ImageVector get() = MI.Outlined.CropSquare
    val Ellipse: ImageVector get() = MI.Outlined.Circle
    val Line: ImageVector get() = MI.Outlined.HorizontalRule
    val Arrow: ImageVector get() = MI.Outlined.NorthEast
    val Polygon: ImageVector get() = MI.Outlined.ChangeHistory
    val Star: ImageVector get() = MI.Outlined.StarOutline
    val Text: ImageVector get() = MI.Outlined.Title
    val Pen: ImageVector get() = MI.Outlined.Polyline
    val Pencil: ImageVector get() = MI.Outlined.Draw
    val Image: ImageVector get() = MI.Outlined.Image
    val Layers: ImageVector get() = MI.Outlined.Layers
    val Fill: ImageVector get() = MI.Outlined.FormatColorFill
    val Stroke: ImageVector get() = MI.Outlined.LineWeight
    val Opacity: ImageVector get() = MI.Outlined.Opacity
    val Corner: ImageVector get() = MI.Outlined.RoundedCorner
    val Size: ImageVector get() = MI.Outlined.AspectRatio
    val Effects: ImageVector get() = MI.Outlined.AutoAwesome
    val AutoLayout: ImageVector get() = MI.Outlined.ViewAgenda
    val Arrange: ImageVector get() = MI.Outlined.AlignHorizontalLeft
    val Export: ImageVector get() = MI.Outlined.IosShare
    val Group: ImageVector get() = MI.Outlined.SelectAll
    val Vector: ImageVector get() = MI.Outlined.Gesture
    val Marquee: ImageVector get() = MI.Outlined.HighlightAlt
    val MultiSelect: ImageVector get() = MI.Outlined.LibraryAddCheck
    val View: ImageVector get() = MI.Outlined.Visibility
    val FxDropShadow: ImageVector get() = MI.Outlined.FilterNone
    val FxInnerShadow: ImageVector get() = MI.Outlined.BorderInner
    val FxLayerBlur: ImageVector get() = MI.Outlined.BlurOn
    val FxBackgroundBlur: ImageVector get() = MI.Outlined.BlurLinear
    val FxNoise: ImageVector get() = MI.Outlined.Grain
    val FxGlass: ImageVector get() = MI.Outlined.WaterDrop
    val FxTint: ImageVector get() = MI.Outlined.Palette
    val FxLight: ImageVector get() = MI.Outlined.WbSunny
    val Mask: ImageVector get() = MI.Outlined.Contrast
    val Icons: ImageVector get() = MI.Outlined.Interests
    val Components: ImageVector get() = MI.Outlined.Widgets
    val ShapeBuilder: ImageVector get() = MI.Outlined.AutoFixHigh
    val BoolUnion: ImageVector get() = MI.Outlined.JoinFull
    val BoolSubtract: ImageVector get() = MI.Outlined.JoinLeft
    val BoolIntersect: ImageVector get() = MI.Outlined.JoinInner
    val BoolExclude: ImageVector get() = MI.Outlined.JoinRight
}

/**
 * The filled form of an outlined Material icon, as Material shows a chosen destination or tool (outlined → filled);
 * icons without a filled form stay as they are.
 */
fun ImageVector.filledForm(): ImageVector = when (name) {
    MI.Outlined.NearMe.name -> MI.Filled.NearMe
    MI.Outlined.PanTool.name -> MI.Filled.PanTool
    MI.Outlined.CropSquare.name -> MI.Filled.Square
    MI.Outlined.Circle.name -> MI.Filled.Circle
    MI.Outlined.StarOutline.name -> MI.Filled.Star
    MI.Outlined.Polyline.name -> MI.Filled.Polyline
    MI.Outlined.Draw.name -> MI.Filled.Draw
    MI.Outlined.Image.name -> MI.Filled.Image
    MI.Outlined.Layers.name -> MI.Filled.Layers
    MI.Outlined.HighlightAlt.name -> MI.Filled.HighlightAlt
    MI.Outlined.Widgets.name -> MI.Filled.Widgets
    MI.Outlined.Gesture.name -> MI.Filled.Gesture
    else -> this
}
