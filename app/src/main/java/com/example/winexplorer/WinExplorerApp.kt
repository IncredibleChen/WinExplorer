package com.example.winexplorer

import android.app.Application
import com.example.winexplorer.network.SmbClientManager
import java.util.concurrent.atomic.AtomicInteger

/**
 * Application 级单例容器，统一托管 ShizukuServiceManager 生命周期，
 * 避免 MainActivity 销毁时误解绑导致后台 LanShareService 失去特权访问能力。
 */
class WinExplorerApp : Application() {

    val shizukuManager: ShizukuServiceManager by lazy {
        ShizukuServiceManager(applicationContext)
    }

    val smbManager: SmbClientManager by lazy {
        SmbClientManager(applicationContext)
    }

    val webDavManager: com.example.winexplorer.network.WebDavClientManager by lazy {
        com.example.winexplorer.network.WebDavClientManager(applicationContext)
    }

    private val activeShizukuClients = AtomicInteger(0)

    fun retainShizukuClient() {
        if (activeShizukuClients.getAndIncrement() == 0) {
            shizukuManager.register()
        } else {
            shizukuManager.refreshState()
        }
    }

    fun releaseShizukuClient() {
        val remaining = activeShizukuClients.updateAndGet { cur -> if (cur > 0) cur - 1 else 0 }
        if (remaining == 0) {
            shizukuManager.unregister()
        }
    }
}
