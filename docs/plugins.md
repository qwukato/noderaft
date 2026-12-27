# Plugins

Noderaft runs plugins written for Figma: the same `manifest.json`, the same `figma.*` code, the same windows made of HTML. It has them on
Android, iPhone, Windows and Linux.

**Where they are:** open a design, then ⋮ → **Plugins**. On a computer also the right-click menu, `Ctrl+/`, and `Ctrl+Alt+P` for the last one again.

## Add one

- **Files:** a `.zip`, or `manifest.json`, `code.js` and `ui.html` together, or one `.js`. On a computer drop them on the canvas or on the home screen; on a phone open them with Noderaft from Telegram or Files, or pick them in ⋮ → Plugins → Add.
- **A folder** on a computer: it is read anew each time the plugin runs, so it can be written in any code editor.
- **The code from the clipboard,** or an AI's whole answer: the files are found in it.
- **A link** to GitHub, a Gist, or a file. TypeScript is taken as it is; a plugin that takes packages from npm has to be built first (or have a ready `.zip` among its releases).

Figma gives the code of the plugins in its Community to nobody, so those can only be had from where their authors keep them.

A plugin sees the open design and the internet, nothing else on the device. An address it may speak with has to be in `networkAccess` of its manifest, as in Figma.

## Have an AI write one

⋮ → Plugins → **Make** copies this request with your words at the end. Send it to any AI and paste its answer back, or add the files it gives.

```text
Write a Figma plugin. It will run in Noderaft, an app that takes the same plugins, so keep strictly to the official Figma Plugin API (https://www.figma.com/plugin-docs/api/).

Rules:
1. Plain modern JavaScript (not TypeScript), no npm, no imports, no build step. Everything the plugin needs is in the files themselves.
2. Answer with exactly these code blocks, each of them whole, nothing like “the rest stays the same”:
   ```json — manifest.json: name, api "1.0.0", main "code.js", editorType ["figma"], and ui "ui.html" if there is a window
   ```js — code.js
   ```html — ui.html, only if the plugin needs a window (styles and script inside the file)
3. Before writing into a text: await figma.loadFontAsync(...). New texts are { family: "Inter", style: "Regular" }.
4. Colours go from 0 to 1. Replace fills, strokes and effects with a new array. A paint’s transparency is opacity beside color, not inside it.
5. Lay things out with auto layout: layoutMode, itemSpacing, padding…, layoutSizingHorizontal / layoutSizingVertical = "HUG" | "FILL" | "FIXED" (FILL after appendChild).
6. Open the window with figma.showUI(__html__, { width, height, themeColors: true }). Take the app’s colours in CSS: var(--figma-color-bg), --figma-color-bg-secondary, --figma-color-bg-brand, --figma-color-text, --figma-color-text-secondary, --figma-color-text-onbrand, --figma-color-border. From the window to the plugin: parent.postMessage({ pluginMessage: … }, "*"); back: figma.ui.postMessage(…) and window.onmessage = e => e.data.pluginMessage.
7. A plugin without a window ends with figma.closePlugin("what was done"). If something has to be selected and isn’t, say so with figma.notify.
8. The window has to fit a phone as well: no wider than 360, nothing to tap smaller than 40 px.
9. There are no team libraries, FigJam, widgets or payments. For the network name the addresses in manifest.json: "networkAccess": { "allowedDomains": ["https://…"] }.

What the plugin has to do:
```

If the plugin stops at a mistake, the console has a button that copies the mistake with the code: the AI mends it, and the new answer takes the place of the old plugin.

## What isn't here

Team libraries, FigJam and Slides, widgets, payments, code generation in Dev Mode, animation (motion) and measurements. Plugins that need these say so in the console.
