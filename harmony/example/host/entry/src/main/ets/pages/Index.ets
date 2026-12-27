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
  private observing: boolean = false
  private alive: boolean = false
  private accent?: ResourceColor

  onWillApplyTheme(theme: Theme): void {
    this.accent = theme.colors.brand
    this.applyAccent()
  }

  private applyAccent(): void {
    if (!this.alive || !this.controller) return
    try {
      const value = ColorMetrics.resourceColor(this.accent ?? $r('sys.color.brand'))
      native.brand(value.alpha > 0 ? value.red * 65536 + value.green * 256 + value.blue : -1)
    } catch (_) { native.brand(-1) }
  }
  private gravity = (event: sensor.GravityResponse): void => {
    if (this.observing) native.tilt(-event.x, -event.y, -event.z)
  }

  aboutToAppear(): void {
    this.alive = true
    this.controller = native.create((command: number, x: number, y: number) => {
      this.host?.request(command, x, y)
    })
    const context = this.getUIContext().getHostContext() as common.UIAbilityContext
    window.getLastWindow(context).then((main: window.Window) => {
      if (!this.alive) return
      this.host = new MiuixWindow(main, context, native.update)
      this.host.attach()
    }).catch((e: Error) => console.warn('Using system window', e))
  }

  onPageShow(): void {
    this.controller?.onPageShow()
    this.applyAccent()
    if (this.observing) return
    try {
      sensor.on(sensor.SensorId.GRAVITY, this.gravity, { interval: 50000000 })
      this.observing = true
    } catch (e) { console.info('Gravity unavailable', e) }
  }

  private stopSensor(): void {
    if (!this.observing) return
    this.observing = false
    try { sensor.off(sensor.SensorId.GRAVITY, this.gravity) } catch (e) { console.warn('Sensor teardown', e) }
    native.tilt(0, 0, 0)
  }

  onPageHide(): void {
    this.stopSensor()
    this.controller?.onPageHide()
  }

  aboutToDisappear(): void {
    this.alive = false
    this.stopSensor()
    this.host?.detach()
    this.host = undefined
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
