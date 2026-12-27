// Part 2: what each kind of layer can do.

const PARTS = {
  blend: ['opacity', 'blendMode', 'isMask', 'maskType', 'effects'],
  fills: ['fills'],
  strokes: ['strokes', 'strokeWeight', 'strokeTopWeight', 'strokeRightWeight', 'strokeBottomWeight', 'strokeLeftWeight', 'strokeAlign', 'strokeJoin', 'strokeCap', 'dashPattern'],
  corners: ['topLeftRadius', 'topRightRadius', 'bottomRightRadius', 'bottomLeftRadius', 'cornerSmoothing'],
  layout: ['layoutMode', 'layoutWrap', 'primaryAxisSizingMode', 'counterAxisSizingMode', 'primaryAxisAlignItems', 'counterAxisAlignItems', 'paddingLeft', 'paddingRight', 'paddingTop', 'paddingBottom', 'itemSpacing', 'counterAxisSpacing', 'itemReverseZIndex', 'fillsW', 'fillsH'],
  child: ['layoutAlign', 'layoutGrow', 'layoutPositioning', 'minWidth', 'maxWidth', 'minHeight', 'maxHeight'],
  frame: ['clipsContent', 'overflowDirection'],
  hold: ['constraints', 'constrainProportions'],
  shape: ['arcData', 'pointCount', 'innerRadius'],
  vector: ['paths', 'network'],
  text: ['textAlignHorizontal', 'textAlignVertical', 'textAutoResize', 'textTruncation', 'maxLines', 'paragraphSpacing', 'autoRename'],
  proto: ['reactions'],
  refs: ['componentPropertyReferences'],
  mode: ['varMode'],
}

const def = (o, name, get, set) => Object.defineProperty(o, name, { get, set: set || function () { throw new Error(`in set_${name}: Property "${name}" is read-only`) }, enumerable: true, configurable: true })
const method = (o, name, f) => Object.defineProperty(o, name, { value: f, enumerable: false, configurable: true, writable: true })

/** A property kept as it is said: [part] tells the app about it; [check] puts its value right. */
function field(o, name, part, check, fallback) {
  def(o, name, function () { const v = props(this)[name]; return v === undefined ? fallback : v }, function (v) {
    alive(this, `set_${name}`)
    const p = props(this), x = check ? check(v, name, this) : v
    if (p[name] === x) return
    p[name] = x
    mark(this, part)
  })
}
/** A property Noderaft has no use for: it keeps what the plugin puts there while it runs. */
function extra(o, name, fallback) {
  def(o, name, function () { const p = props(this); return p[name] === undefined ? typeof fallback === 'function' ? fallback.call(this) : fallback : p[name] }, function (v) { props(this)[name] = freeze(copy(v)) })
}
const alias = (o, name, of) => def(o, name, function () { return this[of] }, function (v) { this[of] = v })

const number = (v, name) => num(v, name)
const positive = (v, name) => { const n = num(v, name); if (n < 0) throw new Error(`in set_${name}: Expected number to be at least 0, received ${n}`); return n }
const maybe = (v, name) => v === null || v === undefined ? null : positive(v, name)
const flag = (v, name) => { if (typeof v !== 'boolean') throw new Error(`in set_${name}: Expected boolean, received ${v === null ? 'null' : typeof v}`); return v }
const among = (...list) => (v, name) => oneOf(v, list, name)
const text = v => String(v)

// ---------------------------------------------------------------- everything

const Base = {}
def(Base, 'id', function () { return this[S].id })
def(Base, 'type', function () { return this[S].type })
def(Base, 'name', function () { return this[S].name }, function (v) { alive(this, 'set_name'); if (typeof v !== 'string') throw new Error(`in set_name: Expected string, received ${v === null ? 'null' : typeof v}`); this[S].name = v; if (this[S].type === 'TEXT') props(this).autoRename = false; mark(this, 'base') })
def(Base, 'parent', function () { return this[S].removed ? null : this[S].parent })
def(Base, 'removed', function () { return this[S].removed })
def(Base, 'isAsset', function () { return this[S].type === 'VECTOR' })
method(Base, 'toString', function () { return `${this[S].type} "${this[S].name}"` })
method(Base, 'toJSON', function () { return { id: this[S].id } })
method(Base, 'getTopLevelFrame', function () { let n = this; while (n[S].parent && n[S].parent[S].type !== 'PAGE') n = n[S].parent; return ['FRAME', 'COMPONENT', 'COMPONENT_SET', 'INSTANCE', 'SECTION'].indexOf(n[S].type) >= 0 ? n : undefined })
method(Base, 'setRelaunchData', function (d) { data(this).relaunch = Object.assign({}, d); mark(this, 'data') })
method(Base, 'getRelaunchData', function () { return Object.assign({}, data(this).relaunch) })

/** What plugins have written down on the layer: {own: {key: value}, shared: {space: {key: value}}}. */
function data(n) { const s = n[S]; if (s.data === undefined) s.data = JSON.parse(host('data', s.id) || '{}'); return s.data }
method(Base, 'getPluginData', function (k) { const d = data(this).own; return (d && d[k]) || '' })
method(Base, 'setPluginData', function (k, v) { alive(this, 'setPluginData'); if (typeof v !== 'string') throw new Error(`in setPluginData: Expected argument #2 to be a string, received ${typeof v}`); const d = data(this); d.own = d.own || {}; if (v === '') delete d.own[k]; else d.own[k] = v; mark(this, 'data') })
method(Base, 'getPluginDataKeys', function () { return Object.keys(data(this).own || {}) })
method(Base, 'getSharedPluginData', function (space, k) { const d = data(this).shared; return (d && d[space] && d[space][k]) || '' })
method(Base, 'setSharedPluginData', function (space, k, v) { alive(this, 'setSharedPluginData'); const d = data(this); d.shared = d.shared || {}; const x = d.shared[space] = d.shared[space] || {}; if (v === '') delete x[k]; else x[k] = String(v); mark(this, 'data') })
method(Base, 'getSharedPluginDataKeys', function (space) { const d = data(this).shared; return Object.keys((d && d[space]) || {}) })
method(Base, 'getDevResourcesAsync', async function () { return [] })
for (const k of ['addDevResourceAsync', 'editDevResourceAsync', 'deleteDevResourceAsync', 'setDevResourcePreviewAsync']) method(Base, k, async function () {})

// ---------------------------------------------------------------- those that hold others

const Holder = {}
def(Holder, 'children', function () { return view(this) })
/** Every layer inside, parents before their children, the lowest first. */
function walk(n, f) {
  const k = view(n)
  for (let i = 0; i < k.length; i++) {
    const c = k[i], s = c[S]
    if (s.removed) continue
    if (hidden && !s.on && inside(c)) continue
    if (f(c) === true) return true
    if ((s.kids && s.kids.length || s.type === 'PAGE') && walk(c, f)) return true
  }
  return false
}
let hidden = false // figma.skipInvisibleInstanceChildren
function inside(n) { let p = n[S].parent; while (p) { if (p[S].type === 'INSTANCE') return p; p = p[S].parent } return null }
method(Holder, 'findAll', function (f) { const out = []; walk(this, n => { if (!f || f(n)) out.push(n) }); return out })
method(Holder, 'findOne', function (f) { let r = null; walk(this, n => { if (f(n)) { r = n; return true } }); return r })
method(Holder, 'findChildren', function (f) { return view(this).filter(n => !f || f(n)) })
method(Holder, 'findChild', function (f) { return view(this).find(n => f(n)) || null })
method(Holder, 'findAllWithCriteria', function (c) {
  const types = c && c.types ? new Set(c.types) : null, own = c && c.pluginData, shared = c && c.sharedPluginData
  const out = []
  walk(this, n => {
    if (types && !types.has(n[S].type)) return
    if (own) { const k = n.getPluginDataKeys(); if (own.keys ? !own.keys.some(x => k.indexOf(x) >= 0) : !k.length) return }
    if (shared) { const k = n.getSharedPluginDataKeys(shared.namespace); if (shared.keys ? !shared.keys.some(x => k.indexOf(x) >= 0) : !k.length) return }
    out.push(n)
  })
  return out
})
method(Holder, 'findWidgetNodesByWidgetId', () => [])
method(Holder, 'appendChild', function (c) { put(this, c, undefined, 'appendChild') })
method(Holder, 'insertChild', function (i, c) { put(this, c, i, 'insertChild') })

function put(p, c, at, what) {
  alive(p, what)
  if (!c || !c[S]) throw new Error(`in ${what}: Expected node, got ${c === null ? 'null' : typeof c}`)
  alive(c, what)
  const ps = p[S], cs = c[S]
  if (cs.type === 'PAGE' || cs.type === 'DOCUMENT') throw new Error(`in ${what}: Cannot move a page into a layer`)
  for (let q = p; q; q = q[S].parent) if (q === c) throw new Error(`in ${what}: A node cannot be added to itself or to a layer inside it`)
  if (ps.type === 'INSTANCE' || inside(p)) throw new Error(`in ${what}: Cannot move node. New parent is an instance or is inside of an instance`)
  if (inside(c)) throw new Error(`in ${what}: Cannot move node. The node is inside of an instance`)
  if (ps.type === 'COMPONENT_SET' && cs.type !== 'COMPONENT') throw new Error(`in ${what}: Only components can be in a component set`)
  const kids = kidsOf(p), old = cs.parent
  if (at === undefined) at = kids.length - (old === p ? 1 : 0)
  at = Math.floor(num(at, 'index'))
  if (at < 0 || at > kids.length) throw new Error(`in ${what}: Index must be between 0 and the number of children`)
  if (old) {
    stir(old)
    const o = old[S].kids, i = o.indexOf(c)
    if (old === p && (i === at)) return
    o.splice(i, 1); old[S].view = null
    // (counted among those that were there before the layer was taken from among them)
    if (old === p) at = Math.min(at, kids.length)
  }
  placed(c)
  kids.splice(at, 0, c); ps.view = null; cs.parent = p
  log.push(['p', cs.id, ps.id, at]); stir(c)
  if (ps.p && ps.p.layoutMode === 'GRID') grids.add(p)
  placed(c)
  if (old && old !== p) emptied(old)
}
/** A group with nothing in it is no more. */
function emptied(p) { const s = p[S]; if (GROUPS.has(s.type) && !s.kids.length && !s.removed) drop(p) }
function drop(n) {
  const s = n[S], p = s.parent
  placed(n); stir(n)
  if (p) { const k = p[S].kids; k.splice(k.indexOf(n), 1); p[S].view = null }
  ;(function gone(x) { x[S].removed = true; all.delete(x[S].id); entry.delete(x[S].id); if (x[S].kids) x[S].kids.forEach(gone) })(n)
  log.push(['d', s.id])
  if (p) emptied(p)
}

// ---------------------------------------------------------------- what every layer on a page has

const Scene = {}
def(Scene, 'visible', function () { return this[S].on }, function (v) { alive(this, 'set_visible'); v = flag(v, 'visible'); if (this[S].on !== v) { this[S].on = v; mark(this, 'base'); placed(this) } })
def(Scene, 'locked', function () { return this[S].locked }, function (v) { alive(this, 'set_locked'); this[S].locked = flag(v, 'locked'); mark(this, 'base') })
extra(Scene, 'expanded', false)
extra(Scene, 'exportSettings', [])
extra(Scene, 'devStatus', null)
extra(Scene, 'annotations', [])
extra(Scene, 'measurements', [])
for (const k of ['transform3d', 'transformOrigin', 'animations', 'timelines', 'manualKeyframeTracks']) extra(Scene, k, null)
extra(Scene, 'animationStyles', [])
def(Scene, 'stuckNodes', () => [])
def(Scene, 'attachedConnectors', () => [])

/** Moves a group: it has no place of its own, what is in it has. */
function shift(n, dx, dy) { const s = n[S]; s.x += dx; s.y += dy; mark(n, 'geo'); if (GROUPS.has(s.type)) for (const k of s.kids) shift(k, dx, dy) }
def(Scene, 'x', function () { settle(); return this[S].x }, function (v) { alive(this, 'set_x'); v = num(v, 'x'); settle(); const d = v - this[S].x; if (d) shift(this, d, 0) })
def(Scene, 'y', function () { settle(); return this[S].y }, function (v) { alive(this, 'set_y'); v = num(v, 'y'); settle(); const d = v - this[S].y; if (d) shift(this, 0, d) })
def(Scene, 'width', function () { settle(); return this[S].w })
def(Scene, 'height', function () { settle(); return this[S].h })
/** The nearest frame or page around: places are counted from its corner, groups don't matter. */
function around(n) { let p = n[S].parent; while (p && GROUPS.has(p[S].type)) p = p[S].parent; return p && p[S].type !== 'PAGE' && p[S].type !== 'DOCUMENT' ? p : null }
function relative(n) { const s = n[S]; if (!s.rot) return [[1, 0, s.x], [0, 1, s.y]]; const a = s.rot * Math.PI / 180, c = Math.cos(a), i = Math.sin(a); return [[c, i, s.x], [-i, c, s.y]] }
function absolute(n) { let m = relative(n); for (let p = around(n); p; p = around(p)) m = times(relative(p), m); return m }
def(Scene, 'relativeTransform', function () { settle(); return relative(this) }, function (t) {
  alive(this, 'set_relativeTransform')
  const m = transformOf(t, 'relativeTransform')
  this.rotation = Math.atan2(-m[1][0], m[0][0]) * 180 / Math.PI
  this.x = m[0][2]; this.y = m[1][2]
})
def(Scene, 'absoluteTransform', function () { settle(); return absolute(this) })
function boxOf(n) {
  const m = absolute(n), s = n[S]
  if (!m[0][1] && !m[1][0]) return { x: m[0][2], y: m[1][2], width: s.w, height: s.h }
  const xs = [], ys = []
  for (const [u, v] of [[0, 0], [s.w, 0], [0, s.h], [s.w, s.h]]) { xs.push(m[0][0] * u + m[0][1] * v + m[0][2]); ys.push(m[1][0] * u + m[1][1] * v + m[1][2]) }
  const x = Math.min(...xs), y = Math.min(...ys)
  return { x, y, width: Math.max(...xs) - x, height: Math.max(...ys) - y }
}
def(Scene, 'absoluteBoundingBox', function () { settle(); return boxOf(this) })
def(Scene, 'absoluteRenderBounds', function () { if (!this[S].on) return null; flush(); const r = JSON.parse(host('seen', this[S].id) || 'null'); return r && { x: r[0], y: r[1], width: r[2], height: r[3] } })
def(Scene, 'rotation', function () { return this[S].rot }, function (v) {
  alive(this, 'set_rotation')
  v = num(v, 'rotation') % 360; if (v > 180) v -= 360; if (v <= -180) v += 360
  if (Math.abs(v) < 1e-9) v = 0
  if (v === this[S].rot) return
  if (GROUPS.has(this[S].type)) { act({ k: 'rotate', id: this[S].id, v: v - this[S].rot }); this[S].rot = v; return }
  this[S].rot = v; mark(this, 'geo'); placed(this)
})
function resize(n, w, h, held, what) {
  alive(n, what)
  w = num(w, what); h = num(h, what)
  const s = n[S], line = s.type === 'LINE'
  if (w < 0.01 && !line || h < 0.01 && !line) { if (w < 0 || h < 0) throw new Error(`in ${what}: Expected width and height to be at least 0.01`); w = Math.max(0.01, w); h = Math.max(0.01, h) }
  if (line) h = 0
  settle()
  if (s.w === w && s.h === h) return
  if (s.type === 'TEXT') { const p = props(n); if (p.textAutoResize === 'WIDTH_AND_HEIGHT' || p.textAutoResize === 'HEIGHT' && s.h !== h) { p.textAutoResize = s.h !== h && s.w === w || p.textAutoResize === 'HEIGHT' || Math.abs(h - s.h) > 0.5 ? 'NONE' : 'HEIGHT'; mark(n, 'text') } }
  if (s.stack) {
    // A side set by hand no longer hugs what is inside
    const p = props(n), row = p.layoutMode === 'HORIZONTAL'
    // (but where the code has just said that it hugs and there is nothing in it yet, the number is only a number to begin with)
    const empty = !(s.kids && s.kids.length), sides = row ? ['primaryAxisSizingMode', 'counterAxisSizingMode'] : ['counterAxisSizingMode', 'primaryAxisSizingMode']
    ;[s.w !== w, s.h !== h].forEach((other, i) => { const k = sides[i]; if (other && p[k] !== 'FIXED' && !(empty && s.hugs && s.hugs[k])) { p[k] = 'FIXED'; mark(n, 'layout') } if (other && p[i ? 'fillsH' : 'fillsW']) { p[i ? 'fillsH' : 'fillsW'] = false; mark(n, 'layout') } })
  }
  const pinned = s.stack && s.kids && s.kids.some(k => props(k).layoutPositioning === 'ABSOLUTE')
  if (s.kids && s.kids.length && (!s.stack || pinned) && held !== false || s.type === 'INSTANCE') { act({ k: 'resize', id: s.id, w, h }); return }
  s.w = w; s.h = h
  mark(n, 'size'); placed(n)
}
method(Scene, 'resize', function (w, h) { resize(this, w, h, true, 'resize') })
method(Scene, 'resizeWithoutConstraints', function (w, h) { resize(this, w, h, false, 'resizeWithoutConstraints') })
method(Scene, 'rescale', function (k) { alive(this, 'rescale'); k = num(k, 'rescale'); if (k < 0.01) throw new Error('in rescale: Expected scale to be at least 0.01'); act({ k: 'rescale', id: this[S].id, v: k }) })
method(Scene, 'clone', function () { alive(this, 'clone'); return known(act({ k: 'clone', id: this[S].id, page: figma.currentPage.id }), 'clone') })
method(Scene, 'remove', function () { if (this[S].removed) return; if (inside(this)) throw new Error('in remove: Removing this node is not allowed'); drop(this) })
method(Scene, 'getCSSAsync', async function () { flush(); return JSON.parse(host('css', this[S].id)) })
method(Scene, 'exportAsync', function (o) { return exported(this, o) })
async function exported(n, o) {
  if (n[S].removed) throw new Error('in exportAsync: The node does not exist')
  o = o || { format: 'PNG' }
  const f = o.format || 'PNG'
  if (f === 'JSON_REST_V1') { flush(); return { document: rest(n), components: {}, componentSets: {}, schemaVersion: 0, styles: {} } }
  if (['PNG', 'JPG', 'SVG', 'SVG_STRING', 'PDF'].indexOf(f) < 0) throw new Error(`in exportAsync: Noderaft has no ${f} for plugins`)
  flush()
  return ask({ k: 'export', id: n[S].id, format: f, size: o.constraint || null })
}
/** A layer as Figma's web service would describe it. */
function rest(n) {
  const s = n[S], o = { id: s.id, name: s.name, type: s.type === 'POLYGON' ? 'REGULAR_POLYGON' : s.type }
  if (!s.on) o.visible = false
  if (s.type === 'PAGE') { o.type = 'CANVAS'; o.children = view(n).map(rest); return o }
  const p = props(n), b = boxOf(n)
  o.absoluteBoundingBox = b; o.relativeTransform = relative(n); o.size = { x: s.w, y: s.h }
  const paint = q => { const r = { blendMode: q.blendMode, type: q.type }; if (q.opacity !== 1) r.opacity = q.opacity; if (!q.visible) r.visible = false; if (q.color) r.color = { ...q.color, a: 1 }; if (q.gradientStops) { r.gradientStops = q.gradientStops.map(t => ({ color: t.color, position: t.position })); const i = inverse(q.gradientTransform), at = (x, y) => ({ x: i[0][0] * x + i[0][1] * y + i[0][2], y: i[1][0] * x + i[1][1] * y + i[1][2] }); r.gradientHandlePositions = q.type === 'GRADIENT_LINEAR' ? [at(0, 0.5), at(1, 0.5), at(0, 1)] : [at(0.5, 0.5), at(1, 0.5), at(0.5, 1)] } if (q.imageHash !== undefined) { r.imageRef = q.imageHash; r.scaleMode = q.scaleMode } return r }
  if (p.fills && p.fills !== mixed) o.fills = p.fills.map(paint)
  if (p.runs) { const f = p.runs[0][1]; o.characters = p.characters; o.fills = (f.fills || []).map(paint); o.style = { fontFamily: f.fontName.family, fontPostScriptName: null, fontWeight: weightOf(f.fontName.style), fontSize: f.fontSize, textAlignHorizontal: p.textAlignHorizontal, textAlignVertical: p.textAlignVertical, letterSpacing: f.letterSpacing.unit === 'PIXELS' ? f.letterSpacing.value : f.letterSpacing.value * f.fontSize / 100, lineHeightPx: f.lineHeight.unit === 'PIXELS' ? f.lineHeight.value : f.lineHeight.unit === 'PERCENT' ? f.lineHeight.value * f.fontSize / 100 : f.fontSize * 1.2 } }
  if (p.strokes) { o.strokes = p.strokes.map(paint); o.strokeWeight = p.strokeWeight; o.strokeAlign = p.strokeAlign }
  if (p.effects) o.effects = p.effects
  if (p.opacity !== undefined && p.opacity !== 1) o.opacity = p.opacity
  if (p.blendMode) o.blendMode = p.blendMode
  if (p.topLeftRadius !== undefined) { if (p.topLeftRadius === p.topRightRadius && p.topLeftRadius === p.bottomLeftRadius && p.topLeftRadius === p.bottomRightRadius) { if (p.topLeftRadius) o.cornerRadius = p.topLeftRadius } else o.rectangleCornerRadii = [p.topLeftRadius, p.topRightRadius, p.bottomRightRadius, p.bottomLeftRadius] }
  if (p.layoutMode && p.layoutMode !== 'NONE') for (const k of ['layoutMode', 'layoutWrap', 'primaryAxisSizingMode', 'counterAxisSizingMode', 'primaryAxisAlignItems', 'counterAxisAlignItems', 'paddingLeft', 'paddingRight', 'paddingTop', 'paddingBottom', 'itemSpacing']) o[k] = p[k]
  if (p.clipsContent !== undefined) o.clipsContent = p.clipsContent
  if (s.kids) o.children = s.kids.map(rest)
  return o
}

// tied to variables
def(Scene, 'boundVariables', function () {
  const p = props(this), o = Object.assign({}, p.bound)
  for (const k of ['fills', 'strokes']) { const list = (k === 'fills' && p.runs ? p.runs[0][1].fills : p[k]); const b = Array.isArray(list) ? list.filter(x => x.boundVariables && x.boundVariables.color).map(x => x.boundVariables.color) : []; if (b.length) o[k] = b }
  return o
})
method(Scene, 'setBoundVariable', function (f, v) {
  alive(this, 'setBoundVariable')
  const p = props(this)
  if (typeof v === 'string') v = varById(v)
  p.bound = Object.assign({}, p.bound)
  const many = ['fontSize', 'fontFamily', 'fontStyle', 'fontWeight', 'letterSpacing', 'lineHeight', 'paragraphSpacing', 'paragraphIndent'].indexOf(f) >= 0
  if (!v) { delete p.bound[f]; return }
  p.bound[f] = many ? [{ type: 'VARIABLE_ALIAS', id: v.id }] : { type: 'VARIABLE_ALIAS', id: v.id }
  const x = v.resolveForConsumer(this).value
  const text = this[S].type === 'TEXT'
  if (f === 'width') resize(this, x, this[S].h, true, 'resize')
  else if (f === 'height') resize(this, this[S].w, x, true, 'resize')
  else if (f === 'fontFamily' && text) this.fontName = { family: String(x), style: 'Regular' }
  else if (f === 'fontStyle' && text) { const n = this.getRangeFontName(0, Math.max(1, this.characters.length)); this.fontName = { family: n === mixed ? 'Inter' : n.family, style: String(x) } }
  else if (f === 'fontWeight' && text) { const n = this.getRangeFontName(0, Math.max(1, this.characters.length)); this.fontName = { family: n === mixed ? 'Inter' : n.family, style: styleOf(x) } }
  else if ((f === 'letterSpacing' || f === 'lineHeight') && text) this[f] = { unit: 'PIXELS', value: x }
  else if (f === 'opacity') this.opacity = x > 1 ? x / 100 : x
  else if (f in this) this[f] = x
  // (setting it by hand unties it; this wasn't by hand)
  p.bound[f] = many ? [{ type: 'VARIABLE_ALIAS', id: v.id }] : { type: 'VARIABLE_ALIAS', id: v.id }
})
def(Scene, 'inferredVariables', () => ({}))
def(Scene, 'explicitVariableModes', function () { const m = props(this).varMode, c = m && collections().find(c => c.modes.some(x => x.modeId === m)); return c ? { [c.id]: m } : {} })
def(Scene, 'resolvedVariableModes', function () { const o = {}; for (const c of collections()) o[c.id] = modeFor(this, c); return o })
method(Scene, 'setExplicitVariableModeForCollection', function (c, m) { props(this).varMode = m; mark(this, 'mode') })
method(Scene, 'clearExplicitVariableModeForCollection', function () { props(this).varMode = null; mark(this, 'mode') })
def(Scene, 'componentPropertyReferences', function () { return props(this).componentPropertyReferences || null }, function (v) { alive(this, 'set_componentPropertyReferences'); props(this).componentPropertyReferences = freeze(copy(v)); mark(this, 'refs'); flush() })

const Constrained = {}
field(Constrained, 'constraints', 'hold', v => { const all = ['MIN', 'CENTER', 'MAX', 'STRETCH', 'SCALE']; return freeze({ horizontal: oneOf(v.horizontal, all, 'constraints'), vertical: oneOf(v.vertical, all, 'constraints') }) })

const Sized = {}
field(Sized, 'constrainProportions', 'hold', flag, false)
def(Sized, 'targetAspectRatio', function () { return this.constrainProportions ? { x: this[S].w, y: this[S].h } : null })
method(Sized, 'lockAspectRatio', function () { this.constrainProportions = true })
method(Sized, 'unlockAspectRatio', function () { this.constrainProportions = false })
field(Sized, 'layoutAlign', 'child', among('MIN', 'CENTER', 'MAX', 'STRETCH', 'INHERIT'), 'INHERIT')
field(Sized, 'layoutGrow', 'child', positive, 0)
field(Sized, 'layoutPositioning', 'child', (v, name, n) => { oneOf(v, ['AUTO', 'ABSOLUTE'], name); if (v === 'ABSOLUTE' && !(n[S].parent && n[S].parent[S].stack)) throw new Error('in set_layoutPositioning: Can only set layoutPositioning = \'ABSOLUTE\' if the parent node has layoutMode !== NONE'); return v }, 'AUTO')
for (const k of ['minWidth', 'maxWidth', 'minHeight', 'maxHeight']) field(Sized, k, 'child', maybe, null)

/** Figma's one word for how a side is found: FIXED, HUG or FILL. */
function sizing(n, wide) {
  const s = n[S], up = s.parent && s.parent[S].stack, p = props(n)
  if (up && p.layoutPositioning !== 'ABSOLUTE') { const along = (up === 4) === wide; if (along ? p.layoutGrow > 0 : p.layoutAlign === 'STRETCH') return 'FILL' }
  if (s.stack) return p[(s.stack === 4) === wide ? 'primaryAxisSizingMode' : 'counterAxisSizingMode'] === 'AUTO' ? 'HUG' : 'FIXED'
  if (s.type === 'TEXT') return p.textAutoResize === 'WIDTH_AND_HEIGHT' || !wide && p.textAutoResize === 'HEIGHT' ? 'HUG' : 'FIXED'
  return 'FIXED'
}
function setSizing(n, wide, v, name) {
  alive(n, `set_${name}`)
  oneOf(v, ['FIXED', 'HUG', 'FILL'], name)
  const up_ = n[S].parent
  if (up_ && up_[S].p && up_[S].p.layoutMode === 'GRID') { props(n)[wide ? 'gridFillW' : 'gridFillH'] = v === 'FILL'; grids.add(up_); return }
  const s = n[S], up = s.parent && s.parent[S].stack, p = props(n)
  if (v === 'FILL' && !up) throw new Error(`in set_${name}: FILL can only be set on children of auto-layout frames`)
  if (v === 'HUG' && !s.stack && s.type !== 'TEXT') throw new Error(`in set_${name}: HUG can only be set on auto-layout frames and text children of auto-layout frames`)
  if (v !== 'FILL') settle()
  if (up) {
    const along = (up === 4) === wide
    if (along) p.layoutGrow = v === 'FILL' ? 1 : 0
    else if (v === 'FILL') p.layoutAlign = 'STRETCH'
    else if (p.layoutAlign === 'STRETCH') p.layoutAlign = 'INHERIT'
    mark(n, 'child')
  }
  if (s.stack) { const k = (s.stack === 4) === wide ? 'primaryAxisSizingMode' : 'counterAxisSizingMode'; const f = wide ? 'fillsW' : 'fillsH'
    // (one that hugged and now fills a frame that hugs, too, still says how much room it needs)
    p[f] = v === 'FILL' && (p[k] === 'AUTO' || p[f] === true); p[k] = v === 'HUG' ? 'AUTO' : 'FIXED'; (s.hugs = s.hugs || {})[k] = v === 'HUG'; mark(n, 'layout'); if (v === 'FIXED') mark(n, 'size') }
  else if (s.type === 'TEXT') {
    if (wide) p.textAutoResize = v === 'HUG' ? 'WIDTH_AND_HEIGHT' : p.textAutoResize === 'WIDTH_AND_HEIGHT' ? 'HEIGHT' : p.textAutoResize
    else if (v === 'HUG') { if (p.textAutoResize === 'NONE' || p.textAutoResize === 'TRUNCATE') p.textAutoResize = 'HEIGHT' } else p.textAutoResize = 'NONE'
    mark(n, 'text')
  }
}
def(Sized, 'layoutSizingHorizontal', function () { return sizing(this, true) }, function (v) { setSizing(this, true, v, 'layoutSizingHorizontal') })
def(Sized, 'layoutSizingVertical', function () { return sizing(this, false) }, function (v) { setSizing(this, false, v, 'layoutSizingVertical') })

const Blend = {}
field(Blend, 'opacity', 'blend', (v, k) => clamp01(num(v, k)), 1)
field(Blend, 'blendMode', 'blend', among(...BLENDS), 'PASS_THROUGH')
field(Blend, 'isMask', 'blend', flag, false)
field(Blend, 'maskType', 'blend', among('ALPHA', 'VECTOR', 'LUMINANCE'), 'ALPHA')
field(Blend, 'effects', 'blend', v => { if (!Array.isArray(v)) throw new Error('in set_effects: Expected array'); return freeze(v.map(effectOf)) }, freeze([]))
styled(Blend, 'effectStyleId', 'setEffectStyleIdAsync', 'EFFECT', (n, s) => { n.effects = s.effects })

const Filled = {}
def(Filled, 'fills', function () { return props(this).fills }, function (v) { alive(this, 'set_fills'); const p = props(this); p.fills = paintsOf(v, 'fills'); p.fillStyleId = ''; mark(this, 'fills') })
method(Filled, 'setFillsAsync', async function (v) { this.fills = v })
styled(Filled, 'fillStyleId', 'setFillStyleIdAsync', 'PAINT', (n, s) => { n.fills = s.paints })

const Stroked = {}
def(Stroked, 'strokes', function () { return props(this).strokes }, function (v) { alive(this, 'set_strokes'); const p = props(this); p.strokes = paintsOf(v, 'strokes'); p.strokeStyleId = ''; mark(this, 'strokes') })
method(Stroked, 'setStrokesAsync', async function (v) { this.strokes = v })
styled(Stroked, 'strokeStyleId', 'setStrokeStyleIdAsync', 'PAINT', (n, s) => { n.strokes = s.paints })
def(Stroked, 'strokeWeight', function () { const p = props(this); return p.strokeTopWeight !== undefined && (p.strokeTopWeight !== p.strokeRightWeight || p.strokeTopWeight !== p.strokeBottomWeight || p.strokeTopWeight !== p.strokeLeftWeight) ? mixed : p.strokeWeight }, function (v) {
  alive(this, 'set_strokeWeight'); v = positive(v, 'strokeWeight'); const p = props(this); p.strokeWeight = v
  if (p.strokeTopWeight !== undefined) p.strokeTopWeight = p.strokeRightWeight = p.strokeBottomWeight = p.strokeLeftWeight = v
  mark(this, 'strokes')
})
field(Stroked, 'strokeAlign', 'strokes', among('CENTER', 'INSIDE', 'OUTSIDE'), 'INSIDE')
field(Stroked, 'strokeJoin', 'strokes', (v, k) => v === mixed ? 'MITER' : oneOf(v, ['MITER', 'BEVEL', 'ROUND'], k), 'MITER')
field(Stroked, 'strokeCap', 'strokes', (v, k) => oneOf(v, ['NONE', 'ROUND', 'SQUARE', 'ARROW_LINES', 'ARROW_EQUILATERAL', 'DIAMOND_FILLED', 'TRIANGLE_FILLED', 'CIRCLE_FILLED'], k), 'NONE')
field(Stroked, 'dashPattern', 'strokes', v => freeze(Array.from(v, x => positive(x, 'dashPattern'))), freeze([]))
extra(Stroked, 'strokeMiterLimit', 4)
extra(Stroked, 'complexStrokeProperties', null)
extra(Stroked, 'variableWidthStrokeProperties', null)
def(Stroked, 'fillGeometry', function () { flush(); return freeze(JSON.parse(host('outline', this[S].id))) })
def(Stroked, 'strokeGeometry', function () { flush(); return freeze(JSON.parse(host('strokeOutline', this[S].id) || '[]')) })
method(Stroked, 'outlineStroke', function () { alive(this, 'outlineStroke'); const id = act({ k: 'outlineStroke', id: this[S].id }); return id ? find(id) : null })

const Sides = {}
for (const k of ['strokeTopWeight', 'strokeRightWeight', 'strokeBottomWeight', 'strokeLeftWeight']) field(Sides, k, 'strokes', positive, 0)

const Cornered = {}
def(Cornered, 'cornerRadius', function () { const p = props(this); if (p.topLeftRadius === undefined) return p.cornerRadius || 0; return p.topLeftRadius === p.topRightRadius && p.topLeftRadius === p.bottomLeftRadius && p.topLeftRadius === p.bottomRightRadius ? p.topLeftRadius : mixed }, function (v) {
  alive(this, 'set_cornerRadius'); v = positive(v, 'cornerRadius'); const p = props(this)
  p.topLeftRadius = p.topRightRadius = p.bottomLeftRadius = p.bottomRightRadius = v
  mark(this, 'corners')
})
field(Cornered, 'cornerSmoothing', 'corners', (v, k) => clamp01(num(v, k)), 0)
const FourCorners = {}
for (const k of ['topLeftRadius', 'topRightRadius', 'bottomLeftRadius', 'bottomRightRadius']) field(FourCorners, k, 'corners', positive, 0)

const Reacting = {}
field(Reacting, 'reactions', 'proto', v => freeze(copy(v || [])), freeze([]))
method(Reacting, 'setReactionsAsync', async function (v) { this.reactions = v })

const Framed = {}
def(Framed, 'layoutMode', function () { return props(this).layoutMode || 'NONE' }, function (v) {
  alive(this, 'set_layoutMode')
  oneOf(v, ['NONE', 'HORIZONTAL', 'VERTICAL', 'GRID'], 'layoutMode')
  const s = this[S], p = props(this), was = p.layoutMode || 'NONE'
  if (v === was) return
  settle()
  if (v === 'GRID') grids.add(this)
  p.layoutMode = v; s.stack = v === 'HORIZONTAL' ? 4 : v === 'VERTICAL' ? 8 : 0
  if (was === 'NONE') { p.primaryAxisSizingMode = 'AUTO'; p.counterAxisSizingMode = 'AUTO' }
  mark(this, 'layout')
})
field(Framed, 'layoutWrap', 'layout', among('NO_WRAP', 'WRAP'), 'NO_WRAP')
for (const k of ['primaryAxisSizingMode', 'counterAxisSizingMode']) { const which = among('FIXED', 'AUTO'); field(Framed, k, 'layout', (v, name, n) => { v = which(v, name, n); (n[S].hugs = n[S].hugs || {})[k] = v === 'AUTO'; return v }, 'AUTO') }
field(Framed, 'primaryAxisAlignItems', 'layout', among('MIN', 'MAX', 'CENTER', 'SPACE_BETWEEN'), 'MIN')
field(Framed, 'counterAxisAlignItems', 'layout', among('MIN', 'MAX', 'CENTER', 'BASELINE'), 'MIN')
extra(Framed, 'counterAxisAlignContent', 'AUTO')
for (const k of ['paddingLeft', 'paddingRight', 'paddingTop', 'paddingBottom']) field(Framed, k, 'layout', positive, 0)
def(Framed, 'horizontalPadding', function () { return this.paddingLeft }, function (v) { this.paddingLeft = v; this.paddingRight = v })
def(Framed, 'verticalPadding', function () { return this.paddingTop }, function (v) { this.paddingTop = v; this.paddingBottom = v })
field(Framed, 'itemSpacing', 'layout', (v, k) => v === 'AUTO' ? 0 : num(v, k), 0)
field(Framed, 'counterAxisSpacing', 'layout', maybe, null)
field(Framed, 'itemReverseZIndex', 'layout', flag, false)
extra(Framed, 'strokesIncludedInLayout', false)
for (const [k, v] of Object.entries({ gridAutoTracks: 'NONE', gridItemsPositioning: 'AUTO', detachedInfo: null, scene3d: null, layoutGrids: [], guides: [], gridStyleId: '', numberOfFixedChildren: 0, overlayPositionType: 'CENTER', overlayBackground: { type: 'NONE' }, overlayBackgroundInteraction: 'NONE', inferredAutoLayout: null })) extra(Framed, k, freeze(v))
method(Framed, 'setGridStyleIdAsync', async function (id) { this.gridStyleId = id })
field(Framed, 'clipsContent', 'frame', flag, true)
field(Framed, 'overflowDirection', 'frame', among('NONE', 'HORIZONTAL', 'VERTICAL', 'BOTH'), 'NONE')
alias(Framed, 'backgrounds', 'fills')
alias(Framed, 'backgroundStyleId', 'fillStyleId')
extra(Framed, 'isExposedInstance', false)

// Figma's grid: Noderaft has no layout like it, so it is worked out here and its layers are put in their cells

const grids = new Set()
for (const [k, v] of [['gridRowCount', 1], ['gridColumnCount', 2], ['gridRowGap', 0], ['gridColumnGap', 0], ['gridRowSizes', null], ['gridColumnSizes', null]]) def(Framed, k, function () {
  const p = props(this)
  if (k === 'gridRowSizes' || k === 'gridColumnSizes') { const n = this[k === 'gridRowSizes' ? 'gridRowCount' : 'gridColumnCount']; p[k] = p[k] || []; while (p[k].length < n) p[k].push({ type: 'FLEX', value: 1 }); p[k].length = n; grids.add(this); return p[k] }
  return p[k] === undefined ? v : p[k]
}, function (x) { alive(this, `set_${k}`); props(this)[k] = Array.isArray(x) ? copy(x) : num(x, k); grids.add(this) })
const CELL = { gridRowAnchorIndex: -1, gridColumnAnchorIndex: -1, gridRowSpan: 1, gridColumnSpan: 1, gridChildHorizontalAlign: 'AUTO', gridChildVerticalAlign: 'AUTO' }
for (const k in CELL) def(Sized, k, function () { const v = props(this)[k]; return v === undefined ? CELL[k] : v }, function (v) { props(this)[k] = v; if (this[S].parent) grids.add(this[S].parent) })
method(Sized, 'setGridChildPosition', function (r, c) { this.gridRowAnchorIndex = r; this.gridColumnAnchorIndex = c })
method(Framed, 'appendChildAt', function (c, row, col) { put(this, c, undefined, 'appendChildAt'); c.setGridChildPosition(row, col) })
method(Framed, 'reorderRows', () => {}); method(Framed, 'reorderColumns', () => {})
function laidGrids() {
  const list = Array.from(grids); grids.clear()
  for (const g of list) {
    const s = g[S], p = s.p
    if (s.removed || !p || p.layoutMode !== 'GRID') continue
    const rows = Math.max(1, g.gridRowCount), cols = Math.max(1, g.gridColumnCount), busy = new Set(), cells = []
    for (const c of s.kids) if (s.kids.length && c[S].on) { const q = props(c); if (q.layoutPositioning === 'ABSOLUTE') continue; let r = c.gridRowAnchorIndex, k = c.gridColumnAnchorIndex; if (r < 0 || k < 0) { let i = 0; while (busy.has(i)) i++; r = Math.floor(i / cols); k = i % cols } for (let a = 0; a < c.gridRowSpan; a++) for (let b = 0; b < c.gridColumnSpan; b++) busy.add((r + a) * cols + k + b); cells.push([c, r, k]) }
    const tracks = (sizes, n, room, gap, need) => { const l = Array.from({ length: Math.max(n, 1 + Math.max(-1, ...cells.map(e => e[need === 'h' ? 1 : 2]))) }, (_, i) => sizes[i] || { type: 'FLEX', value: 1 }); const w = l.map((t, i) => t.type === 'FIXED' ? t.value || 0 : t.type === 'HUG' ? Math.max(0, ...cells.filter(e => e[need === 'h' ? 1 : 2] === i).map(e => e[0][S][need])) : 0); const left = Math.max(0, room - gap * (l.length - 1) - w.reduce((a, b) => a + b, 0)), parts = l.reduce((a, t) => a + (t.type === 'FLEX' ? t.value || 1 : 0), 0); l.forEach((t, i) => { if (t.type === 'FLEX') w[i] = parts ? left * (t.value || 1) / parts : 0 }); return w }
    const W = tracks(p.gridColumnSizes || [], cols, s.w - (p.paddingLeft || 0) - (p.paddingRight || 0), g.gridColumnGap, 'w'), H = tracks(p.gridRowSizes || [], rows, s.h - (p.paddingTop || 0) - (p.paddingBottom || 0), g.gridRowGap, 'h')
    const at = (l, i, gap) => { let v = 0; for (let k = 0; k < i; k++) v += (l[k] || 0) + gap; return v }, span = (l, i, n, gap) => { let v = -gap; for (let k = i; k < i + n; k++) v += (l[k] || 0) + gap; return v }
    for (const [c, r, k] of cells) {
      const q = props(c), x = c[S], w = span(W, k, c.gridColumnSpan, g.gridColumnGap), h = span(H, r, c.gridRowSpan, g.gridRowGap)
      const fillW = q.layoutGrow > 0 || q.gridFillW, fillH = q.layoutAlign === 'STRETCH' || q.gridFillH
      if (fillW && x.w !== w || fillH && x.h !== h) { x.w = fillW ? Math.max(0.01, w) : x.w; x.h = fillH ? Math.max(0.01, h) : x.h; mark(c, 'size') }
      const put1 = (a, room, size) => a === 'CENTER' ? (room - size) / 2 : a === 'MAX' ? room - size : 0
      const nx = (p.paddingLeft || 0) + at(W, k, g.gridColumnGap) + put1(c.gridChildHorizontalAlign, w, x.w), ny = (p.paddingTop || 0) + at(H, r, g.gridRowGap) + put1(c.gridChildVerticalAlign, h, x.h)
      if (nx !== x.x || ny !== x.y) shift(c, nx - x.x, ny - x.y)
    }
  }
}

/** A style by its number, put on: the layer takes its looks and remembers whose they are. */
function styled(o, name, method_, type, take) {
  function put(n, id) {
    alive(n, `set_${name}`)
    if (id === mixed || typeof id !== 'string') throw new Error(`in set_${name}: Expected string`)
    if (id) { const s = styleById(id); if (!s || s.type !== type) throw new Error(`in set_${name}: Could not find the style ${id}`); take(n, s) }
    props(n)[name] = id
  }
  def(o, name, function () { return props(this)[name] || '' }, function (id) { put(this, id) })
  method(o, method_, async function (id) { put(this, id) })
}

// ---------------------------------------------------------------- texts

const LETTERS = ['fontSize', 'fontName', 'textCase', 'textDecoration', 'letterSpacing', 'lineHeight', 'fills', 'hyperlink', 'textStyleId', 'fillStyleId', 'listOptions', 'indentation', 'textDecorationStyle', 'textDecorationOffset', 'textDecorationThickness', 'textDecorationColor', 'textDecorationSkipInk']
const WEIGHTS = [['thin', 100], ['hairline', 100], ['extralight', 200], ['ultralight', 200], ['light', 300], ['semibold', 600], ['demibold', 600], ['demi', 600], ['extrabold', 800], ['ultrabold', 800], ['black', 900], ['heavy', 900], ['bold', 700], ['medium', 500], ['regular', 400], ['normal', 400], ['book', 400]]
function weightOf(style) { const t = String(style).toLowerCase().replace(/[\s_-]/g, ''); for (const [k, v] of WEIGHTS) if (t.indexOf(k) >= 0) return v; return 400 }
function styleOf(w) { return ['Thin', 'Extra Light', 'Light', 'Regular', 'Medium', 'Semi Bold', 'Bold', 'Extra Bold', 'Black'][Math.max(1, Math.min(9, Math.round(w / 100))) - 1] }
const unit = (auto) => (v, k) => {
  if (typeof v === 'number') return freeze({ unit: 'PIXELS', value: v })
  if (!v || typeof v !== 'object') throw new Error(`in set_${k}: Expected object {unit, value}`)
  if (auto && v.unit === 'AUTO') return freeze({ unit: 'AUTO' })
  return freeze({ unit: oneOf(v.unit, ['PIXELS', 'PERCENT'], k), value: num(v.value, k) })
}
const HOW = {
  fontSize: (v, k) => { v = num(v, k); if (v < 1) throw new Error(`in set_${k}: Expected number to be at least 1`); return v },
  fontName: (v, k) => { if (!v || typeof v.family !== 'string' || typeof v.style !== 'string') throw new Error(`in set_${k}: Expected object {family, style}`); return freeze({ family: v.family, style: v.style }) },
  textCase: among('ORIGINAL', 'UPPER', 'LOWER', 'TITLE', 'SMALL_CAPS', 'SMALL_CAPS_FORCED'), textDecoration: among('NONE', 'UNDERLINE', 'STRIKETHROUGH'),
  letterSpacing: unit(false), lineHeight: unit(true), fills: paintsOf,
}
const LOOK0 = freeze({ fontSize: 12, fontName: { family: 'Inter', style: 'Regular' }, textCase: 'ORIGINAL', textDecoration: 'NONE', letterSpacing: { unit: 'PERCENT', value: 0 }, lineHeight: { unit: 'AUTO' }, fills: [{ type: 'SOLID', visible: true, opacity: 1, blendMode: 'NORMAL', color: { r: 0, g: 0, b: 0 }, boundVariables: {} }] })
const LETTER0 = { hyperlink: null, textStyleId: '', fillStyleId: '', listOptions: freeze({ type: 'NONE' }), indentation: 0, textDecorationStyle: 'SOLID', textDecorationOffset: freeze({ unit: 'AUTO' }), textDecorationThickness: freeze({ unit: 'AUTO' }), textDecorationColor: freeze({ value: 'AUTO' }), textDecorationSkipInk: true }
const look = (r, k) => r[k] === undefined ? LETTER0[k] : r[k]

/** The looks between [a] and [b], as [from, to, look]. */
function between(p, a, b) { const out = []; let at = 0; for (const [n, r] of p.runs) { const x = Math.max(a, at), y = Math.min(b, at + n); if (x < y || a === b && a >= at && a <= at + n && !out.length) out.push([x, y, r]); at += n } return out }
function join(runs) { const out = []; for (const [n, r] of runs) { if (!n && runs.length > 1) continue; const l = out[out.length - 1]; if (l && (l[1] === r || same(l[1], r))) l[0] += n; else out.push([n, r]) } return out.length ? out : [[0, runs[0][1]]] }
function range(n, a, b, what) {
  const len = props(n).characters.length
  if (typeof a !== 'number' || typeof b !== 'number') throw new Error(`in ${what}: Expected start and end to be numbers`)
  if (a < 0 || b > len || a > b) throw new Error(`in ${what}: Range outside of available characters. 'start' must be less than node.characters.length and 'end' must be less than or equal to node.characters.length`)
}
function setLook(n, a, b, change, what) {
  alive(n, what)
  const p = props(n), out = []; let at = 0
  const len = p.characters.length
  for (const [k, r] of p.runs) {
    const x = Math.max(a, at), y = Math.min(b, at + k)
    if (!len) out.push([0, Object.assign({}, r, change)])
    else if (x >= y) out.push([k, r])
    else { if (x > at) out.push([x - at, r]); out.push([y - x, Object.assign({}, r, change)]); if (y < at + k) out.push([at + k - y, r]) }
    at += k
  }
  p.runs = join(out)
  mark(n, 'text')
}
function getLook(n, k, a, b) { const p = props(n), list = a === undefined ? p.runs.map(r => [0, 0, r[1]]) : between(p, a, b); let v; for (let i = 0; i < list.length; i++) { const x = look(list[i][2], k); if (!i) v = x; else if (v !== x && !same(v, x)) return mixed } return v }

const Text = {}
def(Text, 'characters', function () { return props(this).characters }, function (v) {
  alive(this, 'set_characters'); v = String(v)
  const p = props(this)
  p.characters = v; p.runs = [[v.length, p.runs[0][1]]]
  retitle(this); mark(this, 'text')
})
function retitle(n) { const p = props(n); if (p.autoRename) { n[S].name = p.characters.split('\n')[0].trim().slice(0, 48) || n[S].name; mark(n, 'base') } }
for (const k of LETTERS) {
  const how = HOW[k] || (v => freeze(copy(v))), cap = k[0].toUpperCase() + k.slice(1)
  def(Text, k, function () { return getLook(this, k) }, function (v) { const c = { [k]: how(v, k) }; if (k === 'fills') c.fillStyleId = ''; const p = props(this); if (p.bound) p.bound = Object.assign({}, p.bound, { [k]: undefined }); setLook(this, 0, p.characters.length, c, `set_${k}`) })
  method(Text, `getRange${cap}`, function (a, b) { range(this, a, b, `getRange${cap}`); return getLook(this, k, a, b) })
  method(Text, `setRange${cap}`, function (a, b, v) { range(this, a, b, `setRange${cap}`); setLook(this, a, b, { [k]: how(v, k) }, `setRange${cap}`) })
}
def(Text, 'fontWeight', function () { const w = props(this).runs.map(r => weightOf(r[1].fontName.style)); return w.every(x => x === w[0]) ? w[0] : mixed })
method(Text, 'getRangeFontWeight', function (a, b) { const f = getLook(this, 'fontName', a, b); return f === mixed ? mixed : weightOf(f.style) })
method(Text, 'getRangeAllFontNames', function (a, b) { const out = []; for (const [, , r] of between(props(this), a, b)) if (!out.some(f => same(f, r.fontName))) out.push(r.fontName); return out })
method(Text, 'getRangeBoundVariable', () => null)
method(Text, 'setRangeBoundVariable', function (a, b, f, v) { if (typeof v === 'string') v = varById(v); if (v) { const x = v.resolveForConsumer(this).value; if (f === 'fontSize') setLook(this, a, b, { fontSize: x }, 'setRangeBoundVariable') } })
function textStyle(n, a, b, id) { const s = id ? styleById(id) : null; if (id && (!s || s.type !== 'TEXT')) throw new Error(`in set_textStyleId: Could not find the style ${id}`); setLook(n, a, b, s ? { fontName: s.fontName, fontSize: s.fontSize, letterSpacing: s.letterSpacing, lineHeight: s.lineHeight, textCase: s.textCase, textDecoration: s.textDecoration, textStyleId: id } : { textStyleId: '' }, 'set_textStyleId') }
def(Text, 'textStyleId', function () { return getLook(this, 'textStyleId') }, function (id) { textStyle(this, 0, props(this).characters.length, id) })
method(Text, 'setTextStyleIdAsync', async function (id) { this.textStyleId = id })
method(Text, 'setRangeTextStyleId', function (a, b, id) { range(this, a, b, 'setRangeTextStyleId'); textStyle(this, a, b, id) })
method(Text, 'setRangeTextStyleIdAsync', async function (a, b, id) { this.setRangeTextStyleId(a, b, id) })
function fillStyle(n, a, b, id) { const s = id ? styleById(id) : null; if (id && (!s || s.type !== 'PAINT')) throw new Error(`in set_fillStyleId: Could not find the style ${id}`); setLook(n, a, b, s ? { fills: s.paints, fillStyleId: id } : { fillStyleId: '' }, 'set_fillStyleId') }
def(Text, 'fillStyleId', function () { return getLook(this, 'fillStyleId') }, function (id) { fillStyle(this, 0, props(this).characters.length, id) })
method(Text, 'setFillStyleIdAsync', async function (id) { this.fillStyleId = id })
method(Text, 'setRangeFillStyleId', function (a, b, id) { range(this, a, b, 'setRangeFillStyleId'); fillStyle(this, a, b, id) })
method(Text, 'setRangeFillStyleIdAsync', async function (a, b, id) { this.setRangeFillStyleId(a, b, id) })
method(Text, 'insertCharacters', function (at, s, use) {
  range(this, at, at, 'insertCharacters'); s = String(s)
  const p = props(this), out = []; let i = 0, done = false
  const before = between(p, Math.max(0, at - 1), at)[0], after = between(p, at, Math.min(p.characters.length, at + 1))[0]
  const like = (use === 'AFTER' ? after || before : at === 0 ? after || before : before || after || [0, 0, p.runs[0][1]])[2]
  for (const [n, r] of p.runs) { if (!done && at <= i + n) { out.push([at - i, r], [s.length, like], [i + n - at, r]); done = true } else out.push([n, r]); i += n }
  p.characters = p.characters.slice(0, at) + s + p.characters.slice(at)
  p.runs = join(out); retitle(this); mark(this, 'text')
})
method(Text, 'deleteCharacters', function (a, b) {
  range(this, a, b, 'deleteCharacters')
  const p = props(this); let i = 0
  p.runs = join(p.runs.map(([n, r]) => { const cut = Math.max(0, Math.min(b, i + n) - Math.max(a, i)); i += n; return [n - cut, r] }))
  p.characters = p.characters.slice(0, a) + p.characters.slice(b)
  retitle(this); mark(this, 'text')
})
method(Text, 'getStyledTextSegments', function (fields, a, b) {
  const p = props(this)
  a = a === undefined ? 0 : a; b = b === undefined ? p.characters.length : b
  const get = (r, k) => k === 'fontWeight' ? weightOf(r.fontName.style) : k === 'fontStyle' ? /italic|oblique/i.test(r.fontName.style) ? 'ITALIC' : 'REGULAR' : k === 'paragraphSpacing' ? p.paragraphSpacing || 0 : k === 'paragraphIndent' || k === 'listSpacing' ? 0 : k === 'boundVariables' ? {} : k === 'openTypeFeatures' ? {} : k === 'textStyleOverrides' ? [] : k === 'textWrapStyle' ? 'AUTO' : look(r, k)
  const out = []
  for (const [x, y, r] of between(p, a, b)) {
    const o = {}; for (const k of fields) o[k] = get(r, k)
    const l = out[out.length - 1]
    if (l && fields.every(k => same(l[k], o[k]))) l.end = y; else out.push(Object.assign({ characters: '', start: x, end: y }, o))
  }
  for (const s of out) s.characters = p.characters.slice(s.start, s.end)
  return out
})
field(Text, 'textAlignHorizontal', 'text', (v, k) => oneOf(v, ['LEFT', 'CENTER', 'RIGHT', 'JUSTIFIED'], k), 'LEFT')
field(Text, 'textAlignVertical', 'text', among('TOP', 'CENTER', 'BOTTOM'), 'TOP')
def(Text, 'textAutoResize', function () { return props(this).textAutoResize }, function (v) { alive(this, 'set_textAutoResize'); oneOf(v, ['NONE', 'WIDTH_AND_HEIGHT', 'HEIGHT', 'TRUNCATE'], 'textAutoResize'); settle(); props(this).textAutoResize = v; mark(this, 'text'); mark(this, 'size') })
field(Text, 'textTruncation', 'text', among('DISABLED', 'ENDING'), 'DISABLED')
field(Text, 'maxLines', 'text', maybe, null)
field(Text, 'paragraphSpacing', 'text', positive, 0)
field(Text, 'autoRename', 'text', flag, true)
for (const [k, v] of Object.entries({ paragraphIndent: 0, listSpacing: 0, hangingPunctuation: false, hangingList: false, leadingTrim: 'NONE', textWrapStyle: 'AUTO', fontVariations: {} })) extra(Text, k, v)
for (const k of ['paragraphSpacing', 'paragraphIndent', 'listSpacing', 'textWrapStyle']) { const cap = k[0].toUpperCase() + k.slice(1); method(Text, `getRange${cap}`, function () { return this[k] }); method(Text, `setRange${cap}`, function (a, b, v) { this[k] = v }) }
method(Text, 'getRangeOpenTypeFeatures', () => ({}))
def(Text, 'hasMissingFont', () => false)
def(Text, 'openTypeFeatures', () => ({}))

// ---------------------------------------------------------------- shapes

const Ellipse = {}
field(Ellipse, 'arcData', 'shape', v => freeze({ startingAngle: num(v.startingAngle, 'arcData'), endingAngle: num(v.endingAngle, 'arcData'), innerRadius: clamp01(num(v.innerRadius, 'arcData')) }))
const Points = {}
field(Points, 'pointCount', 'shape', (v, k) => { v = Math.round(num(v, k)); if (v < 3) throw new Error('in set_pointCount: Expected number to be at least 3'); return v }, 5)
const Star = {}
field(Star, 'innerRadius', 'shape', (v, k) => clamp01(num(v, k)), 0.382)

const Vector = {}
extra(Vector, 'handleMirroring', 'NONE')
function drawing(n) { const p = props(n); if (!p.paths) { const d = JSON.parse(host('vector', n[S].id)); p.paths = freeze(d.paths); p.network = freeze(d.network) } return p }
def(Vector, 'vectorPaths', function () { return drawing(this).paths }, function (v) {
  alive(this, 'set_vectorPaths')
  if (!Array.isArray(v)) throw new Error('in set_vectorPaths: Expected array')
  const list = v.map(p => { if (typeof p.data !== 'string') throw new Error('in set_vectorPaths: Expected string at [0].data'); return { windingRule: p.windingRule || 'NONZERO', data: p.data } })
  drawn(this, act({ k: 'draw', id: this[S].id, paths: list }))
})
def(Vector, 'vectorNetwork', function () { return drawing(this).network }, function (v) { alive(this, 'set_vectorNetwork'); drawn(this, act({ k: 'draw', id: this[S].id, network: copy(v) })) })
function drawn(n, bad) { if (bad) throw new Error(`in set_vectorPaths: ${bad}`); const p = props(n); p.paths = undefined; p.network = undefined }
method(Vector, 'setVectorNetworkAsync', async function (v) { this.vectorNetwork = v })

const Bool = {}
extra(Bool, 'booleanOperation', 'UNION')

const Section = {}, Grouped = {}
extra(Section, 'sectionContentsHidden', false)

// ---------------------------------------------------------------- components

const Published = {}
extra(Published, 'documentationLinks', [])
def(Published, 'description', function () { return data(this).description || '' }, function (v) { data(this).description = String(v); mark(this, 'data') })
alias(Published, 'descriptionMarkdown', 'description')
def(Published, 'remote', () => false)
def(Published, 'key', function () { return host('sha', this[S].id) })
method(Published, 'getPublishStatusAsync', async () => 'UNPUBLISHED')
const setOf = n => { const p = n[S].parent; return p && p[S].type === 'COMPONENT_SET' ? p : null }
def(Published, 'componentPropertyDefinitions', function () {
  if (setOf(this)) throw new Error('in get_componentPropertyDefinitions: Can only get component property definitions of a component set or non-variant component')
  flush(); return JSON.parse(host('defs', this[S].id))
})
method(Published, 'addComponentProperty', function (name, type, value, o) {
  alive(this, 'addComponentProperty')
  oneOf(type, ['BOOLEAN', 'TEXT', 'INSTANCE_SWAP', 'VARIANT', 'SLOT'], 'type')
  return act({ k: 'addProp', id: this[S].id, name: String(name), type, value: value === undefined ? null : value })
})
method(Published, 'editComponentProperty', function (name, v) { return act({ k: 'editProp', id: this[S].id, name, to: v.name === undefined ? null : v.name, value: v.defaultValue === undefined ? null : v.defaultValue }) })
method(Published, 'deleteComponentProperty', function (name) { act({ k: 'deleteProp', id: this[S].id, name }) })
const variants = name => { const o = {}; for (const part of String(name).split(',')) { const i = part.indexOf('='); if (i > 0) o[part.slice(0, i).trim()] = part.slice(i + 1).trim() } return o }

const Component = {}
method(Component, 'createInstance', function (parent) { alive(this, 'createInstance'); const n = known(act({ k: 'instance', id: this[S].id, page: figma.currentPage.id }), 'createInstance'); if (parent) parent.appendChild(n); return n })
method(Component, 'getInstancesAsync', async function () { flush(); readyAll(); return JSON.parse(host('instances', this[S].id)).map(find).filter(Boolean) })
def(Component, 'instances', function () { flush(); return JSON.parse(host('instances', this[S].id)).map(find).filter(Boolean) })
def(Component, 'variantProperties', function () { return setOf(this) ? variants(this[S].name) : null })

const ComponentSet = {}
def(ComponentSet, 'defaultVariant', function () { return this.children.slice().sort((a, b) => a.y - b.y || a.x - b.x)[0] })
def(ComponentSet, 'variantGroupProperties', function () { const o = {}; for (const c of this.children) for (const [k, v] of Object.entries(variants(c.name))) { o[k] = o[k] || { values: [] }; if (o[k].values.indexOf(v) < 0) o[k].values.push(v) } return o })

const Instance = {}
def(Instance, 'mainComponent', function () { const id = props(this).main; return id ? find(id) : null }, function (c) { this.swapComponent(c) })
method(Instance, 'getMainComponentAsync', async function () { return this.mainComponent })
method(Instance, 'swapComponent', function (c) { alive(this, 'swapComponent'); if (!c || !c[S] || c[S].type !== 'COMPONENT') throw new Error('in swapComponent: Expected a component'); act({ k: 'swap', id: this[S].id, to: c[S].id }) })
def(Instance, 'componentProperties', function () { flush(); return JSON.parse(host('values', this[S].id)) })
method(Instance, 'setProperties', function (o) {
  alive(this, 'setProperties')
  const have = this.componentProperties, v = {}
  for (const k in o) { if (!have[k]) throw new Error(`in setProperties: Could not find a component property with name: '${k}'`); const x = o[k]; v[k] = x && x.type === 'VARIABLE_ALIAS' ? varById(x.id).resolveForConsumer(this).value : x }
  const bad = act({ k: 'setProps', id: this[S].id, values: v }); if (bad) throw new Error(`in setProperties: ${bad}`)
})
method(Instance, 'detachInstance', function () { alive(this, 'detachInstance'); act({ k: 'detach', id: this[S].id }); return find(this[S].id) })
method(Instance, 'resetOverrides', function () { act({ k: 'reset', id: this[S].id }) })
method(Instance, 'removeOverrides', function () { act({ k: 'reset', id: this[S].id }) })
def(Instance, 'overrides', () => [])
def(Instance, 'exposedInstances', () => [])
def(Instance, 'variantProperties', function () { const m = this.mainComponent; return m ? m.variantProperties : null })
extra(Instance, 'scaleFactor', 1)
method(Component, 'createSlot', () => { throw new Error('in createSlot: Noderaft has nothing like it') })

// ---------------------------------------------------------------- pages and the whole file

const Page = {}
def(Page, 'selection', function () { return chosen(this) }, function (v) {
  if (!Array.isArray(v)) throw new Error('in set_selection: Expected array')
  for (const n of v) { if (!n || !n[S]) throw new Error('in set_selection: Expected node'); alive(n, 'set_selection'); if (pageOf(n) !== this) throw new Error('in set_selection: The selection of a page can only include nodes in that page') }
  choose(this, Array.from(new Set(v)))
})
extra(Page, 'selectedTextRange', null)
extra(Page, 'guides', [])
extra(Page, 'exportSettings', [])
extra(Page, 'prototypeStartNode', null)
extra(Page, 'prototypeBackgrounds', [])
def(Page, 'isPageDivider', () => false)
def(Page, 'flowStartingPoints', function () { return freeze(copy((this[S].more && this[S].more.flows) || [])) }, function (v) { act({ k: 'flows', id: this[S].id, v: copy(v) }) })
def(Page, 'backgrounds', function () { const c = this[S].more && this[S].more.bg; return freeze([{ type: 'SOLID', visible: true, opacity: c ? c.a : 1, blendMode: 'NORMAL', color: c ? { r: c.r, g: c.g, b: c.b } : { r: 0.9607843137, g: 0.9607843137, b: 0.9607843137 } }]) }, function (v) {
  const p = paintsOf(v, 'backgrounds')[0]
  act({ k: 'background', id: this[S].id, v: p && p.color ? { ...p.color, a: p.visible ? p.opacity : 0 } : null })
})
method(Page, 'loadAsync', async function () { ready(this) })
def(Page, 'focusedNode', () => null)
method(Page, 'getMeasurements', () => []); method(Page, 'getMeasurementsForNode', () => [])
method(Page, 'clearExplicitVariableModeForCollection', () => {})
method(Page, 'clone', function () { return known(act({ k: 'clonePage', id: this[S].id }), 'clone') })
method(Page, 'remove', function () { if (pages.length < 2) throw new Error('in remove: The only page of the file can\'t be removed'); if (figma.currentPage === this) throw new Error('in remove: Cannot remove the page that is open'); act({ k: 'removePage', id: this[S].id }) })
method(Page, 'on', function (e, f) { on(`${e}:${this[S].id}`, f) })
method(Page, 'once', function (e, f) { once(`${e}:${this[S].id}`, f) })
method(Page, 'off', function (e, f) { off(`${e}:${this[S].id}`, f) })
method(Page, 'exportAsync', function (o) { return exported(this, o) })
def(Page, 'explicitVariableModes', () => ({}))
def(Page, 'resolvedVariableModes', () => { const o = {}; for (const c of collections()) o[c.id] = c.defaultModeId; return o })
method(Page, 'setExplicitVariableModeForCollection', () => {})
def(Page, 'width', () => 0); def(Page, 'height', () => 0)

const Doc = {}
def(Doc, 'documentColorProfile', () => 'SRGB')
method(Doc, 'appendChild', function (p) { act({ k: 'movePage', id: p[S].id, at: pages.length - 1 }) })
method(Doc, 'insertChild', function (i, p) { act({ k: 'movePage', id: p[S].id, at: i }) })

const PROTO = {}
function kind(type, ...parts) {
  const o = {}
  for (const p of [Base, ...parts]) Object.defineProperties(o, Object.getOwnPropertyDescriptors(p))
  // (what a plugin writes down on a layer of its own accord stays on it, as on any object)
  PROTO[type] = o
}
const Box = [Scene, Holder, Constrained, Sized, Blend, Filled, Stroked, Sides, Cornered, FourCorners, Reacting, Framed]
const Shape = [Scene, Constrained, Sized, Blend, Filled, Stroked, Reacting]
kind('FRAME', ...Box)
kind('COMPONENT', ...Box, Published, Component)
kind('COMPONENT_SET', ...Box, Published, ComponentSet)
kind('INSTANCE', ...Box, Instance)
alias(Grouped, 'backgrounds', 'fills')
kind('GROUP', Scene, Holder, Sized, Blend, Reacting, Grouped)
kind('SECTION', Scene, Holder, Sized, Filled, Stroked, Cornered, FourCorners, Section)
kind('RECTANGLE', ...Shape, Sides, Cornered, FourCorners)
kind('ELLIPSE', ...Shape, Cornered, Ellipse)
kind('POLYGON', ...Shape, Cornered, Points)
kind('STAR', ...Shape, Cornered, Points, Star)
kind('LINE', ...Shape)
kind('VECTOR', ...Shape, Cornered, Vector)
kind('BOOLEAN_OPERATION', ...Shape, Holder, Cornered, Bool)
kind('TEXT', ...Shape, Text)
kind('PAGE', Holder, Page)
kind('DOCUMENT', Holder, Doc)
delete PROTO.DOCUMENT.locked
