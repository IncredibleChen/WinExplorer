package com.example.winexplorer.network

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Windows WebDAV MiniRedirector 兼容的 WebDAV XML 构造与日期/ETag 格式化（纯函数，便于 JVM 单测）。
 *
 * 兼容要点（对应 Windows「添加一个网络位置 / 映射网络驱动器」时 MiniRedir 的严格解析）：
 * - 所有 DAV 元素必须显式带 `D:` 前缀并使用 `xmlns:D="DAV:"`；默认命名空间会让 Windows
 *   不报错但不显示任何资源，或直接提示「输入的文件夹似乎无效」；
 * - 每个资源返回 IIS 风格完整属性集：displayname / resourcetype / getcontentlength /
 *   getcontenttype / getlastmodified / creationdate / getetag / supportedlock / lockdiscovery；
 * - getlastmodified 必须是 RFC 1123 GMT 格式（如 `Sat, 19 Dec 2026 06:53:00 GMT`），
 *   其它日期写法会被 MiniRedir 判为无效参数；
 * - 目录的 resourcetype 必须包含 `<D:collection/>`，并同样输出 `getcontentlength=0`；
 * - XML 声明紧贴根元素，响应使用 `text/xml; charset="utf-8"`。
 */
internal object WebDavXml {
    internal const val XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"

    internal fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    /** RFC 1123 GMT 日期：`EEE, dd MMM yyyy HH:mm:ss 'GMT'`（Locale.US，固定 GMT） */
    internal fun formatHttpDate(millis: Long): String {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("GMT")
        return fmt.format(Date(if (millis > 0L) millis else 0L))
    }

    /** ISO 8601 UTC 时间（creationdate 属性） */
    internal fun formatIso8601Utc(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("GMT")
        return fmt.format(Date(if (millis > 0L) millis else 0L))
    }

    /** 弱 ETag：大小与修改时间十六进制组合，足够 Windows 缓存判断使用 */
    internal fun etagFor(size: Long, modifiedMillis: Long): String {
        val safeSize = size.coerceAtLeast(0L)
        val safeModified = modifiedMillis.coerceAtLeast(0L)
        return "\"${java.lang.Long.toHexString(safeSize)}-${java.lang.Long.toHexString(safeModified)}\""
    }

    /**
     * 单个资源的 PROPFIND 响应片段。
     * [contentType] 由调用方（Android 侧 MimeTypeMap / guessMimeType）提供，保持本对象不依赖 Android API。
     */
    internal fun response(
        href: String,
        displayName: String,
        isDir: Boolean,
        size: Long,
        modifiedMillis: Long,
        contentType: String
    ): String {
        val safeSize = size.coerceAtLeast(0L)
        val safeModified = if (modifiedMillis > 0L) modifiedMillis else 0L
        val escapedHref = escape(href)
        val escapedName = escape(displayName)
        val escapedType = escape(contentType.ifBlank { if (isDir) "httpd/unix-directory" else "application/octet-stream" })
        val resourceType = if (isDir) "<D:resourcetype><D:collection/></D:resourcetype>" else "<D:resourcetype/>"
        val length = if (isDir) 0L else safeSize
        return """  <D:response>
    <D:href>$escapedHref</D:href>
    <D:propstat>
      <D:prop>
        <D:displayname>$escapedName</D:displayname>
        $resourceType
        <D:getcontentlength>$length</D:getcontentlength>
        <D:getcontenttype>$escapedType</D:getcontenttype>
        <D:getlastmodified>${formatHttpDate(safeModified)}</D:getlastmodified>
        <D:creationdate>${formatIso8601Utc(safeModified)}</D:creationdate>
        <D:getetag>${escape(etagFor(safeSize, safeModified))}</D:getetag>
        <D:supportedlock><D:lockentry><D:lockscope><D:exclusive/></D:lockscope><D:locktype><D:write/></D:locktype></D:lockentry></D:supportedlock>
        <D:lockdiscovery/>
      </D:prop>
      <D:status>HTTP/1.1 200 OK</D:status>
    </D:propstat>
  </D:response>
"""
    }

    internal fun multiStatus(innerResponses: String): String =
        "$XML_DECLARATION\n<D:multistatus xmlns:D=\"DAV:\">\n$innerResponses</D:multistatus>"

    /** LOCK 成功响应：返回独占写锁与 3600 秒超时 */
    internal fun lockResponseXml(lockToken: String, href: String): String = """$XML_DECLARATION
<D:prop xmlns:D="DAV:">
  <D:lockdiscovery>
    <D:activelock>
      <D:locktype><D:write/></D:locktype>
      <D:lockscope><D:exclusive/></D:lockscope>
      <D:depth>infinity</D:depth>
      <D:timeout>Second-3600</D:timeout>
      <D:locktoken><D:href>${escape(lockToken)}</D:href></D:locktoken>
      <D:lockroot><D:href>${escape(href)}</D:href></D:lockroot>
    </D:activelock>
  </D:lockdiscovery>
</D:prop>"""
}
