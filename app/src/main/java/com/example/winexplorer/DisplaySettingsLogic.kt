package com.example.winexplorer

import kotlin.math.max

/** 屏幕显示模式（与应用层解耦，便于 JVM 单测） */
data class DisplayModeInfo(
    val id: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float
)

/**
 * 显示适配设置（4K / 高分屏界面缩放 + 帧率上限）的纯逻辑计算，供选项面板、MainActivity 与单元测试共用。
 */
object DisplaySettingsLogic {
    const val FRAME_RATE_SYSTEM = 0

    /** 界面缩放：自动（4K 优化） */
    const val UI_SCALE_AUTO = 0

    /** 帧率上限选项：0 表示跟随系统 */
    val FRAME_RATE_OPTIONS: List<Int> = listOf(0, 144, 120, 90, 60, 30)

    /**
     * 界面缩放选项：0 表示自动（4K 优化），其余为手动目标分辨率档位
     * （以纵向像素线数编码：360 / 720 / 1080 / 1440(2K) / 2160(4K)）。
     */
    val UI_SCALE_OPTIONS: List<Int> = listOf(0, 360, 720, 1080, 1440, 2160)

    /** 手动档位对应的目标分辨率长边像素：360p=640、720p=1280、1080p=1920、2K=2560、4K=3840 */
    private val PRESET_LONG_SIDE: Map<Int, Int> = mapOf(
        360 to 640,
        720 to 1280,
        1080 to 1920,
        1440 to 2560,
        2160 to 3840
    )

    private const val MANUAL_MIN_SCALE = 0.5f
    private const val MANUAL_MAX_SCALE = 2.0f

    fun normalizedFrameRate(value: Int): Int =
        if (value in FRAME_RATE_OPTIONS) value else FRAME_RATE_SYSTEM

    fun normalizedUiScale(value: Int): Int =
        if (value in UI_SCALE_OPTIONS) value else UI_SCALE_AUTO

    /** 是否为手动分辨率档位（非自动） */
    fun isManualScale(mode: Int): Boolean = normalizedUiScale(mode) != UI_SCALE_AUTO

    /** 手动档位对应的目标分辨率长边像素；非手动档返回 0 */
    fun presetLongSide(mode: Int): Int = PRESET_LONG_SIDE[normalizedUiScale(mode)] ?: 0

    fun frameRateLabel(limit: Int): String = when (normalizedFrameRate(limit)) {
        144 -> "144 Hz"
        120 -> "120 Hz"
        90 -> "90 Hz"
        60 -> "60 Hz"
        30 -> "30 Hz"
        else -> "跟随系统"
    }

    fun uiScaleLabel(mode: Int): String = when (normalizedUiScale(mode)) {
        UI_SCALE_AUTO -> "自动（4K 优化）"
        360 -> "360p"
        720 -> "720p"
        1080 -> "1080p"
        1440 -> "2K"
        2160 -> "4K"
        else -> "自动（4K 优化）"
    }

    /**
     * 4K / 超高分屏自动缩放：
     * 仅在窗口长边 ≥ 3200 px 时生效，按 1800dp 目标宽度换算目标密度，再相对当前系统密度求缩放比；
     * 结果限制在 1.0x ~ 1.75x，避免界面被异常放大或缩小。
     */
    fun autoUiScale(widthPx: Int, heightPx: Int, density: Float): Float {
        if (density <= 0f) return 1f
        val longSide = max(widthPx, heightPx)
        if (longSide < 3200) return 1f
        val targetDensity = (longSide / 1800f).coerceIn(1.5f, 2.5f)
        return (targetDensity / density).coerceIn(1f, 1.75f)
    }

    /**
     * 手动分辨率档位的界面缩放：
     * 以「窗口长边像素 ÷ 目标分辨率长边」换算相对系统默认密度的倍率——
     * 例如 4K 屏选 1080p 得到 2.0×（界面放大如 1080p），选 4K 得到 1.0×（原生）；
     * 1080p 屏选 1080p 为 1.0×，选 720p 为 1.5×，选 2K / 4K 依次缩小。
     * 窗口尺寸未知时回退 1.0×，最终限制在 0.5× ~ 2.0× 以保证可用性。
     */
    fun manualUiScale(mode: Int, widthPx: Int, heightPx: Int): Float {
        val target = presetLongSide(mode)
        val longSide = max(widthPx, heightPx)
        if (target <= 0 || longSide <= 0) return 1f
        return (longSide.toFloat() / target.toFloat()).coerceIn(MANUAL_MIN_SCALE, MANUAL_MAX_SCALE)
    }

    fun computeUiScale(scaleMode: Int, widthPx: Int, heightPx: Int, density: Float): Float {
        if (isManualScale(scaleMode)) return manualUiScale(scaleMode, widthPx, heightPx)
        return autoUiScale(widthPx, heightPx, density)
    }

    /**
     * 为帧率上限选择最合适的显示模式：
     * 1. 优先在物理分辨率相同的模式中选择，避免误切分辨率；
     * 2. 优先选择刷新率不超过上限的最高模式；若全部高于上限则选择最低模式；
     * 3. 无可用模式或目标为「跟随系统」时返回 null（调用方回退为 preferredRefreshRate）。
     */
    fun chooseModeId(
        modes: List<DisplayModeInfo>,
        currentWidth: Int,
        currentHeight: Int,
        targetFps: Int
    ): Int? {
        val target = normalizedFrameRate(targetFps)
        if (target == 0 || modes.isEmpty()) return null
        val sameResolution = if (currentWidth > 0 && currentHeight > 0) {
            modes.filter { it.width == currentWidth && it.height == currentHeight }
        } else {
            emptyList()
        }
        val candidates = sameResolution.ifEmpty { modes }
        val atOrBelow = candidates.filter { it.refreshRate <= target + 0.25f }
        val chosen = if (atOrBelow.isNotEmpty()) {
            atOrBelow.maxByOrNull { it.refreshRate }
        } else {
            candidates.minByOrNull { it.refreshRate }
        }
        return chosen?.id
    }
}
