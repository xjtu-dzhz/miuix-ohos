import { common } from '@kit.AbilityKit'
import { deviceInfo } from '@kit.BasicServicesKit'
import { ColorMetrics, Theme, window } from '@kit.ArkUI'
import { sensor, vibrator } from '@kit.SensorServiceKit'
import { Compose, ArkUIViewController } from '@cpf-kmp-cmp/compose'
import * as native from 'libentry.so'
import { MiuixWindow } from '../MiuixWindow'

// Check once per controller. Leave preset selection and playback to Compose.
function hasVibrator(): boolean {
  if (!canIUse('SystemCapability.Sensors.MiscDevice')) return false
  if (deviceInfo.sdkApiVersion >= 19) {
    try { return vibrator.getVibratorInfoSync().length > 0 } catch (_) { /* Unknown hardware. */ }
  }
  return true
}

@Entry
@Component
struct Index {
  private controller?: ArkUIViewController
  private host?: MiuixWindow
  private readonly windowValues: Int32Array = new Int32Array(13)
  private stopWatchingVisibility?: () => void
  private gravity?: (event: sensor.GravityResponse) => void
  private wantsTilt: boolean = false
  private visible: boolean = false
  private windowVisible: boolean = true
  private focused: boolean = true
  private alive: boolean = false
  private accent?: ResourceColor
  private sentAccent?: number

  onWillApplyTheme(theme: Theme): void {
    this.accent = theme.colors.brand
    this.applyAccent()
  }

  private applyAccent(): void {
    if (!this.alive || !this.controller) return
    let rgb = -1
    try {
      const value = ColorMetrics.resourceColor(this.accent ?? $r('sys.color.brand'))
      if (value.alpha > 0) rgb = value.red * 65536 + value.green * 256 + value.blue
    } catch (_) { /* Keep the default Miuix palette. */ }
    if (this.sentAccent === rgb) return
    this.sentAccent = rgb
    native.brand(rgb)
  }

  aboutToAppear(): void {
    this.alive = true
    this.controller = native.create((command: number, x: number, y: number) => {
      if (!this.alive) return
      if (command === 0) {
        this.wantsTilt = x !== 0
        this.syncSensor()
        return
      }
      this.host?.request(command, x, y)
    }, hasVibrator())
    const controller = this.controller
    const context = this.getUIContext().getHostContext() as common.UIAbilityContext
    window.getLastWindow(context).then((main: window.Window) => {
      if (!this.alive || controller !== this.controller) return
      const visibility = (shown: boolean): void => {
        if (!this.alive || controller !== this.controller || shown === this.windowVisible) return
        this.windowVisible = shown
        this.syncSensor()
      }
      try {
        main.on('windowVisibilityChange', visibility)
        this.stopWatchingVisibility = () => main.off('windowVisibilityChange', visibility)
        visibility(main.isWindowShowing())
      } catch (_) { /* Page visibility and window focus remain available. */ }
      this.host = new MiuixWindow(main, context, (snapshot: number[]) => {
        const focused = snapshot[3] !== 0
        if (this.focused !== focused) {
          this.focused = focused
          this.syncSensor()
        }
        // Consumed synchronously. Reuse one view for all updates to this window.
        this.windowValues.set(snapshot)
        native.update(this.windowValues.buffer)
      })
      this.host.attach()
    }).catch((e: Error) => console.warn('Using system window', e))
  }

  onPageShow(): void {
    this.visible = true
    this.controller?.onPageShow()
    this.applyAccent()
    this.syncSensor()
  }

  private syncSensor(): void {
    if (!this.alive || !this.visible || !this.windowVisible || !this.focused || !this.wantsTilt) {
      this.stopSensor()
      return
    }
    if (this.gravity) return
    // The SDK can reuse its event object. Keep only values, scoped to this subscription.
    let lastX = Number.NaN
    let lastY = Number.NaN
    let lastZ = Number.NaN
    const listener = (event: sensor.GravityResponse): void => {
      if (this.gravity !== listener) return
      if (event.x === lastX && event.y === lastY && event.z === lastZ) return
      lastX = event.x
      lastY = event.y
      lastZ = event.z
      native.tilt(-lastX, -lastY, -lastZ)
    }
    try {
      sensor.on(sensor.SensorId.GRAVITY, listener, { interval: 50000000 })
      this.gravity = listener
    } catch (e) { console.info('Gravity unavailable', e) }
  }

  private stopSensor(): void {
    const listener = this.gravity
    if (!listener) return
    this.gravity = undefined
    try { sensor.off(sensor.SensorId.GRAVITY, listener) } catch (e) { console.warn('Sensor teardown', e) }
    native.tilt(0, 0, 0)
  }

  onPageHide(): void {
    this.visible = false
    this.stopSensor()
    this.controller?.onPageHide()
  }

  aboutToDisappear(): void {
    this.alive = false
    this.visible = false
    this.wantsTilt = false
    this.windowVisible = true
    this.focused = true
    this.sentAccent = undefined
    this.stopSensor()
    try { this.stopWatchingVisibility?.() } catch (e) { console.warn('Window visibility teardown', e) }
    this.stopWatchingVisibility = undefined
    this.host?.detach()
    this.host = undefined
    this.controller = undefined
    native.release()
  }

  onBackPress(): boolean {
    // The host receives completion only. Miuix owns interactive in-app swipes.
    if (!this.alive || !this.visible || !this.windowVisible) return false
    return this.controller?.onBackPress() ?? false
  }

  private onUnhandledBack(): boolean {
    return this.alive && this.visible && this.windowVisible && native.back()
  }

  build() {
    Stack() {
      if (this.controller) {
        Compose({ controller: this.controller, libraryName: 'entry', onBackPressed: () => this.onUnhandledBack() })
      }
    }.width('100%').height('100%')
  }
}
