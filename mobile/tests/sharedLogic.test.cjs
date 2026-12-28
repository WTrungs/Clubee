// Kiểm thử phần tính toán thuần của giao diện, không cần React Native.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const { loadSrc } = require('./loadTs.cjs')
const { createPushResponseGate } = loadSrc('features/notification/viewModel/responseGate')
const { modalKeyboardOffset, trackModalFrame } = loadSrc('shared/lib/modalKeyboard')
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
test('hộp thoại: Android đã tự thu nhỏ khung thì không đẩy lên lần nữa', () => {
  // Khung co lại trước khi có sự kiện bàn phím mở.
  const frame = trackModalFrame(trackModalFrame(null, 360, 800), 360, 500)
  assert.deepEqual(frame, { width: 360, full: 800, current: 500 })
  assert.equal(modalKeyboardOffset({ keyboardHeight: 300, bottomInset: 24, frame }), 0)
})
test('hộp thoại: khung giữ nguyên (tràn viền) thì tự đẩy lên đủ bàn phím và thanh điều hướng', () => {
  const frame = trackModalFrame(null, 360, 800)
  assert.equal(modalKeyboardOffset({ keyboardHeight: 300, bottomInset: 24, frame }), 324)
  assert.equal(modalKeyboardOffset({ keyboardHeight: 300, bottomInset: 0, frame: null }), 300)
})
test('hộp thoại: đóng bàn phím thì trở về chỗ cũ, xoay màn hình thì đo lại', () => {
  const open = trackModalFrame(trackModalFrame(null, 360, 800), 360, 500)
  const closed = trackModalFrame(open, 360, 800)
  assert.equal(modalKeyboardOffset({ keyboardHeight: 0, bottomInset: 24, frame: closed }), 0)
  assert.equal(trackModalFrame(closed, 360, 800), closed, 'không đổi thì giữ nguyên để khỏi vẽ lại')
  const rotated = trackModalFrame(closed, 800, 360)
  assert.deepEqual(rotated, { width: 800, full: 360, current: 360 })
})
test('FR-NOT-04: một lượt bấm thông báo đẩy chỉ mở màn hình một lần', () => {
  const pass = createPushResponseGate()
  const tap = (identifier, date = 1) => ({ actionIdentifier: 'default', notification: { date, request: { identifier } } })
  assert.equal(pass(tap('n1')), true)
  assert.equal(pass(tap('n1')), false)
  assert.equal(pass(tap('n2')), true)
  assert.equal(pass(tap('n2', 2)), true, 'thông báo trùng mã nhưng gửi lại sau vẫn mở được')
})
