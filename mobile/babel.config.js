const path = require('path')

const expoPreset = require.resolve('babel-preset-expo', {
  paths: [path.dirname(require.resolve('expo/package.json'))],
})

module.exports = function (api) {
  api.cache(true)
  return {
    presets: [[expoPreset, { jsxImportSource: 'nativewind' }], 'nativewind/babel'],
  }
}
