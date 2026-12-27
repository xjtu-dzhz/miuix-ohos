// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import { common } from '@kit.AbilityKit'
import { display, window } from '@kit.ArkUI'
import { deviceInfo } from '@kit.BasicServicesKit'
import { BusinessError } from '@kit.BasicServicesKit'

/** Attach after loadContent. Every listener belongs to this window and is removed by detach. */
export class MiuixWindow {
  private win: window.Window
  private context: common.UIAbilityContext
  private publish: (snapshot: number[]) => void
  private active: boolean = false
  private custom: boolean = false
  private decorRejected: boolean = false
  private free: boolean = false
  private immersive: boolean = false
  private unavailable: number = 0
  private pending: boolean = false
  private lastSnapshot: number[] = []
  private revision: number = 0
  private scheduled: boolean = false
  private tracksDisplay: boolean = false
  private displayId?: number
  private mode: window.WindowStatusType = window.WindowStatusType.UNDEFINED

  constructor(win: window.Window, context: common.UIAbilityContext, publish: (snapshot: number[]) => void) {
    this.win = win
    this.context = context
    this.publish = publish
  }

  // Window size, insets and mode may all change in the same callback turn.
  private changed = (): void => {
    if (!this.active || this.scheduled) return
    this.scheduled = true
    const revision = this.revision
    Promise.resolve().then(() => {
      if (revision !== this.revision) return
      this.scheduled = false
      this.update()
    })
  }
  private modeChanged = (): void => {
    this.unavailable = 0
    this.decorRejected = false
    this.changed()
  }
  private displayChanged = (id: number): void => {
    // Without a reliable move notification the last display ID may be stale.
    if (this.tracksDisplay && this.displayId !== undefined && id !== this.displayId) return
    this.changed()
  }
  private insetsChanged = (event: window.AvoidAreaOptions): void => {
    // Compose handles the IME. Only the system, cutout and navigation areas feed this snapshot.
    if (event.type === window.AvoidAreaType.TYPE_KEYBOARD ||
      event.type === window.AvoidAreaType.TYPE_SYSTEM_GESTURE) return
    this.changed()
  }

  attach(): void {
    if (this.active) return
    this.active = true
    this.decorRejected = false
    this.listen(true)
    this.update()
  }

  detach(): void {
    if (!this.active) return
    this.active = false
    this.revision++
    this.scheduled = false
    this.lastSnapshot = []
    this.listen(false)
    if (this.custom) this.caption(false)
  }

  private listen(add: boolean): void {
    const w = this.win
    try {
      if (add) w.on('windowSizeChange', this.changed)
      else w.off('windowSizeChange', this.changed)
    } catch (e) { console.warn('Window size events unavailable', e) }
    try {
      if (add) w.on('windowEvent', this.changed)
      else w.off('windowEvent', this.changed)
    } catch (e) { console.warn('Focus events unavailable', e) }
    try {
      if (add) w.on('windowStatusChange', this.modeChanged)
      else w.off('windowStatusChange', this.modeChanged)
    } catch (e) { console.warn('Status events unavailable', e) }
    try {
      if (add) w.on('avoidAreaChange', this.insetsChanged)
      else w.off('avoidAreaChange', this.insetsChanged)
    } catch (e) { console.warn('Insets unavailable', e) }
    this.tracksDisplay = false
    try {
      if (add) w.on('displayIdChange', this.changed)
      else w.off('displayIdChange', this.changed)
      this.tracksDisplay = add
    } catch (e) { console.warn('Display switch events unavailable', e) }
    try {
      if (add) display.on('change', this.displayChanged)
      else display.off('change', this.displayChanged)
    } catch (e) { console.warn('Display metrics unavailable', e) }
    if (deviceInfo.sdkApiVersion >= 22) {
      try {
        if (add) w.on('freeWindowModeChange', this.modeChanged)
        else w.off('freeWindowModeChange', this.modeChanged)
      } catch (e) { console.warn('Free window events unavailable', e) }
    }
  }

  private caption(enabled: boolean): void {
    if (enabled === this.custom || (enabled && this.decorRejected)) return
    try {
      this.win.setWindowDecorVisible(!enabled)
      this.custom = enabled
    } catch (e) {
      // A denied title-bar request must not be retried on every drag/size event.
      const error = e as BusinessError
      if (enabled && (error.code === 801 || error.code === 1300004 || error.code === 201)) {
        this.decorRejected = true
      }
      console.warn('Using system decoration', e)
    }
  }

  private boundedSize(value: number, minimum?: number, maximum?: number): number {
    const lower = minimum !== undefined && minimum > 0 ? minimum : 1
    const size = Math.max(value, lower)
    return maximum !== undefined && maximum >= lower ? Math.min(size, maximum) : size
  }

  private async resize(width: number, height: number): Promise<void> {
    // Limits are pixels and can change with the display. Read only on an explicit request.
    let limits: window.WindowLimits = {}
    try { limits = this.win.getWindowLimits() } catch (_) { /* Let the window manager validate. */ }
    await this.win.resize(this.boundedSize(width, limits.minWidth, limits.maxWidth),
      this.boundedSize(height, limits.minHeight, limits.maxHeight))
  }

  private update(): void {
    if (!this.active) return
    const w = this.win
    let properties: window.WindowProperties
    try {
      properties = w.getWindowProperties()
    } catch (_) {
      // A move may be in progress. Allow the next display event to retry.
      this.displayId = undefined
      return
    }
    this.displayId = properties.displayId
    const rect = properties.windowRect
    try { this.mode = w.getWindowStatus() } catch (_) { this.mode = window.WindowStatusType.UNDEFINED }
    const floating = this.mode === window.WindowStatusType.FLOATING
    const maximized = this.mode === window.WindowStatusType.MAXIMIZE
    let freeMode = deviceInfo.deviceType === '2in1' || deviceInfo.deviceType === 'pc' ||
      (deviceInfo.deviceType === 'tablet' && (floating || maximized))
    if (deviceInfo.sdkApiVersion >= 22) {
      try { freeMode = w.isInFreeWindowMode() } catch (_) { /* Keep the mode-based estimate. */ }
    }
    this.free = freeMode && (floating || maximized || this.immersive)
    this.caption(this.free && !this.immersive && this.unavailable === 0)
    let focused = false
    try { focused = w.isFocused() } catch (_) { /* Leave inactive. */ }
    let radius = 0
    try {
      const screen = properties.displayId === undefined
        ? display.getDefaultDisplaySync() : display.getDisplayByIdSync(properties.displayId)
      if (floating) radius = w.getWindowCornerRadius() * screen.densityPixels
      else if (this.mode === window.WindowStatusType.FULL_SCREEN && deviceInfo.sdkApiVersion >= 23 &&
        rect.left === 0 && rect.top === 0 && rect.width === screen.width && rect.height === screen.height) {
        screen.getRoundedCorner().forEach(corner => {
          if (Number.isFinite(corner.radius)) radius = Math.max(radius, corner.radius)
        })
      }
    } catch (_) { /* Older displays and square windows use zero. */ }
    if (!Number.isFinite(radius) || radius < 0 || radius > Math.min(rect.width, rect.height) / 2) radius = 0
    let left = 0
    let right = 0
    let top = 0
    let bottom = 0
    const types = [window.AvoidAreaType.TYPE_SYSTEM, window.AvoidAreaType.TYPE_CUTOUT,
      window.AvoidAreaType.TYPE_NAVIGATION_INDICATOR]
    for (let type of types) {
      try {
        const area = w.getWindowAvoidArea(type)
        left = Math.max(left, area.leftRect.width)
        right = Math.max(right, area.rightRect.width)
        top = Math.max(top, area.topRect.height)
        bottom = Math.max(bottom, area.bottomRect.height)
      } catch (_) { /* Keep the other available insets. */ }
    }
    const snapshot: number[] = [this.mode, rect.width, rect.height, Number(focused), Number(this.free),
      Number(this.custom), Number(this.immersive), left, top, right, bottom, Math.round(radius), this.unavailable]
    if (snapshot.every((value: number, index: number) => value === this.lastSnapshot[index])) return
    this.lastSnapshot = snapshot
    this.publish(snapshot.slice())
  }

  async request(code: number, first: number, second: number): Promise<void> {
    if (!this.active || this.pending || (!this.free && code !== 7 && code !== 8)) return
    this.pending = true
    const w = this.win
    try {
      switch (code) {
        case 1: await w.startMoving(); break
        case 2: await w.minimize(); break
        case 3: await w.maximize(window.MaximizePresentation.EXIT_IMMERSIVE); break
        case 4: await w.recover(); break
        case 5: await this.context.terminateSelf(); break
        case 6: await this.resize(first, second); break
        case 7:
        case 8:
          const enter = code === 7
          if (this.free) {
            if (enter) await w.maximize(window.MaximizePresentation.ENTER_IMMERSIVE)
            else await w.recover()
          } else {
            await w.setWindowLayoutFullScreen(enter)
            try {
              await w.setWindowSystemBarEnable(enter ? [] : ['status', 'navigation'])
            } catch (e) {
              await w.setWindowLayoutFullScreen(!enter)
              const error = e as BusinessError
              if (error.code === 801 || error.code === 201) this.unavailable |= 1 << code
              console.warn('Cannot change system bars', error.code)
              return
            }
          }
          this.immersive = enter
          break
        case 9: await w.setWindowCornerRadius(first); break
        default: return
      }
    } catch (e) {
      const error = e as BusinessError
      if (error.code === 801 || error.code === 201) this.unavailable |= 1 << code
      console.warn('Window command rejected', code, error.code)
    } finally {
      this.pending = false
      if (this.active) this.update()
    }
  }
}
