package com.dadplayer.ui.design

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Screens can only use the design system. What it lacks must be added there, so every screen stays consistent. */
class DesignSystemTest {
    private val screens = File("src/main/java/com/dadplayer/ui").listFiles { file -> file.extension == "kt" }.orEmpty().sorted()

    private val ownedByTheDesignSystem = mapOf(
        "a distance or size of its own: use Space or Measure" to Regex("""\d\.dp\b|\d\.sp\b"""),
        "corners of its own: use MaterialTheme.shapes" to Regex("""RoundedCornerShape\("""),
        "a color of its own: use the theme's" to Regex("""Color\(0x|\.copy\(alpha"""),
        "a movement of its own: use Motion" to Regex("""\b(tween|spring|fadeIn|fadeOut|slideIn\w*|slideOut\w*)\("""),
        "a change of its own: use FadeThrough, Reveal or IconCrossfade" to Regex("""(?<![\w.])(AnimatedContent|Crossfade)\("""),
        "insets that include the keyboard: use WindowInsets.edges" to Regex("""safeDrawing|isImeVisible"""),
        "a Material button: use the actions in Buttons" to Regex("""(?<![\w.])(\w*IconButton|Button|\w+(Tonal|Outlined|Text)Button|TextButton|OutlinedButton)\((?<!ShapedIconButton\()"""),
        "a Material row, chip or menu: use AppRow, ChipRow or AppMenu" to Regex("""(?<![\w.])(ListItem|FilterChip|DropdownMenu|DropdownMenuItem)\("""),
        "a Material dialog or sheet: use AppDialog or AppSheet" to Regex("""(?<![\w.])(AlertDialog|ModalBottomSheet)\("""),
        "a Material progress indicator: use those in Progress" to Regex("""ProgressIndicator\(|LoadingIndicator\("""),
        "literal text: use a string resource" to Regex("""\b(Text|PageTitle|ItemTitle|SectionTitle|Paragraph|Details)\("[^"$]*\p{L}{2}"""),
    )

    @Test fun screensOnlyUseTheDesignSystem() {
        assertTrue("no screens found", screens.size > 10)
        val found = screens.flatMap { screen ->
            screen.readLines().withIndex().filterNot { it.value.startsWith("import ") }.flatMap { (number, line) ->
                ownedByTheDesignSystem.filterValues { it.containsMatchIn(line) }.keys.map { "${screen.name}:${number + 1} has $it" }
            }
        }
        assertEquals("", found.joinToString("\n"))
    }
}
