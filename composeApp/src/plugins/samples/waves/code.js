figma.showUI(__html__, { width: 300, height: 300, themeColors: true })

figma.ui.onmessage = ({ height, count, layers, color }) => {
  const frame = figma.currentPage.selection.find(n => n.type === 'FRAME' || n.type === 'COMPONENT') || figma.currentPage.children.find(n => n.type === 'FRAME')
  if (!frame) { figma.notify('{{A frame is needed|Нужен фрейм}}'); return }
  for (const old of frame.findChildren(n => n.name === '{{Waves|Волны}}')) old.remove()
  // {{In an auto layout the waves stay behind the rest, out of the line|В автолэйауте волны лежат отдельно, вне ряда}}
  const w = frame.width, made = [], free = frame.layoutMode !== 'NONE'
  for (let l = 0; l < layers; l++) {
    const top = height * (l / layers) * 0.6, step = w / count, shift = Math.random() * step
    const y = () => top + height * (0.12 + Math.random() * 0.22)
    let x = -shift, path = `M ${x} ${y()}`
    while (x < w) { path += ` C ${x + step / 2} ${y()} ${x + step / 2} ${y()} ${x + step} ${y()}`; x += step }
    path += ` L ${x} ${height} L ${-shift} ${height} Z`
    const wave = figma.createVector()
    wave.vectorPaths = [{ windingRule: 'NONZERO', data: path }]
    wave.strokes = []
    wave.fills = [{ type: 'SOLID', color, opacity: 0.35 + 0.65 * (l + 1) / layers }]
    frame.appendChild(wave)
    if (free) wave.layoutPositioning = 'ABSOLUTE'
    wave.x = -shift
    wave.y = frame.height - wave.height
    made.push(wave)
  }
  const group = figma.group(made, frame)
  group.name = '{{Waves|Волны}}'
  if (free) { group.layoutPositioning = 'ABSOLUTE'; frame.insertChild(0, group) }
}
