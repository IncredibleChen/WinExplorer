package com.example.winexplorer

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import androidx.core.graphics.createBitmap
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File

/**
 * 基于系统 PdfRenderer 的 PDF 页面渲染器：
 * 将 PDF 单页渲染为白底 ARGB_8888 位图，供右侧预览窗格按页显示。
 */
class PdfPreviewRenderer private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) : Closeable {

    val pageCount: Int = renderer.pageCount

    /**
     * 渲染第 [index] 页（0 起始）为指定宽度的位图，高度按原始宽高比缩放。
     */
    @Synchronized
    fun renderPage(index: Int, targetWidthPx: Int): Bitmap? {
        if (index < 0 || index >= pageCount) return null
        renderer.openPage(index).use { page ->
            val width = targetWidthPx.coerceIn(64, 4096)
            val scale = width.toFloat() / page.width.toFloat().coerceAtLeast(1f)
            val height = (page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        }
    }

    override fun close() {
        try {
            renderer.close()
        } catch (_: Exception) {
        }
        try {
            pfd.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        /**
         * 打开 PDF 文件；失败时抛出异常（加密 PDF 会抛 SecurityException）。
         */
        fun open(file: File): PdfPreviewRenderer {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(pfd)
                return PdfPreviewRenderer(pfd, renderer)
            } catch (e: Exception) {
                try {
                    pfd.close()
                } catch (_: Exception) {
                }
                throw e
            }
        }
    }
}
