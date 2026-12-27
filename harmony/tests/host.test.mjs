// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { stripTypeScriptTypes } from 'node:module'
import { test } from 'node:test'
import { setImmediate as nextTurn } from 'node:timers/promises'
import { runInNewContext } from 'node:vm'

// Exercise the actual ArkTS callbacks. Only the ArkUI layout DSL and SDK imports need replacing.
const source = path => readFileSync(new URL('../' + path, import.meta.url), 'utf8').replace(/^import .*$/gm, '')
const bridge = source('miuix-window/src/ohosMain/ets/MiuixWindow.ets').replace('export class', 'class')
const page = source('example/host/entry/src/main/ets/pages/Index.ets')
  .replace(/@Entry\s+@Component\s+struct Index/, 'class Index')
  .replace(/^  build\(\) \{[\s\S]*$/m, '}')
const program = stripTypeScriptTypes(bridge + '\n' + page + '\nnew Index()')

function harness() {
  const callbacks = new Map()
  const snapshots = [], samples = [], subscriptions = [], colors = []
  const rect = { left: 0, top: 0, width: 1080, height: 2400 }
  const panel = { width: 1080, height: 2400, densityPixels: 3, getRoundedCorner: () => [{ radius: 36 }] }
  const status = { FULL_SCREEN: 1, FLOATING: 4, MAXIMIZE: 2 }
  const state = { focused: true, reads: 0, mode: status.FULL_SCREEN, displayId: 2, bottom: 0 }
  const events = {
    on(name, fn) { assert.ok(!callbacks.has(name)); callbacks.set(name, fn) },
    off(name, fn) { assert.equal(callbacks.get(name), fn); callbacks.delete(name) },
  }
  const win = {
    ...events,
    getWindowProperties() { state.reads++; return { displayId: state.displayId, windowRect: rect } },
    getWindowStatus: () => state.mode,
    isInFreeWindowMode: () => false,
    isFocused: () => state.focused,
    getWindowCornerRadius: () => 8,
    getWindowAvoidArea: () => ({
      leftRect: { width: 0 }, rightRect: { width: 0 }, topRect: { height: 0 }, bottomRect: { height: state.bottom },
    }),
  }
  const window = {
    WindowStatusType: status, AvoidAreaType: {}, getLastWindow: async () => win,
  }
  const display = {
    ...events, getDefaultDisplaySync: () => ({ ...panel, densityPixels: 1, getRoundedCorner: () => [{ radius: 0 }] }),
    getDisplayByIdSync(id) { if (id !== 2) throw Error('display gone'); return panel },
  }
  const sensor = {
    SensorId: { GRAVITY: 1 },
    on(id, fn) { subscriptions.push(fn) },
    off(id, fn) { assert.equal(subscriptions.at(-1), fn); state.stops = (state.stops ?? 0) + 1 },
  }
  const native = {
    create(fn) { state.send = fn; return { onPageShow() {}, onPageHide() {} } },
    release() {}, update: values => snapshots.push(Array.from(values)),
    tilt: (...args) => samples.push(args), brand: color => colors.push(color),
  }
  const page = runInNewContext(program, {
    window, display, sensor, native, deviceInfo: { sdkApiVersion: 24 },
    ColorMetrics: { resourceColor: color => color }, $r: () => ({ alpha: 0 }),
  })
  page.getUIContext = () => ({ getHostContext: () => ({}) })
  page.aboutToAppear()
  page.onPageShow()
  return { page, callbacks, snapshots, state, samples, subscriptions, colors, rect, panel, status, sensor }
}

test('a burst reads one fresh snapshot and unchanged values never cross the bridge', async () => {
  const { page, callbacks, snapshots, rect, state } = harness()
  await nextTurn()
  assert.equal(snapshots.length, 1)
  for (let i = 0; i < 100; i++) callbacks.get('windowSizeChange')()
  await nextTurn()
  assert.equal(state.reads, 2)
  assert.equal(snapshots.length, 1)
  rect.width = 700
  callbacks.get('windowSizeChange')()
  state.bottom = 42
  callbacks.get('avoidAreaChange')()
  await nextTurn()
  assert.equal(snapshots.length, 2)
  assert.equal(snapshots[1][1], 700)
  assert.equal(snapshots[1][10], 42)
  assert.equal(snapshots[1][11], 0)
  callbacks.get('windowEvent')()
  page.aboutToDisappear()
  await nextTurn()
  assert.equal(callbacks.size, 0)
  assert.equal(state.reads, 3)
})

test('corners use the owning display, including density changes and display removal', async () => {
  const { state, callbacks, snapshots, panel, status } = harness()
  await nextTurn()
  assert.equal(snapshots[0][11], 36)
  state.mode = status.FLOATING
  callbacks.get('windowStatusChange')()
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 24)
  panel.densityPixels = 2
  callbacks.get('change')(2)
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 16)
  state.displayId = 9
  callbacks.get('displayIdChange')(9)
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 0)
})

test('tilt needs a reader, a visible page and focus, and ignores late samples', async () => {
  const { page, state, callbacks, subscriptions, samples } = harness()
  await nextTurn()
  assert.equal(subscriptions.length, 0)
  state.send(0, 1, 0)
  state.send(0, 1, 0)
  assert.equal(subscriptions.length, 1)
  subscriptions[0]({ x: 1, y: 2, z: 3 })
  state.focused = false
  callbacks.get('windowEvent')()
  await nextTurn()
  assert.equal(state.stops, 1)
  page.onPageHide()
  state.focused = true
  callbacks.get('windowEvent')()
  await nextTurn()
  assert.equal(subscriptions.length, 1)
  page.onPageShow()
  assert.equal(subscriptions.length, 2)
  subscriptions[0]({ x: 4, y: 5, z: 6 })
  subscriptions[1]({ x: 7, y: 8, z: 9 })
  state.send(0, 0, 0)
  page.aboutToDisappear()
  assert.equal(state.stops, 2)
  assert.deepEqual(samples, [[-1, -2, -3], [0, 0, 0], [-7, -8, -9], [0, 0, 0]])
})

test('missing gravity stays neutral and the same brand is not resent on resume', async () => {
  const { sensor, state, samples, page, colors } = harness()
  await nextTurn()
  sensor.on = () => { throw Error('unavailable') }
  state.send(0, 1, 0)
  page.onPageHide()
  page.onPageShow()
  const theme = { colors: { brand: { alpha: 255, red: 1, green: 2, blue: 3 } } }
  page.onWillApplyTheme(theme)
  page.onWillApplyTheme(theme)
  page.aboutToDisappear()
  assert.deepEqual(colors, [-1, 0x010203])
  assert.deepEqual(samples, [])
})

test('late window lookup cannot attach after teardown', async () => {
  const { page, callbacks, snapshots } = harness()
  page.aboutToDisappear()
  await nextTurn()
  assert.equal(callbacks.size, 0)
  assert.equal(snapshots.length, 0)
})
