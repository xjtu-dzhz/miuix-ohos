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

function harness({ shown = true, unavailable = [], api = 24, hasSensors = true, motors = 1 } = {}) {
  const callbacks = new Map()
  const snapshots = [], samples = [], subscriptions = [], colors = []
  const rect = { left: 0, top: 0, width: 1080, height: 2400 }
  const panel = { width: 1080, height: 2400, densityPixels: 3, getRoundedCorner: () => [{ radius: 36 }] }
  const status = { FULL_SCREEN: 1, FLOATING: 4, MAXIMIZE: 2 }
  const state = { focused: true, reads: 0, mode: status.FULL_SCREEN, displayId: 2, bottom: 0 }
  const events = {
    on(name, fn) {
      if (unavailable.includes(name)) throw Error('unsupported')
      assert.ok(!callbacks.has(name))
      callbacks.set(name, fn)
    },
    off(name, fn) { assert.equal(callbacks.get(name), fn); callbacks.delete(name) },
  }
  const win = {
    ...events,
    getWindowProperties() {
      state.reads++
      if (state.failRead) throw Error('window temporarily unavailable')
      return { displayId: state.displayId, windowRect: rect }
    },
    getWindowStatus: () => state.mode,
    isInFreeWindowMode: () => state.free ?? false,
    getWindowLimits() {
      state.limitReads = (state.limitReads ?? 0) + 1
      if (!state.limits) throw Error('limits unavailable')
      return state.limits
    },
    async resize(width, height) { state.resized = [width, height] },
    setWindowDecorVisible(visible) {
      state.decorCalls = (state.decorCalls ?? 0) + 1
      if (state.denyDecor) throw Object.assign(Error('system decoration required'), { code: 801 })
      state.decorVisible = visible
    },
    isFocused: () => state.focused,
    isWindowShowing: () => shown,
    getWindowCornerRadius: () => 8,
    getWindowAvoidArea: type => state.areas?.[type] ?? ({
      leftRect: { width: 0 }, rightRect: { width: 0 }, topRect: { height: 0 }, bottomRect: { height: state.bottom },
    }),
  }
  const window = {
    WindowStatusType: status, getLastWindow: async () => win,
    AvoidAreaType: { TYPE_SYSTEM: 0, TYPE_CUTOUT: 1, TYPE_SYSTEM_GESTURE: 2, TYPE_KEYBOARD: 3, TYPE_NAVIGATION_INDICATOR: 4 },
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
    create(fn, haptics) {
      state.send = fn
      state.haptics = haptics
      return { onPageShow() {}, onPageHide() {}, onBackPress() { return state.dispatchBack() } }
    },
    back() { state.pops = (state.pops ?? 0) + 1; return true },
    release() {},
    update(buffer) {
      assert.equal(Object.prototype.toString.call(buffer), '[object ArrayBuffer]')
      const values = new Int32Array(buffer)
      assert.equal(values.length, 13)
      if (state.buffer) assert.equal(buffer, state.buffer)
      state.buffer = buffer
      snapshots.push(Array.from(values))
    },
    tilt: (...args) => samples.push(args), brand: color => colors.push(color),
  }
  const page = runInNewContext(program, {
    window, display, sensor, native, deviceInfo: { sdkApiVersion: api },
    canIUse: name => name === 'SystemCapability.Sensors.MiscDevice' && hasSensors,
    vibrator: {
      getVibratorInfoSync() {
        state.probes = (state.probes ?? 0) + 1
        if (motors === null) throw Error('unavailable')
        return Array(motors)
      },
    },
    ColorMetrics: { resourceColor: color => color }, $r: () => ({ alpha: 0 }),
  })
  page.getUIContext = () => ({ getHostContext: () => ({}) })
  state.dispatchBack = () => page.onUnhandledBack()
  page.aboutToAppear()
  page.onPageShow()
  return { page, callbacks, snapshots, state, samples, subscriptions, colors, rect, panel, status, sensor }
}

test('back completes through Compose once and never pops a hidden or detached page', async () => {
  const { page, state, callbacks } = harness()
  await nextTurn()
  state.dispatchBack = () => true
  assert.equal(page.onBackPress(), true)
  assert.equal(state.pops, undefined)
  state.dispatchBack = () => page.onUnhandledBack()
  assert.equal(page.onBackPress(), true)
  callbacks.get('windowVisibilityChange')(false)
  assert.equal(page.onBackPress(), false)
  assert.equal(page.onUnhandledBack(), false)
  callbacks.get('windowVisibilityChange')(true)
  page.onPageHide()
  assert.equal(page.onBackPress(), false)
  page.aboutToDisappear()
  assert.equal(page.onUnhandledBack(), false)
  assert.equal(state.pops, 1)
})

test('safe area takes the largest inset on each edge without adding the IME', async () => {
  const { state, callbacks, snapshots } = harness()
  await nextTurn()
  const rects = (left, top, right, bottom) => ({
    leftRect: { width: left }, topRect: { height: top }, rightRect: { width: right }, bottomRect: { height: bottom },
  })
  state.areas = [rects(0, 80, 0, 40), rects(32, 96, 12, 0), rects(64, 0, 64, 0),
    rects(0, 0, 0, 960), rects(0, 0, 0, 60)]
  callbacks.get('avoidAreaChange')({ type: 1 })
  await nextTurn()
  assert.deepEqual(snapshots.at(-1).slice(7, 11), [32, 96, 12, 60])
  state.areas[1] = rects(0, 0, 0, 0)
  callbacks.get('avoidAreaChange')({ type: 1 })
  await nextTurn()
  assert.deepEqual(snapshots.at(-1).slice(7, 11), [0, 80, 0, 60])
})

test('free windows read current pixel limits only for resize and restore decoration on detach', async () => {
  const { state, callbacks, page, status, snapshots } = harness()
  await nextTurn()
  state.send(6, 1024, 768)
  assert.equal(state.limitReads, undefined)
  state.mode = status.FLOATING
  state.free = true
  callbacks.get('freeWindowModeChange')(true)
  await nextTurn()
  assert.equal(state.decorVisible, false)
  assert.deepEqual(snapshots.at(-1).slice(4, 6), [1, 1])
  assert.equal(state.limitReads, undefined)
  state.limits = { maxWidth: 900, minHeight: 820 }
  state.send(6, 1024, 768)
  await nextTurn()
  assert.deepEqual(state.resized, [900, 820])
  state.limits = { minWidth: 1100, maxHeight: 600 }
  state.send(6, 1024, 768)
  await nextTurn()
  assert.deepEqual(state.resized, [1100, 600])
  state.limits = undefined
  state.send(6, 1024, 768)
  await nextTurn()
  assert.deepEqual(state.resized, [1024, 768])
  page.aboutToDisappear()
  assert.equal(state.decorVisible, true)
})

test('denied custom decoration waits for a mode change before retrying', async () => {
  const { state, callbacks, snapshots, status } = harness()
  await nextTurn()
  state.free = true
  state.mode = status.FLOATING
  state.denyDecor = true
  callbacks.get('windowStatusChange')()
  await nextTurn()
  for (let i = 0; i < 10; i++) {
    callbacks.get('windowSizeChange')()
    await Promise.resolve()
  }
  assert.equal(state.decorCalls, 1)
  assert.equal(snapshots.at(-1)[5], 0)
  state.denyDecor = false
  state.mode = status.MAXIMIZE
  callbacks.get('windowStatusChange')()
  await nextTurn()
  assert.equal(state.decorCalls, 2)
  assert.equal(snapshots.at(-1)[5], 1)
})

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
  callbacks.get('avoidAreaChange')({ type: 4 })
  await nextTurn()
  assert.equal(snapshots.length, 2)
  assert.equal(snapshots[1][1], 700)
  assert.equal(snapshots[0][1], 1080)
  assert.equal(snapshots[1][10], 42)
  assert.equal(snapshots[1][11], 0)
  callbacks.get('windowEvent')()
  page.aboutToDisappear()
  await nextTurn()
  assert.equal(callbacks.size, 0)
  assert.equal(state.reads, 3)
})

test('haptics skip known missing hardware and keep the platform fallback when unknown', () => {
  const missing = harness({ motors: 0 })
  missing.page.onPageHide()
  missing.page.onPageShow()
  assert.equal(missing.state.haptics, false)
  assert.equal(missing.state.probes, 1)
  const old = harness({ api: 17, motors: 0 })
  assert.equal(old.state.haptics, true)
  assert.equal(old.state.probes, undefined)
  assert.equal(harness({ hasSensors: false }).state.haptics, false)
  assert.equal(harness({ motors: 1 }).state.haptics, true)
  assert.equal(harness({ motors: null }).state.haptics, true)
})

test('IME, gesture and unrelated display events do not query window metrics', async () => {
  const { callbacks, snapshots, state } = harness()
  await nextTurn()
  for (let i = 0; i < 100; i++) {
    callbacks.get('avoidAreaChange')({ type: i % 2 ? 2 : 3 })
    callbacks.get('change')(9)
    await Promise.resolve()
  }
  assert.equal(state.reads, 1)
  state.bottom = 45
  callbacks.get('avoidAreaChange')({ type: 0 })
  await nextTurn()
  assert.equal(snapshots.at(-1)[10], 45)
  state.displayId = 9
  callbacks.get('displayIdChange')(9)
  await nextTurn()
  callbacks.get('change')(2)
  await nextTurn()
  assert.equal(state.reads, 3)
  callbacks.get('change')(9)
  await nextTurn()
  assert.equal(state.reads, 4)
})

test('missing native listeners keep conservative display and page fallbacks', async () => {
  const { state, callbacks, subscriptions, page } = harness({
    unavailable: ['displayIdChange', 'windowVisibilityChange'],
  })
  await nextTurn()
  callbacks.get('change')(9)
  await nextTurn()
  assert.equal(state.reads, 2)
  state.send(0, 1, 0)
  assert.equal(subscriptions.length, 1)
  page.onPageHide()
  assert.equal(state.stops, 1)
  page.aboutToDisappear()
  assert.equal(callbacks.size, 0)
})

test('a failed read during a display move does not block the next screen update', async () => {
  const { callbacks, state, rect, snapshots } = harness()
  await nextTurn()
  state.displayId = 9
  rect.width = 890
  state.failRead = true
  callbacks.get('displayIdChange')(9)
  await nextTurn()
  assert.equal(snapshots.length, 1)
  state.failRead = false
  callbacks.get('change')(9)
  await nextTurn()
  assert.equal(snapshots.at(-1)[1], 890)
  callbacks.get('change')(2)
  await nextTurn()
  assert.equal(state.reads, 3)
})

test('window visibility gates sampling and deduplication resets per subscription', async () => {
  const { page, state, callbacks, subscriptions, samples } = harness({ shown: false })
  await nextTurn()
  state.send(0, 1, 0)
  assert.equal(subscriptions.length, 0)
  const visibility = callbacks.get('windowVisibilityChange')
  visibility(true)
  const event = { x: 1, y: 2, z: 3 }
  for (let i = 0; i < 100; i++) subscriptions[0](event)
  assert.deepEqual(samples, [[-1, -2, -3]])
  event.z = 4
  subscriptions[0](event)
  visibility(false)
  subscriptions[0]({ x: 9, y: 9, z: 9 })
  visibility(true)
  subscriptions[1](event)
  page.aboutToDisappear()
  visibility(true)
  assert.equal(subscriptions.length, 2)
  assert.equal(state.stops, 2)
  assert.equal(callbacks.size, 0)
  assert.deepEqual(samples, [[-1, -2, -3], [-1, -2, -4], [0, 0, 0], [-1, -2, -4], [0, 0, 0]])
})

test('a display corner is restored only after full-screen bounds and mode both return', async () => {
  const { state, callbacks, snapshots, rect, status } = harness()
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 36)
  rect.width = 540
  callbacks.get('windowSizeChange')()
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 0)
  state.mode = status.MAXIMIZE
  rect.width = 1080
  callbacks.get('windowStatusChange')()
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 0)
  state.mode = status.FULL_SCREEN
  rect.left = 1
  callbacks.get('windowStatusChange')()
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 0)
  rect.left = 0
  callbacks.get('windowSizeChange')()
  await nextTurn()
  assert.equal(snapshots.at(-1)[11], 36)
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
