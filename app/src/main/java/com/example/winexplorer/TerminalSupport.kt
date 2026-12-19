package com.example.winexplorer

/**
 * 内置终端的纯逻辑辅助：工作目录解析与 shell 参数转义（可 JVM 单测）。
 */
object TerminalPathLogic {

    /** 解析 `cd` 目标路径：支持绝对路径、相对路径、`~` 与 `.`/`..`，忽略多余分隔符 */
    fun resolveCwd(currentCwd: String, rawTarget: String): String {
        val trimmed = rawTarget.trim().trim('"').trim('\'').trim()
        val target = when {
            trimmed.isEmpty() || trimmed == "~" -> ExplorerUiState.DEFAULT_ROOT_PATH
            trimmed.startsWith("~/") -> ExplorerUiState.DEFAULT_ROOT_PATH + "/" + trimmed.removePrefix("~/")
            trimmed.startsWith("/") -> trimmed
            else -> "${currentCwd.trimEnd('/')}/$trimmed"
        }
        val parts = ArrayDeque<String>()
        for (seg in target.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts.addLast(seg)
            }
        }
        return "/" + parts.joinToString("/")
    }

    /** POSIX 单引号转义：将任意文本安全嵌入 sh -c 命令 */
    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
