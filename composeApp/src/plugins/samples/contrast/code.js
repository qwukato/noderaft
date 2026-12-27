figma.showUI(__html__, { width: 320, height: 420, themeColors: true })

const line = v => v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4
const light = c => 0.2126 * line(c.r) + 0.7152 * line(c.g) + 0.0722 * line(c.b)
// {{The colour of a layer: a plain one or, of a gradient, its middle; nothing for pictures|Цвет слоя: сплошной, а у градиента средний; у картинок его нет}}
const middle = stops => { const sum = k => stops.reduce((s, p) => s + p.color[k], 0) / stops.length; return { r: sum('r'), g: sum('g'), b: sum('b') } }
const solid = n => {
  const top = 'fills' in n && Array.isArray(n.fills) ? n.fills.filter(f => f.visible && f.opacity > 0.5).pop() : null
  return !top ? null : top.type === 'SOLID' ? top : top.gradientStops ? { color: middle(top.gradientStops) } : { color: null }
}

/** {{What lies behind a text: the nearest layer around it that has a colour|Что под текстом: ближайший слой вокруг него, у которого есть цвет}} */
function behind(node) {
  const box = node.absoluteBoundingBox
  for (let n = node; n.parent; n = n.parent) {
    if (n.parent.type === 'PAGE') break
    const beside = n.parent.children.slice(0, n.parent.children.indexOf(n)).reverse()
    for (const b of beside) { const r = b.absoluteBoundingBox, f = solid(b); if (b.visible && f && b.type !== 'TEXT' && r.x <= box.x + 1 && r.y <= box.y + 1 && r.x + r.width >= box.x + box.width - 1 && r.y + r.height >= box.y + box.height - 1) return f.color }
    const f = solid(n.parent)
    if (f) return f.color
  }
  return { r: 1, g: 1, b: 1 }
}

function check() {
  const found = []
  for (const t of figma.currentPage.findAllWithCriteria({ types: ['TEXT'] })) {
    const paint = solid(t)
    const under = behind(t)
    if (!t.visible || !paint || !paint.color || !under || !t.characters.trim()) continue
    const a = light(paint.color), b = light(under)
    const ratio = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05)
    const size = typeof t.fontSize === 'number' ? t.fontSize : 14
    const need = size >= 24 || size >= 19 && t.fontWeight >= 700 ? 3 : 4.5
    if (ratio < need) found.push({ id: t.id, text: t.characters.slice(0, 60), ratio: Math.round(ratio * 100) / 100, need })
  }
  figma.ui.postMessage(found.sort((a, b) => a.ratio - b.ratio).slice(0, 200))
}

figma.ui.onmessage = async m => {
  if (m.type === 'check') { check(); return }
  const n = await figma.getNodeByIdAsync(m.id)
  if (n) { figma.currentPage.selection = [n]; figma.viewport.scrollAndZoomIntoView([n]) }
}
check()
