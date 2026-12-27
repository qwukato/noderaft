figma.showUI(__html__, { width: 300, height: 250, themeColors: true })

// {{The colour of what is selected is the one to begin with|Начинаем с цвета того, что выделено}}
const layer = figma.currentPage.selection[0]
const paint = layer && 'fills' in layer && Array.isArray(layer.fills) ? layer.fills.filter(f => f.visible && f.type !== 'IMAGE').pop() : null
const first = paint && (paint.color || paint.gradientStops && paint.gradientStops[0].color)
if (first) figma.ui.postMessage(first)

const mix = (a, b, k) => ({ r: a.r + (b.r - a.r) * k, g: a.g + (b.g - a.g) * k, b: a.b + (b.b - a.b) * k })
const hex = c => '#' + [c.r, c.g, c.b].map(v => Math.round(v * 255).toString(16).padStart(2, '0')).join('').toUpperCase()
const light = c => 0.2126 * c.r ** 2.2 + 0.7152 * c.g ** 2.2 + 0.0722 * c.b ** 2.2

figma.ui.onmessage = async ({ color, name, variables }) => {
  await figma.loadFontAsync({ family: 'Inter', style: 'Medium' })
  const white = { r: 1, g: 1, b: 1 }, black = { r: 0.06, g: 0.05, b: 0.08 }
  const steps = [[50, .92], [100, .82], [200, .64], [300, .44], [400, .22], [500, 0], [600, -.16], [700, -.34], [800, -.52], [900, -.7]]
  // {{A free place: to the right of everything on the page|Свободное место: правее всего, что есть на странице}}
  const others = figma.currentPage.children
  const x = others.length ? Math.max(...others.map(n => n.x + n.width)) + 120 : 0
  const y = others.length ? Math.min(...others.map(n => n.y)) : 0
  const board = figma.createFrame()
  board.name = name
  board.layoutMode = 'HORIZONTAL'
  board.itemSpacing = 0
  board.cornerRadius = 24
  board.x = x
  board.y = y
  const collection = variables ? figma.variables.getLocalVariableCollections()[0] || figma.variables.createVariableCollection('Colors') : null
  for (const [step, k] of steps) {
    const shade = k >= 0 ? mix(color, white, k) : mix(color, black, -k)
    const tile = figma.createFrame()
    tile.name = `${name}/${step}`
    tile.layoutMode = 'VERTICAL'
    tile.primaryAxisAlignItems = 'MAX'
    tile.paddingLeft = tile.paddingRight = tile.paddingTop = tile.paddingBottom = 12
    board.appendChild(tile)
    tile.resize(96, 140)
    tile.fills = [{ type: 'SOLID', color: shade }]
    if (collection) {
      const old = figma.variables.getLocalVariables('COLOR').find(v => v.name === tile.name)
      const variable = old || figma.variables.createVariable(tile.name, collection, 'COLOR')
      for (const mode of collection.modes) variable.setValueForMode(mode.modeId, shade)
      tile.fills = [figma.variables.setBoundVariableForPaint(tile.fills[0], 'color', variable)]
    }
    for (const [text, size] of [[String(step), 16], [hex(shade), 12]]) {
      const t = figma.createText()
      t.fontName = { family: 'Inter', style: 'Medium' }
      t.characters = text
      t.fontSize = size
      t.fills = [{ type: 'SOLID', color: light(shade) > 0.32 ? black : white }]
      tile.appendChild(t)
    }
  }
  figma.currentPage.selection = [board]
  figma.viewport.scrollAndZoomIntoView([board])
}
