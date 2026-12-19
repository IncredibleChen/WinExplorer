package com.example.winexplorer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.core.content.edit

/** 「打开方式」对话框的纯逻辑（不依赖 Android，便于 JVM 单测） */
object DefaultAppPickerLogic {
    /**
     * 对话框中「设为默认打开方式」复选框的初始勾选状态：
     * - 从「选择默认打开方式」菜单进入（isDefaultPickerMode=true）：不展示复选框，固定返回 false；
     * - 打开文件时尚未设置过该类型的默认打开方式：默认勾选（选择应用后可直接设为默认并打开）；
     * - 通过「打开方式…」菜单再次打开且已有默认：默认不勾选，避免误改默认应用。
     */
    fun shouldPreselectDefault(isDefaultPickerMode: Boolean, currentDefaultLabel: String?): Boolean =
        !isDefaultPickerMode && currentDefaultLabel == null
}

data class ResolvedAppOption(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable?,
    val isDefault: Boolean
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)
}

/**
 * 管理按文件扩展名保存的“默认打开方式”，并查询系统内支持打开目标文件的所有应用。
 */
class DefaultAppManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("winexplorer_default_apps", Context.MODE_PRIVATE)

    private fun keyFor(extension: String): String = "ext_${extension.lowercase().trimStart('.')}"

    fun getDefaultComponent(fileName: String): ComponentName? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return null
        val saved = prefs.getString(keyFor(ext), null) ?: return null
        return ComponentName.unflattenFromString(saved)
    }

    fun setDefaultComponent(fileName: String, component: ComponentName) {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return
        prefs.edit { putString(keyFor(ext), component.flattenToString()) }
    }

    fun clearDefaultComponent(fileName: String) {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return
        prefs.edit { remove(keyFor(ext)) }
    }

    fun queryAppsForFile(fileName: String, contentUri: Uri): List<ResolvedAppOption> {
        val pm = context.packageManager
        val mimeType = guessMimeType(fileName)
        val savedDefault = getDefaultComponent(fileName)

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val resolved = queryActivitiesCompat(pm, intent)
            .ifEmpty {
                // 若精确 MIME 无匹配应用，回退查询通用 */* 查看器
                val fallback = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                queryActivitiesCompat(pm, fallback)
            }

        return resolved
            .distinctBy { "${it.activityInfo.packageName}/${it.activityInfo.name}" }
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val cls = info.activityInfo.name
                val isDef = savedDefault?.packageName == pkg && savedDefault.className == cls
                ResolvedAppOption(
                    packageName = pkg,
                    activityName = cls,
                    label = info.loadLabel(pm)?.toString() ?: pkg,
                    icon = try {
                        info.loadIcon(pm)
                    } catch (_: Exception) {
                        null
                    },
                    isDefault = isDef
                )
            }
            .sortedWith(compareByDescending<ResolvedAppOption> { it.isDefault }.thenBy { it.label.lowercase() })
    }

    private fun queryActivitiesCompat(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }
}
