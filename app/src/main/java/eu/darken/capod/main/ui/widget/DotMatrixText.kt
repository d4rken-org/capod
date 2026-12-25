package eu.darken.capod.main.ui.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.ColorInt

/**
 * Renders short battery strings as dots. Widgets can't use bundled fonts for text, so this is drawn
 * into a bitmap instead. Every glyph is 7 rows high; width varies.
 */
internal object DotMatrixText {

    private const val ROWS = 7
    private const val GLYPH_GAP = 1

    private val GLYPHS: Map<Char, List<String>> = mapOf(
        '0' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
        '2' to listOf(".###.", "#...#", "....#", ".###.", "#....", "#....", "#####"),
        '3' to listOf("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
        '4' to listOf("#...#", "#...#", "#...#", "#####", "....#", "....#", "....#"),
        '5' to listOf("#####", "#....", "#....", "####.", "....#", "....#", "####."),
        '6' to listOf(".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."),
        '7' to listOf("#####", "....#", "...#.", "...#.", "..#..", "..#..", "..#.."),
        '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
        '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."),
        '%' to listOf("##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"),
        '-' to listOf("...", "...", "...", "###", "...", "...", "..."),
        ' ' to listOf("...", "...", "...", "...", "...", "...", "..."),
    )

    /** Dot columns that [text] occupies. Characters without a glyph are skipped. */
    fun columns(text: String): Int {
        val glyphs = text.mapNotNull { GLYPHS[it] }
        if (glyphs.isEmpty()) return 0
        return glyphs.sumOf { it.first().length } + GLYPH_GAP * (glyphs.size - 1)
    }

    /** [pitchPx] is the distance between two dot centers. */
    fun render(text: String, pitchPx: Float, @ColorInt color: Int): Bitmap {
        val width = (columns(text) * pitchPx).toInt().coerceAtLeast(1)
        val height = (ROWS * pitchPx).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val radius = pitchPx * 0.42f

        var column = 0
        text.mapNotNull { GLYPHS[it] }.forEach { glyph ->
            glyph.forEachIndexed { y, row ->
                row.forEachIndexed { x, dot ->
                    if (dot == '#') {
                        canvas.drawCircle((column + x + 0.5f) * pitchPx, (y + 0.5f) * pitchPx, radius, paint)
                    }
                }
            }
            column += glyph.first().length + GLYPH_GAP
        }
        return bitmap
    }
}
