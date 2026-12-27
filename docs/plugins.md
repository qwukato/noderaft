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

````text
Write a Figma plugin. It will run in Noderaft, an app that takes the same plugins, so keep strictly to the official Figma Plugin API (https://www.figma.com/plugin-docs/api/) and don’t invent methods it doesn’t have.

Rules:
1. Plain modern JavaScript (not TypeScript), no npm, import, require or build step. No outside libraries or fonts by links.
2. Answer with exactly two code blocks, each of them whole, nothing like “the rest stays the same”: manifest.json (name, api "1.0.0", main "code.js", editorType ["figma"], no ui field) and code.js. There is no separate ui.html. The first line of code.js: // name: Name of the plugin
3. Before writing into a text: await figma.loadFontAsync(...). New texts are { family: "Inter", style: "Regular" }. A text that is there already may have several fonts: load each of text.getRangeAllFontNames(0, text.characters.length).
4. Colours go from 0 to 1. Replace fills, strokes and effects with a new array. A paint’s transparency is opacity beside color, not inside it. fills and fontName may be figma.mixed: check for it.
5. Lay things out with auto layout: layoutMode, itemSpacing, padding…, layoutSizingHorizontal / layoutSizingVertical = "HUG" | "FILL" | "FIXED" (FILL only after appendChild).
6. If a window is needed, all of its HTML with styles and script is a string in code.js: const UI_HTML = `…`. Open it with figma.showUI(UI_HTML, { width, height, themeColors: true }). Inside that HTML use no backticks and no ${…} (join strings with +), and escape backslashes: \\n for \n. Take the app’s colours in CSS: var(--figma-color-bg), --figma-color-bg-secondary, --figma-color-bg-brand, --figma-color-text, --figma-color-text-secondary, --figma-color-text-onbrand, --figma-color-border. From the window to the plugin: parent.postMessage({ pluginMessage: … }, "*"); back: figma.ui.postMessage(…) and window.onmessage = e => e.data.pluginMessage. The window has no figma object, code.js has no document or window.
7. A plugin without a window ends with figma.closePlugin("what was done"), after a mistake, too. If something has to be selected and isn’t, say so with figma.notify or in the window. Wrap code that awaits in try / catch and show the mistake with figma.notify(text, { error: true }).
8. The window has to fit a phone as well: no wider than 360, no higher than 560, buttons and fields at least 40 px high. Everything works by touch, without hovering. Work out the height from what is in the window, so that the buttons below are not scrolled away.
9. Put what is made in a free place, select it and show it: figma.currentPage.selection = […], figma.viewport.scrollAndZoomIntoView([…]).
10. There are no team libraries, FigJam, widgets or payments. For the network name the addresses in manifest.json: "networkAccess": { "allowedDomains": ["https://…"] }.

This is a working code.js with a window:
```js
// name: Counter
const UI_HTML = `<style>
  * { box-sizing: border-box } body { margin: 0; padding: 16px; font: 14px system-ui, sans-serif; color: var(--figma-color-text); background: var(--figma-color-bg) }
  input, button { width: 100%; height: 44px; border: 0; border-radius: 12px; padding: 0 12px; font: inherit }
  input { background: var(--figma-color-bg-secondary); color: inherit; margin-bottom: 12px }
  button { background: var(--figma-color-bg-brand); color: var(--figma-color-text-onbrand); font-weight: 600 }
</style>
<input id="count" type="number" value="5">
<button id="go">Make</button>
<script>
  document.getElementById('go').onclick = function () {
    parent.postMessage({ pluginMessage: { type: 'make', count: Number(document.getElementById('count').value) } }, '*')
  }
  window.onmessage = function (e) { var m = e.data.pluginMessage; if (m && m.type === 'done') document.getElementById('go').textContent = 'Done: ' + m.count }
</script>`

figma.showUI(UI_HTML, { width: 300, height: 140, themeColors: true })
figma.ui.onmessage = async (msg) => {
  try {
    if (msg.type === 'make') {
      const others = figma.currentPage.children, made = []
      const left = others.length ? Math.max(...others.map(n => n.x + n.width)) + 100 : 0
      for (let i = 0; i < msg.count; i++) { const r = figma.createRectangle(); r.x = left + i * 120; made.push(r) }
      figma.currentPage.selection = made
      figma.viewport.scrollAndZoomIntoView(made)
      figma.ui.postMessage({ type: 'done', count: made.length })
    }
  } catch (e) { figma.notify(String(e.message || e), { error: true }) }
}
```

Before you answer, check: both blocks are whole, the window opens with UI_HTML, and there are no backticks or ${…} inside UI_HTML.

What the plugin has to do:
````

If the plugin stops at a mistake, the console has a button that copies the mistake with the code: the AI mends it, and the new answer takes the place of the old plugin.

## What isn't here

Team libraries, FigJam and Slides, widgets, payments, code generation in Dev Mode, animation (motion) and measurements. Plugins that need these say so in the console.
