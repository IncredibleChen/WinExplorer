package com.example.winexplorer

import android.content.ContentResolver
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.edit
import java.io.File

/**
 * 字体设置状态。
 * cjkFontId：中文字体，取值 "system" 或 "file:<文件名>"。
 * latinFontId：英文/数字字体，取值 "system" / "serif" / "monospace" 或 "file:<文件名>"。
 */
data class FontSettingsState(
    val cjkFontId: String = FontSettingsManager.FONT_SYSTEM,
    val latinFontId: String = FontSettingsManager.FONT_SYSTEM
)

data class ImportedFont(
    val id: String,
    val displayName: String,
    val file: File
)

/**
 * 外部字体导入与字体设置管理：
 * - 把用户选择的 .ttf / .otf / .ttc 字体复制到应用私有目录 files/fonts/；
 * - 持久化「中文字体」「英文字体」选择；
 * - 解析为 Compose FontFamily（API 29+ 用 Typeface.CustomFallbackBuilder 实现中文 + 英文双字体回退）。
 */
class FontSettingsManager(private val context: Context) {

    companion object {
        const val FONT_SYSTEM = "system"
        const val FONT_SERIF = "serif"
        const val FONT_MONOSPACE = "monospace"
        const val FILE_PREFIX = "file:"
        private val FONT_EXTENSIONS = setOf("ttf", "otf", "ttc")
    }

    private val prefs = context.getSharedPreferences("winexplorer_fonts", Context.MODE_PRIVATE)

    private val fontsDir: File
        get() = File(context.filesDir, "fonts").apply { if (!exists()) mkdirs() }

    fun listImportedFonts(): List<ImportedFont> {
        val files = fontsDir.listFiles() ?: return emptyList()
        return files
            .filter { it.isFile && it.extension.lowercase() in FONT_EXTENSIONS && it.length() > 0L }
            .sortedBy { it.name.lowercase() }
            .map { f -> ImportedFont(id = FILE_PREFIX + f.name, displayName = f.nameWithoutExtension, file = f) }
    }

    fun fileForId(id: String): File? {
        if (!id.startsWith(FILE_PREFIX)) return null
        val name = id.removePrefix(FILE_PREFIX)
        if (name.isEmpty() || name.contains('/') || name.contains('\\')) return null
        val f = File(fontsDir, name)
        return if (f.isFile) f else null
    }

    fun loadState(): FontSettingsState {
        val cjk = prefs.getString("cjk_font", FONT_SYSTEM) ?: FONT_SYSTEM
        val latin = prefs.getString("latin_font", FONT_SYSTEM) ?: FONT_SYSTEM
        return FontSettingsState(
            cjkFontId = if (cjk.startsWith(FILE_PREFIX) && fileForId(cjk) == null) FONT_SYSTEM else cjk,
            latinFontId = if (latin.startsWith(FILE_PREFIX) && fileForId(latin) == null) FONT_SYSTEM else latin
        )
    }

    fun saveState(state: FontSettingsState) {
        prefs.edit {
            putString("cjk_font", state.cjkFontId)
            putString("latin_font", state.latinFontId)
        }
    }

    /**
     * 从系统文件选择器返回的 Uri 导入字体文件，成功返回新导入的字体信息。
     */
    fun importFont(uri: Uri): Result<ImportedFont> {
        return try {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(resolver, uri)
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "font"
            val ext = displayName.substringAfterLast('.', "").lowercase()
                .let { if (it in FONT_EXTENSIONS) it else "ttf" }
            val baseName = sanitizeBaseName(displayName.substringBeforeLast('.', displayName))
            var target = File(fontsDir, "$baseName.$ext")
            var index = 1
            while (target.exists()) {
                target = File(fontsDir, "$baseName ($index).$ext")
                index++
            }
            val input = resolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("无法读取所选字体文件"))
            input.use { ins ->
                target.outputStream().use { out -> ins.copyTo(out, bufferSize = 64 * 1024) }
            }
            if (target.length() <= 0L) {
                target.delete()
                return Result.failure(IllegalStateException("所选字体文件为空"))
            }
            if (!isValidFont(target)) {
                target.delete()
                return Result.failure(IllegalStateException("无法解析字体文件，请确认是 .ttf / .otf / .ttc 格式"))
            }
            Result.success(ImportedFont(FILE_PREFIX + target.name, target.nameWithoutExtension, target))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteFont(fontId: String): Boolean {
        val file = fileForId(fontId) ?: return false
        val deleted = try {
            file.delete()
        } catch (_: Exception) {
            false
        }
        val state = loadState()
        var newState = state
        if (state.cjkFontId == fontId) newState = newState.copy(cjkFontId = FONT_SYSTEM)
        if (state.latinFontId == fontId) newState = newState.copy(latinFontId = FONT_SYSTEM)
        if (newState != state) saveState(newState)
        return deleted
    }

    /**
     * 解析当前字体设置对应的 Compose FontFamily。
     * - 仅选择了英文字体：英文字体（或系统衬线/等宽）作为基础字体，缺字回退系统字体；
     * - 仅选择了中文字体：中文字体作为基础字体（其西文字形同时用于英文）；
     * - 两者都选了：API 29+ 用 CustomFallbackBuilder 以「英文字体为 base、中文字体为 fallback」组合；
     *   API 26~28 退化为优先使用中文字体。
     */
    fun resolveFontFamily(state: FontSettingsState): FontFamily? {
        val cjkFile = fileForId(state.cjkFontId)
        val latinFile = fileForId(state.latinFontId)
        val latinSerif = state.latinFontId == FONT_SERIF
        val latinMono = state.latinFontId == FONT_MONOSPACE

        if (cjkFile == null && latinFile == null && !latinSerif && !latinMono) return null

        return try {
            val cjkTypeface: Typeface? = cjkFile?.let { Typeface.createFromFile(it) }
            val latinTypeface: Typeface? = when {
                latinFile != null -> Typeface.createFromFile(latinFile)
                latinSerif -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                latinMono -> Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                else -> null
            }
            val result: Typeface? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // 优先用平台 FontFamily 组合「英文 base + 中文 fallback」；
                // 若字体文件无法构建平台 FontFamily（如部分 .ttc），退化为单字体。
                val latinFamily = latinFile?.let { file -> runCatching { loadPlatformFontFamily(file) }.getOrNull() }
                val cjkFamily = cjkFile?.let { file -> runCatching { loadPlatformFontFamily(file) }.getOrNull() }
                when {
                    latinFamily != null || cjkFamily != null -> {
                        val base = latinFamily ?: cjkFamily!!
                        try {
                            val builder = Typeface.CustomFallbackBuilder(base)
                            if (cjkFamily != null && cjkFamily !== base) {
                                builder.addCustomFallback(cjkFamily)
                            }
                            builder.build()
                        } catch (_: Exception) {
                            latinTypeface ?: cjkTypeface
                        }
                    }
                    latinTypeface != null -> latinTypeface
                    else -> cjkTypeface
                }
            } else {
                // API 26~28 无 CustomFallbackBuilder，优先中文字体，其次英文字体/系统衬线等宽
                cjkTypeface ?: latinTypeface
            }
            result?.let { FontFamily(it) }
        } catch (_: Exception) {
            null
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun loadPlatformFontFamily(file: File): android.graphics.fonts.FontFamily {
        val font = android.graphics.fonts.Font.Builder(file).build()
        return android.graphics.fonts.FontFamily.Builder(font).build()
    }

    private fun isValidFont(file: File): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.graphics.fonts.Font.Builder(file).build()
                true
            } else {
                Typeface.createFromFile(file)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun sanitizeBaseName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimEnd('.')
        return cleaned.ifBlank { "font" }.take(80)
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
