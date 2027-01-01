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

Videos are read and made with [FFmpeg](https://ffmpeg.org) and, inside it, [x264](https://www.videolan.org/developers/x264.html)
(Copyright the x264 project, GNU GPL 2 or later), in the unmodified GPL build published by
[Bytedeco](https://github.com/bytedeco/javacpp-presets) (`org.bytedeco:ffmpeg`, the `-gpl` files; its source and build scripts
are there). [JavaCV](https://github.com/bytedeco/javacv) and [JavaCPP](https://github.com/bytedeco/javacpp) connect it to
the app; both are used under the Apache License 2.0. Android and iPhone use the decoder of the system itself.

## JetBrains Runtime (Linux)

The Linux packages carry [JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime), a build of OpenJDK, under the
GNU GPL 2 with the Classpath Exception.

## Figtree and Commissioner (the typeface of the One UI kit)

`NoderaftOne-*.ttf` / `noderaft_one_*.ttf` are static cuts joined from [Figtree](https://github.com/erikdkennedy/figtree)
(Latin, Copyright 2022 The Figtree Project Authors) and [Commissioner](https://github.com/kosbarts/Commissioner)
(Cyrillic, Copyright 2019 The Commissioner Project Authors), and stay under the SIL Open Font License 1.1:

```
This Font Software is licensed under the SIL Open Font License, Version 1.1.
This license is copied below, and is also available with a FAQ at:
http://scripts.sil.org/OFL


-----------------------------------------------------------
SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007
-----------------------------------------------------------

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide
development of collaborative font projects, to support the font creation
efforts of academic and linguistic communities, and to provide a free and
open framework in which fonts may be shared and improved in partnership
with others.

The OFL allows the licensed fonts to be used, studied, modified and
redistributed freely as long as they are not sold by themselves. The
fonts, including any derivative works, can be bundled, embedded,
redistributed and/or sold with any software provided that any reserved
names are not used by derivative works. The fonts and derivatives,
however, cannot be released under any other type of license. The
requirement for fonts to remain under this license does not apply
to any document created using the fonts or their derivatives.

DEFINITIONS
"Font Software" refers to the set of files released by the Copyright
Holder(s) under this license and clearly marked as such. This may
include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the
copyright statement(s).

"Original Version" refers to the collection of Font Software components as
distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting,
or substituting -- in part or in whole -- any of the components of the
Original Version, by changing formats or by porting the Font Software to a
new environment.

"Author" refers to any designer, engineer, programmer, technical
writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining
a copy of the Font Software, to use, study, copy, merge, embed, modify,
redistribute, and sell modified and unmodified copies of the Font
Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components,
in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled,
redistributed and/or sold with any software, provided that each copy
contains the above copyright notice and this license. These can be
included either as stand-alone text files, human-readable headers or
in the appropriate machine-readable metadata fields within text or
binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font
Name(s) unless explicit written permission is granted by the corresponding
Copyright Holder. This restriction only applies to the primary font name as
presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font
Software shall not be used to promote, endorse or advertise any
Modified Version, except to acknowledge the contribution(s) of the
Copyright Holder(s) and the Author(s) or with their explicit written
permission.

5) The Font Software, modified or unmodified, in part or in whole,
must be distributed entirely under this license, and must not be
distributed under any other license. The requirement for fonts to
remain under this license does not apply to any document created
using the Font Software.

TERMINATION
This license becomes null and void if any of the above conditions are
not met.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT
OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE
COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
INCLUDING ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL
DAMAGES, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
FROM, OUT OF THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM
OTHER DEALINGS IN THE FONT SOFTWARE.
```

## Samsung Settings icons

The artwork in `composeApp/src/commonMain/kotlin/app/maket/editor/OneIconData.kt` shows the coloured icons of the Settings
app of Samsung's One UI. The drawings belong to Samsung Electronics; they are here for mock-ups of One UI screens and are
**not** covered by Noderaft's GPL licence. Noderaft is not made or endorsed by Samsung.

## OpenPencil (schema of Figma's files)

`composeApp/src/commonMain/kotlin/app/maket/figma/FigmaSchema.kt` holds the list of record kinds of the `.fig` format, compiled from
`fig.kiwi` of [OpenPencil](https://github.com/open-pencil/open-pencil) 0.19.0 (`@open-pencil/kiwi`). Its code was also a reference for
how that format works. Noderaft is not made or endorsed by Figma.

```
MIT License

Copyright (c) 2026 Danila Poyarkov and OpenPencil contributors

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

## QuickJS-ng (the engine of plugins)

`native/quickjs` holds [QuickJS-ng](https://github.com/quickjs-ng/quickjs) 0.18.0, built into the libraries `noderaftjs` of the Android,
Windows and Linux apps.

```
The MIT License (MIT)

Copyright (c) 2017-2026 Fabrice Bellard
Copyright (c) 2017-2025 Charlie Gordon
Copyright (c) 2023-2026 Ben Noordhuis
Copyright (c) 2023-2026 Saúl Ibarra Corretgé

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL
THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```

## Sucrase (TypeScript in plugins)

`composeApp/src/plugins/typescript.js` is built from [Sucrase](https://github.com/alangpierce/sucrase) 3.35.1 by `native/typescript.sh`.

```
The MIT License (MIT)

Copyright (c) 2012-2018 various contributors (see AUTHORS)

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

## OpenJFX (the windows of plugins on computers)

The Windows and Linux apps contain [OpenJFX](https://openjfx.io) 21, unchanged, under the GNU General Public License, version 2, with the
Classpath Exception. Its source: https://github.com/openjdk/jfx21u. Its web view includes WebKit (LGPL 2.1 and BSD licences).
