package com.example.winexplorer.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.example.winexplorer.LanShareStatus
import com.example.winexplorer.MainActivity
import com.example.winexplorer.R
import com.example.winexplorer.WinExplorerApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局局域网共享协调器，负责将正在运行的文件共享状态同步给 UI，并控制前台服务生命周期。
 */
object LanShareCoordinator {
    private val _status = MutableStateFlow(LanShareStatus())
    val status: StateFlow<LanShareStatus> = _status.asStateFlow()

    @Volatile
    internal var pendingConfig: LanShareStatus? = null

    fun startShare(context: Context, config: LanShareStatus) {
        pendingConfig = config.copy(isRunning = false, errorMessage = null)
        val intent = Intent(context, LanShareService::class.java).apply {
            action = LanShareService.ACTION_START
        }
        context.startForegroundService(intent)
    }

    fun stopShare(context: Context) {
        val intent = Intent(context, LanShareService::class.java).apply {
            action = LanShareService.ACTION_STOP
        }
        context.startService(intent)
    }

    internal fun updateStatus(status: LanShareStatus) {
        _status.value = status
    }

    /**
     * 按当前网卡重新计算共享 URL（DHCP 换 IP、Wi-Fi 重连、关开热点后立即反映）。
     * 返回最新 URL 列表，并在发生变化时更新状态流。
     */
    fun refreshUrls(): List<String> {
        val cur = _status.value
        if (!cur.isRunning || cur.port <= 0) return cur.urls
        val fresh = LanDiscoveryManager.buildShareUrls(cur.port)
        if (fresh != cur.urls) {
            _status.value = cur.copy(urls = fresh)
        }
        return fresh
    }
}

class LanShareService : Service() {

    companion object {
        const val ACTION_START = "com.example.winexplorer.action.START_LAN_SHARE"
        const val ACTION_STOP = "com.example.winexplorer.action.STOP_LAN_SHARE"
        private const val CHANNEL_ID = "winexplorer_lan_share"
        private const val NOTIFICATION_ID = 2048
        private const val URL_REFRESH_INTERVAL_MS = 4000L
    }

    private var activeServer: LanShareServer? = null
    private var nsdManager: NsdManager? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
    private var retainedAppShizuku = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val urlRefreshRunnable = object : Runnable {
        override fun run() {
            val cur = LanShareCoordinator.status.value
            if (!cur.isRunning || activeServer == null) return
            val before = cur.urls
            val fresh = LanShareCoordinator.refreshUrls()
            if (fresh != before) {
                runCatching {
                    getSystemService(NotificationManager::class.java)?.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = "WinExplorer 文件共享运行中 (${cur.shareName})",
                            text = fresh.firstOrNull() ?: "端口 ${cur.port}"
                        )
                    )
                }
            }
            mainHandler.postDelayed(this, URL_REFRESH_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        (application as? WinExplorerApp)?.let {
            it.retainShizukuClient()
            retainedAppShizuku = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()

        if (intent?.action == ACTION_STOP) {
            stopServerAndService()
            return START_NOT_STICKY
        }

        // Android 12+ 通过 startForegroundService 启动必须在 5 秒内调用 startForeground，
        // 先行挂起占位通知，避免配置缺失或启动异常时触发 ForegroundServiceDidNotStartInTimeException。
        startForegroundCompat(
            buildNotification(
                title = "WinExplorer 文件共享",
                text = "正在启动局域网文件共享服务..."
            )
        )

        val config = LanShareCoordinator.pendingConfig
        if (config == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        startServerWithConfig(config)
        return START_NOT_STICKY
    }

    private fun startServerWithConfig(config: LanShareStatus) {
        stopActiveServerOnly()

        val app = application as? WinExplorerApp
        if (app == null) {
            LanShareCoordinator.updateStatus(
                config.copy(isRunning = false, errorMessage = "初始化应用上下文失败")
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val server = LanShareServer(
            config = config,
            shizukuManager = app.shizukuManager,
            onStopped = { reason ->
                if (reason != null) {
                    LanShareCoordinator.updateStatus(
                        LanShareCoordinator.status.value.copy(
                            isRunning = false,
                            errorMessage = reason
                        )
                    )
                }
            }
        )

        try {
            val actualPort = server.start()
            activeServer = server
            val urls = LanDiscoveryManager.buildShareUrls(actualPort)

            val runningStatus = config.copy(
                isRunning = true,
                port = actualPort,
                urls = urls,
                errorMessage = null
            )
            LanShareCoordinator.updateStatus(runningStatus)
            registerNsdService(config.shareName, actualPort)
            mainHandler.removeCallbacks(urlRefreshRunnable)
            mainHandler.postDelayed(urlRefreshRunnable, URL_REFRESH_INTERVAL_MS)

            val notification = buildNotification(
                title = "WinExplorer 文件共享运行中 (${config.shareName})",
                text = urls.firstOrNull() ?: "端口 $actualPort"
            )
            startForegroundCompat(notification)
        } catch (e: Exception) {
            LanShareCoordinator.updateStatus(
                config.copy(
                    isRunning = false,
                    errorMessage = "启动共享服务失败: ${e.message}"
                )
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun registerNsdService(shareName: String, port: Int) {
        try {
            val mgr = getSystemService(NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                serviceName = "WinExplorer-$shareName"
                serviceType = "_http._tcp."
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            nsdRegistrationListener = listener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    private fun unregisterNsdService() {
        val listener = nsdRegistrationListener ?: return
        try {
            nsdManager?.unregisterService(listener)
        } catch (_: Exception) {
        }
        nsdRegistrationListener = null
    }

    private fun stopActiveServerOnly() {
        mainHandler.removeCallbacks(urlRefreshRunnable)
        unregisterNsdService()
        try {
            activeServer?.stop()
        } catch (_: Exception) {
        }
        activeServer = null
    }

    private fun stopServerAndService() {
        stopActiveServerOnly()
        val prev = LanShareCoordinator.status.value
        LanShareCoordinator.updateStatus(
            prev.copy(isRunning = false, urls = emptyList(), errorMessage = null)
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopActiveServerOnly()
        if (retainedAppShizuku) {
            retainedAppShizuku = false
            (application as? WinExplorerApp)?.releaseShizukuClient()
        }
        val prev = LanShareCoordinator.status.value
        if (prev.isRunning) {
            LanShareCoordinator.updateStatus(prev.copy(isRunning = false, urls = emptyList()))
        }
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "局域网文件共享",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "用于保持 Windows WebDAV 与浏览器文件共享服务在后台运行"
        }
        mgr?.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, LanShareService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_share)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "停止共享", stopIntent)
            .build()
    }
}
