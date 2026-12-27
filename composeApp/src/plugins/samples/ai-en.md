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
