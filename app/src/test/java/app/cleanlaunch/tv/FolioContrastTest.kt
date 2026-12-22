package app.cleanlaunch.tv

import app.cleanlaunch.tv.theme.FolioPalette
import app.cleanlaunch.tv.ui.FocusWave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class FolioContrastTest {
    @Test
    fun restingInkAndMutedClearSevenToOne() {
        for (id in listOf("cream", "night", "harbour")) {
            val (ink, paper) = FolioPalette.resting(id)
            assertTrue("$id ink ${contrast(ink, paper)}", contrast(ink, paper) >= 7.0)
            assertTrue("$id muted ${contrast(FolioPalette.muted(id), paper)}", contrast(FolioPalette.muted(id), paper) >= 7.0)
            assertEquals(0.36f, FolioPalette.hairlineAlpha(id), 0.001f)
        }
    }

    @Test
    fun focusPlatesAndEdgesClearContrastFloors() {
        assertEquals(1.0f, FolioPalette.highlighterAlpha("cream"), 0.001f)
        assertEquals(0.26f, FolioPalette.highlighterAlpha("night"), 0.001f)
        assertEquals(0.26f, FolioPalette.highlighterAlpha("harbour"), 0.001f)

        val creamTextOnPlate = contrast(0x1c1a17, 0xe6b23e)
        assertTrue("cream plate $creamTextOnPlate", creamTextOnPlate >= 7.0)
        assertTrue("cream edge", contrast(0x6b5220, 0xf3eee3) >= 4.5)

        val nightComposite = blend(0x1a1510, 0xffc46e, FolioPalette.highlighterAlpha("night"))
        assertTrue("night plate ${contrast(0xfff6e2, nightComposite)}", contrast(0xfff6e2, nightComposite) >= 7.0)
        assertTrue("night edge", contrast(0xffc46e, 0x1a1510) >= 4.5)

        val harbourComposite = blend(0x0e1a2a, 0x86d9a8, FolioPalette.highlighterAlpha("harbour"))
        assertTrue("harbour plate ${contrast(0xf2fbf6, harbourComposite)}", contrast(0xf2fbf6, harbourComposite) >= 7.0)
        assertTrue("harbour edge", contrast(0x86d9a8, 0x0e1a2a) >= 4.5)
    }

    @Test
    fun focusedSourceTileSubtitleClearsSevenToOneOnEveryPlate() {
        val creamPlate = 0xe6b23e
        val creamSubtitle = contrast(0x1c1a17, creamPlate)
        assertTrue("cream focused HDMI subtitle $creamSubtitle", creamSubtitle >= 7.0)
        assertEquals(8.93, creamSubtitle, 0.01)

        val nightPlate = blend(0x1a1510, 0xffc46e, FolioPalette.highlighterAlpha("night"))
        val nightSubtitle = contrast(0xfff6e2, nightPlate)
        assertTrue("night focused HDMI subtitle $nightSubtitle", nightSubtitle >= 7.0)

        val harbourPlate = blend(0x0e1a2a, 0x86d9a8, FolioPalette.highlighterAlpha("harbour"))
        val harbourSubtitle = contrast(0xf2fbf6, harbourPlate)
        assertTrue("harbour focused HDMI subtitle $harbourSubtitle", harbourSubtitle >= 7.0)

        assertTrue("old cream muted subtitle " + contrast(0x524f4a, creamPlate), contrast(0x524f4a, creamPlate) < 4.5)
    }

    @Test
    fun midWaveStopsClearFourPointFive() {
        for (id in listOf("cream", "night", "harbour")) {
            val paper = FolioPalette.resting(id).second
            val wave = FolioPalette.wave(id)
            val mids = wave.base.filter { it.at in 0.30f..0.65f }
            assertEquals(3, mids.size)
            for (stop in mids) {
                assertTrue("$id #${stop.rgb.toString(16)} ${contrast(stop.rgb, paper)}", contrast(stop.rgb, paper) >= 4.5)
            }
            assertTrue("$id glint", contrast(wave.glint, paper) >= 4.5)
        }
    }

    @Test
    fun dimClockStaysReadableOnTheLightestStop() {
        val paper = FolioPalette.dim("cream")
        val harbour = FolioPalette.dim("harbour")
        assertTrue(contrast(0xffffff, paper.core) >= 7.0)
        assertTrue(contrast(0xf2ede4, paper.core) >= 7.0)
        assertTrue(contrast(0xcfc8bd, paper.core) >= 7.0)
        assertTrue(contrast(0xffffff, harbour.core) >= 7.0)
        assertTrue(contrast(0xcfc8bd, harbour.core) >= 7.0)
        assertEquals(paper.core, FolioPalette.dim("night").core)
    }

    @Test
    fun theTwoBrushesKeepTheSpecTimings() {
        assertEquals(2200, FocusWave.BASE_MS)
        assertEquals(1600, FocusWave.GLINT_MS)
        assertEquals(120, FocusWave.BASE_DELAY_MS)
        assertEquals(420, FocusWave.GLINT_DELAY_MS)
        assertEquals(0f, FocusWave.ease(FolioPalette.baseEase, 0f), 0.001f)
        assertEquals(1f, FocusWave.ease(FolioPalette.baseEase, 1f), 0.001f)
        assertEquals(0f, FocusWave.ease(FolioPalette.glintEase, 0f), 0.001f)
        assertEquals(1f, FocusWave.ease(FolioPalette.glintEase, 1f), 0.001f)
        assertTrue(FolioPalette.wave("harbour").lightGlyphs)
        assertTrue(FolioPalette.wave("night").lightGlyphs)
        assertTrue(!FolioPalette.wave("cream").lightGlyphs)
    }

    private fun blend(bg: Int, fg: Int, alpha: Float): Int {
        fun ch(shift: Int): Int {
            val b = (bg shr shift) and 0xff
            val f = (fg shr shift) and 0xff
            return (f * alpha + b * (1f - alpha)).toInt().coerceIn(0, 255)
        }
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun contrast(fg: Int, bg: Int): Double {
        val lighter = maxOf(luminance(fg), luminance(bg))
        val darker = minOf(luminance(fg), luminance(bg))
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(rgb: Int): Double {
        fun channel(value: Int): Double {
            val s = value / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((rgb shr 16) and 0xff)
        val g = channel((rgb shr 8) and 0xff)
        val b = channel(rgb and 0xff)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
