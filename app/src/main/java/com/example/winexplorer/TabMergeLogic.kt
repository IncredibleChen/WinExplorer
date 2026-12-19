package com.example.winexplorer

import kotlin.math.abs

/** 插入方向：落到目标标签左半侧 → BEFORE，落到右半侧 → AFTER */
enum class TabDropSide {
    BEFORE,
    AFTER
}

/** 标签页在根坐标系中的水平范围（用于拖拽落点判定） */
data class TabLayoutInfo(
    val id: String,
    val left: Float,
    val right: Float
)

/** 整个标签栏在根坐标系中的热区（拖拽落点必须位于栏内，允许纵向容差） */
data class TabBarBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/** 解析后的插入目标：落在哪个标签的左侧或右侧 */
data class TabDropTarget(
    val targetTabId: String,
    val side: TabDropSide
)

/**
 * 标签页跨窗口拖拽时写入 ClipData 的轻量描述（Windows 11 标签页拖拽语义）。
 * 真正的标签状态保存在进程内 TabTransferRegistry（按 token 关联），ClipData 只负责跨窗口传递身份。
 */
data class TabDragDescriptor(
    val token: String,
    val sourceWindowId: String,
    val title: String = ""
) {
    fun encode(): String = "$PREFIX$SEPARATOR$token$SEPARATOR$sourceWindowId"

    companion object {
        const val CLIP_LABEL = "WinExplorerTabMerge"
        const val PREFIX = "winexplorer-tab-merge"
        private const val SEPARATOR = "|"

        fun decodeClipText(text: String?): TabDragDescriptor? {
            val raw = text?.trim().orEmpty()
            if (!raw.startsWith("$PREFIX$SEPARATOR")) return null
            val parts = raw.split(SEPARATOR)
            if (parts.size < 3) return null
            val token = parts[1].trim()
            val windowId = parts[2].trim()
            if (token.isEmpty() || windowId.isEmpty()) return null
            return TabDragDescriptor(token = token, sourceWindowId = windowId)
        }
    }
}

/**
 * 标签页跨窗口合并的纯逻辑（不依赖 Android / Compose，可 JVM 单测）：
 * - 落点解析：将光标坐标解析为「目标标签 + 左侧/右侧」，对应 Windows 11 标签栏插入位置；
 * - 合并排序：把拖入的标签插入目标标签左/右，并处理同源标签去重。
 */
object TabMergeLogic {
    /** 标签左右边缘热区占标签宽度的比例（其余中间区域按中线就近归类） */
    const val EDGE_ZONE_FRACTION = 0.32f

    /** 拖拽标签离开原始位置多少距离后分离为独立窗口（dp） */
    const val TAB_DETACH_DISTANCE_DP = 72f

    /**
     * 拖拽进行中是否立即分离为独立窗口（无需松手、无需拖出窗口）：
     * 指针相对原始位置的纵向偏移达到 [thresholdPx]（已离开顶部标签栏带）→ 分离；
     * 沿标签栏横向移动（纵向偏移未达阈值）不触发，保留拖到其他窗口标签栏合并的路径。
     */
    fun shouldDetachDuringDrag(originY: Float, currentY: Float, thresholdPx: Float): Boolean {
        if (thresholdPx <= 0f) return false
        return abs(currentY - originY) >= thresholdPx
    }

    /**
     * 拖拽结束且未被其他窗口接受时是否分离为独立窗口：
     * 1. 拖拽过程中离开过来源窗口 → 分离（沿用拖出窗口的语义）；
     * 2. 最终位置与原始位置的直线距离达到 [thresholdPx]（任意方向）→ 分离；
     * 3. 否则视为在原始位置附近取消，标签保持原样。
     */
    fun shouldDetachOnRelease(
        originX: Float,
        originY: Float,
        x: Float,
        y: Float,
        thresholdPx: Float,
        leftSourceWindow: Boolean
    ): Boolean {
        if (leftSourceWindow) return true
        if (thresholdPx <= 0f) return false
        val dx = x - originX
        val dy = y - originY
        return dx * dx + dy * dy >= thresholdPx * thresholdPx
    }

    /** 只有来源窗口与当前窗口不同才接受合并（禁止拖回自身产生无效合并） */
    fun isAcceptableSource(sourceWindowId: String, ownWindowId: String): Boolean =
        sourceWindowId.isNotBlank() && ownWindowId.isNotBlank() && sourceWindowId != ownWindowId

    /**
     * 将光标位置（根坐标系）解析为插入目标。
     *
     * 判定规则：
     * 1. 标签列表为空 → null；光标纵向超出标签栏上下容差（含 [verticalSlop]）→ null；
     * 2. 光标在首个标签左侧 → 插到首个标签左侧（BEFORE 首项）；在末个标签右侧 → AFTER 末项；
     * 3. 光标在标签内：距左边缘 ≤ 宽度 × [EDGE_ZONE_FRACTION] → BEFORE；距右边缘同样范围 → AFTER；
     *    中间区域以标签中线为界（与 Windows 11 左半/右半插入一致）；
     * 4. 光标在标签间隙：靠近左标签右缘 → AFTER 左标签，靠近右标签左缘 → BEFORE 右标签（两者插入下标相同，仅指示线贴靠的标签不同）。
     */
    fun resolveDrop(
        x: Float,
        y: Float,
        bar: TabBarBounds,
        tabs: List<TabLayoutInfo>,
        verticalSlop: Float = 0f
    ): TabDropTarget? {
        if (tabs.isEmpty()) return null
        if (bar.right <= bar.left || bar.bottom <= bar.top) return null
        val slop = verticalSlop.coerceAtLeast(0f)
        if (y < bar.top - slop || y > bar.bottom + slop) return null
        val ordered = tabs.sortedBy { it.left }
        val first = ordered.first()
        val last = ordered.last()

        if (x <= first.left) return TabDropTarget(first.id, TabDropSide.BEFORE)
        if (x >= last.right) return TabDropTarget(last.id, TabDropSide.AFTER)

        for (index in ordered.indices) {
            val tab = ordered[index]
            val width = tab.right - tab.left
            if (width <= 0f) continue
            if (x >= tab.left && x <= tab.right) {
                val edge = (width * EDGE_ZONE_FRACTION).coerceAtLeast(1f)
                return when {
                    x <= tab.left + edge -> TabDropTarget(tab.id, TabDropSide.BEFORE)
                    x >= tab.right - edge -> TabDropTarget(tab.id, TabDropSide.AFTER)
                    x < tab.left + width / 2f -> TabDropTarget(tab.id, TabDropSide.BEFORE)
                    else -> TabDropTarget(tab.id, TabDropSide.AFTER)
                }
            }
            if (index < ordered.lastIndex) {
                val next = ordered[index + 1]
                if (x > tab.right && x < next.left) {
                    val gapMid = (tab.right + next.left) / 2f
                    return if (x <= gapMid) {
                        TabDropTarget(tab.id, TabDropSide.AFTER)
                    } else {
                        TabDropTarget(next.id, TabDropSide.BEFORE)
                    }
                }
            }
        }
        return TabDropTarget(last.id, TabDropSide.AFTER)
    }

    /**
     * 计算合并后的标签顺序（元素为标签 id）。
     *
     * @param existingIds 目标窗口现有标签 id（按显示顺序）
     * @param duplicateId 目标窗口中与拖入标签同源（originKey 相同）的既有标签 id；不存在时为 null
     * @param incomingId 拖入标签在目标窗口中的 id（复用 [duplicateId]，否则为新 id）
     * @param targetTabId 落点目标标签 id；null 表示追加到末尾
     * @param side 落到目标标签左侧 / 右侧
     *
     * 边界：
     * - 先移除同源副本再定位目标，避免重复标签与下标偏移；
     * - 落点目标恰为被替换的同源副本时，保持在其原位置，不产生跳动；
     * - 目标标签已不存在（例如并发关闭）时追加到末尾。
     */
    fun buildMergedOrder(
        existingIds: List<String>,
        duplicateId: String?,
        incomingId: String,
        targetTabId: String?,
        side: TabDropSide?
    ): List<String> {
        val removedIndex = if (duplicateId != null) existingIds.indexOf(duplicateId) else -1
        val base = if (removedIndex >= 0) {
            existingIds.filterIndexed { index, _ -> index != removedIndex }
        } else {
            existingIds
        }
        val targetIndex = if (targetTabId != null) base.indexOf(targetTabId) else -1
        val insertAt = when {
            targetIndex >= 0 -> targetIndex + if (side == TabDropSide.AFTER) 1 else 0
            duplicateId != null && targetTabId == duplicateId && removedIndex >= 0 ->
                removedIndex.coerceIn(0, base.size)
            else -> base.size
        }
        val result = base.toMutableList()
        result.add(insertAt.coerceIn(0, result.size), incomingId)
        return result
    }
}
