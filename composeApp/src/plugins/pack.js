// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
//
// Values on their way between a plugin, its window and its storage: JSON, with what JSON has no words for (bytes, dates, maps,
// undefined…) written as {"$": what}. Used on both sides: beside the plugin's code and in its window.

function __packer(toBase64, fromBase64, nodeId) {
  var VIEWS = ['Uint8Array', 'Uint8ClampedArray', 'Int8Array', 'Uint16Array', 'Int16Array', 'Uint32Array', 'Int32Array', 'Float32Array', 'Float64Array']
  var G = typeof globalThis !== 'undefined' ? globalThis : self
  function enc(v, depth) {
    if (v === null || v === true || v === false) return v
    var t = typeof v
    if (t === 'string') return v
    if (t === 'number') return isFinite(v) ? v : { $: 'n', v: String(v) }
    if (t === 'undefined') return { $: 'u' }
    if (t === 'bigint') return { $: 'i', v: String(v) }
    if (t === 'function' || t === 'symbol') throw new Error('Cannot unwrap ' + t)
    if (depth > 200) throw new Error('The value refers to itself')
    if (Array.isArray(v)) { var a = new Array(v.length); for (var i = 0; i < v.length; i++) a[i] = enc(v[i], depth + 1); return a }
    var id = nodeId && nodeId(v)
    if (id) return { id: id }
    if (v instanceof ArrayBuffer) return { $: 'a', v: toBase64(new Uint8Array(v)) }
    if (ArrayBuffer.isView(v)) return { $: 'b', t: v.constructor.name, v: toBase64(new Uint8Array(v.buffer, v.byteOffset, v.byteLength)) }
    if (v instanceof Date) return { $: 'd', v: v.getTime() }
    if (v instanceof Map) { var m = []; v.forEach(function (x, k) { m.push([enc(k, depth + 1), enc(x, depth + 1)]) }); return { $: 'm', v: m } }
    if (v instanceof Set) { var s = []; v.forEach(function (x) { s.push(enc(x, depth + 1)) }); return { $: 's', v: s } }
    if (v instanceof Error) return { $: 'e', n: v.name, v: v.message }
    var o = {}, keys = Object.keys(v)
    for (var j = 0; j < keys.length; j++) o[keys[j]] = enc(v[keys[j]], depth + 1)
    return '$' in o ? { $: 'o', v: o } : o
  }
  function dec(v) {
    if (v === null || typeof v !== 'object') return v
    if (Array.isArray(v)) { for (var i = 0; i < v.length; i++) v[i] = dec(v[i]); return v }
    switch (v.$) {
      case undefined: { for (var k in v) v[k] = dec(v[k]); return v }
      case 'n': return Number(v.v)
      case 'u': return undefined
      case 'i': return BigInt(v.v)
      case 'a': { var p = fromBase64(v.v); return p.byteLength === p.buffer.byteLength ? p.buffer : p.slice().buffer }
      case 'b': { var b = fromBase64(v.v); if (v.t === 'Uint8Array') return b; if (VIEWS.indexOf(v.t) < 0) return b; return new G[v.t](b.slice().buffer) }
      case 'd': return new Date(v.v)
      case 'm': return new Map(v.v.map(function (e) { return [dec(e[0]), dec(e[1])] }))
      case 's': return new Set(v.v.map(dec))
      case 'e': { var x = new Error(v.v); x.name = v.n; return x }
      case 'o': { var o = {}; for (var q in v.v) o[q] = dec(v.v[q]); return o }
      default: return v
    }
  }
  return { pack: function (v) { return JSON.stringify(enc(v, 0)) }, unpack: function (s) { return dec(JSON.parse(s)) } }
}
