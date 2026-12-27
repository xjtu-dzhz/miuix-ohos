import { ArkUIViewController } from '@cpf-kmp-cmp/compose/src/main/cpp/types/libcompose_arkui_utils'

export const create: (command: (action: number, x: number, y: number) => void, haptics: boolean) => ArkUIViewController
export const update: (snapshot: ArrayBuffer) => void
export const brand: (rgb: number) => void
export const tilt: (x: number, y: number, z: number) => void
export const back: () => boolean
export const release: () => void
