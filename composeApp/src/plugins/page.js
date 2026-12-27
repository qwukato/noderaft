// In front of a plugin's own page: what a page inside an app can't do by itself goes through the app — files to save, the clipboard, its mistakes.
(function () {
  var up = window.parent
  function app(o) { up.postMessage({ __noderaft: o }, '*') }
  // Pages that speak to https://www.figma.com and nobody else are heard here, too
  try { window.parent = { postMessage: function (m, o, t) { up.postMessage(m, '*', o && typeof o === 'object' && !Array.isArray(o) ? o.transfer : t) } } } catch (e) {}
  // JavaFX's web view doesn't say where a thing dragged out of the window was let go: the app is asked, and the page hears of it with the place
  if (/JavaFX/.test(navigator.userAgent)) {
    // (its scrollbars are of another age: thin ones, unless the page has its own, which come later and win)
    var bars = document.createElement('style'); bars.textContent = '::-webkit-scrollbar{width:8px;height:8px}::-webkit-scrollbar-track,::-webkit-scrollbar-corner{background:transparent}::-webkit-scrollbar-button{display:none;width:0;height:0}::-webkit-scrollbar-thumb{background:rgba(128,128,128,.45);border-radius:4px}'
    ;(document.head || document.documentElement).appendChild(bars)
    var held = null
    window.addEventListener('message', function (e) {
      var m = e.data && e.data.__mouse
      if (!m) return
      e.stopImmediatePropagation()
      var t = held; held = null; if (!t) return
      var inside = m[0] >= 0 && m[1] >= 0 && m[0] < innerWidth && m[1] < innerHeight, o = { bubbles: true, cancelable: true, clientX: m[0], clientY: m[1], screenX: m[2], screenY: m[3], view: window }, n
      if (!inside) try { o.view = up; n = new MouseEvent('dragend', o) } catch (x) { o.view = window }
      n = n || new MouseEvent('dragend', o); n.__placed = true; t.dispatchEvent(n)
    }, true)
    window.addEventListener('dragend', function (e) { if (e.__placed || e.clientX || e.clientY) return; e.stopImmediatePropagation(); held = e.target; app({ t: 'mouse' }) }, true)
  }
  function to64(b) { var s = ''; for (var i = 0; i < b.length; i += 8192) s += String.fromCharCode.apply(null, b.subarray(i, i + 8192)); return btoa(s) }
  function save(a) {
    var h = a.href || ''
    if (!/^(blob|data):/.test(h)) return false
    fetch(h).then(function (r) { return r.blob() }).then(function (b) { return b.arrayBuffer().then(function (d) { app({ t: 'save', name: a.getAttribute('download') || 'file', type: b.type, data: to64(new Uint8Array(d)) }) }) }).catch(function (e) { app({ t: 'log', level: 'error', text: 'download: ' + e }) })
    return true
  }
  var click = HTMLElement.prototype.click
  HTMLAnchorElement.prototype.click = function () { if (this.hasAttribute('download') && save(this)) return; if (/^https?:/.test(this.href) && this.target === '_blank') { app({ t: 'open', url: this.href }); return } click.call(this) }
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest ? e.target.closest('a[href]') : null
    if (!a || e.defaultPrevented) return
    if (a.hasAttribute('download') && save(a)) e.preventDefault()
    else if (/^https?:|^mailto:/.test(a.href) && (a.target || !/^#/.test(a.getAttribute('href')))) { e.preventDefault(); app({ t: 'open', url: a.href }) }
  }, false)
  var open = window.open
  window.open = function (u) { if (u && /^https?:/.test(String(u))) { app({ t: 'open', url: String(u) }); return null } return open.apply(window, arguments) }
  function copy(t) { app({ t: 'copy', text: String(t) }) }
  var write = { writeText: function (t) { copy(t); return Promise.resolve() } }
  try { if (navigator.clipboard) navigator.clipboard.writeText = write.writeText; else Object.defineProperty(navigator, 'clipboard', { value: write, configurable: true }) } catch (e) {}
  var exec = document.execCommand
  document.execCommand = function (c) {
    if (String(c).toLowerCase() === 'copy') { var f = document.activeElement, s = f && typeof f.selectionStart === 'number' && typeof f.value === 'string' ? f.value.substring(f.selectionStart, f.selectionEnd) : String(window.getSelection()); if (s) { copy(s); return true } }
    return exec.apply(document, arguments)
  }
  function text(a) { return Array.prototype.map.call(a, function (v) { if (typeof v === 'string') return v; if (v instanceof Error) return v + (v.stack ? '\n' + v.stack : ''); try { return JSON.stringify(v, null, 1) } catch (e) { return String(v) } }).join(' ') }
  ;['log', 'info', 'warn', 'error'].forEach(function (k) { var was = console[k]; console[k] = function () { app({ t: 'log', level: k === 'info' ? 'log' : k, text: text(arguments) }); if (was) was.apply(console, arguments) } })
  window.addEventListener('error', function (e) { app({ t: 'log', level: 'error', broken: true, text: (e.message || 'Error') + (e.lineno ? ' (ui.html:' + e.lineno + ')' : '') }) })
  window.addEventListener('unhandledrejection', function (e) { app({ t: 'log', level: 'error', text: 'Unhandled: ' + text([e.reason]) }) })
  function tall() { var d = document.documentElement; if (d && d.scrollHeight > innerHeight + 1) app({ t: 'tall', h: d.scrollHeight }) }
  window.addEventListener('load', function () { requestAnimationFrame(tall) })
  // Storage of its own a page here has none, as in Figma; for those that count on it: something that lasts while the window is open
  try { window.localStorage } catch (e) { var m = {}; var st = { getItem: function (k) { return Object.prototype.hasOwnProperty.call(m, k) ? m[k] : null }, setItem: function (k, v) { m[k] = String(v) }, removeItem: function (k) { delete m[k] }, clear: function () { m = {} }, key: function (i) { return Object.keys(m)[i] || null }, get length() { return Object.keys(m).length } }; try { Object.defineProperty(window, 'localStorage', { value: st }); Object.defineProperty(window, 'sessionStorage', { value: st }) } catch (x) {} }
})()
