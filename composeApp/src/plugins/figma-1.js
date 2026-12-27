// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
//
// What Figma's plugins find around them in Noderaft: the global `figma` with its layers, pages, styles, variables and window
// (https://www.figma.com/plugin-docs/api/). Written from the public description of that interface.
//
// The design lives in the app; here is its likeness. Reading a layer asks the app once; what a plugin changes is kept in a list and
// goes to the app in one piece when the plugin pauses or needs to know what came of it (the size of a text, where auto layout put things).
// Parts 1–3 are run as one text: this one is the ground (messages with the app, values, layers).

const host = globalThis.__host
delete globalThis.__host

const S = Symbol('layer')
const mixed = Symbol('figma.mixed')
const wire = __packer(b => host('b64', '', b), s => host('unb64', s), v => (v[S] && v[S].id) || null)
const { pack, unpack } = wire

// ---------------------------------------------------------------- values

function freeze(v) {
  if (v === null || typeof v !== 'object' || Object.isFrozen(v) || ArrayBuffer.isView(v)) return v
  for (const k in v) freeze(v[k])
  return Object.freeze(v)
}
function copy(v) {
  if (v === null || typeof v !== 'object' || ArrayBuffer.isView(v)) return v
  if (Array.isArray(v)) return v.map(copy)
  const o = {}
  for (const k in v) { const x = v[k]; if (x !== undefined && typeof x !== 'function') o[k] = copy(x) }
  return o
}
function same(a, b) {
  if (a === b) return true
  if (a === null || b === null || typeof a !== 'object' || typeof b !== 'object') return a !== a && b !== b
  if (Array.isArray(a) !== Array.isArray(b)) return false
  const x = Object.keys(a), y = Object.keys(b)
  if (x.length !== y.length) return false
  for (const k of x) if (!same(a[k], b[k])) return false
  return true
}
const num = (v, what) => { const n = typeof v === 'string' && v.trim() !== '' ? Number(v) : v; if (typeof n !== 'number' || n !== n) throw new Error(`in set_${what}: Expected number, received ${v === null ? 'null' : v !== v ? 'nan' : typeof v}`); return n }
const oneOf = (v, all, what) => { if (all.indexOf(v) < 0) throw new Error(`in set_${what}: Invalid enum value. Expected ${all.map(a => `'${a}'`).join(' | ')}, received '${String(v)}'`); return v }
const clamp01 = v => v < 0 ? 0 : v > 1 ? 1 : v

const BLENDS = ['PASS_THROUGH', 'NORMAL', 'DARKEN', 'MULTIPLY', 'LINEAR_BURN', 'COLOR_BURN', 'LIGHTEN', 'SCREEN', 'LINEAR_DODGE', 'COLOR_DODGE', 'OVERLAY', 'SOFT_LIGHT', 'HARD_LIGHT', 'DIFFERENCE', 'EXCLUSION', 'HUE', 'SATURATION', 'COLOR', 'LUMINOSITY']

function rgbOf(c, what) {
  if (typeof c === 'string') { const p = parseColor(c); return { r: p.r, g: p.g, b: p.b } }
  if (!c || typeof c !== 'object') throw new Error(`in set_${what}: Required value missing at color`)
  return { r: clamp01(num(c.r, what)), g: clamp01(num(c.g, what)), b: clamp01(num(c.b, what)) }
}
function rgbaOf(c, what) {
  if (typeof c === 'string') return parseColor(c)
  return { ...rgbOf(c, what), a: c.a === undefined ? 1 : clamp01(num(c.a, what)) }
}

function paintOf(p, what) {
  if (!p || typeof p !== 'object') throw new Error(`in set_${what}: Expected object, received ${p === null ? 'null' : typeof p}`)
  const o = { type: p.type, visible: p.visible !== false, opacity: p.opacity === undefined ? 1 : clamp01(num(p.opacity, what)), blendMode: p.blendMode || 'NORMAL' }
  if (p.type === 'SOLID') {
    // (a colour with its own transparency isn't in the rules, but what is meant is clear)
    if (p.opacity === undefined && p.color && p.color.a !== undefined) o.opacity = clamp01(num(p.color.a, what))
    o.color = rgbOf(p.color, what)
    o.boundVariables = p.boundVariables ? copy(p.boundVariables) : {}
  } else if (/^GRADIENT_(LINEAR|RADIAL|ANGULAR|DIAMOND)$/.test(p.type)) {
    if (!Array.isArray(p.gradientStops) || !p.gradientStops.length) throw new Error(`in set_${what}: Required value missing at gradientStops`)
    o.gradientStops = p.gradientStops.map(s => ({ position: num(s.position, what), color: rgbaOf(s.color, what), boundVariables: s.boundVariables ? copy(s.boundVariables) : {} }))
    let t = p.gradientTransform
    if (!t && p.gradientHandlePositions) t = fromHandles(p.type, p.gradientHandlePositions)
    o.gradientTransform = t ? transformOf(t, what) : [[1, 0, 0], [0, 1, 0]]
  } else if (p.type === 'IMAGE' || p.type === 'VIDEO') {
    o.scaleMode = p.scaleMode || 'FILL'
    o.imageHash = p.imageHash === undefined ? null : p.imageHash
    if (o.scaleMode === 'CROP') o.imageTransform = p.imageTransform ? transformOf(p.imageTransform, what) : [[1, 0, 0], [0, 1, 0]]
    if (o.scaleMode === 'TILE') o.scalingFactor = p.scalingFactor === undefined ? 0.5 : num(p.scalingFactor, what)
    if (o.scaleMode !== 'CROP') o.rotation = p.rotation || 0
    o.filters = Object.assign({ exposure: 0, contrast: 0, saturation: 0, temperature: 0, tint: 0, highlights: 0, shadows: 0 }, p.filters || {})
  } else if (p.type === undefined) throw new Error(`in set_${what}: Required value missing at type`)
  else return copy(p)
  return o
}
function transformOf(t, what) {
  if (!Array.isArray(t) || t.length < 2 || t[0].length !== 3 || t[1].length !== 3) throw new Error(`in set_${what}: Expected a transform [[a, b, c], [d, e, f]]`)
  return [t[0].map(v => num(v, what)), t[1].map(v => num(v, what))]
}
function inverse(m) {
  const [[a, c, e], [b, d, f]] = m, k = a * d - b * c
  if (Math.abs(k) < 1e-12) return [[1, 0, 0], [0, 1, 0]]
  return [[d / k, -c / k, (c * f - d * e) / k], [-b / k, a / k, (b * e - a * f) / k]]
}
function times(m, n) {
  const [[a, c, e], [b, d, f]] = m, [[g, i, k], [h, j, l]] = n
  return [[a * g + c * h, a * i + c * j, a * k + c * l + e], [b * g + d * h, b * i + d * j, b * k + d * l + f]]
}
/** The three points of Figma's web service, as the matrix the plugins know. */
function fromHandles(type, h) {
  const [a, b, c] = h
  return inverse(type === 'GRADIENT_LINEAR' ? [[b.x - a.x, c.x - a.x, a.x - (c.x - a.x) / 2], [b.y - a.y, c.y - a.y, a.y - (c.y - a.y) / 2]]
    : [[(b.x - a.x) * 2, (c.x - a.x) * 2, a.x * 3 - b.x - c.x], [(b.y - a.y) * 2, (c.y - a.y) * 2, a.y * 3 - b.y - c.y]])
}
const paintsOf = (v, what) => { if (v === mixed) throw new Error(`in set_${what}: figma.mixed can't be set`); if (!Array.isArray(v)) throw new Error(`in set_${what}: Expected array, received ${v === null ? 'null' : typeof v}`); return freeze(v.map(p => paintOf(p, what))) }

function effectOf(e) {
  const what = 'effects'
  if (!e || typeof e !== 'object') throw new Error('in set_effects: Expected object')
  const o = copy(e)
  o.visible = e.visible !== false
  if (o.radius !== undefined) o.radius = Math.max(0, num(o.radius, what))
  if (e.type === 'DROP_SHADOW' || e.type === 'INNER_SHADOW') {
    o.color = rgbaOf(e.color || { r: 0, g: 0, b: 0, a: 0.25 }, what)
    o.offset = { x: num(e.offset ? e.offset.x : 0, what), y: num(e.offset ? e.offset.y : 0, what) }
    if (o.radius === undefined) o.radius = 0
    o.spread = e.spread === undefined ? 0 : num(e.spread, what)
    o.blendMode = e.blendMode || 'NORMAL'
    if (e.type === 'DROP_SHADOW') o.showShadowBehindNode = !!e.showShadowBehindNode
    o.boundVariables = e.boundVariables ? copy(e.boundVariables) : {}
  } else if (e.type === 'LAYER_BLUR' || e.type === 'BACKGROUND_BLUR') { if (o.radius === undefined) o.radius = 0; o.blurType = e.blurType || 'NORMAL'; o.boundVariables = e.boundVariables ? copy(e.boundVariables) : {} }
  else if (['NOISE', 'TEXTURE', 'GLASS', 'SHADER'].indexOf(e.type) < 0) throw new Error(`in set_effects: Invalid effect type '${e.type}'`)
  return o
}

const NAMED = { black: '#000', white: '#fff', red: '#f00', green: '#008000', blue: '#00f', yellow: '#ff0', orange: '#ffa500', purple: '#800080', pink: '#ffc0cb', gray: '#808080', grey: '#808080', cyan: '#0ff', magenta: '#f0f', lime: '#0f0', teal: '#008080', navy: '#000080', maroon: '#800000', olive: '#808000', silver: '#c0c0c0', transparent: '#0000' }
function parseColor(s) {
  let t = String(s).trim().toLowerCase()
  if (NAMED[t]) t = NAMED[t]
  let m = /^#?([0-9a-f]{3,8})$/.exec(t)
  if (m) {
    let h = m[1]
    if (h.length === 3 || h.length === 4) h = h.split('').map(c => c + c).join('')
    if (h.length === 6 || h.length === 8) { const v = i => parseInt(h.substr(i, 2), 16) / 255; return { r: v(0), g: v(2), b: v(4), a: h.length === 8 ? v(6) : 1 } }
  }
  m = /^(rgb|hsl|hwb)a?\(([^)]*)\)$/.exec(t)
  if (m) {
    const p = m[2].split(/[\s,\/]+/).filter(Boolean)
    const pct = (x, of) => x.endsWith('%') ? parseFloat(x) / 100 : parseFloat(x) / of
    const a = p[3] === undefined ? 1 : clamp01(pct(p[3], 1))
    if (m[1] === 'rgb') return { r: clamp01(pct(p[0], 255)), g: clamp01(pct(p[1], 255)), b: clamp01(pct(p[2], 255)), a }
    const h = ((parseFloat(p[0]) % 360) + 360) % 360 / 360, q1 = clamp01(pct(p[1], 100)), q2 = clamp01(pct(p[2], 100))
    if (m[1] === 'hwb') { const g = hsl(h, 1, 0.5), k = q1 + q2 > 1 ? 1 / (q1 + q2) : 1, w = q1 * k, b = q2 * k; return { r: g.r * (1 - w - b) + w, g: g.g * (1 - w - b) + w, b: g.b * (1 - w - b) + w, a } }
    return { ...hsl(h, q1, q2), a }
  }
  throw new Error(`Invalid color: ${s}`)
}
function hsl(h, s, l) {
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q
  const f = t => { t = (t + 1) % 1; return t < 1 / 6 ? p + (q - p) * 6 * t : t < 1 / 2 ? q : t < 2 / 3 ? p + (q - p) * (2 / 3 - t) * 6 : p }
  return { r: f(h + 1 / 3), g: f(h), b: f(h - 1 / 3) }
}

// ---------------------------------------------------------------- the console

function inspect(v, depth = 0, seen = []) {
  switch (typeof v) {
    case 'string': return depth ? JSON.stringify(v) : v
    case 'function': return `[Function ${v.name || 'anonymous'}]`
    case 'symbol': return v === mixed ? 'figma.mixed' : String(v)
    case 'object': break
    default: return String(v)
  }
  if (v === null) return 'null'
  if (v instanceof Error) return depth ? `[${v}]` : `${v}${v.stack ? '\n' + v.stack : ''}`
  if (v[S]) return `${v[S].type} "${v[S].name}" (${v[S].id})`
  if (seen.indexOf(v) >= 0) return '[Circular]'
  if (v instanceof Date) return v.toISOString()
  if (v instanceof ArrayBuffer) return `ArrayBuffer(${v.byteLength})`
  if (v instanceof Promise) return 'Promise'
  if (v instanceof RegExp) return String(v)
  seen = seen.concat([v])
  const pad = '  '.repeat(depth + 1), end = '  '.repeat(depth)
  const wrap = (a, items, b) => { const line = items.join(', '); return !items.length ? a + b : line.length < 80 && line.indexOf('\n') < 0 ? `${a}${a === '[' ? '' : ' '}${line}${a === '[' ? '' : ' '}${b}` : `${a}\n${items.map(i => pad + i).join(',\n')}\n${end}${b}` }
  if (ArrayBuffer.isView(v)) return `${v.constructor.name}(${v.length || 0}) [${Array.from(v.slice ? v.slice(0, 16) : []).join(', ')}${v.length > 16 ? ', …' : ''}]`
  if (depth > 4) return Array.isArray(v) ? '[Array]' : '[Object]'
  if (Array.isArray(v)) return wrap('[', v.slice(0, 100).map(x => inspect(x, depth + 1, seen)).concat(v.length > 100 ? [`… ${v.length - 100} more`] : []), ']')
  if (v instanceof Map) return 'Map ' + wrap('{', Array.from(v, ([k, x]) => `${inspect(k, depth + 1, seen)} => ${inspect(x, depth + 1, seen)}`), '}')
  if (v instanceof Set) return 'Set ' + wrap('{', Array.from(v, x => inspect(x, depth + 1, seen)), '}')
  const name = v.constructor && v.constructor !== Object && v.constructor.name ? v.constructor.name + ' ' : ''
  const keys = Object.keys(v)
  return name + wrap('{', keys.slice(0, 100).map(k => { let x; try { x = inspect(v[k], depth + 1, seen) } catch (e) { x = `[${e}]` } return `${/^[A-Za-z_$][\w$]*$/.test(k) ? k : JSON.stringify(k)}: ${x}` }).concat(keys.length > 100 ? ['…'] : []), '}')
}
function say(level, args) {
  let list = Array.from(args)
  if (typeof list[0] === 'string' && /%[sdifoOjc]/.test(list[0])) { const rest = list.slice(1); const f = list[0].replace(/%([sdifoOjc%])/g, (m, c) => c === '%' ? '%' : !rest.length ? m : c === 'c' ? (rest.shift(), '') : c === 'd' || c === 'i' ? String(parseInt(rest.shift())) : c === 'f' ? String(parseFloat(rest.shift())) : inspect(rest.shift(), c === 's' ? 0 : 1)); list = [f, ...rest] }
  host('log', level + ' ' + '  '.repeat(folds) + list.map(v => inspect(v)).join(' '))
}
let folds = 0
const clocks = new Map(), counts = new Map()
globalThis.console = {
  log() { say('log', arguments) }, info() { say('log', arguments) }, debug() { say('log', arguments) }, dir(v) { say('log', [v]) }, warn() { say('warn', arguments) }, error() { say('error', arguments) }, trace() { say('log', [...arguments, '\n' + new Error().stack]) },
  table(v) { say('log', [v]) }, assert(ok, ...a) { if (!ok) say('error', ['Assertion failed:', ...a]) }, clear() { host('log', 'clear ') },
  group() { if (arguments.length) say('log', arguments); folds++ }, groupCollapsed() { if (arguments.length) say('log', arguments); folds++ }, groupEnd() { folds = Math.max(0, folds - 1) },
  time(n = 'default') { clocks.set(n, Date.now()) }, timeLog(n = 'default') { say('log', [`${n}: ${Date.now() - (clocks.get(n) || Date.now())} ms`]) }, timeEnd(n = 'default') { console.timeLog(n); clocks.delete(n) },
  count(n = 'default') { counts.set(n, (counts.get(n) || 0) + 1); say('log', [`${n}: ${counts.get(n)}`]) }, countReset(n = 'default') { counts.delete(n) },
}

// ---------------------------------------------------------------- time, answers that take time

let seq = 0
const timers = new Map()
let woken = Infinity
function wake() {
  let t = Infinity
  for (const x of timers.values()) if (x.at < t) t = x.at
  if (t < woken) { woken = t; host('wake', String(Math.max(0, Math.ceil(t - Date.now())))) }
}
function later(f, ms, args, every) {
  if (typeof f !== 'function') throw new TypeError('The callback must be a function')
  const id = ++seq
  ms = Math.max(0, Number(ms) || 0)
  timers.set(id, { f, args, at: Date.now() + ms, every: every ? Math.max(4, ms) : 0, n: id })
  wake()
  return id
}
globalThis.setTimeout = (f, ms, ...a) => later(f, ms, a, false)
globalThis.setInterval = (f, ms, ...a) => later(f, ms, a, true)
globalThis.clearTimeout = globalThis.clearInterval = id => { timers.delete(id) }
globalThis.queueMicrotask = globalThis.queueMicrotask || (f => { Promise.resolve().then(f) })
function tick() {
  woken = Infinity
  const now = Date.now()
  const due = Array.from(timers).filter(([, t]) => t.at <= now + 1).sort((a, b) => a[1].at - b[1].at || a[1].n - b[1].n)
  for (const [id, t] of due) {
    if (!timers.has(id) || closed) continue
    if (t.every) t.at = Math.max(now + 1, t.at + t.every); else timers.delete(id)
    guard(() => t.f(...t.args))
  }
  wake()
}
/** Runs a piece of the plugin's code: its mistake doesn't stop the others. */
function guard(f) { try { return f() } catch (e) { host('mistake', `${e && e.name ? `${e.name}: ${e.message}` : inspect(e)}\n${(e && e.stack) || ''}`) } }

const asks = new Map()
/** Something the app does beside the plugin: [what] with [bytes] along; the answer comes later. */
function ask(what, bytes) {
  return new Promise((yes, no) => {
    const id = ++seq
    asks.set(id, { yes, no })
    try { host('ask', JSON.stringify({ ...what, n: id }), bytes) } catch (e) { asks.delete(id); no(e) }
  })
}
function answered(e) {
  const a = asks.get(e.n)
  if (!a) return
  asks.delete(e.n)
  if (e.bad !== undefined) a.no(new Error(e.bad))
  else a.yes(e.bin ? host('take', String(e.n)) : e.v)
}

// ---------------------------------------------------------------- layers, as the app knows them

const all = new Map() // id → layer
const pages = []
let log = []
let entry = new Map() // id → what of it is to be told
let unsettled = false // sizes and places may have changed by what isn't told yet
let closed = false

const KINDS = {
  F: 'FRAME', G: 'GROUP', R: 'RECTANGLE', E: 'ELLIPSE', P: 'POLYGON', A: 'STAR', L: 'LINE', T: 'TEXT', V: 'VECTOR', C: 'COMPONENT', S: 'COMPONENT_SET', I: 'INSTANCE', X: 'SECTION', B: 'BOOLEAN_OPERATION',
}

/** One line of the app's: [id, kind, name, flags, x, y, width, height, rotation]. Flags: 1 shown, 2 locked, 4 row, 8 column. */
function row(r, page) {
  let n = all.get(r[0])
  const type = KINDS[r[1]]
  if (!n || n[S].type !== type && !(n[S].type === 'SECTION' && type === 'FRAME')) {
    const was = n
    n = make(type, r[0])
    if (was) { n[S].kids = was[S].kids; if (n[S].kids) for (const k of n[S].kids) k[S].parent = n; n[S].parent = was[S].parent; const p = n[S].parent; if (p) { p[S].kids[p[S].kids.indexOf(was)] = n; p[S].view = null } was[S].removed = true }
    all.set(r[0], n)
  }
  const s = n[S]
  s.name = r[2]; s.on = (r[3] & 1) !== 0; s.locked = (r[3] & 2) !== 0; s.stack = r[3] & 12
  s.x = r[4]; s.y = r[5]; s.w = r[6]; s.h = r[7]; s.rot = r[8]
  s.p = null; s.removed = false
  if (page) s.page = page
  return n
}

function make(type, id) {
  const n = Object.create(PROTO[type])
  n[S] = { id, type, name: '', on: true, locked: false, stack: 0, x: 0, y: 0, w: 100, h: 100, rot: 0, parent: null, kids: HOLDERS.has(type) ? [] : null, view: null, page: null, p: null, removed: false, more: null, data: undefined }
  return n
}
const HOLDERS = new Set(['FRAME', 'GROUP', 'COMPONENT', 'COMPONENT_SET', 'INSTANCE', 'SECTION', 'BOOLEAN_OPERATION'])
const GROUPS = new Set(['GROUP', 'BOOLEAN_OPERATION'])

/** The layers of a page are asked for when somebody looks at them. */
function ready(page) {
  const s = page[S]
  if (s.loaded) return
  s.loaded = true
  const d = JSON.parse(host('page', s.id))
  const list = d.rows
  const made = list.map(r => row(r, page))
  s.kids = []
  for (let i = 0; i < made.length; i++) { const up = d.up[i], p = up < 0 ? page : made[up]; made[i][S].parent = p; p[S].kids.push(made[i]) }
  s.view = null
}
function readyAll() { for (const p of pages) ready(p) }

/** What the app says has changed: {pages, gone, rows, kids, geo}. */
function apply(d) {
  if (d.pages) {
    const old = new Map(pages.map(p => [p[S].id, p]))
    pages.length = 0
    for (const [id, name, more] of d.pages) {
      let p = old.get(id)
      if (!p) { p = make('PAGE', id); p[S].loaded = false; all.set(id, p) }
      p[S].name = name; p[S].more = more; p[S].parent = root
      pages.push(p); old.delete(id)
    }
    for (const p of old.values()) { p[S].removed = true; all.delete(p[S].id) }
    root[S].view = null
  }
  if (d.gone) for (const id of d.gone) { const n = all.get(id); if (n) { n[S].removed = true; n[S].parent = null; all.delete(id) } }
  if (d.rows) for (const r of d.rows) row(r, null)
  if (d.kids) for (const [id, list] of d.kids) {
    const p = all.get(id)
    if (!p || p[S].type === 'PAGE' && !p[S].loaded) continue
    p[S].kids = list.map(k => all.get(k)).filter(Boolean)
    p[S].view = null
    for (const k of p[S].kids) k[S].parent = p
  }
  if (d.geo) for (const g of d.geo) { const n = all.get(g[0]); if (n) { const s = n[S]; s.x = g[1]; s.y = g[2]; s.w = g[3]; s.h = g[4]; s.rot = g[5] } }
}

/** Main components something was changed in that isn't told yet. */
const stirred = new Set()
function stir(n) { for (let p = n; p; p = p[S].parent) if (p[S].type === 'COMPONENT') stirred.add(p[S].id) }
/** Whether the layer is a likeness of something in one of them: what is changed there shows here. */
function follows(n) {
  if (!stirred.size) return false
  let i = null
  for (let p = n; p; p = p[S].parent) if (p[S].type === 'INSTANCE') i = p
  if (!i) return false
  let w = wells.get(i)
  if (!w) wells.set(i, w = JSON.parse(host('wells', i[S].id)))
  return w.some(id => stirred.has(id))
}
let wells = new Map()
const kidsOf = n => { const s = n[S]; if (s.type === 'PAGE') ready(n); else if (s.type === 'DOCUMENT') return pages; return s.kids }
function view(n) { if (n[S].type === 'INSTANCE' && follows(n)) flush(); const k = kidsOf(n), s = n[S]; return s.view || (s.view = Object.freeze(k.slice())) }
function pageOf(n) { let p = n; while (p && p[S].type !== 'PAGE') p = p[S].parent; return p }

/** The layer by its number, wherever it is. */
function find(id) {
  if (typeof id !== 'string') return null
  const n = all.get(id)
  if (n) return n[S].removed ? null : n
  if (id === root[S].id || id === '0:0') return root
  for (const p of pages) if (!p[S].loaded) { const at = host('where', id); if (!at) return null; const q = all.get(at); if (q) ready(q); return all.get(id) || null }
  return null
}

/** Everything a layer has besides its place, asked for once; its neighbours come along, they are often next. */
function props(n) {
  const s = n[S]
  if (stirred.size && follows(n)) flush()
  if (s.p) return s.p
  if (s.type === 'PAGE' || s.type === 'DOCUMENT') return s.p = {}
  if (s.removed) throw new Error(`in get: The node with id "${s.id}" does not exist`)
  const ids = [s.id]
  const up = s.parent && s.parent[S].kids
  if (up && up.length > 1 && up.length < 4000) { const i = up.indexOf(n); for (let k = i + 1; k < up.length && ids.length < 24; k++) if (!up[k][S].p) ids.push(up[k][S].id) }
  if (s.kids) for (let k = 0; k < s.kids.length && ids.length < 32; k++) if (!s.kids[k][S].p) ids.push(s.kids[k][S].id)
  const d = JSON.parse(host('look', JSON.stringify(ids)))
  for (const id in d) { const m = all.get(id); if (m && !m[S].p) m[S].p = settleProps(d[id]) }
  if (!s.p) throw new Error(`in get: The node with id "${s.id}" does not exist`)
  return s.p
}
function settleProps(p) { for (const k in p) if (k !== 'runs') freeze(p[k]); return p }

function alive(n, what) { if (n[S].removed) throw new Error(`in ${what}: The node with id "${n[S].id}" does not exist`); if (closed) return }

/** [part] of the layer has to be told to the app. */
function mark(n, part) {
  const s = n[S]
  let e = entry.get(s.id)
  if (!e) { e = { n, parts: new Set() }; entry.set(s.id, e); stir(n) }
  e.parts.add(part)
  if (!unsettled && SHAPES.has(part) && moves(n, part)) unsettled = true
}
const SHAPES = new Set(['geo', 'size', 'layout', 'child', 'text', 'base', 'strokes'])
/** Whether a change of [part] may move or resize something else (or the layer itself). */
function moves(n, part) {
  const s = n[S], p = s.parent
  if (part === 'layout' || part === 'text') return true
  if (part === 'strokes') return s.stack !== 0
  if (p && (p[S].stack !== 0 || GROUPS.has(p[S].type))) return true
  return part === 'child' && s.stack !== 0
}
function placed(n) { const p = n[S].parent; if (n[S].stack || n[S].kids && n[S].kids.length || p && (p[S].stack || GROUPS.has(p[S].type)) || n[S].type === 'TEXT') unsettled = true }

function told(n, parts) {
  const s = n[S], o = {}, p = s.p
  for (const part of parts) {
    if (part === 'base') { o.name = s.name; o.visible = s.on; o.locked = s.locked }
    else if (part === 'geo') { o.x = s.x; o.y = s.y; o.rotation = s.rot }
    else if (part === 'size') { o.width = s.w; o.height = s.h }
    else if (part === 'text') { o.runs = p.runs; o.characters = p.characters; for (const k of PARTS.text) o[k] = p[k] }
    else if (part === 'data') o.data = s.data
    else for (const k of PARTS[part]) o[k] = p[k] === undefined ? null : p[k]
  }
  return o
}

/** The list of changes goes to the app; what came of them comes back. */
function flush() {
  if (grids.size) laidGrids()
  if (!log.length && !entry.size && !touched.size) { unsettled = false; return }
  const ops = log
  for (const [id, e] of entry) if (!e.n[S].removed) ops.push(['s', id, told(e.n, e.parts)])
  for (const t of touched) ops.push(TELL[t]())
  touched.clear()
  log = []; entry = new Map(); unsettled = false; stirred.clear(); wells.clear()
  const r = host('ops', JSON.stringify(ops))
  if (r) apply(JSON.parse(r))
}
/** Something the app does with the layers at once; returns what it says. */
function act(what) {
  flush()
  const d = JSON.parse(host('do', JSON.stringify(what)))
  apply(d)
  return d.v
}
const settle = () => { if (unsettled) flush() }
const known = (id, what) => { const n = find(id); if (!n) throw new Error(`in ${what}: nothing came of it`); return n }
