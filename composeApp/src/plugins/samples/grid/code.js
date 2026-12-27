figma.showUI(__html__, { width: 300, height: 260, themeColors: true })

figma.ui.onmessage = ({ rows, columns, gapX, gapY, together }) => {
  const layers = figma.currentPage.selection
  if (!layers.length) { figma.notify('{{Select a layer to repeat|Выделите слой, который повторять}}'); return }
  const made = []
  for (const layer of layers) {
    const parent = layer.parent
    for (let r = 0; r < rows; r++) for (let c = 0; c < columns; c++) {
      if (r === 0 && c === 0) { made.push(layer); continue }
      const copy = layer.clone()
      parent.appendChild(copy)
      copy.x = layer.x + c * (layer.width + gapX)
      copy.y = layer.y + r * (layer.height + gapY)
      made.push(copy)
    }
  }
  if (together && made.length > 1) {
    const group = figma.group(made, made[0].parent)
    group.name = `${layers[0].name} × ${rows * columns}`
    figma.currentPage.selection = [group]
  } else figma.currentPage.selection = made
  figma.viewport.scrollAndZoomIntoView(made)
}
