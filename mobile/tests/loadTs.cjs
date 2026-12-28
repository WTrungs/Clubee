// Nạp tệp .ts trong src để kiểm thử bằng node:test, dùng TypeScript đã có sẵn nên không cần thêm thư viện.
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const src = path.resolve(__dirname, '../src')
const modules = new Map()
function load(file) {
  const full = `${file.replace(/\.ts$/, '')}.ts`
  if (modules.has(full)) return modules.get(full).exports
  const module = { exports: {} }
  modules.set(full, module)
  const code = ts.transpileModule(fs.readFileSync(full, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  vm.runInThisContext(`(function(require,module,exports){${code}\n})`, { filename: full })((id) => load(id.startsWith('@/') ? path.join(src, id.slice(2)) : path.resolve(path.dirname(full), id)), module, module.exports)
  return module.exports
}
/** Nạp theo đường dẫn tính từ src, ví dụ `loadSrc('shared/lib/searchText')`. */
const loadSrc = (id) => load(path.join(src, id))
module.exports = { loadSrc }
