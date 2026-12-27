figma.showUI(__html__, { width: 360, height: 440, themeColors: true })

const hex = (c, a = 1) => '#' + [c.r, c.g, c.b, ...(a < 1 ? [a] : [])].map(v => Math.round(v * 255).toString(16).padStart(2, '0')).join('')

;(async () => {
  await figma.loadAllPagesAsync()
  const out = { variables: {}, styles: {}, colors: {}, texts: {} }
  for (const c of await figma.variables.getLocalVariableCollectionsAsync()) for (const id of c.variableIds) {
    const v = await figma.variables.getVariableByIdAsync(id), modes = {}
    for (const m of c.modes) { const x = v.valuesByMode[m.modeId]; modes[m.name] = x && x.r !== undefined ? hex(x, x.a) : x && x.type === 'VARIABLE_ALIAS' ? figma.variables.getVariableById(x.id).name : x }
    out.variables[v.name] = c.modes.length > 1 ? modes : Object.values(modes)[0]
  }
  for (const s of await figma.getLocalPaintStylesAsync()) { const p = s.paints[0]; if (p && p.type === 'SOLID') out.styles[s.name] = hex(p.color, p.opacity) }
  const colors = new Map(), texts = new Map()
  for (const n of figma.root.findAll(n => n.type !== 'PAGE')) {
    if ('fills' in n && Array.isArray(n.fills)) for (const f of n.fills) if (f.type === 'SOLID' && f.visible) { const h = hex(f.color, f.opacity); colors.set(h, (colors.get(h) || 0) + 1) }
    if (n.type === 'TEXT' && n.fontName !== figma.mixed && n.fontSize !== figma.mixed) { const k = `${n.fontName.family} ${n.fontName.style} ${n.fontSize}`; texts.set(k, (texts.get(k) || 0) + 1) }
  }
  const often = m => Object.fromEntries(Array.from(m).sort((a, b) => b[1] - a[1]).slice(0, 60))
  out.colors = often(colors); out.texts = often(texts)
  figma.ui.postMessage(JSON.stringify(out, null, 2))
})()
