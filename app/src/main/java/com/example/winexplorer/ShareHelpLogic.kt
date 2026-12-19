package com.example.winexplorer

import java.util.Random

/**
 * Windows 挂载本机 WebDAV 共享时的排错命令生成（纯函数，便于单元测试）。
 *
 * Windows 11 默认不启动 WebClient（WebDAV 重定向器）服务，且默认禁止在明文 http:// 上发送
 * Basic 凭据（BasicAuthLevel 默认 1，仅 SSL）。`net use Z: http://...` 报
 * 「发生系统错误 67。找不到网络名。」通常就是 WebClient 未运行或服务不可达。
 * 这里的命令均把共享地址、用户名、密码（如有）和盘符直接填好，用户复制即可运行，无需再编辑。
 */
object ShareHelpLogic {
    /** 启动 WebDAV 重定向器服务（管理员 PowerShell） */
    const val PS_START_WEB_CLIENT =
        "Set-Service -Name WebClient -StartupType Automatic; Start-Service -Name WebClient"

    /** 允许在 http:// 明文连接上发送 Basic 凭据（仅建议可信局域网使用） */
    const val CMD_ALLOW_BASIC_HTTP =
        "reg add \"HKLM\\SYSTEM\\CurrentControlSet\\Services\\WebClient\\Parameters\" /v BasicAuthLevel /t REG_DWORD /d 2 /f"

    /** 修改注册表后必须重启 WebClient 服务才会生效 */
    const val PS_RESTART_WEB_CLIENT = "Restart-Service WebClient -Force"

    /**
     * 生成电脑端「端口连通性检测」命令（普通 PowerShell 即可运行）：
     * Test-NetConnection 判断 TCP 端口是否可达，curl 查看 HTTP 响应头。
     * 用于区分「电脑 ping 得通但 TCP 被隔离 / 安全软件拦截」（TcpTestSucceeded=False）
     * 与「HTTP 层异常」（curl 有响应）。
     */
    fun buildPortTestCommand(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        val authority = trimmed.substringAfter("://", trimmed).substringBefore('/')
        val host = authority.substringBefore(':')
        val port = authority.substringAfter(':', "").toIntOrNull() ?: 80
        val target = if (host.isEmpty()) "192.168.1.2" else host
        val httpUrl = if (trimmed.startsWith("http")) trimmed else "http://$target:$port"
        return "Test-NetConnection $target -Port $port; curl.exe -v --max-time 5 $httpUrl/"
    }

    /** 由共享地址推导手机本机自测地址（127.0.0.1 + 相同端口），用于验证共享服务本身是否在监听 */
    fun localLoopbackUrl(url: String): String {
        val trimmed = url.trim()
        val authority = trimmed.substringAfter("://", trimmed).substringBefore('/')
        val port = authority.substringAfter(':', "").toIntOrNull()
        return if (port != null && port in 1..65535) "http://127.0.0.1:$port/" else "http://127.0.0.1:5280/"
    }

    /** 由服务器地址推导默认连接显示名（host:port 或 host），避免要求用户另行填写名称 */
    fun deriveConnectionName(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val noScheme = trimmed.substringAfter("://", trimmed)
        return noScheme.substringBefore('/').take(80)
    }

    /** 生成一个便于手抄/免输入的可读随机共享密码（去除 0/O/1/l 等易混字符） */
    fun generateSharePassword(random: Random = Random()): String {
        val alphabet = "23456789abcdefghjkmnpqrstuvwxyz"
        return buildString(6) {
            repeat(6) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
    }

    private fun normalizeDrive(driveLetter: String): String =
        driveLetter.trim().trimEnd(':').uppercase().ifEmpty { "Z" }

    private fun quoteForShell(value: String): String {
        val safe = value.isNotEmpty() && value.all { ch ->
            ch.isLetterOrDigit() || ch in "._@#%-+/:"
        }
        if (safe) return value
        return "'" + value.replace("'", "''") + "'"
    }

    private fun composeNetUse(target: String, username: String, password: String, drive: String): String {
        val user = username.trim().ifEmpty { "win" }
        return if (password.isEmpty()) {
            "net use $drive: $target"
        } else {
            "net use $drive: $target /user:$user ${quoteForShell(password)}"
        }
    }

    /**
     * 生成命令行映射命令，便于绕开向导直接看到具体错误码：
     * - 未开启密码保护：`net use Z: <url>`；
     * - 开启密码保护：`net use Z: <url> /user:<username> <password>`。
     */
    fun buildNetUseCommand(
        url: String,
        username: String,
        password: String,
        driveLetter: String = "Z"
    ): String {
        val drive = normalizeDrive(driveLetter)
        val target = url.trim().ifEmpty { "http://<手机IP>:5280/" }
        return composeNetUse(target, username, password, drive)
    }

    /** 将 http://host:port/... 转为 WebDAV 重定向器可识别的 UNC 形式 `\\host@port\DavWWWRoot\...` */
    fun toUncWebDavPath(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return null
        val rest = trimmed.substring("http://".length)
        val authority = rest.substringBefore('/')
        if (authority.isEmpty()) return null
        val host = authority.substringBefore(':')
        if (host.isEmpty()) return null
        val port = authority.substringAfter(':', "").toIntOrNull()
        val path = rest.substringAfter('/', "").trim('/')
        val server = if (port != null && port != 80) "$host@$port" else host
        val base = "\\\\$server\\DavWWWRoot"
        return if (path.isEmpty()) base else base + "\\" + path.replace('/', '\\')
    }

    /** UNC 形式的 net use 备用命令（部分环境下 http:// 形式解析失败时使用） */
    fun buildUncNetUseCommand(
        url: String,
        username: String,
        password: String,
        driveLetter: String = "Z"
    ): String? {
        val unc = toUncWebDavPath(url) ?: return null
        return composeNetUse(unc, username, password, normalizeDrive(driveLetter))
    }

    /**
     * 生成「一键准备并映射」管理员 PowerShell 命令（所有参数已填好，直接粘贴运行）：
     * - 设为自动并启动 WebClient；
     * - 开启密码保护时写入 BasicAuthLevel=2 并重启 WebClient（改注册表后必须重启服务才生效）；
     * - 等待 2 秒后执行已带凭据的 net use 映射到指定盘符。
     */
    fun buildOneShotMountScript(
        url: String,
        username: String,
        password: String,
        requirePassword: Boolean,
        driveLetter: String = "Z"
    ): String {
        val drive = normalizeDrive(driveLetter)
        val map = buildNetUseCommand(url, username, if (requirePassword) password else "", drive)
        return if (requirePassword) {
            "$PS_START_WEB_CLIENT; $CMD_ALLOW_BASIC_HTTP; $PS_RESTART_WEB_CLIENT; " +
                "Start-Sleep -Seconds 2; $map"
        } else {
            "$PS_START_WEB_CLIENT; Start-Sleep -Seconds 2; $map"
        }
    }
}
