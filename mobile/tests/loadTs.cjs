// Nạp tệp .ts trong src để kiểm thử bằng node:test, dùng TypeScript đã có sẵn nên không cần thêm thư viện.
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const src = path.resolve(__dirname, '../src')
const modules = new Map()
const stubs = new Map()
function resolveId(id, from) {
  if (id.startsWith('@/')) return load(path.join(src, id.slice(2)))
  if (id.startsWith('.')) return load(path.resolve(path.dirname(from), id))
  return stubs.has(id) ? stubs.get(id) : require(id)
}
function load(file) {
  const full = `${file.replace(/\.ts$/, '')}.ts`
  if (modules.has(full)) return modules.get(full).exports
  const module = { exports: {} }
  modules.set(full, module)
  const code = ts.transpileModule(fs.readFileSync(full, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  vm.runInThisContext(`(function(require,module,exports){${code}\n})`, { filename: full })((id) => resolveId(id, full), module, module.exports)
  return module.exports
}
/** Nạp theo đường dẫn tính từ src, ví dụ `loadSrc('shared/lib/searchText')`. */
const loadSrc = (id) => load(path.join(src, id))
/** Thay thư viện chỉ chạy được trên điện thoại bằng bản giả. Phải gọi trước `loadSrc`. */
const stubPackage = (id, exports) => stubs.set(id, exports)
/** Quên mọi tệp đã nạp để lần nạp sau bắt đầu lại từ đầu, giống như tắt mở ứng dụng. */
const resetModules = () => modules.clear()
module.exports = { loadSrc, stubPackage, resetModules }
