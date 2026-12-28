// Kiểm thử phần tính toán thuần của giao diện, không cần React Native.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const { loadSrc } = require('./loadTs.cjs')
const { createPushResponseGate } = loadSrc('features/notification/viewModel/responseGate')
const { addToastHost, removeToastHost, topToastHost } = loadSrc('shared/lib/toastHosts')

test('toast hiện ở gốc app khi không có hộp thoại nào mở', () => {
  assert.equal(topToastHost([]), null)
})
test('toast hiện ở hộp thoại mở sau cùng, đóng lại thì lùi về hộp trước', () => {
  let hosts = addToastHost(addToastHost([], 'sheet'), 'confirm')
  assert.equal(topToastHost(hosts), 'confirm')
  hosts = removeToastHost(hosts, 'confirm')
  assert.equal(topToastHost(hosts), 'sheet')
  assert.equal(topToastHost(removeToastHost(hosts, 'sheet')), null)
})
test('đăng ký lại không tạo bản trùng, gỡ hộp chưa đăng ký thì giữ nguyên', () => {
  const hosts = addToastHost(addToastHost(addToastHost([], 'a'), 'b'), 'a')
  assert.deepEqual(hosts, ['b', 'a'])
  assert.equal(removeToastHost(hosts, 'khong-co'), hosts)
})
test('FR-NOT-04: một lượt bấm thông báo đẩy chỉ mở màn hình một lần', () => {
  const pass = createPushResponseGate()
  const tap = (identifier, date = 1) => ({ actionIdentifier: 'default', notification: { date, request: { identifier } } })
  assert.equal(pass(tap('n1')), true)
  assert.equal(pass(tap('n1')), false)
  assert.equal(pass(tap('n2')), true)
  assert.equal(pass(tap('n2', 2)), true, 'thông báo trùng mã nhưng gửi lại sau vẫn mở được')
})
