import {transform} from 'sucrase'
const join = (from, to) => { const a = from.split('/').slice(0, -1); for (const p of to.split('/')) if (p === '..') a.pop(); else if (p !== '.') a.push(p); return a.join('/') }
const near = (files, p) => [p, p + '.ts', p + '.tsx', p + '.js', p + '.mjs', p + '/index.ts', p + '/index.js', p.replace(/\.js$/, '.ts')].find(q => q in files)
/** {files, main}: TypeScript without its types; files that take from one another become one. Answer: {code} or {bad}. */
globalThis.__plain = function (s) {
  const {files, main} = JSON.parse(s)
  const all = new Map(), missing = new Set()
  const modules = /^\s*(import\s*[\w{*'"]|export\s+[\w{*])/m
  const plain = (path, cjs) => { const t = ['typescript']; if (cjs) t.push('imports'); return transform(files[path], {transforms: t, disableESTransforms: true, filePath: path}).code }
  try {
    if (!modules.test(files[main])) return JSON.stringify({code: /\.tsx?$/.test(main) ? plain(main, false) : files[main]})
    const visit = path => {
      if (all.has(path)) return
      all.set(path, '')
      const code = /\.json$/.test(path) ? 'module.exports = ' + files[path] : plain(path, true)
      all.set(path, code.replace(/\brequire\((['"])([^'"]+)\1\)/g, (m, q, id) => {
        if (id[0] !== '.') { missing.add(id); return m }
        const at = near(files, join(path, id)); if (!at) { missing.add(id); return m }
        visit(at); return `require(${JSON.stringify(at)})`
      }))
    }
    visit(main)
    if (missing.size) return JSON.stringify({bad: Array.from(missing).join(', ')})
    return JSON.stringify({code: '(function () { var modules = {' + Array.from(all, ([k, v]) => `${JSON.stringify(k)}: function (module, exports, require) {\n${v}\n}`).join(',\n') + '}, done = {};\nfunction require(id) { if (!done[id]) { done[id] = {exports: {}}; modules[id](done[id], done[id].exports, require) } return done[id].exports }\nrequire(' + JSON.stringify(main) + ') })()'})
  } catch (e) { return JSON.stringify({bad: '', error: String(e.message || e)}) }
}
