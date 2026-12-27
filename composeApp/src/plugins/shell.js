// The page around a plugin's page. The plugin's page is in a frame of its own, as in Figma: it speaks with parent.postMessage({pluginMessage: …}, '*')
// and listens to window.onmessage.
(function () {
  function to64(b) { var s = ''; for (var i = 0; i < b.length; i += 8192) s += String.fromCharCode.apply(null, b.subarray(i, i + 8192)); return btoa(s) }
  function from64(s) { var t = atob(s), b = new Uint8Array(t.length); for (var i = 0; i < t.length; i++) b[i] = t.charCodeAt(i); return b }
  var wire = __packer(to64, from64, null), ready = false
  var frame = document.createElement('iframe')
  frame.setAttribute('sandbox', 'allow-scripts allow-forms allow-modals allow-popups allow-popups-to-escape-sandbox allow-downloads allow-pointer-lock')
  frame.setAttribute('allow', 'clipboard-write; clipboard-read; fullscreen')
  function out(o) { window.__out(JSON.stringify(o)) }
  function up() { if (!ready) { ready = true; out({ t: 'ready' }) } }
  /** From the plugin's code: a value, packed. */
  window.__in = function (s) { frame.contentWindow.postMessage({ pluginMessage: wire.unpack(s), pluginId: 'noderaft' }, '*') }
  window.addEventListener('message', function (e) {
    if (e.source !== frame.contentWindow) return
    var d = e.data
    if (!d || typeof d !== 'object') return
    if (d.__noderaft) { out(d.__noderaft); return }
    try {
      if ('pluginMessage' in d) { up(); out({ t: 'ui', v: wire.pack(d.pluginMessage), from: e.origin }) }
      else if (d.pluginDrop) out({ t: 'drop', x: d.pluginDrop.clientX, y: d.pluginDrop.clientY, items: d.pluginDrop.items || [], metadata: d.pluginDrop.dropMetadata || null })
    } catch (x) { out({ t: 'log', level: 'error', text: 'postMessage: ' + x.message }) }
  })
  frame.onload = up
  // A page made for a wider window than there is room for is shown whole, smaller
  var want = WIDTH
  function fit() { var k = want && innerWidth && innerWidth < want ? innerWidth / want : 1; frame.style.transformOrigin = '0 0'; frame.style.transform = k < 1 ? 'scale(' + k + ')' : ''; frame.style.width = frame.style.height = 100 / k + '%' }
  window.__mouse = function (x, y, sx, sy) { frame.contentWindow.postMessage({ __mouse: [x, y, sx, sy] }, '*') }
  window.__want = function (w) { want = w; fit() }
  window.addEventListener('resize', fit)
  frame.srcdoc = PAGE
  document.body.appendChild(frame)
  fit()
})()
