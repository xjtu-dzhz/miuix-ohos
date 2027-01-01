// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package sample

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import component.*
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.LocalBackdropMotion
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.material.GlassCapsule
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavController
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.window.MiuixWindowController
import top.yukonga.miuix.kmp.window.WindowAction

@Serializable
private sealed interface Page : NavKey {
    @Serializable data object Home : Page
    @Serializable data object Controls : Page
    @Serializable data object Overlays : Page
}

@Composable
internal fun Showcase(window: MiuixWindowController) {
    val systemDark = isSystemInDarkTheme()
    var dark by rememberSaveable(systemDark) { mutableStateOf(systemDark) }
    var seed by rememberSaveable { mutableIntStateOf(0) }
    val canShade = isRuntimeShaderSupported()
    var wantsEffects by rememberSaveable { mutableStateOf(true) }
    val effects = canShade && wantsEffects
    val theme = remember(dark, seed) {
        ThemeController(
            colorSchemeMode = if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
            keyColor = listOf(null, Color(0xff00886b), Color(0xffb44b29))[seed],
        )
    }
    val nav = rememberNavController<Page>(Page.Home)
    MiuixTheme(controller = theme) {
        val swipe = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
            NavSwipeDirection.RightToLeft
        } else {
            NavSwipeDirection.LeftToRight
        }
        // Merge the host's edge-to-edge cutout and indicator with Compose by edge.
        // CPF already supplies animated IME insets to the editable lists below.
        val area by remember(window) { derivedStateOf { window.info.run { if (immersive) safeArea else null } } }
        val system = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val insets = area?.let { system.union(WindowInsets(it.left, it.top, it.right, it.bottom)) } ?: system
        val surface = MiuixTheme.colorScheme.surface
        val displayEffects = NavDisplayEffects.Default
        val slide = remember(surface, displayEffects) { showcaseSlide(Page.Home, surface, displayEffects) }
        Scaffold(contentWindowInsets = insets, containerColor = surface) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                if (window.info.customCaption) Caption(window)
                NavDisplay(navController = nav, modifier = Modifier.fillMaxSize(), effects = displayEffects) {
                    entry<Page.Home> {
                        LazyColumn(
                            Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 18.dp),
                        ) {
                            item { Text("Miuix  /  HarmonyOS", style = MiuixTheme.textStyles.title1) }
                            item {
                                CompositionLocalProvider(LocalBackdropMotion provides LocalNavTransitionScope.current.isRunning) {
                                    Materials(effects)
                                }
                            }
                            item { SwitchPreference(title = "Dark mode", checked = dark, onCheckedChange = { dark = it }) }
                            item {
                                SwitchPreference(
                                    title = "Glass and blur",
                                    checked = effects,
                                    enabled = canShade,
                                    onCheckedChange = { wantsEffects = it },
                                )
                            }
                            item {
                                val name = listOf("System", "Jade", "Copper")[seed]
                                Action("Change palette · $name") { seed = (seed + 1) % 3 }
                            }
                            item { Action("Controls and preferences") { nav.push(Page.Controls) } }
                            item { Action("Search and overlays") { nav.push(Page.Overlays) } }
                            item { WindowActions(window) }
                        }
                    }
                    entry<Page.Controls>(transition = slide, swipeDismiss = swipe) {
                        LazyColumn(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface).imePadding()) {
                            item { Action("Back") { nav.pop() } }
                            buttonSection()
                            switchSection()
                            sliderSection()
                            textFieldSection()
                            textFieldPreferenceSection()
                            checkboxSection()
                            radioButtonSection()
                            switchPreferenceSection()
                            checkboxPreferenceSection()
                        }
                    }
                    entry<Page.Overlays>(transition = slide, swipeDismiss = swipe) {
                        OverlayExamples(effects) { nav.pop() }
                    }
                }
            }
        }
    }
}

private val PreviewSaver = Saver<GlassPreview, String>(
    save = { if (it.visible) it.demo?.name else null },
    restore = { GlassPreview(GlassDemo.valueOf(it)) },
)

@Composable
private fun OverlayExamples(effects: Boolean, back: () -> Unit) {
    var preview by rememberSaveable(effects, stateSaver = PreviewSaver) { mutableStateOf(GlassPreview()) }
    val owner = preview
    // Keep the capture outside the lazy items. A scrolling list needs no recorder
    // until a glass surface actually samples it, including the last exit frame.
    val layer = if (effects && owner.needsBackdrop) rememberLayerBackdrop() else null
    LazyColumn(Modifier.fillMaxSize().captureIfNeeded(layer).background(MiuixTheme.colorScheme.surface).imePadding()) {
        item { Action("Back", back) }
        searchBarSection()
        dialogSection(null)
        if (effects) item { Action("GlassDialog") { preview = GlassPreview(GlassDemo.Dialog) } }
        dropdownPopupSection()
        bottomSheetSection(null)
        if (effects) {
            item { Action("GlassBottomSheet") { preview = GlassPreview(GlassDemo.Sheet) } }
            item { Action("Half GlassBottomSheet") { preview = GlassPreview(GlassDemo.HalfSheet) } }
        }
    }
    if (layer == null) return
    val dismiss = { preview = preview.dismiss(owner) }
    val finish = { preview = preview.finish(owner) }
    when (owner.demo) {
        GlassDemo.Dialog -> GlassDialogDemo(dismiss, owner.visible, layer, onDismissFinished = finish)
        GlassDemo.Sheet -> GlassBottomSheetDemo(dismiss, owner.visible, layer, onDismissFinished = finish)
        GlassDemo.HalfSheet -> GlassHalfBottomSheetDemo(dismiss, owner.visible, layer, onDismissFinished = finish)
        null -> Unit
    }
}

@Composable
private fun Action(label: String, click: () -> Unit) {
    TextButton(text = label, onClick = click, modifier = Modifier.fillMaxWidth())
}

// Omitting both the recorder and the readers releases the graphics layer when effects are off.
private fun Modifier.captureIfNeeded(layer: LayerBackdrop?): Modifier =
    if (layer == null) this else layerBackdrop(layer)

@Composable
private fun Materials(enabled: Boolean) {
    val layer = if (enabled) rememberLayerBackdrop() else null
    val colors = MiuixTheme.colorScheme
    val primary = colors.primary
    val surface = colors.surface
    val gradient = remember(primary, surface) { Brush.linearGradient(listOf(primary, surface, primary)) }
    Box(Modifier.fillMaxWidth().height(144.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().captureIfNeeded(layer).background(gradient))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val glass = if (layer == null) Modifier else Modifier.glass(layer, GlassCapsule)
            val blur = if (layer == null) Modifier else Modifier.textureBlur(layer, CircleShape)
            Box(glass.padding(24.dp)) { Text("Glass") }
            Box(blur.padding(24.dp)) { Text("Blur") }
        }
    }
}

@Composable
private fun Caption(window: MiuixWindowController) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Miuix",
            modifier = Modifier.weight(1f).pointerInput(window) {
                detectDragGestures(onDragStart = { window.request(WindowAction.Move) }) { change, _ -> change.consume() }
            }.padding(12.dp),
        )
        for ((action, label) in listOf(WindowAction.Minimize to "−", WindowAction.Maximize to "□",
            WindowAction.Restore to "❐", WindowAction.Close to "×")) {
            if (window.info.supports(action)) {
                TextButton(text = label, onClick = { window.request(action) }, minWidth = 40.dp)
            }
        }
    }
}

@Composable
private fun WindowActions(window: MiuixWindowController) {
    val state = window.info
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${state.mode} · ${state.widthPx} × ${state.heightPx} px · ${if (state.focused) "Focused" else "Inactive"}")
        if (state.supports(WindowAction.FullScreen) || state.supports(WindowAction.ExitFullScreen)) {
            Action(if (state.immersive) "Exit full screen" else "Full screen") { window.toggleFullScreen() }
        }
        if (state.supports(WindowAction.Resize)) {
            Action("Resize to 1024 × 768 px") { window.resize(1024, 768) }
        }
        if (state.supports(WindowAction.SetCornerRadius)) {
            Action("Round window corners") { window.request(WindowAction.SetCornerRadius, 18) }
        }
    }
}
