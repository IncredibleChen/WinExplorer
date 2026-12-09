package com.example.winexplorer.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.winexplorer.DiscoveredNetworkHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

object LanDiscoveryManager {

    /**
     * 获取当前设备有效的局域网 IPv4 地址列表（优先 wlan/eth/ap 网卡）。
     */
    fun getLocalLanIpv4Addresses(): List<String> {
        val preferred = mutableListOf<String>()
        val fallback = mutableListOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                val ifName = nif.name.lowercase()
                if (ifName.startsWith("rmnet") || ifName.startsWith("ccmni") || ifName.startsWith("tun")) continue

                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ifName.startsWith("wlan") || ifName.startsWith("eth") || ifName.startsWith("ap")) {
                            preferred.add(ip)
                        } else {
                            fallback.add(ip)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return (preferred + fallback).distinct()
    }

    /**
     * 并发扫描当前局域网内开启 SMB (445) 或 WinExplorer 共享 (5280) 的主机，并结合 NSD 服务发现。
     */
    suspend fun scanLanHosts(context: Context): List<DiscoveredNetworkHost> = withContext(Dispatchers.IO) {
        val localIps = getLocalLanIpv4Addresses()
        val foundMap = ConcurrentHashMap<String, DiscoveredNetworkHost>()

        // 1. 启动短时 mDNS / NSD 发现 (_smb._tcp. 与 _http._tcp.)
        val nsdManager = try {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        } catch (_: Exception) {
            null
        }
        val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
        if (nsdManager != null) {
            listOf("_smb._tcp.", "_http._tcp.").forEach { serviceType ->
                try {
                    val listener = object : NsdManager.DiscoveryListener {
                        override fun onDiscoveryStarted(regType: String) {}
                        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                            try {
                                @Suppress("DEPRECATION")
                                nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                                    override fun onServiceResolved(info: NsdServiceInfo) {
                                        @Suppress("DEPRECATION")
                                        val hostIp = info.host?.hostAddress ?: return
                                        val isSmb = serviceType.startsWith("_smb") || info.port == 445
                                        val httpPort = if (!isSmb && info.port > 0) info.port else null
                                        val serviceName = info.serviceName.orEmpty().ifBlank { hostIp }
                                        foundMap.compute(hostIp) { _, prev ->
                                            if (prev == null) {
                                                DiscoveredNetworkHost(
                                                    ip = hostIp,
                                                    hostname = serviceName,
                                                    smbOpen = isSmb,
                                                    httpSharePort = httpPort
                                                )
                                            } else {
                                                prev.copy(
                                                    hostname = if (prev.hostname == prev.ip) serviceName else prev.hostname,
                                                    smbOpen = prev.smbOpen || isSmb,
                                                    httpSharePort = prev.httpSharePort ?: httpPort
                                                )
                                            }
                                        }
                                    }
                                })
                            } catch (_: Exception) {
                            }
                        }
                        override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                        override fun onDiscoveryStopped(serviceType: String) {}
                        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    }
                    nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                    activeListeners.add(listener)
                } catch (_: Exception) {
                }
            }
        }

        // 2. 并发 TCP 探测每个本地网段内的 1..254 主机
        val primaryIp = localIps.firstOrNull()
        if (primaryIp != null) {
            val prefix = primaryIp.substringBeforeLast('.')
            val semaphore = Semaphore(48)
            coroutineScope {
                val jobs = (1..254).map { octet ->
                    val targetIp = "$prefix.$octet"
                    async {
                        if (targetIp == primaryIp) return@async
                        semaphore.withPermit {
                            val smbOpen = isTcpPortOpen(targetIp, 445, 220)
                            val winShareOpen = isTcpPortOpen(targetIp, 5280, 180)
                            if (smbOpen || winShareOpen) {
                                val resolvedName = try {
                                    val name = InetAddress.getByName(targetIp).hostName
                                    if (name.isNullOrBlank() || name == targetIp) targetIp else name
                                } catch (_: Exception) {
                                    targetIp
                                }
                                foundMap.compute(targetIp) { _, prev ->
                                    if (prev == null) {
                                        DiscoveredNetworkHost(
                                            ip = targetIp,
                                            hostname = resolvedName,
                                            smbOpen = smbOpen,
                                            httpSharePort = if (winShareOpen) 5280 else null
                                        )
                                    } else {
                                        prev.copy(
                                            hostname = if (prev.hostname == prev.ip) resolvedName else prev.hostname,
                                            smbOpen = prev.smbOpen || smbOpen,
                                            httpSharePort = prev.httpSharePort ?: if (winShareOpen) 5280 else null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                jobs.awaitAll()
            }
        }

        if (activeListeners.isNotEmpty()) {
            delay(350)
            activeListeners.forEach { listener ->
                try {
                    nsdManager?.stopServiceDiscovery(listener)
                } catch (_: Exception) {
                }
            }
        }

        foundMap.values.sortedWith(compareBy({ !it.smbOpen }, { it.ip }))
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
