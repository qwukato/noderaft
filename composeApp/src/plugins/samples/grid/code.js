figma.showUI(__html__, { width: 300, height: 260, themeColors: true })

figma.ui.onmessage = ({ rows, columns, gapX, gapY, together }) => {
  const layers = figma.currentPage.selection
  if (!layers.length) { figma.notify('{{Select a layer to repeat|Выделите слой, который повторять}}'); return }
  const made = [], boxes = []
  for (const layer of layers) {
    const parent = layer.parent, name = `${layer.name} × ${rows * columns}`
    // {{In an auto layout everything stands in a line, so the copies get a frame of their own that wraps|В автолэйауте всё стоит в ряд, поэтому копиям нужен свой фрейм с переносом}}
    if (parent.layoutMode && parent.layoutMode !== 'NONE' && layer.layoutPositioning !== 'ABSOLUTE') {
      const w = layer.width, h = layer.height, box = figma.createFrame()
      box.name = name
      box.fills = []
      parent.insertChild(parent.children.indexOf(layer), box)
      box.layoutMode = 'HORIZONTAL'
      box.layoutWrap = 'WRAP'
      box.itemSpacing = gapX
      box.counterAxisSpacing = gapY
      box.primaryAxisSizingMode = 'FIXED'
      box.counterAxisSizingMode = 'AUTO'
      box.resize(columns * w + (columns - 1) * gapX, rows * h + (rows - 1) * gapY)
      box.appendChild(layer)
      layer.layoutSizingHorizontal = 'FIXED'
      layer.layoutSizingVertical = 'FIXED'
      layer.resize(w, h)
      for (let i = 1; i < rows * columns; i++) box.appendChild(layer.clone())
      box.layoutSizingVertical = 'HUG'
      boxes.push(box)
      continue
    }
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
    group.name = `${made[0].name} × ${rows * columns}`
    boxes.push(group)
  } else boxes.push(...made)
  figma.currentPage.selection = boxes
  figma.viewport.scrollAndZoomIntoView(boxes)
}
