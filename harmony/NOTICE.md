# Third-party notices for the HarmonyOS build

Miuix is Copyright compose-miuix-ui contributors, Apache License 2.0. Original
headers remain in the shared sources. The HarmonyOS build, adapters and example
use the same [license](../LICENSE). The files selected in patches.json are
modified by tools/adapt.py only in the generated trees.

| Component | Terms and provenance |
| --- | --- |
| MaterialKolor material-color-utilities 6.1.0 | [MIT, Jordon de Hoog](licenses/MaterialKolor.txt), including Google's Material Color Utilities under Apache-2.0. The build transforms annotated value classes and JVM annotations. The pinned source archive supplies both licenses. |
| Kotlin, Kotlin/Native, kotlinx.coroutines, kotlinx.serialization | JetBrains and contributors, Apache-2.0. The CPF build uses the OHOS variants. |
| Compose Multiplatform, AndroidX Lifecycle and NavigationEvent | JetBrains, Android Open Source Project and contributors, Apache-2.0. |
| CPF-KMP-CMP Compose HAR 1.12.0-0.1.0 and Skiko 0.150.1-0.1.0 | Apache-2.0. The HAR contains the ArkUI integration and native Skiko bridge. |
| Skia | [BSD-3-Clause, Google](licenses/Skia.txt). |
| libc++ runtime | LLVM project, Apache-2.0 with [LLVM exceptions](licenses/LLVM-Exceptions.txt). |
| Gradle wrapper | Gradle Inc. and contributors, Apache-2.0. Build tool only. |

The SDK, compiler, OHPM and Hvigor remain external build inputs subject to
their own distribution terms. No SDK binaries or signing material are
vendored. Recheck notices for transitive native dependencies and the SDK
distribution terms before shipping a signed application.

The GPL-3.0 dzhz repository was consulted for compatibility history. Its
application and build scripts are not distributed with this port.
