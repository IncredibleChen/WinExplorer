package com.example.winexplorer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * 标签页跨窗口交接的进程内注册表（同一应用进程内所有 MainActivity 窗口共享）：
 *
 * 1. 拖出为独立窗口：原窗口 popOutTab 时登记 [PoppedRecord]（含完整 ExplorerUiState 快照与 originKey），
 *    通过 Intent extra 只传递 token；新窗口启动时 claim 该记录，从而恢复完整标签状态。
 * 2. 拖拽合并：任意窗口开始拖动标签时登记 [DragPayload]（携带最新状态与来源标签信息）；
 *    目标窗口在 onDrop 时 take 记录完成插入，并通过 [MergeOutcome] 通知来源窗口移除标签/关闭窗口。
 *
 * 记录均为内存态、带容量与时间清理：进程重启后不会残留，窗口被系统销毁后也不影响其他窗口。
 */
object TabTransferRegistry {

    data class PoppedRecord(
        val token: String,
        val originKey: String,
        val state: ExplorerUiState,
        val createdAt: Long = System.currentTimeMillis()
    )

    data class DragPayload(
        val token: String,
        val tabId: String,
        val originKey: String,
        val sourceWindowId: String,
        val state: ExplorerUiState,
        val createdAt: Long = System.currentTimeMillis()
    )

    data class MergeOutcome(
        val token: String,
        val accepted: Boolean,
        val sourceWindowId: String,
        val targetWindowId: String,
        val originKey: String
    )

    private const val MAX_ENTRIES = 48
    private const val MAX_AGE_MS = 30 * 60 * 1000L

    private val poppedRecords = ConcurrentHashMap<String, PoppedRecord>()
    private val dragPayloads = ConcurrentHashMap<String, DragPayload>()
    private val _outcomes = MutableStateFlow<Map<String, MergeOutcome>>(emptyMap())
    val outcomes: StateFlow<Map<String, MergeOutcome>> = _outcomes.asStateFlow()

    fun registerPopped(record: PoppedRecord) {
        val now = System.currentTimeMillis()
        prune(now)
        if (poppedRecords.size >= MAX_ENTRIES) {
            poppedRecords.entries.minByOrNull { it.value.createdAt }?.let { poppedRecords.remove(it.key) }
        }
        poppedRecords[record.token] = record
    }

    /** 独立窗口启动时领取一次拖出记录（领取后从表中移除，避免配置变更重复建标签） */
    fun claimPopped(token: String): PoppedRecord? {
        prune(System.currentTimeMillis())
        return poppedRecords.remove(token)
    }

    fun removePopped(token: String) {
        poppedRecords.remove(token)
    }

    fun registerDragPayload(payload: DragPayload) {
        val now = System.currentTimeMillis()
        prune(now)
        if (dragPayloads.size >= MAX_ENTRIES) {
            dragPayloads.entries.minByOrNull { it.value.createdAt }?.let { dragPayloads.remove(it.key) }
        }
        dragPayloads[payload.token] = payload
    }

    /** 目标窗口在 onDrop 时领取拖拽负载（一次性消费，防止重复插入） */
    fun takeDragPayload(token: String): DragPayload? {
        prune(System.currentTimeMillis())
        return dragPayloads.remove(token)
    }

    fun removeDragPayload(token: String) {
        dragPayloads.remove(token)
    }

    fun reportMergeOutcome(
        token: String,
        accepted: Boolean,
        sourceWindowId: String,
        targetWindowId: String,
        originKey: String
    ) {
        val outcome = MergeOutcome(token, accepted, sourceWindowId, targetWindowId, originKey)
        _outcomes.value = _outcomes.value + (token to outcome)
    }

    fun consumeOutcome(token: String) {
        val current = _outcomes.value
        if (token in current) {
            _outcomes.value = current - token
        }
    }

    /** 测试辅助：清空全部交接状态 */
    internal fun clearAll() {
        poppedRecords.clear()
        dragPayloads.clear()
        _outcomes.value = emptyMap()
    }

    private fun prune(now: Long) {
        poppedRecords.entries.removeIf { now - it.value.createdAt > MAX_AGE_MS }
        dragPayloads.entries.removeIf { now - it.value.createdAt > MAX_AGE_MS }
        val outcomes = _outcomes.value
        if (outcomes.size > MAX_ENTRIES) {
            _outcomes.value = outcomes.entries.toList().takeLast(MAX_ENTRIES).associate { it.key to it.value }
        }
    }
}
