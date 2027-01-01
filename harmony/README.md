# Miuix for OpenHarmony and HarmonyOS NEXT

[中文](README.zh-CN.md) · [Verification and remaining work](PORTING.md) · [Third-party notices](NOTICE.md)

The repository root retains the upstream Android, iOS, macOS, JVM, JS and WasmJS build.
Run the commands below **inside harmony**. This is an independent Gradle build with
ten library projects and a gallery. It uses the same Miuix packages as upstream.

| Build | Kotlin | Compose | Other inputs |
| --- | --- | --- | --- |
| Upstream 7065441b | 2.5.0 | 1.13.0 | Gradle 9.9.4, AGP 9.5.3 |
| Harmony | 2.4.21-0.1.0 | 1.12.0-0.1.0 | Gradle 9.6.1, Skiko 0.150.1-0.1.0, JDK 21 |
| Gallery host | OHOS ARM64 or x64 | @cpf-kmp-cmp/compose 1.12.0-0.1.0 | HarmonyOS API 17 minimum, newer window APIs guarded |

## Build and verify

Use JDK 21, Python 3.10+ and the matching CPF Kotlin/Native distribution.
Set `CPF_KOTLIN_NATIVE_HOME` to the unpacked directory containing `bin/konanc`.
For HAPs, install DevEco Studio or the compatible command-line tools. Put
`node`, `ohpm`, `hvigorw` and optionally `hdc` on PATH. Set `DEVECO_SDK_HOME`
and `HOS_SDK_HOME` to the SDK directory containing `default`. The build needs
access to the [CPF repository](https://maven.eazytec-cloud.com/nexus/repository/maven-public/),
Maven Central and OHPM. No other checkout is needed.

Use Node 24 for `node --test tests/host.test.mjs` before putting the SDK's Node
on PATH. These tests exercise the ArkTS callbacks with simulated window and sensor
events. Building the HAP separately checks the ArkUI layout and SDK bindings.

```bash
python3 -m unittest discover -s tests -v
./gradlew -Pkotlin.native.home="$CPF_KOTLIN_NATIVE_HOME" \
  compileKotlinOhosArm64 compileKotlinOhosX64 \
  compileTestKotlinOhosArm64 compileTestKotlinOhosX64 publishToMavenLocal
python3 tools/check_publications.py
./gradlew -p consumer -Pkotlin.native.home="$CPF_KOTLIN_NATIVE_HOME" compileKotlinOhosArm64 compileKotlinOhosX64
./gradlew -p tests jvmTest
python3 tools/hap.py arm64-v8a
python3 tools/hap.py x86_64
python3 tools/hap.py x86_64 --tests
hdc list targets
python3 tools/device_tests.py --device <emulator-id>
```

PowerShell users can follow the [Windows commands](README.zh-CN.md).
Run the builds sequentially. The instrumented variant uses the same Gradle link output
as the gallery and a separate bundle ID ending in `.tests`. It runs the actual Kotlin/Native
suites under ArkUI with the main dispatcher installed. The verifier installs only
that test bundle on the specified target, reads its PID's log, and rejects a failing,
incomplete or ignored suite. Use a development emulator accepting unsigned HAPs.
On a tall emulator where the gallery heading and window size fit on the same screen,
add `--check-gallery` to verify the rendered size after launch. This requires
`uitest dumpLayout -b` and reads only the test bundle's layout.
Only the test HAP logs `MiuixGC` on a window update or back fallback when a new
collection is available. Each sample reports the epoch, live Kotlin heap bytes
(`-1` if unavailable), combined pause time in nanoseconds and stable reference count.
It does not force GC. Intermediate collections may be missed. For process memory,
measure PSS separately with `hidumper --mem <pid>`.
A standalone test executable may link successfully but fail to load the Ark runtime in a shell.

The unsigned HAPs, Maven ZIP and SHA-256 files appear in `build/artifacts`.
The packaging tool validates the manifest, ArkTS bytecode, ABI of three shared
libraries, license resources and ZIP CRC. It stages the host under
`example/build/host`. Edit the template under `example/host`, not the generated copy.
Each HAP link uses a single-use Gradle daemon and a private temporary directory
under `build/`. The tool removes that directory on success or failure, including
any static libraries unpacked by Kotlin/Native.

For profiling, run `python3 tools/hap.py x86_64 --release` or substitute `arm64-v8a`.
This builds an unsigned optimized gallery with separate staging and output paths.
Only debug builds support `--tests`. To compare **Glass and blur** on and off,
record one back drag per text HiTrace file using the `graphic` category. Pass the gallery
PID and trace to `python3 tools/frame_stats.py --pid <pid> drag.trace`. This measures
app buffer submissions during the drag. Displayed FPS and device power require separate
measurements. See the [capture procedure](README.zh-CN.md#比较玻璃与模糊的开销).

## Renderer and motion sampling

Skia remains the default. In a subtree with large, equally blurred axes, you can
provide `LocalBackdropMotion` from `top.yukonga.miuix.kmp.blur` for the duration
of a drag and its settling animation. The [gallery](example/src/ohosMain/kotlin/Showcase.kt)
uses `LocalNavTransitionScope.current.isRunning` inside its home entry.
The signal changes the sampling level, never the requested radius. It defaults to
false. The regular scale returns at rest. Leave it off for pixel-critical surfaces.

Run the optional Fusion checks from `harmony`.

```sh
python3 tools/hap.py x86_64 --fusion
python3 tools/hap.py x86_64 --fusion --tests
python3 tools/device_tests.py --device <emulator-id> --fusion --check-gallery
```

The current Fusion overlay lacks the native SkSL compiler used by Miuix. This
configuration reports `isRuntimeShaderSupported() == false` and disables the
gallery's glass and blur switch. Custom shader callers must check the capability.
The Fusion files have a `-fusion` suffix and share the corresponding Skia bundle
IDs. Installing one replaces that variant on the device. For a separate app,
build the libraries and host together with `-PrendererBackend=fusion-renderer`
and an isolated artifact repository. The normal Maven ZIP targets Skia.

## Consume the libraries

Use a CPF KMP build with OHOS targets and the same repositories as
[consumer/settings.gradle.kts](consumer/settings.gradle.kts). The sample resolves
the fork's group exclusively from Maven Local. After local publication, add only
the modules you use to your OHOS source set.

```kotlin
val release = "0.9.5-ohos.1-SNAPSHOT"
implementation("io.github.jimmywang0417:miuix-ui:$release")
implementation("io.github.jimmywang0417:miuix-nav:$release")
implementation("io.github.jimmywang0417:miuix-glass:$release")
```

The fork coordinates contain OHOS variants only. Keep upstream coordinates
in the upstream build. Avoid combining both Miuix implementations in a single
target. The ZIP can also be extracted as an isolated file-based Maven repository.
GitHub Packages is opt-in through `enableGitHubPackages`. No remote publishing
or signing task runs in the workflow.

## Host integration

- Initialize the main dispatcher before creating Compose. Use one
  `HarmonyBackDispatcher` for the window and give Compose the first chance to
  consume back. The host sends one completion through the fallback. Interactive
  Miuix swipes support progress. This host receives only system back completion.
  Dispose the dispatcher with its owner. Active gestures are cancelled once and
  events arriving after disposal are ignored.
- Provide `LocalHarmonyBrand` and `LocalSystemCornerRadiusPx` from the theme and
  the window's own display. Only use display corners for a window spanning that
  display. Floating windows use their own radius for controls. Also provide
  `LocalNavSystemCornerRadiusPx` from `window.info.navigationCornerRadiusPx`
  so navigation returns zero in floating, maximized and split windows. Without this
  provider, navigation continues to use the host's original radius. The host merges window events
  in the same turn and sends only changed snapshots after the initial one.
- `LocalDeviceGravity` accepts an existing `State<GravitySample?>` or one
  `HarmonyGravitySource` per host. Its callback tells the host when the first
  `rememberDeviceTilt` reader arrives or the last leaves. The gallery uses
  command 0 for this signal. Subscribe only while requested, focused and visible
  at both the page and window level. Filter identical samples within a subscription.
  Send `update(null)` on suspension. Missing sensors keep the light neutral.
- The gallery declares `ohos.permission.VIBRATE` for CPF's existing haptic feedback.
  It checks the system capability and, on API 19+, the vibrator list once per
  controller. A device with no motor gets silent feedback. If detection fails,
  Compose retains its default handler. The libraries request no permission.
- `miuix-window` exposes `HarmonyWindowState` and `MiuixWindowController`.
  Copy `ohosMain/ets/MiuixWindow.ets` from the source JAR into the host. Follow
  [Index.ets](example/host/entry/src/main/ets/pages/Index.ets),
  [entry.cpp](example/host/entry/src/main/cpp/entry.cpp) and
  [Host.kt](example/src/ohosMain/kotlin/Host.kt) for the UI-thread bridge.
  Keep the three files and the TypeScript declarations in sync. The sample sends
  a reusable 52-byte `ArrayBuffer` with 13 signed 32-bit fields. Native code copies
  it synchronously into per-host storage. The window adapter still publishes `number[]`.
  It checks current pixel limits before resizing. In immersive mode, merge the
  host safe area with system bars and cutouts by edge. Consume scaffold padding
  before applying IME padding to editable content.
  Attach and detach with the page. Use the reported capabilities before showing
  commands. Requests are asynchronous, and system policy decides the outcome.
  The gallery binds one singleton Ability. Multiple windows require separate
  per-window bridge contexts.
- The gallery records the overlay list only from opening a glass dialog or sheet
  through the end of its exit animation. Keep capture alive through
  `onDismissFinished` and ignore callbacks for previous instances.
  For devices with slow rendering, disable the gallery's glass and blur switch.
  Keep a regular opaque surface when disabling an effect in your own component.

## Synchronize upstream

Fetch `upstream`, create a review branch from the downstream `main`, and inspect
`git diff HEAD...upstream/main -- 'miuix-*' example/shared gradle` from the root.
Apply the reviewed upstream changes on that branch. Never refresh hashes blindly.
The catalog version checks and [patches.json](patches.json) protect the files
changed by [adapt.py](tools/adapt.py). Review each changed path, update its rule,
and recompute SHA-256 from UTF-8 source with LF endings. Run the checks above
and the upstream regression commands in [PORTING.md](PORTING.md) before merging.

## GitHub Actions

[PR Gate](../.github/workflows/pr-gate.yml) routes pushes and pull requests by path.
It always reports `gate`, including on documentation-only PRs. Shared source, workflow
and unknown changes run all checks. Use the `ci/full` label or start PR Gate manually
to force a full run. Manual runs can disable the remote caches with `no_cache`.

[Matrix CI](../.github/workflows/matrix-ci.yml) covers Spotless, Android test assembly
and the unsigned example, Linux desktop tests, Windows compilation, JS and Wasm browser
tests, macOS native tests and iOS simulator test linking. The
[HarmonyOS workflow](../.github/workflows/harmonyos.yml) builds both ABIs, runs Python
and JVM tests and verifies an external consumer against the extracted Maven ZIP.
Both workflows can also be run separately. Get the unsigned examples, x64 native test
HAP, local Maven repository, SHA-256 files and reports from the run's **Artifacts** for
seven days. Run the native suite separately on a device. Downstream CI never signs or
publishes releases. Review the [archived upstream workflows](../.github/upstream-workflows)
when syncing upstream. Keep release credentials and deployment steps out of pull requests.

When using a licensed original SDK ZIP, configure `HARMONY_TOOLS_URL` with the
matching digest in [linux.sh](tools/linux.sh). Without that variable, the workflow
uses the pinned public split archive. Review distribution terms for your environment.
