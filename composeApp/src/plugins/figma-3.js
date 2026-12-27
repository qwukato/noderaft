// Part 3: `figma` itself.

let info = JSON.parse(host('start', '')) // {file, user, command, page, selection, html, files, pages, root, view…}
const root = make('DOCUMENT', info.root)
root[S].name = info.file; root[S].kids = null
all.set(info.root, root)
const selections = new Map()
let current = null

/** What has changed besides layers, and how to tell it. */
const touched = new Set()
const TELL = { styles: () => ['styles', styles.map(styleOut)], vars: () => ['vars', varsOut()], sel: () => ['sel', current[S].id, (selections.get(current[S].id) || []).filter(n => !n[S].removed).map(n => n[S].id)] }

function chosen(p) {
  const l = (selections.get(p[S].id) || []).filter(n => !n[S].removed)
  return Object.freeze(l)
}
function choose(p, list) {
  selections.set(p[S].id, list)
  if (p === current) { touched.add('sel'); if (heard('selectionchange')) later(() => fire('selectionchange'), 0, [], false) }
}

// ---------------------------------------------------------------- new layers

const NIL = freeze([])
const solid = (r, g, b, more) => freeze({ type: 'SOLID', visible: true, opacity: 1, blendMode: 'NORMAL', color: { r, g, b }, boundVariables: {}, ...more })
const GREY = freeze([solid(0.8509804010391235, 0.8509804010391235, 0.8509804010391235)]), WHITE = freeze([solid(1, 1, 1)]), INK = freeze([solid(0, 0, 0)])
const START = freeze({ horizontal: 'MIN', vertical: 'MIN' })
const letter = '0123456789abcdefghijklmnopqrstuvwxyz'
const salt = Array.from({ length: 6 }, () => letter[Math.floor(Math.random() * 36)]).join('')
let fresh = 0

function create(type, name, p, w, h, parts, parent) {
  if (closed) throw new Error('The plugin is closed')
  const n = make(type, `p${salt}${(fresh++).toString(36)}`), s = n[S]
  s.name = name; s.w = w; s.h = h; s.page = current; s.data = {}
  s.p = Object.assign({ opacity: 1, blendMode: 'PASS_THROUGH', isMask: false, effects: NIL, constraints: START, reactions: NIL, strokes: NIL, strokeWeight: 1, strokeAlign: 'INSIDE', layoutMode: 'NONE' }, p)
  all.set(s.id, n)
  parent = parent || current
  kidsOf(parent).push(n); parent[S].view = null; s.parent = parent
  log.push(['n', s.id, type, parent[S].id])
  for (const k of ['base', 'geo', 'size', ...parts]) mark(n, k)
  return n
}
const FOUR = { topLeftRadius: 0, topRightRadius: 0, bottomLeftRadius: 0, bottomRightRadius: 0 }, EDGES = { strokeTopWeight: 1, strokeRightWeight: 1, strokeBottomWeight: 1, strokeLeftWeight: 1 }

function byPaths(op, nodes, parent, index) {
  const list = nodesOf(nodes, op)
  if (!list.length) throw new Error(`in ${op}: First argument must be an array of at least one node`)
  const n = known(act({ k: 'bool', op, ids: list.map(x => x[S].id) }), op)
  into(n, parent, index)
  return n
}
function into(n, parent, index) { if (parent && (n[S].parent !== parent || index !== undefined)) { const keep = n[S].parent !== parent && absolute(n); index === undefined ? parent.appendChild(n) : parent.insertChild(Math.min(index, parent.children.length), n); if (keep) stay(n, keep) } }
/** The layer stands on the page where it stood, whatever it is in now. */
function stay(n, was) { const p = around(n), m = p ? times(inverse(absolute(p)), was) : was; if (GROUPS.has(n[S].type)) { n.x = m[0][2]; n.y = m[1][2] } else n.relativeTransform = m }
function nodesOf(list, what) { if (!list || typeof list[Symbol.iterator] !== 'function') throw new Error(`in ${what}: Expected an array of nodes`); const a = Array.from(list); for (const n of a) { if (!n || !n[S]) throw new Error(`in ${what}: Expected node`); alive(n, what) } return a }

// ---------------------------------------------------------------- styles

let styles = null
function loadStyles() {
  if (styles) return styles
  styles = JSON.parse(host('styles', '')).map(d => styleMade(d.id, d.type, d))
  return styles
}
const styleById = id => loadStyles().find(s => s.id === id || s.id === String(id).replace(/,.*$/, '')) || null
const STYLE = { PAINT: ['paints'], EFFECT: ['effects'], GRID: ['layoutGrids'], TEXT: ['fontName', 'fontSize', 'letterSpacing', 'lineHeight', 'textCase', 'textDecoration', 'paragraphSpacing', 'paragraphIndent', 'listSpacing', 'leadingTrim', 'hangingPunctuation', 'hangingList', 'textWrapStyle'] }
const STYLE0 = { paints: NIL, effects: NIL, layoutGrids: NIL, fontName: LOOK0.fontName, fontSize: 12, letterSpacing: LOOK0.letterSpacing, lineHeight: LOOK0.lineHeight, textCase: 'ORIGINAL', textDecoration: 'NONE', paragraphSpacing: 0, paragraphIndent: 0, listSpacing: 0, leadingTrim: 'NONE', hangingPunctuation: false, hangingList: false, textWrapStyle: 'AUTO' }
function styleMade(id, type, d) {
  const o = Object.create(StyleBase), v = {}
  for (const k of STYLE[type]) v[k] = d && d[k] !== undefined ? freeze(d[k]) : STYLE0[k]
  Object.defineProperty(o, V, { value: { id, type, name: (d && d.name) || '', description: (d && d.description) || '', v, data: (d && d.data) || {} } })
  for (const k of STYLE[type]) def(o, k, function () { return this[V].v[k] }, function (x) {
    this[V].v[k] = k === 'paints' ? paintsOf(x, 'paints') : k === 'effects' ? freeze(x.map(effectOf)) : HOW[k] ? HOW[k](x, k) : freeze(copy(x))
    touched.add('styles'); worn(this)
  })
  return o
}
const V = Symbol('style')
/** Layers that wear the style take what is new in it. */
function worn(s) {
  const t = s[V], id = t.id
  if (t.type === 'GRID') return
  for (const n of all.values()) {
    const x = n[S], p = x.p
    if (x.removed || !p) continue
    if (t.type === 'PAINT') { if (p.fillStyleId === id) { p.fills = t.v.paints; mark(n, 'fills') } if (p.strokeStyleId === id) { p.strokes = t.v.paints; mark(n, 'strokes') } }
    if (t.type === 'EFFECT' && p.effectStyleId === id) { p.effects = t.v.effects; mark(n, 'blend') }
    if (p.runs && p.runs.some(r => r[1].textStyleId === id || r[1].fillStyleId === id)) { p.runs = p.runs.map(([k, r]) => [k, r.textStyleId === id ? Object.assign({}, r, { fontName: t.v.fontName, fontSize: t.v.fontSize, letterSpacing: t.v.letterSpacing, lineHeight: t.v.lineHeight, textCase: t.v.textCase, textDecoration: t.v.textDecoration }) : r.fillStyleId === id ? Object.assign({}, r, { fills: t.v.paints }) : r]); mark(n, 'text') }
  }
}
const StyleBase = {}
def(StyleBase, 'id', function () { return this[V].id })
def(StyleBase, 'key', function () { return host('sha', this[V].id) })
def(StyleBase, 'type', function () { return this[V].type })
def(StyleBase, 'name', function () { return this[V].name }, function (v) { this[V].name = String(v); touched.add('styles') })
def(StyleBase, 'description', function () { return this[V].description }, function (v) { this[V].description = String(v); touched.add('styles') })
alias(StyleBase, 'descriptionMarkdown', 'description')
def(StyleBase, 'remote', () => false)
def(StyleBase, 'documentationLinks', () => [])
def(StyleBase, 'boundVariables', () => ({}))
def(StyleBase, 'consumers', function () { const id = this[V].id, out = []; readyAll(); for (const n of all.values()) if (n[S].type !== 'PAGE' && n[S].type !== 'DOCUMENT' && !n[S].removed) { const f = ['fillStyleId', 'strokeStyleId', 'effectStyleId', 'textStyleId'].filter(k => k in n && n[k] === id); if (f.length) out.push({ node: n, fields: f }) } return out })
method(StyleBase, 'getStyleConsumersAsync', async function () { return this.consumers })
method(StyleBase, 'getPublishStatusAsync', async () => 'UNPUBLISHED')
method(StyleBase, 'remove', function () { const i = loadStyles().indexOf(this); if (i >= 0) { styles.splice(i, 1); touched.add('styles') } })
method(StyleBase, 'setBoundVariable', () => {})
method(StyleBase, 'getPluginData', function (k) { return this[V].data[k] || '' })
method(StyleBase, 'setPluginData', function (k, v) { this[V].data[k] = String(v); touched.add('styles') })
method(StyleBase, 'getPluginDataKeys', function () { return Object.keys(this[V].data) })
method(StyleBase, 'getSharedPluginData', function (s, k) { return this[V].data[`${s}/${k}`] || '' })
method(StyleBase, 'setSharedPluginData', function (s, k, v) { this[V].data[`${s}/${k}`] = String(v); touched.add('styles') })
method(StyleBase, 'getSharedPluginDataKeys', function (s) { return Object.keys(this[V].data).filter(k => k.startsWith(s + '/')).map(k => k.slice(s.length + 1)) })
const styleOut = s => ({ id: s[V].id, type: s[V].type, name: s[V].name, description: s[V].description, data: s[V].data, ...s[V].v })
function styleNew(type) { const s = styleMade(`s${salt}${(fresh++).toString(36)}`, type, { name: '' }); loadStyles().push(s); touched.add('styles'); return s }
const stylesOf = type => loadStyles().filter(s => s.type === type)
function styleAfter(s, ref) { const l = loadStyles(); l.splice(l.indexOf(s), 1); l.splice(ref ? l.indexOf(ref) + 1 : l.findIndex(x => x.type === s.type), 0, s); touched.add('styles') }

// ---------------------------------------------------------------- variables

let vars = null, sets = null
function loadVars() {
  if (vars) return
  const d = JSON.parse(host('vars', ''))
  sets = d.sets.map(setMade); vars = d.vars.map(varMade)
}
const collections = () => { loadVars(); return sets }
const varById = id => { loadVars(); return vars.find(v => v.id === id) || null }
const setById = id => { loadVars(); return sets.find(v => v.id === id) || null }
const varsOut = () => ({ sets: sets.map(s => s[V]), vars: vars.map(v => v[V]) })
const VarBase = {}, SetBase = {}
const varMade = d => Object.defineProperty(Object.create(VarBase), V, { value: Object.assign({ description: '', scopes: ['ALL_SCOPES'], codeSyntax: {}, hidden: false, data: {} }, d) })
const setMade = d => Object.defineProperty(Object.create(SetBase), V, { value: Object.assign({ hidden: false, data: {} }, d) })
for (const o of [VarBase, SetBase]) {
  def(o, 'id', function () { return this[V].id }); def(o, 'key', function () { return host('sha', this[V].id) }); def(o, 'remote', () => false)
  def(o, 'name', function () { return this[V].name }, function (v) { this[V].name = String(v); touched.add('vars') })
  def(o, 'hiddenFromPublishing', function () { return this[V].hidden }, function (v) { this[V].hidden = !!v; touched.add('vars') })
  method(o, 'getPublishStatusAsync', async () => 'UNPUBLISHED')
  method(o, 'getPluginData', function (k) { return this[V].data[k] || '' }); method(o, 'setPluginData', function (k, v) { this[V].data[k] = String(v); touched.add('vars') }); method(o, 'getPluginDataKeys', function () { return Object.keys(this[V].data) })
  method(o, 'getSharedPluginData', function (s, k) { return this[V].data[`${s}/${k}`] || '' }); method(o, 'setSharedPluginData', function (s, k, v) { this[V].data[`${s}/${k}`] = String(v); touched.add('vars') })
  method(o, 'toJSON', function () { return { id: this[V].id } })
  method(o, 'getSharedPluginDataKeys', function (s) { return Object.keys(this[V].data).filter(k => k.startsWith(s + '/')).map(k => k.slice(s.length + 1)) })
}
def(VarBase, 'description', function () { return this[V].description }, function (v) { this[V].description = String(v); touched.add('vars') })
def(VarBase, 'variableCollectionId', function () { return this[V].set })
def(VarBase, 'resolvedType', function () { return this[V].type })
def(VarBase, 'valuesByMode', function () { const c = setById(this[V].set), o = {}; for (const m of c ? c[V].modes : []) if (this[V].values[m.modeId] !== undefined) o[m.modeId] = copy(this[V].values[m.modeId]); return o })
def(VarBase, 'scopes', function () { return this[V].scopes.slice() }, function (v) { this[V].scopes = Array.from(v); touched.add('vars') })
def(VarBase, 'codeSyntax', function () { return copy(this[V].codeSyntax) })
method(VarBase, 'setVariableCodeSyntax', function (p, v) { this[V].codeSyntax[p] = v; touched.add('vars') })
method(VarBase, 'removeVariableCodeSyntax', function (p) { delete this[V].codeSyntax[p]; touched.add('vars') })
method(VarBase, 'setValueForMode', function (m, v) {
  const c = setById(this[V].set), t = this[V].type
  if (!c || !c[V].modes.some(x => x.modeId === m)) throw new Error(`in setValueForMode: Could not find the mode ${m}`)
  if (v && v.type === 'VARIABLE_ALIAS') { const o = varById(v.id); if (!o) throw new Error('in setValueForMode: Could not find the variable of the alias'); v = { type: 'VARIABLE_ALIAS', id: v.id } }
  else if (t === 'COLOR') { const x = rgbaOf(v, 'valueForMode'); v = x }
  else if (t === 'FLOAT') v = num(v, 'valueForMode'); else if (t === 'BOOLEAN') { if (typeof v !== 'boolean') throw new Error('in setValueForMode: Expected boolean') } else v = String(v)
  this[V].values[m] = v; touched.add('vars'); revalued()
})
method(VarBase, 'remove', function () { vars.splice(vars.indexOf(this), 1); touched.add('vars') })
method(VarBase, 'resolveForConsumer', function (n) { return { value: copy(resolved(this, n)), resolvedType: this[V].type } })
method(VarBase, 'valuesByModeForCollectionAsync', async function () { return this.valuesByMode })
function modeFor(n, c) { const has = m => c[V].modes.some(x => x.modeId === m); for (let p = n; p && p[S].type !== 'PAGE' && p[S].type !== 'DOCUMENT'; p = p[S].parent) { const m = props(p).varMode; if (m && has(m)) return m } return c[V].modes[0].modeId }
function resolved(v, n, deep = 0) {
  const c = setById(v[V].set)
  const m = n && n[S] ? modeFor(n, c) : c[V].modes[0].modeId
  let x = v[V].values[m]; if (x === undefined) x = v[V].values[c[V].modes[0].modeId]
  if (x && x.type === 'VARIABLE_ALIAS' && deep < 16) { const o = varById(x.id); return o ? resolved(o, n, deep + 1) : undefined }
  return x
}
/** Layers tied to numbers and words follow them (colours the app itself keeps up with). */
function revalued() { for (const n of all.values()) { const x = n[S]; if (x.removed || !x.p || !x.p.bound) continue; for (const f in x.p.bound) { const b = x.p.bound[f], id = b && (Array.isArray(b) ? b[0].id : b.id), v = id && varById(id); if (v) n.setBoundVariable(f, v) } } }
def(SetBase, 'modes', function () { return this[V].modes.map(m => ({ modeId: m.modeId, name: m.name })) })
def(SetBase, 'defaultModeId', function () { return this[V].modes[0].modeId })
def(SetBase, 'variableIds', function () { return vars.filter(v => v[V].set === this[V].id).map(v => v[V].id) })
def(SetBase, 'isExtension', () => false)
method(SetBase, 'addMode', function (name) { const id = `m${salt}${(fresh++).toString(36)}`, first = this[V].modes[0].modeId; this[V].modes.push({ modeId: id, name: String(name) }); for (const v of vars) if (v[V].set === this[V].id) v[V].values[id] = copy(v[V].values[first]); touched.add('vars'); return id })
method(SetBase, 'renameMode', function (id, name) { const m = this[V].modes.find(m => m.modeId === id); if (!m) throw new Error('in renameMode: Could not find the mode'); m.name = String(name); touched.add('vars') })
method(SetBase, 'removeMode', function (id) { if (this[V].modes.length < 2) throw new Error('in removeMode: The last mode can\'t be removed'); this[V].modes = this[V].modes.filter(m => m.modeId !== id); for (const v of vars) if (v[V].set === this[V].id) delete v[V].values[id]; touched.add('vars') })
method(SetBase, 'remove', function () { sets.splice(sets.indexOf(this), 1); vars = vars.filter(v => v[V].set !== this[V].id); touched.add('vars') })
const EMPTY = { COLOR: () => ({ r: 1, g: 1, b: 1, a: 1 }), FLOAT: () => 0, STRING: () => '', BOOLEAN: () => false }

// ---------------------------------------------------------------- who listens

const ears = new Map()
function on(e, f) { if (typeof f !== 'function') throw new TypeError(`in on: Expected a function for '${e}'`); const l = ears.get(e) || []; l.push({ f, once: false }); ears.set(e, l) }
function once(e, f) { on(e, f); const l = ears.get(e); l[l.length - 1].once = true }
function off(e, f) { ears.set(e, (ears.get(e) || []).filter(x => x.f !== f)) }
const heard = e => (ears.get(e) || []).length > 0
function fire(e, ...a) { let r; for (const x of (ears.get(e) || []).slice()) { if (x.once) ears.set(e, ears.get(e).filter(y => y !== x)); r = guard(() => x.f(...a)) } return r }

// ---------------------------------------------------------------- the window

const uiState = { open: false, message: undefined }
const ui = {
  show() { host('ui', '{"k":"show"}') }, hide() { host('ui', '{"k":"hide"}') }, close() { uiState.open = false; host('ui', '{"k":"close"}') },
  resize(w, h) { host('ui', JSON.stringify({ k: 'size', w: Math.max(70, num(w, 'resize')), h: Math.max(0, num(h, 'resize')) })) },
  reposition(x, y) { host('ui', JSON.stringify({ k: 'at', x, y })) },
  getPosition() { return JSON.parse(host('uiAt', '')) },
  postMessage(m) { if (!uiState.open) throw new Error('in postMessage: No UI is open'); host('post', pack(m)) },
  on(e, f) { on(`ui:${e}`, f) }, once(e, f) { once(`ui:${e}`, f) }, off(e, f) { off(`ui:${e}`, f) },
}
def(ui, 'onmessage', () => uiState.message, v => { uiState.message = v })

const utf8 = { encode: s => host('utf8', String(s === undefined ? '' : s)), decode: b => host('text', '', b instanceof ArrayBuffer ? new Uint8Array(b) : new Uint8Array(b.buffer, b.byteOffset, b.byteLength)) }
globalThis.TextEncoder = class TextEncoder { get encoding() { return 'utf-8' } encode(s) { return utf8.encode(s) } }
globalThis.TextDecoder = class TextDecoder { get encoding() { return 'utf-8' } decode(b) { return b ? utf8.decode(b) : '' } }
globalThis.btoa = s => { const b = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) { const c = s.charCodeAt(i); if (c > 255) throw new Error('btoa: The string contains characters outside of the Latin1 range'); b[i] = c } return host('b64', '', b) }
globalThis.atob = s => { const b = host('unb64', String(s).replace(/\s/g, '')); let o = ''; for (let i = 0; i < b.length; i += 8192) o += String.fromCharCode.apply(null, b.subarray(i, i + 8192)); return o }
globalThis.structuredClone = v => unpack(pack(v))
globalThis.performance = globalThis.performance || { now: () => Date.now() }

class Headers {
  constructor(h) { Object.defineProperty(this, 'h', { value: {} }); if (h) for (const [k, v] of h instanceof Headers ? h.entries() : Array.isArray(h) ? h : Object.entries(h)) this.h[k.toLowerCase()] = String(v) }
  get(k) { const v = this.h[k.toLowerCase()]; return v === undefined ? null : v } has(k) { return k.toLowerCase() in this.h } set(k, v) { this.h[k.toLowerCase()] = String(v) } append(k, v) { const o = this.get(k); this.set(k, o === null ? v : `${o}, ${v}`) } delete(k) { delete this.h[k.toLowerCase()] }
  forEach(f) { for (const k in this.h) f(this.h[k], k, this) } entries() { return Object.entries(this.h)[Symbol.iterator]() } keys() { return Object.keys(this.h)[Symbol.iterator]() } values() { return Object.values(this.h)[Symbol.iterator]() } [Symbol.iterator]() { return this.entries() }
}
globalThis.Headers = globalThis.Headers || Headers
globalThis.fetch = async (url, o) => {
  o = o || {}
  if (url && url.url) url = url.url
  const h = {}; if (o.headers) for (const [k, v] of new Headers(o.headers)) h[k] = v
  let body = o.body, bytes
  if (body !== undefined && body !== null) { if (body instanceof ArrayBuffer) bytes = new Uint8Array(body); else if (ArrayBuffer.isView(body)) bytes = new Uint8Array(body.buffer, body.byteOffset, body.byteLength); else bytes = utf8.encode(typeof body === 'string' ? body : String(body)) }
  const r = await ask({ k: 'fetch', url: String(url), method: String(o.method || 'GET').toUpperCase(), headers: h }, bytes)
  let data = r.n === undefined ? new Uint8Array(0) : host('take', String(r.n)), used = false
  const use = () => { if (used) throw new TypeError('body stream already read'); used = true; return data }
  const headers = new Headers(r.headers)
  return { ok: r.status >= 200 && r.status < 300, status: r.status, statusText: r.statusText || '', url: r.url || String(url), redirected: false, type: 'basic', headers, headersObject: r.headers, get bodyUsed() { return used }, async text() { return utf8.decode(use()) }, async json() { return JSON.parse(utf8.decode(use())) }, async arrayBuffer() { const b = use(); return b.buffer.byteLength === b.byteLength ? b.buffer : b.slice().buffer }, clone() { return this } }
}

// ---------------------------------------------------------------- figma

class Image {
  constructor(hash) { Object.defineProperty(this, 'hash', { value: hash, enumerable: true }) }
  async getBytesAsync() { return ask({ k: 'imageBytes', hash: this.hash }) }
  async getSizeAsync() { const s = JSON.parse(host('imageSize', this.hash)); if (!s) throw new Error('in getSizeAsync: The image could not be read'); return s }
}
const no = (what, why) => () => { throw new Error(`in ${what}: ${why || 'Noderaft has nothing like it'}`) }
const noAsync = (what, why) => async () => { throw new Error(`in ${what}: ${why || 'Noderaft has nothing like it'}`) }
const LIBRARY = 'Team libraries belong to Figma\'s own server'

/** What can't be read in the scripts of a page: a web view says only “Script error” of them. */
function slipIn(html) {
  const all = /<script\b([^>]*)>([\s\S]*?)<\/script\s*>/gi
  for (let m; (m = all.exec(html));) {
    if (/\bsrc\s*=/i.test(m[1]) || /\btype\s*=/i.test(m[1]) && !/javascript/i.test(m[1]) || m[2].length > 300000) continue
    try { new Function(m[2]) } catch (e) {
      // (the place comes last in the first line of the stack; the function's own head is two lines)
      const at = /:(\d+)(?::\d+)?\)?\s*$/m.exec(String(e.stack || '')), line = at ? m[2].split('\n')[at[1] - 3] : null
      return `${e.name}: ${e.message}${line && line.trim() ? ' → ' + line.trim().slice(0, 120) : ''}`
    }
  }
  return null
}

const figma = {
  apiVersion: '1.0.0', editorType: 'figma', mode: 'default', pluginId: info.plugin, fileKey: undefined, command: info.command || '', mixed, root,
  get skipInvisibleInstanceChildren() { return hidden }, set skipInvisibleInstanceChildren(v) { hidden = !!v },
  get hasMissingFont() { return false },
  currentUser: freeze({ id: info.user.id, name: info.user.name, photoUrl: null, color: '#7c5cff', sessionId: 1 }),
  get activeUsers() { return [figma.currentUser] },
  get currentPage() { return current }, set currentPage(p) { go(p) },
  async setCurrentPageAsync(p) { go(p) },
  ui,
  showUI(html, o) {
    if (typeof html !== 'string') throw new Error(`in showUI: Expected argument #1 to be a string, received ${typeof html}`)
    o = o || {}
    if (!html.trim() && o.visible !== false) throw new Error('in showUI: the page of the window is empty: this plugin has no ui.html, so there is nothing in __html__. Put the HTML into code.js as a string, const UI_HTML = `…`, and call figma.showUI(UI_HTML, …)')
    uiState.open = true
    const slip = slipIn(html)
    if (slip) host('ui', JSON.stringify({ k: 'slip', text: slip }))
    host('ui', JSON.stringify({ k: 'open', html, w: o.width === undefined ? 300 : Number(o.width), h: o.height === undefined ? 200 : Number(o.height), title: o.title === undefined ? null : String(o.title), visible: o.visible !== false, colors: !!o.themeColors, at: o.position || null }))
  },
  closePlugin(m) { if (closed) return; fire('close'); host('close', m === undefined ? '' : String(m)); closed = true },
  notify(m, o) {
    o = o || {}
    const n = ++seq
    if (o.onDequeue || o.button) notes.set(n, o)
    host('notify', JSON.stringify({ n, text: String(m), error: !!o.error, time: o.timeout === undefined ? null : o.timeout === Infinity ? 0 : o.timeout, button: o.button ? String(o.button.text) : null }))
    return { cancel() { host('unnotify', String(n)) } }
  },
  commitUndo() { flush(); host('step', '') }, triggerUndo() { flush(); act({ k: 'undo' }) },
  async saveVersionHistoryAsync(title, d) { flush(); await ask({ k: 'version', title: String(title || ''), about: String(d || '') }); return { id: String(Date.now()) } },
  openExternal(u) { host('open', String(u && u.href ? u.href : u)) },
  on(e, f) { on(e, f) }, once(e, f) { once(e, f) }, off(e, f) { off(e, f) }, get listeners() { return e => (ears.get(e) || []).map(x => x.f) },
  getNodeById(id) { return find(id) }, async getNodeByIdAsync(id) { return find(id) },
  getStyleById(id) { return styleById(id) }, async getStyleByIdAsync(id) { return styleById(id) },
  async loadAllPagesAsync() { readyAll() },

  createRectangle() { return create('RECTANGLE', 'Rectangle', { fills: GREY, ...FOUR, ...EDGES }, 100, 100, ['fills']) },
  createEllipse() { return create('ELLIPSE', 'Ellipse', { fills: GREY, arcData: freeze({ startingAngle: 0, endingAngle: 2 * Math.PI, innerRadius: 0 }) }, 100, 100, ['fills']) },
  createPolygon() { return create('POLYGON', 'Polygon', { fills: GREY, pointCount: 3 }, 100, 100, ['fills', 'shape']) },
  createStar() { return create('STAR', 'Star', { fills: GREY, pointCount: 5, innerRadius: 0.3819660246372223 }, 100, 100, ['fills', 'shape']) },
  createLine() { return create('LINE', 'Line', { fills: NIL, strokes: INK, strokeAlign: 'CENTER' }, 100, 0, ['strokes']) },
  createVector() { return create('VECTOR', 'Vector', { fills: NIL, strokes: INK, strokeAlign: 'CENTER', paths: NIL, network: freeze({ vertices: [], segments: [], regions: [] }) }, 100, 100, ['fills', 'strokes']) },
  createText() { return create('TEXT', 'Text', { characters: '', runs: [[0, LOOK0]], textAlignHorizontal: 'LEFT', textAlignVertical: 'TOP', textAutoResize: 'WIDTH_AND_HEIGHT', textTruncation: 'DISABLED', maxLines: null, paragraphSpacing: 0, autoRename: true, strokeAlign: 'OUTSIDE' }, 0, 14, ['text']) },
  createFrame() { return create('FRAME', 'Frame', { fills: WHITE, clipsContent: true, ...FOUR, ...EDGES }, 100, 100, ['fills', 'frame']) },
  createAutoLayout(d, o) { if (d && typeof d === 'object') { o = d; d = undefined } const f = figma.createFrame(); f.layoutMode = d || 'HORIZONTAL'; if (o) for (const k in o) if (k === 'width') f.resize(o.width, f.height); else if (k === 'height') f.resize(f.width, o.height); else f[k] = o[k]; return f },
  createComponent() { return create('COMPONENT', 'Component', { fills: NIL, clipsContent: true, ...FOUR, ...EDGES }, 100, 100, ['fills', 'frame']) },
  createSection() { return create('SECTION', 'Section', { fills: WHITE }, 400, 300, ['fills']) },
  createSlice() { return create('RECTANGLE', 'Slice', { fills: NIL, ...FOUR, ...EDGES }, 100, 100, ['fills']) },
  createPage() { return known(act({ k: 'newPage' }), 'createPage') },
  createPageDivider(n) { const p = figma.createPage(); p.name = n || '---'; return p },
  createComponentFromNode(n) { alive(n, 'createComponentFromNode'); return known(act({ k: 'component', id: n[S].id }), 'createComponentFromNode') },
  createBooleanOperation: no('createBooleanOperation', 'Use figma.union, subtract, intersect or exclude'),
  createNodeFromSvg(s) { const r = act({ k: 'svg', svg: String(s), page: current[S].id }); if (!r) throw new Error('in createNodeFromSvg: Failed to convert SVG'); return known(r, 'createNodeFromSvg') },
  createNodeFromJSXAsync: noAsync('createNodeFromJSXAsync'),
  createImage(b) { if (!(b instanceof Uint8Array)) { if (b instanceof ArrayBuffer) b = new Uint8Array(b); else throw new Error('in createImage: Expected Uint8Array') } const r = host('image', '', b); if (r[0] === '!') throw new Error(`in createImage: ${r.slice(1)}`); return new Image(r) },
  async createImageAsync(u) { return new Image(await ask({ k: 'imageUrl', url: String(u) })) },
  getImageByHash(h) { return h && host('hasImage', String(h)) ? new Image(h) : null },
  createVideoAsync: noAsync('createVideoAsync', 'Noderaft takes videos only from its own menu'), createLinkPreviewAsync: noAsync('createLinkPreviewAsync'), createGif: no('createGif'),

  group(list, parent, index) {
    list = nodesOf(list, 'group')
    if (!list.length) throw new Error('in group: First argument must be an array of at least one node')
    if (!parent || !parent[S]) throw new Error('in group: Expected a parent')
    const all_ = list.map(n => [n, (settle(), absolute(n))])
    const order = new Map(); let i = 0; walk(pageOf(parent), n => { order.set(n, i++) })
    all_.sort((a, b) => order.get(a[0]) - order.get(b[0]))
    const at = index === undefined ? null : index
    const g = create('GROUP', 'Group', {}, 1, 1, [], parent)
    for (const [n, m] of all_) { put(g, n, undefined, 'group'); stay(n, m) }
    if (at !== null) parent.insertChild(Math.min(at, parent.children.length - 1), g)
    unsettled = true
    return g
  },
  ungroup(g) { alive(g, 'ungroup'); const p = g[S].parent, out = view(g).slice(); let at = kidsOf(p).indexOf(g); const ms = out.map(n => (settle(), absolute(n))); out.forEach((n, i) => { put(p, n, at + i, 'ungroup'); stay(n, ms[i]) }); if (!g[S].removed) drop(g); return out },
  union: (n, p, i) => byPaths('UNION', n, p, i), subtract: (n, p, i) => byPaths('SUBTRACT', n, p, i), intersect: (n, p, i) => byPaths('INTERSECT', n, p, i), exclude: (n, p, i) => byPaths('EXCLUDE', n, p, i),
  flatten(list, parent, index) { list = nodesOf(list, 'flatten'); if (!list.length) throw new Error('in flatten: First argument must be an array of at least one node'); const n = known(act({ k: 'flatten', ids: list.map(x => x[S].id) }), 'flatten'); into(n, parent, index); return n },
  transformGroup: no('transformGroup'), createTextPath: no('createTextPath'), createTable: no('createTable'),
  combineAsVariants(list, parent, index) { list = nodesOf(list, 'combineAsVariants'); if (!list.length || list.some(n => n[S].type !== 'COMPONENT')) throw new Error('in combineAsVariants: Expected an array of at least one component'); const n = known(act({ k: 'combine', ids: list.map(x => x[S].id) }), 'combineAsVariants'); into(n, parent, index); return n },

  createPaintStyle: () => styleNew('PAINT'), createTextStyle: () => styleNew('TEXT'), createEffectStyle: () => styleNew('EFFECT'), createGridStyle: () => styleNew('GRID'),
  getLocalPaintStyles: () => stylesOf('PAINT'), getLocalTextStyles: () => stylesOf('TEXT'), getLocalEffectStyles: () => stylesOf('EFFECT'), getLocalGridStyles: () => stylesOf('GRID'),
  async getLocalPaintStylesAsync() { return stylesOf('PAINT') }, async getLocalTextStylesAsync() { return stylesOf('TEXT') }, async getLocalEffectStylesAsync() { return stylesOf('EFFECT') }, async getLocalGridStylesAsync() { return stylesOf('GRID') },
  moveLocalPaintStyleAfter: styleAfter, moveLocalTextStyleAfter: styleAfter, moveLocalEffectStyleAfter: styleAfter, moveLocalGridStyleAfter: styleAfter,
  moveLocalPaintFolderAfter() {}, moveLocalTextFolderAfter() {}, moveLocalEffectFolderAfter() {}, moveLocalGridFolderAfter() {},
  getSelectionColors() { const s = chosen(current); if (!s.length) return null; const paints = [], st = new Set(); const see = n => { for (const k of ['fills', 'strokes']) { const l = k in n ? n[k] : null; if (Array.isArray(l)) for (const p of l) if (p.visible && !paints.some(q => same(p, q))) paints.push(p) } if (n[S].kids) n[S].kids.forEach(see) }; s.forEach(see); return { paints, styles: Array.from(st) } },
  importComponentByKeyAsync: noAsync('importComponentByKeyAsync', LIBRARY), importComponentSetByKeyAsync: noAsync('importComponentSetByKeyAsync', LIBRARY), importStyleByKeyAsync: noAsync('importStyleByKeyAsync', LIBRARY),

  async listAvailableFontsAsync() { return ask({ k: 'fonts' }) },
  async loadFontAsync(f) { if (!f || typeof f.family !== 'string') throw new Error('in loadFontAsync: Expected object {family, style}'); await ask({ k: 'font', family: f.family, style: String(f.style || 'Regular') }) },
  getFontFamilyVariationAxes: () => null,
  base64Encode: b => host('b64', '', b), base64Decode: s => host('unb64', String(s)),
  async getFileThumbnailNodeAsync() { return null }, getFileThumbnailNode: () => null, async setFileThumbnailNodeAsync() {},

  viewport: {
    get center() { const v = seen(); return { x: v.x + v.w / 2, y: v.y + v.h / 2 } }, set center(p) { host('view', JSON.stringify({ x: num(p.x, 'center'), y: num(p.y, 'center') })) },
    get zoom() { return seen().zoom }, set zoom(z) { host('view', JSON.stringify({ zoom: num(z, 'zoom') })) },
    get bounds() { const v = seen(); return { x: v.x, y: v.y, width: v.w, height: v.h } },
    scrollAndZoomIntoView(l) { const b = nodesOf(l, 'scrollAndZoomIntoView').filter(n => n[S].type !== 'PAGE').map(n => (settle(), boxOf(n))); if (!b.length) return; const x = Math.min(...b.map(q => q.x)), y = Math.min(...b.map(q => q.y)); flush(); host('view', JSON.stringify({ show: [x, y, Math.max(...b.map(q => q.x + q.width)) - x, Math.max(...b.map(q => q.y + q.height)) - y] })) },
  },
  clientStorage: {
    async getAsync(k) { const v = host('store', JSON.stringify({ get: String(k) })); return v === undefined || v === null ? undefined : unpack(v) },
    async setAsync(k, v) { host('store', JSON.stringify({ set: String(k), v: pack(v) })) },
    async deleteAsync(k) { host('store', JSON.stringify({ del: String(k) })) },
    async keysAsync() { return JSON.parse(host('store', '{"keys":1}')) },
  },
  parameters: { on(e, f) { on(`parameters:${e}`, f) }, once(e, f) { once(`parameters:${e}`, f) }, off(e, f) { off(`parameters:${e}`, f) } },
  variables: {
    getVariableById: varById, async getVariableByIdAsync(id) { return varById(id) }, getVariableCollectionById: setById, async getVariableCollectionByIdAsync(id) { return setById(id) },
    getLocalVariables(t) { loadVars(); return vars.filter(v => !t || v[V].type === t) }, async getLocalVariablesAsync(t) { return this.getLocalVariables(t) },
    getLocalVariableCollections() { return collections().slice() }, async getLocalVariableCollectionsAsync() { return collections().slice() },
    createVariableCollection(name) { loadVars(); const c = setMade({ id: `c${salt}${(fresh++).toString(36)}`, name: String(name), modes: [{ modeId: `m${salt}${(fresh++).toString(36)}`, name: 'Mode 1' }] }); sets.push(c); touched.add('vars'); return c },
    createVariable(name, c, type) {
      const set = typeof c === 'string' ? setById(c) : c
      if (!set) throw new Error('in createVariable: Could not find the collection')
      oneOf(type, ['BOOLEAN', 'COLOR', 'FLOAT', 'STRING'], 'resolvedType')
      if (vars.some(v => v[V].set === set.id && v[V].name === name)) throw new Error(`in createVariable: duplicate variable name '${name}'`)
      const values = {}; for (const m of set[V].modes) values[m.modeId] = EMPTY[type]()
      const v = varMade({ id: `v${salt}${(fresh++).toString(36)}`, name: String(name), set: set.id, type, values })
      vars.push(v); touched.add('vars'); return v
    },
    createVariableAlias: v => ({ type: 'VARIABLE_ALIAS', id: v.id }), async createVariableAliasByIdAsync(id) { if (!varById(id)) throw new Error('Could not find the variable'); return { type: 'VARIABLE_ALIAS', id } },
    setBoundVariableForPaint(p, f, v) { const o = copy(p); if (!v) { if (o.boundVariables) delete o.boundVariables.color; return paintOf(o, 'paint') } if (v[V].type !== 'COLOR') throw new Error('in setBoundVariableForPaint: Expected a variable of type COLOR'); const c = resolved(v, null); o.type = 'SOLID'; if (c) { o.color = { r: c.r, g: c.g, b: c.b }; if (c.a !== undefined && c.a < 1) o.opacity = c.a } o.boundVariables = { ...o.boundVariables, color: { type: 'VARIABLE_ALIAS', id: v.id } }; return paintOf(o, 'paint') },
    setBoundVariableForEffect(e, f, v) { const o = copy(e); o.boundVariables = { ...o.boundVariables }; if (!v) { delete o.boundVariables[f]; return o } const x = resolved(v, null); if (f === 'color') o.color = copy(x); else if (f === 'offsetX') o.offset.x = x; else if (f === 'offsetY') o.offset.y = x; else o[f] = x; o.boundVariables[f] = { type: 'VARIABLE_ALIAS', id: v.id }; return o },
    setBoundVariableForLayoutGrid: g => copy(g), importVariableByKeyAsync: noAsync('importVariableByKeyAsync', LIBRARY), extendLibraryCollectionByKeyAsync: noAsync('extendLibraryCollectionByKeyAsync', LIBRARY),
  },
  teamLibrary: { async getAvailableLibraryVariableCollectionsAsync() { return [] }, async getVariablesInLibraryCollectionAsync() { return [] } },
  annotations: { async getAnnotationCategoriesAsync() { return [] }, async getAnnotationCategoryByIdAsync() { return null }, addAnnotationCategoryAsync: noAsync('addAnnotationCategoryAsync') },
  payments: { status: { type: 'NOT_SUPPORTED' }, setPaymentStatusInDevelopment() {}, getUserFirstRanSecondsAgo: () => 0, async initiateCheckoutAsync() {}, requestCheckout() {}, async getPluginPaymentTokenAsync() { return '' } },
  util: {
    rgb: c => typeof c === 'string' ? rgbOf(c, 'color') : { r: c.r, g: c.g, b: c.b }, rgba: (c, a) => { const x = typeof c === 'string' ? parseColor(c) : { r: c.r, g: c.g, b: c.b, a: c.a === undefined ? 1 : c.a }; if (a !== undefined) x.a = a; return x },
    solidPaint: (c, o) => { const x = typeof c === 'string' ? parseColor(c) : c; return { type: 'SOLID', color: { r: x.r, g: x.g, b: x.b }, ...(x.a !== undefined ? { opacity: x.a } : {}), ...o } }, normalizeMarkdown: m => String(m).trim(),
  },
  constants: { colors: { figma: {}, figJam: {}, figJamBase: {}, figJamBaseLight: {}, slides: {} } },
}
figma.codegen = undefined
for (const k of ['createSlide', 'createSlideRow', 'createSticky', 'createConnector', 'createShapeWithText', 'createCodeBlock', 'createCustomAnimationStyle', 'getSlideGrid', 'setSlideGrid', 'getCanvasGrid', 'setCanvasGrid', 'createCanvasRow', 'moveNodesToCoord']) figma[k] = no(k, `"${k}" is not a supported API in design files`)
figma.getLocalCustomAnimationStyles = () => []; figma.getLocalCustomAnimationStylesAsync = async () => []; figma.listAvailableShaders = async () => []; figma.loadBrushesAsync = async () => {}; figma.importShaderById = noAsync('importShaderById')
const notes = new Map()
let shown = null
function seen() { return JSON.parse(host('viewport', '')) }
function go(p) {
  if (!p || !p[S] || p[S].type !== 'PAGE') throw new Error('in setCurrentPageAsync: Expected a page')
  alive(p, 'setCurrentPageAsync'); ready(p)
  if (p === current) return
  flush(); current = p; act({ k: 'page', id: p[S].id })
  later(() => fire('currentpagechange'), 0, [], false)
}
def(PROTO.PAGE, 'name', function () { return this[S].name }, function (v) { this[S].name = String(v); act({ k: 'namePage', id: this[S].id, v: String(v) }) })
method(PROTO.PAGE, 'loadAsync', async function () { ready(this) })
def(PROTO.DOCUMENT, 'name', function () { return this[S].name }, function () { throw new Error('in set_name: The file is renamed in Noderaft itself') })
def(PROTO.DOCUMENT, 'children', () => view(root))

// ---------------------------------------------------------------- the beginning, and what comes from the app

apply({ pages: info.pages })
current = all.get(info.page)
ready(current)
selections.set(info.page, info.selection.map(find).filter(Boolean))
Object.defineProperty(globalThis, 'figma', { value: figma, enumerable: true, configurable: true })
globalThis.__html__ = info.html
globalThis.__uiFiles__ = info.files || {}

function changes(d) {
  const out = [], was = new Set()
  for (const id of d.gone || []) { out.push({ type: 'DELETE', origin: 'LOCAL', id, node: { id, removed: true, type: (all.get(id) && all.get(id).type) || 'FRAME' } }) }
  const news = new Set(d.fresh || [])
  for (const r of d.rows || []) out.push(news.has(r[0]) ? { type: 'CREATE', origin: 'LOCAL', id: r[0] } : { type: 'PROPERTY_CHANGE', origin: 'LOCAL', id: r[0], properties: (d.what && d.what[r[0]]) || ['name'] })
  return out
}
/** What the person has answered: words, or what the plugin gave along with a suggestion. */
const answersOf = p => p && Object.fromEntries(Object.entries(p).map(([k, v]) => [k, v && typeof v === 'object' && typeof v.__p === 'string' ? unpack(v.__p) : v]))
const EVENTS = {
  run(e) { if (e.command !== undefined) figma.command = e.command; fire('run', { command: e.command || '', parameters: answersOf(e.parameters) }) },
  ui(e) {
    const m = unpack(e.v), p = { origin: e.from || 'null' }
    if (typeof uiState.message === 'function') guard(() => uiState.message(m, p))
    fire('ui:message', m, p)
  },
  tick, done: answered,
  sel(e) { selections.set(e.page, e.ids.map(find).filter(Boolean)); if (current[S].id !== e.page) { const p = find(e.page); if (p) { current = p; ready(p); fire('currentpagechange') } } fire('selectionchange') },
  edit(e) { const c = heard('documentchange') || pages.some(p => heard(`nodechange:${p[S].id}`)) ? changes(e.d) : null; apply(e.d); if (c && c.length) { for (const x of c) if (!x.node) x.node = all.get(x.id); fire('documentchange', { documentChanges: c }); for (const p of pages) { const l = c.filter(x => x.node && x.node[S] && pageOf(x.node) === p); if (l.length) fire(`nodechange:${p[S].id}`, { nodeChanges: l }) } } },
  forget(e) { if (e.styles) styles = null; if (e.vars) { vars = null; sets = null } },
  notified(e) { const o = notes.get(e.n); if (!o) return; if (e.why === 'action_button_click' && o.button) guard(() => o.button.action()); if (o.onDequeue) guard(() => o.onDequeue(e.why)); notes.delete(e.n) },
  input(e) { fire('parameters:input', { query: e.query, key: e.key, parameters: answersOf(e.parameters) || {}, result: { setSuggestions(l) { host('suggest', JSON.stringify({ n: e.n, list: l.map(x => typeof x === 'string' ? { name: x } : { name: String(x.name), data: x.data === undefined ? undefined : pack(x.data) }) })) }, setError(m) { host('suggest', JSON.stringify({ n: e.n, error: String(m) })) }, setLoadingMessage(m) { host('suggest', JSON.stringify({ n: e.n, wait: String(m) })) } } }) },
  drop(e) { const at = e.node && find(e.node) || current; const m = around(at) || at[S].type !== 'PAGE' ? inverse(absolute(at)) : [[1, 0, 0], [0, 1, 0]]; fire('drop', { node: at, x: m[0][0] * e.x + m[0][1] * e.y + m[0][2], y: m[1][0] * e.x + m[1][1] * e.y + m[1][2], absoluteX: e.x, absoluteY: e.y, items: e.items || [], files: (e.files || []).map(f => ({ name: f.name, type: f.type, async getBytesAsync() { return host('unb64', f.data) }, async getTextAsync() { return utf8.decode(host('unb64', f.data)) } })), dropMetadata: e.metadata }) },
  closing() { fire('close') },
}
const entrance = (name, f) => Object.defineProperty(globalThis, name, { value: f, enumerable: false, configurable: false, writable: false })
entrance('__event', s => { const e = JSON.parse(s); if (!closed || e.t === 'closing') { const f = EVENTS[e.t]; if (f) f(e) } })
/** Everything said so far goes to the app; and whether there is still something to wait for. */
entrance('__pause', () => { flush(); return JSON.stringify({ closed, waits: timers.size > 0 || asks.size > 0 || uiState.open || notes.size > 0, hears: Array.from(ears.values()).some(l => l.length), timers: timers.size, asks: asks.size }) })
