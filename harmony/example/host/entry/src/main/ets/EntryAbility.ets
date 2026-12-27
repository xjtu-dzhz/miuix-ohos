import { ConfigurationConstant, UIAbility } from '@kit.AbilityKit'
import { window } from '@kit.ArkUI'

export default class EntryAbility extends UIAbility {
  async onWindowStageCreate(stage: window.WindowStage): Promise<void> {
    try {
      this.context.getApplicationContext().setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET)
    } catch (e) { console.warn('Cannot follow the system theme', e) }
    try {
      await stage.loadContent('pages/Index')
    } catch (e) { console.error('Failed to load Miuix Gallery', e) }
  }
}
