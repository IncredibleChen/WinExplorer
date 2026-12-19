# WinExplorer — Android 端 Windows 11 风格文件资源管理器

**简体中文** | [English](README_EN.md)

**WinExplorer** 是一款基于 **Kotlin + Jetpack Compose + Material 3** 构建的 Android 文件管理器，还原 **Windows 11 文件资源管理器** 的 Fluent 视觉、浮层动效与键鼠交互，并结合 **Shizuku** 特权服务、**SMB2/SMB3** 网络驱动器映射以及内置 **HTTP / WebDAV 文件共享服务器**，在平板、桌面模式与大屏设备上提供桌面级文件管理体验。

> 当前版本：**v4.4**（`versionName 4.4` / `versionCode 31`） · 最新安装包见 [Releases](https://github.com/IncredibleChen/WinExplorer/releases/latest)

---

## 下载与安装

- 前往 [Releases](https://github.com/IncredibleChen/WinExplorer/releases/latest) 下载最新安装包 `WinExplorer-v4.4-release.apk`；若 Release 页面尚未更新到 v4.4，可按下方教程从源码构建。
- Release 包经过 R8 混淆与资源裁剪，体积约 **1.95 MB**，使用调试签名（APK Signature Scheme v2/v3），可直接安装。
- 系统要求：**Android 8.0+（minSdk 26）**。

---

## 核心特性

### 1. Windows 11 视觉与交互
- **Fluent 图标体系**：内置 Windows 11 风格文件夹、此电脑、磁盘、TF 卡 / USB 驱动器、网络、Microsoft Word / Excel / PowerPoint / PDF / 压缩包 / 音视频 / APK 等矢量图标（`ui/AppIcons.kt`）。
- **Win11 浮层与对话框**：下拉菜单、右键菜单、子菜单统一使用 8dp 圆角、1dp 描边、12~16dp 阴影与 Fluent 减速曲线进出场动画（`Win11Flyout.kt`、`Win11Menus.kt`）；对话框关闭时先播完退场动画再卸载。所有弹窗内部输入框、按钮、开关、单选框与复选框已统一替换为 Win11 风格控件（`Win11Controls.kt`），带聚焦下划线、悬停/按下颜色过渡与按压缩放动效，并保留表单展开/收起动画。
- **完整布局**：顶部命令工具栏 + 标签页栏 + 后退/前进/上一级/刷新/面包屑地址栏 + 实时搜索框 + 左侧「快速访问 / 外置设备 / 网络」导航窗格 + 文件区域 + 右侧详细信息/预览窗格 + 底部状态栏。
- **浅色 / 深色主题**：颜色统一取自 `ui/theme/Color.kt` 中的 Win11 设计令牌。

### 2. 标签页与多窗口
- 应用内标签页：新建、切换、关闭、右键菜单，关闭带占位退场动画。
- Windows 11 风格标签拖拽（任意标签页，鼠标 / 触控移动超过阈值即发起系统 DragAndDrop）：
  - 拖到另一个 WinExplorer 窗口的标签栏：按光标所落标签的左 / 右半区（32% 边缘热区）判定插入到该标签左侧或右侧，悬停时显示 2dp 强调色插入指示线；松开后标签合并到目标窗口并自动激活显示其内容，标签栏同时显示两窗口的全部标签；来源窗口移除该标签，若原窗口只剩这一个标签则自动关闭。
  - 拖拽中离开原始位置达到分离距离（纵向离开标签栏 72dp）：立即结束系统拖拽并分离为独立窗口，无需拖出窗口或等待松手。
  - 松手时未被其他窗口接受：若拖出过本窗口，或最终位置距原始位置达到 72dp（任意方向），自动分离为独立窗口（完整迁移标签状态；原窗口多标签时移除该标签，单标签时整体迁移并关闭原窗口）。
  - 在窗口内原始位置附近松手或取消拖拽：标签保持原样，指示线清除；右键菜单「在新窗口中打开标签页」与 `Ctrl+N` 仍可用。
- 标签页状态跨窗口恢复：合并 / 拖出时携带当前路径、目录内容、前进 / 后退导航栈、选中项、搜索词与视图设置；同源标签自动去重，避免重复。
- 多窗口共享同一套管理器实例，Shizuku 客户端使用引用计数管理；普通全屏模式为新任务，平板自由窗口 / 桌面模式下表现为浮动窗口。

### 3. 视图与列宽管理
- **8 种视图模式**：超大图标、大图标、中图标、小图标、列表、详细信息、平铺、内容；支持紧凑视图、项目复选框、显示扩展名、显示隐藏文件等显示选项。
- **排序与分组**：按名称、修改日期、类型、大小升/降序排序，支持按列分组。
- **详细信息列**：支持 **名称、修改日期、类型、大小、创建日期、作者** 6 列；列间 8dp 拖拽手柄调整宽度，双击左列自适应；右键/长按列头可选择显示哪些列（名称列始终显示）。
  - **创建日期**：读取文件系统状态时间（`st_ctime`）并回退到 NIO `creationTime`；SMB 使用远端 `creationTime`。
  - **作者**：Office 文档（docx / xlsx / pptx）读取 `docProps/core.xml` 的 `dc:creator`；其余文件显示系统所有者（`root` / `system` / `media_rw` / `u0_aXXX` 等）。属性弹窗与右侧详细信息窗格同步展示创建日期与作者。
- **「将列调整为合适的大小」**：支持单列适配与所有列适配，列宽变化使用 240ms Fluent 曲线平滑过渡；拖拽时保持跟手。
- **窄屏适配**：宽度不足时自动隐藏「类型」列，工具栏与地址栏折叠为紧凑布局，快速访问改为抽屉。

### 4. 文件管理与自定义
- 新建文件夹、空白文件、Word / Excel / PowerPoint 模板文档（生成后调用 WPS 打开）。
- 剪切、复制、粘贴、复制路径、重命名、删除（带确认弹窗）、属性、打开方式、设为默认打开方式。
- 打开文件：已设置过默认打开方式时直接用默认应用打开；未设置时弹出「打开方式」对话框，列出可用应用并勾选「设为默认打开方式」（首次默认勾选），确定后按选择设为默认并打开或仅打开；默认应用失效时自动清除并回到选择对话框。
- **内置文本 / 代码编辑器**：右键文本文件「编辑文本」打开等宽编辑器，支持常见文本/代码文件，基础语法高亮（注释 / 字符串 / 关键字 / 数字，识别 Kotlin、Java、C 系、JS/TS、Python、Shell、JSON、XML/HTML、Markdown、YAML、SQL）；自动识别并保留 UTF-8 / UTF-8 BOM / UTF-16 / GBK 编码，按原编码保存；超过 2 MB 的大文件以只读方式显示前 256 KB，超长文本自动关闭高亮保证输入流畅；网络位置文件以只读打开。
- **压缩包内浏览与按需提取**：右键压缩包「浏览压缩包」，无需完整解压即可查看目录树（ZIP / 7Z / TAR / RAR，目录优先排序、可筛选），点击文件即时预览文本内容（二进制提示），勾选文件或文件夹后仅提取所选内容（保持目录结构）到压缩包所在目录；带进度、取消、Zip Slip 防护与索引 LRU 缓存。
- **内置终端 / ADB Shell**：工具栏「终端」按钮或目录空白处右键「在终端中打开」，默认定位到当前目录；通过 Shizuku Shell 执行命令，深色等宽终端、快捷命令、清屏、15 秒超时与 256 KB 输出上限。
- **空间分析与重复文件查找**：工具栏「··· → 空间分析」或目录空白处右键「空间分析」，显示总占用、分类占比条、Top 30 最大文件与筛选（名称 / 路径 / 扩展名 / 类别）及「定位」；「查找重复文件」仅对大小相同的候选做 SHA-256 校验，默认每组保留第一份、可勾选并确认删除所选副本（支持取消与进度）。
- **更多远程协议与统一连接管理**：新增 WebDAV 客户端（PROPFIND 列目录 / GET / PUT / MKCOL / DELETE / MOVE，Keystore AES-GCM 加密凭据）；「网络」页新增「连接管理」统一管理 SMB 与 WebDAV 连接（添加 / 编辑 / 删除 / 测试 / 打开），WebDAV 连接出现在网络页并支持浏览、预览打开、上传、下载、重命名、删除、新建文件夹/文件与面包屑导航。
- 本地存储、外置存储、SMB 网络路径之间支持跨文件系统复制、剪切、粘贴、重命名、删除。
- 支持 `Ctrl+左键` 多选、`Shift+左键` 连续区间选择、全选与清空选择。

### 5. 压缩与解压
- **创建压缩包**：ZIP、7Z、TAR。
- **解压**：ZIP、7Z、TAR、RAR（RAR 仅支持解压，不支持创建）。
- 内置 Zip Slip 路径穿越防护、UTF-8 / GBK 文件名回退、失败回滚，并支持本地 / Shizuku / SAF / SMB 来源。

### 6. 右侧预览窗格
- 图片支持缩放查看；文本直接预览；视频内嵌播放。
- **Word / Excel / PowerPoint** 原生解析预览：docx 标题层级与段落、xlsx 表格网格、pptx 逐页卡片。
- **PDF** 基于系统 `PdfRenderer` 逐页渲染，支持翻页。
- 预览窗格可收起为 34dp 窄条，点击窄条重新展开。

### 7. 自定义字体
- 支持导入 `.ttf` / `.otf` / `.ttc` 字体文件，可在「字体列表」中查看名称、大小、修改日期并删除。
- 中文与英文字体可分别设置，通过 `FontFamily + CustomFallbackBuilder` 组合回退。
- 支持实时预览；应用后作用于主界面文本及下拉菜单/右键菜单。
- 字体文件保存在应用私有目录 `files/fonts/`，配置持久化于 `winexplorer_fonts`。

### 8. 文件夹选项
- **常规**：启动位置、浏览文件夹方式（同窗口 / 不同窗口）、单击或双击打开、隐私（最近使用的文件、常用文件夹、清除历史）。
- **查看**：应用到所有文件夹、重置文件夹、导航窗格、紧凑视图、项目复选框、隐藏项目、隐藏扩展名等高级显示设置。
- **搜索**：实时按文件名过滤；支持「始终搜索文件名和内容」——覆盖文本 / 代码 / 配置类文件（UTF-8、UTF-16、GBK 自动识别，本地 ≤32 MB）与 Office Open XML 文档（docx / xlsx / pptx 正文提取，本地 ≤32 MB），受限目录经 Shizuku / SAF 流式读取，SMB 路径下载 ≤4 MB 候选文件后检索。

### 9. 「此电脑」与存储设备
- 结合 Android `StorageManager`、SAF 授权与 Shizuku 特权挂载探测，识别内部存储、TF / SD 卡、USB OTG 外接存储与网络位置。
- 监听外置存储插拔广播实时刷新卷列表；支持通过 Shizuku 弹出外置存储卷（`sm unmount`）。

### 10. Shizuku 特权文件管理
- 通过 AIDL（`IFileService.aidl`）与 `Shizuku.UserService` 绑定独立特权进程（`FileUserService`），无需 Root 即可浏览并管理：
  - `/storage/emulated/0/Android/data`
  - `/storage/emulated/0/Android/obb`
  - 系统根目录 `/`（受控访问）
- 使用 `ParcelFileDescriptor` 流式传输大目录与文件内容，避免 Binder 事务缓冲区溢出。

### 11. 网络功能（SMB 映射 / 局域网发现 / 文件共享）
- **局域网设备发现**：结合 NSD/mDNS（`_smb._tcp.` / `_http._tcp.`）与局域网 `/24` 端口探测（445 / 5280）发现局域网内设备。
- **映射网络驱动器**：基于 `smbj:0.15.0` 实现 SMB2/SMB3 客户端，支持驱动器号、`\\192.168.1.10\Share` 路径解析、账号密码/域/来宾匿名登录、连接测试与配置持久化。
- **局域网文件共享**：内置多线程 HTTP/1.1 + WebDAV 服务器（默认端口 `5280`），支持：
  - Windows 资源管理器 / 浏览器挂载访问（`OPTIONS` / `PROPFIND` / `GET` / `PUT` / `MKCOL` / `DELETE` / `MOVE`）；
  - 只读 / 读写模式切换、可选 Basic Auth 密码保护；
  - 共享当前文件夹或选中的多个文件/文件夹；
  - 系统级分享：通过 `FileProvider` 调用 Android 系统分享菜单。

### 12. 架构与状态管理
- **ViewModel + StateFlow**：`ExplorerViewModel`（`AndroidViewModel`）以 `StateFlow` 持有 `ExplorerUiState`、标签页列表、活动标签与按键请求计数作为单一数据源；`MainActivity` 仅保留生命周期、权限/SAF 启动器、系统广播与外部应用拉起，并通过回调注入 ViewModel。
- **纯状态逻辑**：路径规范化、点击/Shift/Ctrl 选择、复选切换与列头排序切换抽离到 `ExplorerStateLogic`，由 JVM 单元测试覆盖（当前 24 项）。
- **按功能拆分 UI**：`CommandToolbar.kt`（工具栏与状态横幅）、`AddressBar.kt`（导航栏与搜索框）、`SidebarPane.kt`（侧栏）、`FileViewport.kt`（文件视图、列头与空白区菜单）、`FileItemViews.kt`（文件项与右键菜单）、`ExplorerStatusBar.kt`（状态栏）、`PreviewPane.kt`（预览/详细信息窗格）、`ThisPcPane.kt`、`NetworkPane.kt` / `NetworkDialogs.kt`、`WinExplorerDialogs.kt` 等，便于增量编译与维护。

### 13. 显示适配（4K / 高刷新率）
- **4K 高分屏界面缩放**：「文件夹选项 → 显示」提供「自动（4K 优化）」与 360p / 720p / 1080p / 2K / 4K 手动分辨率档；自动模式在窗口长边 ≥ 3200 px 时按屏幕像素与系统密度自动放大界面（1.0× ~ 1.75×），手动档按「窗口长边像素 ÷ 目标分辨率长边（360p=640 / 720p=1280 / 1080p=1920 / 2K=2560 / 4K=3840）」换算缩放并限制在 0.5× ~ 2.0×（如 4K 屏选 1080p 得 2.0×、4K 屏选 4K 得原生 1.0×），缩放同时作用于控件与文字（通过 LocalDensity 整体生效）。全部界面图标均为矢量资源，4K 下保持清晰。
- **帧率上限**：可选跟随系统 / 144 / 120 / 90 / 60 / 30 Hz。优先在相同物理分辨率的显示模式中选择不超过上限的最高刷新率（`preferredDisplayModeId`），无可用模式时回退 `preferredRefreshRate`；切换选项立即生效并在回到前台时重新应用。

---

## 环境要求与构建

### 开发环境
- **Android Studio**：支持 AGP 9.5+ 的最新版本
- **JDK**：Java 11 或更高版本
- **Android Gradle Plugin**：`9.5.3`
- **Kotlin**：`2.2.10`
- **SDK 配置**：`minSdk = 26`（Android 8.0+），`compileSdk = 37`，`targetSdk = 37`

### 核心依赖
- Jetpack Compose BOM `2026.02.01` + Material 3 + `material-icons-core`
- Shizuku SDK：`dev.rikka.shizuku:api:13.1.5`、`dev.rikka.shizuku:provider:13.1.5`
- SMB2/SMB3 客户端：`com.hierynomus:smbj:0.15.0`
- 归档：`org.apache.commons:commons-compress:1.27.1`、`org.tukaani:xz:1.10`、`com.github.junrar:junrar:8.1.2`、`org.slf4j:slf4j-nop:2.0.18`

### 编译与安装
1. 使用 Android Studio 打开项目目录 `WinExplorer`，等待 Gradle Sync 完成。
2. 连接设备后点击 **Run `app`**，或通过命令行编译：

```bash
# Debug APK
./gradlew :app:assembleDebug

# Release APK（R8 混淆 + 资源裁剪，默认未签名）
./gradlew :app:assembleRelease
```

Windows PowerShell 下执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
- Release APK：`app/build/outputs/apk/release/app-release-unsigned.apk`（发布前需 `zipalign` + `apksigner` 签名）

---

## 使用教程

### 一、配置 Shizuku（解锁 `Android/data` 与系统目录）
1. 在手机或平板上安装并启动 **Shizuku**（可通过无线调试、ADB 或 Root 启动）。
2. 打开 **WinExplorer**，若顶部出现授权提示条，按提示授予 Shizuku 权限并选择“始终允许”。
3. 授权成功后底部状态栏显示 `Shizuku 已连接 (Shell UID 2000)`，即可访问与管理 `Android/data`、`Android/obb` 及外置存储，并支持弹出外置存储卷。

### 二、连接 Windows 电脑共享文件夹（SMB 映射网络驱动器）
1. **在 Windows 电脑端开启共享**：
   - 右键需要共享的文件夹 → **属性** → **共享** → **高级共享** → 勾选“共享此文件夹”并设置权限。
   - 确保电脑与设备处于同一局域网，且防火墙允许“文件和打印机共享”。
2. **在 WinExplorer 中连接**：
   - 左侧导航栏点击 **网络**，点击扫描局域网，发现电脑后点击 **连接**。
   - 或点击 **映射网络驱动器**，填写驱动器号（如 `Z:`）、服务器 IP 与共享文件夹名称（也可直接输入 `\\192.168.1.10\Shared` 自动拆分）。
   - 输入 Windows 用户名与密码（来宾共享可勾选“使用来宾/匿名凭据”）。
   - 点击 **测试连接** 验证后点击 **完成并连接**，即可像本地磁盘一样浏览、复制、剪切、粘贴、重命名与删除文件。

### 三、将手机文件夹共享给 Windows 电脑（WebDAV / HTTP）
1. 进入需要共享的目录（或先选中要共享的文件），点击工具栏 **共享**（或右键 → **共享...**）。
2. 在 **文件共享** 窗口中设置共享名称与端口（默认 `5280`），按需开启读写模式与密码保护。
3. 点击 **启动局域网共享**，界面显示本机局域网地址（例如 `http://192.168.1.66:5280/`，端口被占用时会自动换端口），可点击 **复制地址**；Wi-Fi 重连或 IP 变化后地址每 4 秒自动刷新；未连接 Wi-Fi 时卡片会提示仅本机可用（`127.0.0.1`）。
4. **在 Windows 电脑端访问**：
   - **方式 A（浏览器访问）**：在浏览器地址栏粘贴 `http://192.168.1.66:5280/`，即可浏览、下载或网页上传文件。
   - **方式 B（资源管理器挂载）**：打开「此电脑」→ 右键空白处 → **添加一个网络位置** → 输入共享地址即可挂载；也可点击共享卡片上的 **Windows 挂载**：对话框会先对共享地址做本机 HTTP 自检，列出全部候选地址与手机本机自测地址，并给出「电脑浏览器打不开」的排查清单（同网段 / AP 隔离 / 代理 / 端口）与电脑端端口连通性检测命令（`Test-NetConnection` + `curl.exe`，用于判断「ping 通但 TCP 被隔离 / 安全软件拦截」），再提供已预填参数的「一键准备并映射」命令。
     > **Windows WebDAV 提示**：若提示「输入的文件夹似乎无效」或 `net use` 报「系统错误 67。找不到网络名」，多为 Windows 11 默认未启动 WebDAV 重定向器服务 `WebClient`。在管理员 PowerShell 运行帮助对话框中的「一键准备并映射」命令（自动启动 `WebClient`、写入 `BasicAuthLevel=2` 并执行带凭据的 `net use`）即可；手动排错时：在管理员 PowerShell 执行 `Set-Service -Name WebClient -StartupType Automatic; Start-Service -Name WebClient`；若共享开启了密码保护，在可信局域网内还需执行 `reg add "HKLM\SYSTEM\CurrentControlSet\Services\WebClient\Parameters" /v BasicAuthLevel /t REG_DWORD /d 2 /f` 并重启 `WebClient` 服务（明文 HTTP 传递凭据，公网请改用 HTTPS 或关闭密码）。失败后 Windows 会缓存约 60 秒，请稍等重试。

### 四、压缩、解压与预览
- **压缩**：选中文件/文件夹 → 工具栏「更多」或右键 → **压缩为...** → 选择 ZIP / 7Z / TAR 并输入压缩包名称。
- **解压**：选中压缩包 → 右键 → **解压到...**；支持 ZIP / 7Z / TAR / RAR，自动处理中文文件名编码。
- **预览**：开启右侧预览窗格（工具栏「查看」→ 预览窗格），选中图片、文本、视频、PDF、docx / xlsx / pptx 即可查看；窗格可收起为窄条。

### 五、自定义字体与文件夹选项
- **字体设置**：工具栏 `···` → **字体设置...**，可导入 ttf / otf / ttc，分别选择中文字体与英文字体，「预览」页签实时查看效果，点击确定后应用到界面与下拉菜单。
- **文件夹选项**：工具栏 `···` → **文件夹选项...**，在「常规 / 查看 / 搜索」三个页签中调整启动位置、打开方式、显示选项与搜索行为；支持「应用到文件夹」与「重置文件夹」。

### 六、键盘与鼠标快捷键（适配平板 / 外接键鼠）

| 快捷键 / 操作 | 功能说明 |
| :--- | :--- |
| `Delete` / `Ctrl + D` / `Shift + Delete` | 删除选中项（弹出确认框，确认后删除） |
| `F2` | 重命名选中项（单选） |
| `F5` | 刷新当前目录 / 重新扫描网络 |
| `Enter` | 打开选中项（单选） |
| `Alt + Enter` | 查看选中项属性（单选） |
| `Backspace` | 返回上一级目录 |
| `Alt + ←` / `Alt + →` / `Alt + ↑` | 后退 / 前进 / 上一级 |
| `Ctrl + A` | 全选当前目录项目 |
| `Ctrl + C` / `Ctrl + X` / `Ctrl + V` | 复制 / 剪切 / 粘贴（支持本地与 SMB 跨端粘贴） |
| `Ctrl + T` / `Ctrl + W` / `Ctrl + Tab` | 新建标签页 / 关闭当前标签页 / 下一个标签页 |
| `Ctrl + N` | 以新窗口打开当前文件夹 |
| `Ctrl + Shift + N` | 新建文件夹 |
| `↑` / `↓` / `PageUp` / `PageDown` / `Home` / `End` | 文件列表键盘导航（`Shift + ↑/↓` 扩展连续选择，自动滚动到可见位置） |
| `Ctrl + F` | 展开并聚焦搜索框 |
| `Ctrl + L` | 进入并聚焦地址栏编辑 |
| `Esc` | 清空搜索词；无搜索词时清除选中；输入框内取消编辑/清空 |
| `Ctrl + 左键` / `Shift + 左键` | 多选 / 连续区间选择 |
| `右键`（文件或空白处） | 打开 Windows 风格上下文菜单 |

> 硬件键盘快捷键统一在 `MainActivity.dispatchKeyEvent` 中处理，不依赖 Compose 焦点；地址栏或搜索框聚焦时，编辑类按键自动让给输入框。

---

## 项目目录结构

```text
WinExplorer/
├── app/
│   ├── build.gradle.kts                          # 模块配置与依赖（Compose / Shizuku / SMBJ / 归档）
│   ├── proguard-rules.pro                        # Release 混淆规则
│   └── src/main/
│       ├── AndroidManifest.xml                   # 权限、FileProvider、ShizukuProvider、LanShareService
│       ├── aidl/com/example/winexplorer/
│       │   ├── IFileService.aidl                 # Shizuku 跨进程文件服务接口
│       │   ├── FileItemParcel.aidl
│       │   └── StorageVolumeParcel.aidl
│       ├── java/com/example/winexplorer/
│       │   ├── MainActivity.kt                   # Activity 宿主：生命周期、权限/SAF 启动器、广播、外部应用与动作路由
│       │   ├── ExplorerViewModel.kt              # ViewModel + StateFlow：UI 状态、标签页、导航/选择/排序、目录加载与内容搜索
│       │   ├── TabMergeLogic.kt                  # 跨窗口标签合并纯逻辑：落点热区解析、插入排序、同源去重、ClipData 编解码
│       │   ├── TabTransferRegistry.kt            # 跨窗口标签交接注册表：拖出状态恢复、拖拽负载与合并结果通知
│       │   ├── ExplorerStateLogic.kt             # 纯状态推导逻辑（选择/路径规范化/排序切换），可 JVM 单测
│       │   ├── ExplorerDialogStates.kt           # 打开方式 / Office 创建完成弹窗状态（跨配置变更保留）
│       │   ├── DisplaySettingsLogic.kt           # 4K 界面缩放与帧率上限模式选择纯逻辑（可 JVM 单测）
│       │   ├── WinExplorerApp.kt                 # Application：单例管理器与 Shizuku 引用计数
│       │   ├── ExplorerModels.kt                 # UI 状态、排序/分组、枚举、显示名称与大小格式化
│       │   ├── FileItemParcel.kt                 # 文件项 Parcelable 模型
│       │   ├── StorageVolumeParcel.kt            # 存储卷 Parcelable 模型
│       │   ├── ShizukuServiceManager.kt          # Shizuku 连接生命周期、卷发现、流式读写封装
│       │   ├── FileUserService.kt                # Shizuku 特权进程文件服务实现
│       │   ├── SafVolumeManager.kt               # SAF 存储授权与访问
│       │   ├── DefaultAppManager.kt              # 打开方式与扩展名默认应用持久化
│       │   ├── FolderOptionsManager.kt           # 文件夹选项持久化与 DetailsColumnStore 列宽/列可见性存储
│       │   ├── FontSettingsManager.kt            # 自定义字体导入、持久化与 FontFamily 组合回退
│       │   ├── ArchiveManager.kt                 # ZIP/7Z/TAR 压缩与 ZIP/7Z/TAR/RAR 解压
│       │   ├── ContentSearch.kt                  # 内容搜索：文本流式解码、Office OOXML 正文提取
│       │   ├── FileMetadata.kt                   # 创建日期、作者（Office core.xml / 系统 uid）解析
│       │   ├── OfficePreviewParser.kt            # docx / xlsx / pptx 解析
│       │   ├── OfficeTemplateHelper.kt           # 新建 Office 文档模板并交 WPS 打开
│       │   ├── PdfPreviewRenderer.kt             # PDF 逐页位图渲染
│       │   ├── network/
│       │   │   ├── LanDiscoveryManager.kt        # NSD/mDNS + 局域网 445/5280 端口扫描
│       │   │   ├── SmbClientManager.kt           # SMB2/SMB3 客户端与连接配置存储
│       │   │   ├── LanShareServer.kt             # 多线程 HTTP/1.1 + WebDAV 服务器
│       │   │   └── LanShareService.kt            # 局域网共享前台服务与协调器
│       │   └── ui/
│       │       ├── WinExplorerScreen.kt          # 主界面根布局与对话框状态编排
│       │       ├── CommandToolbar.kt             # 命令工具栏、状态横幅与菜单入口
│       │       ├── AddressBar.kt                 # 导航栏、面包屑地址栏与搜索框
│       │       ├── SidebarPane.kt                # 侧栏与快速访问导航项
│       │       ├── FileViewport.kt               # 文件视图分发、列头、空白区右键菜单与指针处理
│       │       ├── FileItemViews.kt              # 详细信息行/列表/平铺/内容/图标卡片与文件右键菜单
│       │       ├── ExplorerStatusBar.kt          # 底部状态栏
│       │       ├── PreviewPane.kt                # 右侧预览窗格 / 详细信息窗格与各类文件预览
│       │       ├── ThisPcPane.kt                 # 「此电脑」驱动器列表与容量卡片
│       │       ├── NetworkPane.kt                # 网络视图、共享状态卡片、网络驱动器/主机卡片
│       │       ├── NetworkDialogs.kt             # 映射网络驱动器与文件共享配置弹窗
│       │       ├── WinExplorerDialogs.kt         # 打开方式/压缩/文本输入/删除/属性/Office 创建完成等弹窗
│       │       ├── ExplorerTabBar.kt             # 标签栏（新建/切换/关闭动画/标签拖拽合并、跨窗口插入指示）
│       │       ├── DetailsColumns.kt             # 列宽模型、拖拽手柄、列头菜单、选择详细信息
│       │       ├── Win11Flyout.kt                # Win11 浮层菜单核心（定位/动效/菜单行）
│       │       ├── Win11Menus.kt                 # DropdownMenu/DropdownMenuItem/AlertDialog 兼容层与对话框动画
│       │       ├── Win11Controls.kt              # Win11 输入框/按钮/开关/单选/选择块控件与交互动效
│       │       ├── FontSettingsDialog.kt         # 字体设置对话框与公共 Win11 对话框组件
│       │       ├── FolderOptionsDialog.kt        # 文件夹选项对话框
│       │       ├── AppIcons.kt                   # 自绘 ImageVector 图标
│       │       └── theme/                        # Color.kt / Theme.kt / Type.kt
│       └── res/
│           ├── drawable/                         # 应用图标与 Fluent 矢量资源
│           ├── mipmap-*/                         # 启动图标
│           └── xml/file_paths.xml                # FileProvider 分享缓存路径
├── gradle/libs.versions.toml                     # 版本目录
├── README.html                                   # 可离线打开的 HTML 使用手册
├── README.md                                     # 项目说明与使用教程（简体中文）
└── README_EN.md                                  # English README
```

---

## 已知限制

1. **多窗口依赖系统桌面模式**：普通全屏模式下新窗口为独立任务（最近任务可见），平板自由窗口 / 桌面模式才表现为浮动窗口；同屏分屏未接入。
2. **内容搜索范围**：覆盖常见文本 / 代码 / 配置类文件与 docx / xlsx / pptx 文档；受限于移动端性能，本地读取上限 32 MB、SMB 仅检索 ≤4 MB 的候选文件；PDF、加密文档与其它二进制格式不参与内容匹配。
3. **RAR 仅支持解压**，不支持创建。
4. **创建日期 / 作者来源**：外置存储与 SAF 文档提供程序可能不暴露创建时间，此时创建日期显示 `-`；普通文件的「创建日期」在部分文件系统上取 inode 状态变更时间；SAF 与 SMB 文件可能没有作者信息（显示 `-`）。
5. **自定义字体兼容性**：部分复杂 `.ttc` 字体在 API 29+ 可能无法构建平台 `FontFamily`，会自动回退为系统默认字体。

---

## 版本历史

| 版本 | 日期 | 主要更新 |
| :--- | :--- | :--- |
| **v4.4** | 2026-12-19 | 「Windows 挂载」排查增强：新增电脑端「端口连通性检测」一键复制命令（`Test-NetConnection <主机> -Port <端口>; curl.exe -v --max-time 5 <地址>`，均按当前共享地址预填），并在排查清单中说明 `ping` 通但端口不通时的常见原因（路由器 AP 隔离 / 客户端隔离、电脑安全软件、VPN 或 natpierce 等虚拟网卡抢占路由、手机热点直连对照）；新增 `buildPortTestCommand` 单测（共 85 项全过） |
| **v4.3** | 2026-12-19 | 修复电脑访问共享地址打不开时难以定位的问题：共享地址在运行期间每 4 秒按当前网卡自动刷新（Wi-Fi 重连 / DHCP 换 IP 后无需重启共享），网卡枚举过滤蜂窝 / VPN / Wi-Fi Direct 并优先 `wlan0` / `eth0`；仅剩回环地址时共享卡片明确提示「未检测到局域网地址」；「Windows 挂载」对话框新增手机本机 HTTP 自检（区分服务未监听与电脑到手机网络不通）、多候选地址与手机自测地址（`127.0.0.1:端口`）复制、以及浏览器打不开时的排查清单；新增 `localLoopbackUrl` 单测（共 84 项全过） |
| **v4.2** | 2026-12-19 | 「Windows 挂载」帮助升级为全参数预填：一键「准备并映射」管理员命令（启动 `WebClient`、开启密码时写入 `BasicAuthLevel=2` 并重启服务、自动执行带用户名/密码/盘符的 `net use`）、备用 UNC 形式命令（`\\host@port\DavWWWRoot`），并给出系统错误 67 的原因与排查；开启「受密码保护的共享」时自动生成 6 位随机密码（可修改），密码保护下挂载命令直接带入凭据；WebDAV 连接表单随地址自动生成显示名称；新增 `ShareHelpLogic` 6 项单测（共 83 项全过） |
| **v4.1** | 2026-12-19 | 修复 Windows「添加网络位置」挂载本机共享报「输入的文件夹似乎无效」：WebDAV PROPFIND 响应按 IIS 风格补全 Windows MiniRedirector 所需属性（`D:resourcetype` / `getcontentlength` 含目录 0 值 / `getcontenttype` / `getlastmodified` RFC 1123 GMT / `creationdate` ISO 8601 / `getetag` / `supportedlock` / `lockdiscovery`），全部元素显式 `D:` 前缀并改用 `text/xml; charset="utf-8"`，OPTIONS/LOCK/207/GET/HTML/错误响应补齐 `Date` 头与 `MS-Author-Via: DAV`、`Timeout` 头；网络页共享卡片新增「Windows 挂载」帮助对话框，提供地址复制、`net use` 命令、启动 `WebClient` 与放行 `BasicAuthLevel=2` 的命令一键复制；共享默认名称对内部存储显示为「内部存储」；新增 `WebDavXml` 与 `ShareHelpLogic` 10 项单测（共 77 项全过） |
| **v4.0** | 2026-12-19 | 功能扩展与性能优化：新增内置文本/代码编辑器（语法高亮、UTF-8/UTF-16/GBK 编码探测与保存、大文件只读截断、超长文本关闭高亮）；压缩包内浏览与按需提取（ZIP/7Z/TAR/RAR 树形目录、筛选、文本预览、提取选中项并带进度/取消/Zip Slip 防护、索引 LRU 缓存）；内置终端/ADB Shell（AIDL `execShellCommand`、工具栏单按钮与空白右键「在终端中打开」、默认当前目录、超时与输出上限）；空间分析与重复文件查找（分类占用条、Top 30、筛选定位、同大小候选 SHA-256 去重、默认保留每组一份、确认删除）；WebDAV 客户端与统一远程连接管理（网络页「连接管理」与 WebDAV 分区、Keystore 加密凭据、浏览/上传/下载/重命名/删除/建目录/新建文件/粘贴）；性能优化（归档索引 LRU、编辑器与预览读取上限、空间扫描上限与进度节流、终端输出限流、WebDAV 流式传输与超时）；新增 19 项单测（共 67 项全过） |
| **v3.5** | 2026-12-19 | 打开文件行为升级：已设置默认打开方式（按扩展名记忆）时直接以默认应用打开，未设置时弹出「打开方式」对话框（应用列表 + 「设为默认打开方式」复选框，首次打开默认勾选；按钮为「设为默认并打开 / 仅打开」）；通过「打开方式…」再次打开且已有默认时复选框默认不勾选避免误改默认；「选择默认打开方式」模式保持仅设置不打开；新增 `DefaultAppPickerLogic` 与 2 项单元测试（共 48 项） |
| **v3.4** | 2026-12-19 | 修复切换/关闭标签页或导航时目录加载态残留：切换标签取消未完成的目录加载任务，带 `isLoading` 的快照切回时自动重新加载被中断的目录（`ExplorerStateLogic.resumeTabLoading`），虚拟根残留加载态复位；新建/关闭标签与前进/后退/跳转同步清理加载态并取消旧加载任务；合并/拖出标签恢复时清除残留加载态（新增 2 项单测，共 46 项） |
| **v3.3** | 2026-12-19 | 修复外接存储（U 盘）容量缺失与刷新偶发空目录：卷容量发现新增 Shizuku 服务放宽 `/mnt/media_rw` 挂载点校验（不再要求可列目录，改以 StatFs 有效确认）与 `/proc/mounts` 直接 StatFs 扫描、应用侧直接 StatFs 候选路径、SAF 根容量查询增强（根 ID 去冒号匹配、树根/目录/文件描述符 fstatvfs、扩大遍历上限），并按路径兜底合并同卷容量；`FileUserService.lastError` 由 ThreadLocal 改为 volatile 修复 Binder 线程池下错误丢失，`listDirectorySync` 移除会把失败误判为空目录的 `listFiles` 兜底；本地回退对 Scoped Storage 受限目录（外置卷、Android/data、Android/obb）不再把 FUSE 假空当作空目录；已发现外置卷 id 改为累积记录避免抖动重触发自动授权；容量卡片统一用已用口径计算可用空间并支持两行显示 |
| **v3.2** | 2026-12-19 | 分离标签页逻辑升级：由「拖出窗口后松手」改为「离开原始位置一定距离（72dp）即分离为独立窗口」——拖拽中纵向离开标签栏达到距离立即取消系统拖拽并弹出独立窗口；松手未被合并时按「出窗或距原始位置达到距离（任意方向）」判定分离，原始位置附近松手/取消仍保持原样；沿标签栏横向拖动不触发即时分离，保留跨窗口拖拽合并；新增 `TabMergeLogic.shouldDetachDuringDrag` / `shouldDetachOnRelease` 与 2 项单元测试（共 43 项） |
| **v3.1** | 2026-12-19 | 修复跨窗口拖拽合并完全不生效：`ACTION_DRAG_STARTED` 阶段系统只提供 `ClipDescription`（`ClipData` 为 null），原 `shouldStartDragAndDrop` 读取 `ClipData` 恒为空导致所有窗口拒绝接收拖拽；改为将编码后的拖拽身份写入 `ClipDescription.label` 进行识别，`ACTION_DROP` 同时兼容 label 与 ClipData，来源窗口自跟踪与目标标签栏落点/指示线恢复工作 |
| **v3.0** | 2026-12-19 | Windows 11 风格标签页跨窗口拖拽：任意窗口拖动标签超过阈值发起系统 DragAndDrop，拖到另一窗口标签栏按左/右半区插入并显示 2dp 强调色指示线，松开合并标签、激活并显示其内容、来源窗口移除标签或自动关闭；拖出窗口外松手回退为独立窗口，窗口内取消则保持原样；合并 / 拖出均携带完整状态（currentPath、前进/后退栈、选中项、搜索词、视设置）并同源去重；新增 `TabMergeLogic`、`TabTransferRegistry` 与 9 项单元测试（共 41 项） |
| **v2.9** | 2026-12-18 | 界面缩放手动档由百分比改为分辨率档位：360p / 720p / 1080p / 2K / 4K，按「窗口长边像素 ÷ 目标分辨率长边」换算缩放（0.5× ~ 2.0×），自动档保持 4K 优化逻辑；更新 `DisplaySettingsLogic` 与 8 项单测 |
| **v2.8** | 2026-12-18 | 显示适配：「文件夹选项」新增「显示」页签，提供 4K 高分屏界面缩放（自动 4K 优化 + 80%~150% 手动档，通过 LocalDensity 统一缩放控件与文字）与帧率上限（跟随系统 / 144 / 120 / 90 / 60 / 30 Hz，按同分辨率显示模式选择并持久化）；新增 `DisplaySettingsLogic` 与 8 项单测（共 32 项） |
| **v2.7** | 2026-12-17 | 稳定性与一致性修复：ViewModel 初始化仅在首次创建执行，打开方式/Office 创建完成弹窗与临时 URI/WPS 路径/Saf 卷状态迁入 ViewModel，Activity 因深色模式/字体缩放重建时保留标签页与弹窗状态；Activity 销毁时清理 ViewModel 宿主回调；StateFlow 改为生命周期感知收集（STOPPED 暂停）；局域网共享增加单文件上传上限（2 GB、保留 64 MB 可用空间）与共享根目录 canonicalPath 越界校验；全部残留 Material 按钮/图标按钮替换为 Win11 控件；列宽拖拽手柄补充无障碍语义与自定义动作 |
| **v2.6** | 2026-12-17 | 架构重构：`ExplorerUiState`、标签页、按键请求迁移到 `ExplorerViewModel`（`AndroidViewModel` + `StateFlow` 单一数据源），`MainActivity` 仅保留生命周期/启动器/广播与平台动作；选择、路径规范化、列头排序抽离到 `ExplorerStateLogic` 并补 8 项单测（共 24 项）；`WinExplorerScreen.kt` 按功能拆为工具栏/地址栏/侧栏/文件视图/文件项/状态栏，`WinExplorerDialogs.kt` 拆出预览窗格与此电脑面板，网络 UI 拆为 `NetworkPane.kt` 与 `NetworkDialogs.kt`；行为与界面保持不变 |
| **v2.5** | 2026-12-17 | 修复内容搜索结果不刷新（补全 `visibleItems` 记忆化键）、目录加载旧请求覆盖竞态（Job 取消 + 路径校验）、内容搜索协作取消；`visibleItems` 按 UiState 缓存；Office 作者改为后台异步补全；预览图片使用 RGB_565、文本预览支持编码探测与 64 KB 截断；新增文件列表键盘导航与 Ctrl+F / Ctrl+L；补齐 16 项 JVM 单元测试；依赖迁入 version catalog、清理 Lint 警告；局域网共享有界线程池、常量时间密码比较、请求行/请求头长度与数量上限；控件补充无障碍语义 |
| **v2.4** | 2026-12-17 | 菜单宽度改为按最宽内容自适应（`IntrinsicSize.Max`，136~272dp），不再固定撑满宽度，减少菜单右侧留白；菜单项文本取消 `weight(1f)` 强制拉伸，仅子菜单箭头使用弹性占位 |
| **v2.3** | 2026-12-17 | 对照 Windows 11 调整控件比例与圆角：菜单项收紧至 32dp 行高、16dp 图标、13sp 文字、200~288dp 宽度；复选框 20dp/4dp 圆角、单选 20dp、开关滑块 12dp，列表复选框统一替换 Material Checkbox；全界面圆角收敛为 Windows 体系（控件/列表行 4dp、浮层/对话框/卡片/选项卡 8dp，移除 6dp 圆角） |
| **v2.2** | 2026-12-17 | 详细信息列新增「创建日期」「作者」（含 Office 文档作者元数据、SMB 创建时间、排序/适配/列显隐/属性展示）；全部旧弹窗内部输入框、按钮、开关、单选框替换为 Win11 风格与动效；内容搜索扩展至更多文本/代码类型、docx/xlsx/pptx、GBK/UTF-16、Shizuku/SAF 流与 SMB（≤4 MB），本地上限提升至 32 MB |
| **v2.1** | 2026-12-17 | 硬件快捷键统一到 Activity 层，修复 F2/Delete 失效；新增 Delete 删除确认、Enter 打开、Alt+Enter 属性、Ctrl+Shift+N 新建文件夹、Alt+↑ 上级；复制/剪切/粘贴等全量快捷键；输入框编辑保护 |
| **v2.0** | 2026-12-17 | 下拉菜单字体跟随自定义字体设置；修复列头菜单勾选项文字空白；列宽适配增加平滑过渡动效 |
| **v1.9** | 2026-12-17 | 下拉菜单统一为 Win11 浮层，对话框接入进出场动画，标签关闭占位动画，窄屏侧栏抽屉动画 |
| **v1.0** | 2026-12-10 | 首个正式版：Windows 11 风格界面、Shizuku 特权管理、SMB 网络驱动器、HTTP/WebDAV 文件共享、Office 模板创建 |

---

## 常见问题排查 (FAQ)

1. **看不到 `Android/data` 或无法在目录内新建/粘贴？**
   - 请检查 Shizuku 是否已启动并在 WinExplorer 中授权；设备重启后需重新激活 Shizuku。
2. **按 `Delete` 没有删除文件？**
   - 请先选中文件/文件夹；删除前会弹出确认框，确认后才会真正删除。在搜索框或地址栏中输入文字时，`Delete` 会作为文本编辑键使用；点击文件列表或空白处即可恢复快捷键。
3. **插上 TF 卡或 U 盘后没有显示？**
   - 确认系统已识别并挂载该外置存储，在「此电脑」页面点击工具栏 **刷新** 重新枚举存储卷。
4. **局域网扫描不到 Windows 电脑？**
   - 确认设备与电脑处于同一网段（非访客隔离 Wi-Fi），电脑网络配置文件为“专用网络”并开启文件和打印机共享（TCP 445）。也可以直接点击 **映射网络驱动器** 手动输入 IP 连接。
5. **SMB 连接提示认证失败或超时？**
   - Windows 10/11 使用微软在线账号登录时，SMB 用户名通常需填写微软邮箱或本地账户对应的用户名与密码，或新建一个专门用于局域网共享的本地账户。
6. **自定义字体导入后没有生效？**
   - 请在「字体设置」中分别为中文/英文字体选择字体，点击「应用」或「确定」；若字体文件为特殊 `.ttc` 或损坏文件，可能回退为系统默认字体。
