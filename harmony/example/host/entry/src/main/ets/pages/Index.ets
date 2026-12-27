import { common } from '@kit.AbilityKit'
import { ColorMetrics, Theme, window } from '@kit.ArkUI'
import { sensor } from '@kit.SensorServiceKit'
import { Compose, ArkUIViewController } from '@cpf-kmp-cmp/compose'
import * as native from 'libentry.so'
import { MiuixWindow } from '../MiuixWindow'

@Entry
@Component
struct Index {
  private controller?: ArkUIViewController
  private host?: MiuixWindow
  private gravity?: (event: sensor.GravityResponse) => void
  private wantsTilt: boolean = false
  private visible: boolean = false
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
    })
    const controller = this.controller
    const context = this.getUIContext().getHostContext() as common.UIAbilityContext
    window.getLastWindow(context).then((main: window.Window) => {
      if (!this.alive || controller !== this.controller) return
      this.host = new MiuixWindow(main, context, (snapshot: number[]) => {
        const focused = snapshot[3] !== 0
        if (this.focused !== focused) {
          this.focused = focused
          this.syncSensor()
        }
        native.update(snapshot)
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
    if (!this.alive || !this.visible || !this.focused || !this.wantsTilt) {
      this.stopSensor()
      return
    }
    if (this.gravity) return
    const listener = (event: sensor.GravityResponse): void => {
      if (this.gravity === listener) native.tilt(-event.x, -event.y, -event.z)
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
    this.focused = true
    this.sentAccent = undefined
    this.stopSensor()
    this.host?.detach()
    this.host = undefined
    this.controller = undefined
    native.release()
  }

  onBackPress(): boolean {
    // Compose forwards an unconsumed event to the sole fallback below.
    return this.controller?.onBackPress() ?? false
  }

  build() {
    Stack() {
      if (this.controller) {
        Compose({ controller: this.controller, libraryName: 'entry', onBackPressed: () => native.back() })
      }
    }.width('100%').height('100%')
  }
}
