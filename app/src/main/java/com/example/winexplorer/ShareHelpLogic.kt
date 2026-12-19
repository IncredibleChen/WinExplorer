package com.example.winexplorer

/**
 * Windows 挂载本机 WebDAV 共享时的排错命令生成（纯函数，便于单元测试）。
 *
 * Windows 11 默认不启动 WebClient（WebDAV 重定向器）服务，且默认禁止在明文 http:// 上发送
 * Basic 凭据（BasicAuthLevel 默认 1，仅 SSL）；这两点是「添加网络位置」提示
 * 「输入的文件夹似乎无效」的最常见原因，而不是共享服务端本身的问题。
 */
object ShareHelpLogic {
    /** 启动 WebDAV 重定向器服务（管理员 PowerShell） */
    const val PS_START_WEB_CLIENT =
        "Set-Service -Name WebClient -StartupType Automatic; Start-Service -Name WebClient"

    /** 允许在 http:// 明文连接上发送 Basic 凭据（仅建议可信局域网使用） */
    const val CMD_ALLOW_BASIC_HTTP =
        "reg add \"HKLM\\SYSTEM\\CurrentControlSet\\Services\\WebClient\\Parameters\" /v BasicAuthLevel /t REG_DWORD /d 2 /f"

    /** 修改注册表后必须重启 WebClient 服务才会生效 */
    const val PS_RESTART_WEB_CLIENT = "Restart-Service WebClient"

    /**
     * 生成命令行映射命令，便于绕开向导直接看到具体错误码：
     * - 未开启密码保护：`net use Z: <url>`；
     * - 开启密码保护：`net use Z: <url> /user:<username> <password>`（占位符或真实密码按需替换）。
     */
    fun buildNetUseCommand(
        url: String,
        username: String,
        password: String,
        driveLetter: String = "Z"
    ): String {
        val drive = driveLetter.trim().trimEnd(':').uppercase().ifEmpty { "Z" }
        val target = url.trim().ifEmpty { "http://<手机IP>:5280/" }
        val user = username.trim().ifEmpty { "win" }
        return if (password.isEmpty()) {
            "net use $drive: $target"
        } else {
            val quotedPassword = if (password.any { it.isWhitespace() || it == '"' }) {
                "\"" + password.replace("\"", "\\\"") + "\""
            } else {
                password
            }
            "net use $drive: $target /user:$user $quotedPassword"
        }
    }
}
