"""Keep the navigation scrim's deferred alpha without a translucent full-screen layer."""


def transform(path, text, once):
    if not path.endswith("/nav/core/NavDisplay.kt"):
        return text
    text = once(text, "import androidx.compose.ui.draw.drawWithContent",
                "import androidx.compose.ui.draw.drawBehind\nimport androidx.compose.ui.draw.drawWithContent")
    text = once(text, "fraction is read inside the deferred graphicsLayer",
                "fraction is read inside the deferred draw block")
    return once(text, """                                .graphicsLayer {
                                    alpha = effects.dimAmount * ownTransition.scrimFraction(scrimScope).coerceIn(0f, 1f)
                                }
                                .background(Color.Black),""",
                """                                .drawBehind {
                                    val alpha = effects.dimAmount * ownTransition.scrimFraction(scrimScope).coerceIn(0f, 1f)
                                    if (alpha > 0f) drawRect(Color.Black, alpha = alpha.coerceAtMost(1f))
                                },""")
