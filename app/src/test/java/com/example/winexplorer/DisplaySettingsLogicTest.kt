package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplaySettingsLogicTest {

    @Test
    fun normalizedFrameRateAcceptsOnlySupportedOptions() {
        assertEquals(0, DisplaySettingsLogic.normalizedFrameRate(0))
        assertEquals(30, DisplaySettingsLogic.normalizedFrameRate(30))
        assertEquals(60, DisplaySettingsLogic.normalizedFrameRate(60))
        assertEquals(90, DisplaySettingsLogic.normalizedFrameRate(90))
        assertEquals(120, DisplaySettingsLogic.normalizedFrameRate(120))
        assertEquals(144, DisplaySettingsLogic.normalizedFrameRate(144))
        assertEquals(0, DisplaySettingsLogic.normalizedFrameRate(240))
        assertEquals(0, DisplaySettingsLogic.normalizedFrameRate(-1))
        assertEquals(0, DisplaySettingsLogic.normalizedFrameRate(75))
    }

    @Test
    fun normalizedUiScaleAcceptsPresetsOrFallsBackToAuto() {
        assertEquals(0, DisplaySettingsLogic.normalizedUiScale(0))
        assertEquals(360, DisplaySettingsLogic.normalizedUiScale(360))
        assertEquals(720, DisplaySettingsLogic.normalizedUiScale(720))
        assertEquals(1080, DisplaySettingsLogic.normalizedUiScale(1080))
        assertEquals(1440, DisplaySettingsLogic.normalizedUiScale(1440))
        assertEquals(2160, DisplaySettingsLogic.normalizedUiScale(2160))
        // 旧百分比档位与未知值回退为自动
        assertEquals(0, DisplaySettingsLogic.normalizedUiScale(100))
        assertEquals(0, DisplaySettingsLogic.normalizedUiScale(125))
        assertEquals(0, DisplaySettingsLogic.normalizedUiScale(95))
        assertEquals(0, DisplaySettingsLogic.normalizedUiScale(300))
    }

    @Test
    fun labelsMatchOptions() {
        assertEquals("跟随系统", DisplaySettingsLogic.frameRateLabel(0))
        assertEquals("144 Hz", DisplaySettingsLogic.frameRateLabel(144))
        assertEquals("120 Hz", DisplaySettingsLogic.frameRateLabel(120))
        assertEquals("90 Hz", DisplaySettingsLogic.frameRateLabel(90))
        assertEquals("60 Hz", DisplaySettingsLogic.frameRateLabel(60))
        assertEquals("30 Hz", DisplaySettingsLogic.frameRateLabel(30))
        assertEquals("自动（4K 优化）", DisplaySettingsLogic.uiScaleLabel(0))
        assertEquals("360p", DisplaySettingsLogic.uiScaleLabel(360))
        assertEquals("720p", DisplaySettingsLogic.uiScaleLabel(720))
        assertEquals("1080p", DisplaySettingsLogic.uiScaleLabel(1080))
        assertEquals("2K", DisplaySettingsLogic.uiScaleLabel(1440))
        assertEquals("4K", DisplaySettingsLogic.uiScaleLabel(2160))
    }

    @Test
    fun manualUiScaleDerivesFromTargetResolution() {
        // 4K 窗口：1080p → 2.0×，2K → 1.5×，4K → 1.0×（原生）
        assertEquals(2f, DisplaySettingsLogic.computeUiScale(1080, 3840, 2160, 2f), 0.0001f)
        assertEquals(1.5f, DisplaySettingsLogic.computeUiScale(1440, 3840, 2160, 2f), 0.0001f)
        assertEquals(1f, DisplaySettingsLogic.computeUiScale(2160, 3840, 2160, 2f), 0.0001f)
        // 1080p 窗口：1080p → 1.0×，720p → 1.5×，360p → 2.0×（上限截断自 3.0×）
        assertEquals(1f, DisplaySettingsLogic.computeUiScale(1080, 1920, 1080, 3f), 0.0001f)
        assertEquals(1.5f, DisplaySettingsLogic.computeUiScale(720, 1920, 1080, 3f), 0.0001f)
        assertEquals(2f, DisplaySettingsLogic.computeUiScale(360, 1920, 1080, 3f), 0.0001f)
        // 1080p 窗口选 2K / 4K：缩小到 0.75× / 0.5×
        assertEquals(0.75f, DisplaySettingsLogic.computeUiScale(1440, 1920, 1080, 3f), 0.0001f)
        assertEquals(0.5f, DisplaySettingsLogic.computeUiScale(2160, 1920, 1080, 3f), 0.0001f)
        // 竖屏按长边计算；窗口尺寸未知时回退 1.0×
        assertEquals(2f, DisplaySettingsLogic.computeUiScale(1080, 2160, 3840, 2f), 0.0001f)
        assertEquals(1f, DisplaySettingsLogic.computeUiScale(720, 0, 0, 2f), 0.0001f)
        // 自动档不受手动分辨率影响，仍走 autoUiScale
        assertEquals(1f, DisplaySettingsLogic.computeUiScale(0, 1920, 1080, 2f), 0.0001f)
    }

    @Test
    fun autoUiScaleOnlyAppliesToUltraHighResolutionWindows() {
        // 1080p / 2K 窗口保持 100%
        assertEquals(1f, DisplaySettingsLogic.autoUiScale(1920, 1080, 2f), 0.0001f)
        assertEquals(1f, DisplaySettingsLogic.autoUiScale(2560, 1440, 2f), 0.0001f)
        // 4K @ density 1.0：目标密度约 2.13，放大至上限 1.75x
        assertEquals(1.75f, DisplaySettingsLogic.autoUiScale(3840, 2160, 1f), 0.0001f)
        // 4K @ density 2.0：约 1.07x
        assertEquals(1.0667f, DisplaySettingsLogic.autoUiScale(3840, 2160, 2f), 0.001f)
        // 4K @ density 3.0：不缩小，保持 1.0x
        assertEquals(1f, DisplaySettingsLogic.autoUiScale(3840, 2160, 3f), 0.0001f)
        // 竖屏 4K 同样按长边计算
        assertEquals(1.75f, DisplaySettingsLogic.autoUiScale(2160, 3840, 1f), 0.0001f)
        // 非法密度保护
        assertEquals(1f, DisplaySettingsLogic.autoUiScale(3840, 2160, 0f), 0.0001f)
    }

    @Test
    fun chooseModeIdPrefersSameResolutionAndHighestRateNotAboveTarget() {
        val modes = listOf(
            DisplayModeInfo(1, 3840, 2160, 60f),
            DisplayModeInfo(2, 3840, 2160, 90f),
            DisplayModeInfo(3, 3840, 2160, 120f),
            DisplayModeInfo(4, 3840, 2160, 144f),
            DisplayModeInfo(9, 1920, 1080, 144f)
        )
        // 当前 4K：在 4K 模式中选择不超过目标的最高刷新率
        assertEquals(4, DisplaySettingsLogic.chooseModeId(modes, 3840, 2160, 144))
        assertEquals(3, DisplaySettingsLogic.chooseModeId(modes, 3840, 2160, 120))
        assertEquals(2, DisplaySettingsLogic.chooseModeId(modes, 3840, 2160, 90))
        assertEquals(1, DisplaySettingsLogic.chooseModeId(modes, 3840, 2160, 60))
        // 30 Hz 无对应模式：回退到同分辨率最低刷新率模式
        assertEquals(1, DisplaySettingsLogic.chooseModeId(modes, 3840, 2160, 30))
        // 当前 1080p：不应误选 4K 的 144 Hz 模式，而应选同分辨率的 144 Hz 模式
        assertEquals(9, DisplaySettingsLogic.chooseModeId(modes, 1920, 1080, 144))
    }

    @Test
    fun chooseModeIdFallsBackToAllModesWhenCurrentResolutionUnknown() {
        val modes = listOf(
            DisplayModeInfo(1, 3840, 2160, 60f),
            DisplayModeInfo(2, 3840, 2160, 120f)
        )
        assertEquals(1, DisplaySettingsLogic.chooseModeId(modes, 0, 0, 90))
        assertEquals(2, DisplaySettingsLogic.chooseModeId(modes, 0, 0, 144))
        assertEquals(1, DisplaySettingsLogic.chooseModeId(modes, 0, 0, 30))
    }

    @Test
    fun chooseModeIdReturnsNullForSystemOrEmptyModes() {
        val modes = listOf(DisplayModeInfo(1, 3840, 2160, 120f))
        assertNull(DisplaySettingsLogic.chooseModeId(modes, 3840, 2160, 0))
        assertNull(DisplaySettingsLogic.chooseModeId(emptyList(), 3840, 2160, 120))
    }
}
