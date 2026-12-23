# Third-party notices

## Phosphor Icons (basic icon pack)

The basic icon set (`composeApp/src/commonMain/kotlin/app/maket/editor/BasicIconData.kt`) is generated from
[Phosphor Icons](https://phosphoricons.com) 2.1 (`@phosphor-icons/core`), regular and fill weights, without brand logos.

```
MIT License

Copyright (c) 2023 Phosphor Icons

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Framework7 Icons (iOS-style symbols)

The iOS icon set (`composeApp/src/commonMain/kotlin/app/maket/editor/IosSymbolData.kt`) is generated from
[Framework7 Icons](https://github.com/framework7io/framework7-icons) 5.0.5, `src/sf`.

```
The MIT License (MIT)

Copyright (c) 2016 Vladimir Kharlampidi

Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the "Software"), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
the Software, and to permit persons to whom the Software is furnished to do so,
subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS
FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
```

## Kyant0/AndroidLiquidGlass

The glass lens profile and dispersion follow ideas from [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (Copyright 2025 Kyant, Apache License 2.0). The interactive glass motion in Play mode (press scale on two springs, speed squash, tanh drag offset, finger highlight, the tab bar drop) is adapted from the formulas of its catalog app (LiquidButton, LiquidBottomTabs, LiquidToggle, LiquidSlider, DampedDragAnimation, InteractiveHighlight), rewritten for Noderaft's renderer. License: http://www.apache.org/licenses/LICENSE-2.0

## One UI Design Kit

The sizes, colours and arrangement of the One UI components (`editor/OneUiLibrary.kt`, `editor/OneUiKit.kt`) and the outlines
of its widget shapes follow the community [One UI Design Kit](https://www.figma.com/community/file/1456035621603784201) 4.0 by
That Josh Guy, DalgleishGX and @tim_tom_0. Everything was built again from plain layers: none of its files, icons, pictures
or fonts are included. One UI and Galaxy are trademarks of Samsung Electronics; Noderaft is not affiliated with Samsung.

## Google: Material 3, Material Symbols, graphics-shapes

- The 35 Material 3 Expressive shapes (`editor/M3ShapeDefs.kt`) are ported from `androidx.compose.material3`
  `MaterialShapes`, and are drawn with `androidx.graphics:graphics-shapes`. Copyright The Android Open Source
  Project, Apache License 2.0.
- Material 3 motion and component tokens follow `androidx.compose.material3` 1.5.0 (Apache License 2.0).
- Material icons in `composeApp/src/materialIcons` (from `androidx.compose.material:material-icons-extended`): Copyright
  The Android Open Source Project, Apache License 2.0, unchanged
- Material Symbols icons and their categories (fonts.google.com icon metadata): Copyright Google LLC, Apache
  License 2.0.

Apache License 2.0: http://www.apache.org/licenses/LICENSE-2.0 — compatible with GPL-3.0; these parts keep
their Apache-2.0 notices.

## FFmpeg, JavaCV and JavaCPP (videos on Windows and Linux)

Videos are decoded with [FFmpeg](https://ffmpeg.org), under the GNU LGPL 2.1 or later, in the unmodified LGPL build
published by [Bytedeco](https://github.com/bytedeco/javacpp-presets) (`org.bytedeco:ffmpeg`; its source and build scripts
are there). [JavaCV](https://github.com/bytedeco/javacv) and [JavaCPP](https://github.com/bytedeco/javacpp) connect it to
the app; both are used under the Apache License 2.0. Android and iPhone use the decoder of the system itself.

## JetBrains Runtime (Linux)

The Linux packages carry [JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime), a build of OpenJDK, under the
GNU GPL 2 with the Classpath Exception.
