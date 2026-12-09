# WinExplorer — Android 端 Windows 11 风格文件资源管理器

**WinExplorer** 是一款基于 **Jetpack Compose + Material 3** 构建的 Android 文件管理器，高度还原 **Windows 11 文件资源管理器** 的界面布局、Fluent 图标体系与键鼠交互习惯，并结合 **Shizuku** 特权服务、**SMB2/SMB3** 局域网协议以及内置 **HTTP/WebDAV 文件共享服务器**，实现手机、外置存储与 Windows 电脑之间的无缝文件管理与互传。

---

## 核心特性

### 1. Windows 11 视觉与字体体验
- **Fluent 矢量图标体系**：内置 Windows 11 风格文件夹、此电脑、磁盘驱动器、TF 卡/USB 驱动器、网络/映射网络驱动器以及 Microsoft Word / Excel / PowerPoint / PDF / 压缩包 / 音视频 / APK 矢量图标。
- **混排字体**：中文采用楷体（`res/font/kaiti.ttf`），英文与数字采用 Times New Roman（`res/font/times_*.ttf`），并完整适配浅色与深色主题。
- **经典资源管理器布局**：顶部命令工具栏 + 后退/前进/上级/刷新/面包屑地址栏 + 实时搜索框 + 左侧“快速访问 / 外置设备 / 网络与共享”导航窗格 + 底部状态栏。

### 2. 「此电脑」与外置设备识别
- 融合 Android `StorageManager` 与 Shizuku 特权挂载探测，准确识别：
  - **内部存储** (`/storage/emulated/0`)
  - **TF / SD 存储卡**
  - **USB OTG 外接存储设备**
  - **网络位置**（已映射的 SMB 网络驱动器）
- 自动监听外置存储插拔广播（`ACTION_MEDIA_MOUNTED` / `UNMOUNTED` / `EJECT`）实时刷新卷列表。

### 3. Shizuku 特权文件管理
- 通过 AIDL（`IFileService.aidl`）与 `Shizuku.UserService` 绑定独立特权进程（`FileUserService`），无需 Root 即可浏览并管理：
  - `/storage/emulated/0/Android/data`
  - `/storage/emulated/0/Android/obb`
  - 系统根目录 `/`（只读/受控访问）
- 采用 `ParcelFileDescriptor` 流式传输大目录与文件内容，避免 Binder 事务缓冲区溢出。

### 4. 丰富的视图、右键菜单与桌面级快捷键
- **8 种视图模式**：超大图标、大图标、中图标、小图标、列表、详细信息、平铺、内容。
- **排序与分组**：支持按名称、修改日期、类型、大小升/降序排序与分组；支持隐藏文件开关、文件扩展名显示开关、紧凑视图、项目复选框。
- **右窗格**：支持 **详细信息窗格** 与 **预览窗格**（文本/图片实时预览）。
- **右键菜单（支持鼠标右键与长按）**：
  - **文件/文件夹右键**：打开、打开方式、选择默认打开方式、复制、剪切、复制路径、共享、重命名、删除、属性。
  - **空白处右键**：查看、排序方式、分组依据、刷新、粘贴、新建（文件夹 / 文本文档）、在此共享目录、属性。
- **外部应用“打开方式”与“默认打开方式”**：按扩展名记住偏好应用，支持“仅一次”与“始终使用”。

### 5. 网络选项（局域网发现 & SMB2/SMB3 映射网络驱动器）
- **局域网设备扫描**：结合 Android NSD/mDNS（`_smb._tcp.` / `_http._tcp.`）与局域网 `/24` 网段并发端口探测（445 / 5280），自动发现局域网内的 Windows PC 与共享设备。
- **映射网络驱动器**：基于 `smbj:0.15.0` 实现 SMB2/SMB3 客户端，支持设置驱动器号（如 `Z:`）、直接输入 `\\192.168.1.10\Share` 自动解析、账号密码/域/来宾匿名登录、连接测试与配置持久化。
- **跨文件系统文件操作**：支持 SMB 目录浏览、新建、重命名、删除、预览打开，以及 **本地/Shizuku ↔ SMB** 双向递归复制、剪切与粘贴。

### 6. 文件共享中心（WebDAV / HTTP + 系统分享）
- **局域网文件共享服务器**：由 `LanShareService` 前台服务保活，内置多线程 `HTTP/1.1 + WebDAV` 服务器（默认端口 `5280`）：
  - 支持 **Windows 11 资源管理器直接挂载**（WebDAV `OPTIONS` / `PROPFIND` / `GET` / `PUT` / `MKCOL` / `DELETE` / `MOVE`）。
  - 支持 **浏览器直接访问**（带路径面包屑、在线下载/预览、读写模式下支持网页上传文件与新建文件夹）。
  - 支持共享“当前文件夹”或“选中的多个文件/文件夹”，支持 **只读 / 允许读写** 切换与 **可选密码保护（Basic Auth）**。
- **系统级分享**：选中文件后可通过 Android `FileProvider` 一键调用系统分享菜单发送给微信、QQ、邮件等应用。

---

## 环境要求与构建教程

### 开发环境
- **Android Studio**：支持 AGP 9.5+ 的最新版本
- **JDK**：Java 11 或更高版本
- **Android Gradle Plugin (AGP)**：`9.5.3`
- **Kotlin**：`2.2.10`
- **SDK 配置**：`minSdk = 26`（Android 8.0+），`compileSdk = 37`，`targetSdk = 37`

### 核心依赖
- Jetpack Compose BOM `2026.02.01` + Material 3 + `material-icons-extended:1.7.6`
- Shizuku SDK：`dev.rikka.shizuku:api:13.1.5`、`dev.rikka.shizuku:provider:13.1.5`
- SMB2/SMB3 客户端：`com.hierynomus:smbj:0.15.0`

### 编译与安装
1. 使用 Android Studio 打开项目目录 `WinExplorer`。
2. 等待 Gradle Sync 完成。
3. 连接 Android 设备或平板/模拟器后，点击 **Run `app`**；或通过命令行编译 Debug APK：
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Windows PowerShell 下执行：
   ```powershell
   .\gradlew.bat :app:assembleDebug
   ```
   生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

---

## 使用教程

### 一、配置 Shizuku（解锁 `Android/data` 与系统目录）
1. 在手机或平板上安装并启动 **Shizuku**（可通过无线调试、ADB 或 Root 启动）。
2. 打开 **WinExplorer**，若右下角状态栏提示未授权，点击顶部提示条或工具栏中的 **Shizuku 授权** 按钮并选择“始终允许”。
3. 授权成功后，底部状态栏会显示 `Shizuku 已连接 (Shell UID 2000)`，此时即可自由访问与编辑 `Android/data`、`Android/obb` 及外置存储。

### 二、连接 Windows 电脑共享文件夹（SMB 映射网络驱动器）
1. **在 Windows 电脑端开启共享**：
   - 右键需要共享的文件夹 → **属性** → **共享** → 点击 **高级共享** → 勾选“共享此文件夹”并设置权限（建议添加当前 Windows 账户的读取/更改权限）。
   - 确保电脑与手机处于**同一局域网 Wi-Fi** 下，且 Windows 防火墙允许“文件和打印机共享”。
2. **在 WinExplorer 中连接**：
   - 在左侧导航栏点击 **网络**，点击右上角 **扫描局域网**，发现电脑后直接点击卡片上的 **连接**。
   - 或点击 **映射网络驱动器**，填写驱动器号（如 `Z:`）、服务器 IP（如 `192.168.1.10`）和共享文件夹名称（也可在服务器框直接输入 `\\192.168.1.10\Shared` 自动拆分）。
   - 输入 Windows 用户名与密码（若开启了无密码来宾共享可勾选“使用来宾/匿名凭据”）。
   - 点击 **测试连接** 验证通过后，点击 **完成并连接**，即可像操作本地盘一样在手机与电脑之间复制、剪切、粘贴文件。

### 三、将手机文件夹共享给 Windows 电脑（文件共享）
1. 在 WinExplorer 中进入需要共享的目录（或先勾选/选中要共享的文件），点击顶部工具栏的 **共享**（或右键空白处/文件 → **共享...**）。
2. 在弹出的 **文件共享** 窗口中：
   - 设置共享名称与端口（默认 `5280`）。
   - 按需开启 **允许电脑上传、新建、修改与删除（读写模式）**。
   - 按需开启 **密码保护** 并设置用户名/密码。
3. 点击 **启动局域网共享**，界面会显示本机局域网地址（例如 `http://192.168.1.66:5280/`），点击 **复制地址**。
4. **在 Windows 11 电脑端访问**：
   - **方式 A（浏览器访问，最简单）**：在电脑浏览器地址栏粘贴 `http://192.168.1.66:5280/`，即可浏览、下载或网页上传文件。
   - **方式 B（资源管理器直接挂载为网络位置）**：
     1. 打开电脑「此电脑」→ 右键空白处 → **添加一个网络位置**。
     2. 输入共享地址 `http://192.168.1.66:5280/` 即可挂载到「此电脑」中直接拖拽文件。
     > **Windows WebDAV 小提示**：Windows 11 默认的 `WebClient` 服务出于安全策略，在通过 `http://`（非 HTTPS）挂载 WebDAV 时，若开启密码保护（Basic Auth）可能会被系统拦截。局域网内建议在安全可控的 Wi-Fi 下关闭密码保护直接挂载，或在浏览器中使用密码访问；如需在 Windows 允许 HTTP Basic Auth，可将注册表 `HKEY_LOCAL_MACHINE\SYSTEM\CurrentControlSet\Services\WebClient\Parameters\BasicAuthLevel` 设为 `2` 并重启 WebClient 服务。

### 四、常用键盘与鼠标快捷键（适配平板/外接键鼠）

| 快捷键 / 操作 | 功能说明 |
| :--- | :--- |
| `Ctrl + A` | 全选当前目录项目 |
| `Ctrl + C` / `Ctrl + X` / `Ctrl + V` | 复制 / 剪切 / 粘贴（支持本地与 SMB 跨端粘贴） |
| `Alt + ←` / `Alt + →` | 后退 / 前进 |
| `Backspace` | 返回上一级目录 |
| `F5` | 刷新当前目录 / 重新扫描网络 |
| `Esc` | 清除当前选中 |
| `Ctrl + 左键` / `Shift + 左键` | 多选 / 连续区间选择 |
| `右键`（文件或空白处） | 打开 Windows 风格上下文菜单 |

---

## 项目目录结构

```text
WinExplorer/
├── app/
│   ├── build.gradle.kts                      # 模块配置、Compose / AIDL / Shizuku / SMBJ 依赖
│   └── src/main/
│       ├── AndroidManifest.xml               # 权限声明、FileProvider、ShizukuProvider、LanShareService
│       ├── aidl/com/example/winexplorer/
│       │   ├── IFileService.aidl             # Shizuku 跨进程文件服务接口
│       │   ├── FileItemParcel.aidl
│       │   └── StorageVolumeParcel.aidl
│       ├── java/com/example/winexplorer/
│       │   ├── MainActivity.kt               # 主 Activity：状态管理、快捷键、SMB/本地/共享路由调度
│       │   ├── ExplorerModels.kt             # UI 状态模型、排序/分组、MIME 推断、SMB/共享数据类
│       │   ├── ShizukuServiceManager.kt      # Shizuku 连接生命周期、卷发现、AIDL/本地流式读写封装
│       │   ├── FileUserService.kt            # 运行在 Shizuku 特权进程中的文件服务端实现
│       │   ├── DefaultAppManager.kt          # 外部“打开方式”与扩展名默认应用持久化管理
│       │   ├── FileItemParcel.kt             # 文件项 Parcelable 模型
│       │   ├── StorageVolumeParcel.kt        # 存储卷 Parcelable 模型
│       │   ├── network/
│       │   │   ├── LanDiscoveryManager.kt    # NSD/mDNS + 局域网 445/5280 端口扫描
│       │   │   ├── SmbClientManager.kt       # SMB2/SMB3 客户端与网络驱动器配置存储
│       │   │   ├── LanShareServer.kt         # 多线程 HTTP/1.1 + WebDAV 服务器实现
│       │   │   └── LanShareService.kt        # 局域网共享前台保活服务与协调器
│       │   └── ui/
│       │       ├── WinExplorerScreen.kt      # 资源管理器主界面（工具栏、导航栏、视图、右键菜单、窗格）
│       │       ├── WinExplorerDialogs.kt     # 此电脑视图、新建/重命名/删除/属性/打开方式弹窗
│       │       ├── WinExplorerNetworkUi.kt   # 网络视图、映射网络驱动器弹窗、文件共享配置弹窗
│       │       └── theme/                    # Win11 配色、楷体 + Times New Roman 字体排版与主题
│       └── res/
│           ├── drawable/                     # Windows 11 Fluent 矢量图标与 Office/网络图标
│           ├── font/                         # kaiti.ttf、times_*.ttf 字体资源
│           └── xml/file_paths.xml            # FileProvider 分享缓存路径配置
├── gradle/libs.versions.toml                 # 版本目录
└── README.md                                 # 项目说明与使用教程
```

---

## 常见问题排查 (FAQ)

1. **看不到 `Android/data` 或无法在目录内新建/粘贴？**
   - 请检查系统是否已启动 Shizuku 服务，并在 WinExplorer 中授予权限；若设备已重启，需重新激活 Shizuku。
2. **插上 TF 卡或 U 盘后没有显示？**
   - 请确认系统通知栏已识别并挂载该外置存储，在“此电脑”页面点击工具栏 **刷新** 即可重新枚举存储卷。
3. **局域网扫描不到 Windows 电脑？**
   - 确认手机与电脑处于同一网段（非访客隔离 Wi-Fi），且电脑网络配置文件已设为“专用网络”并开启了文件和打印机共享（TCP 445 端口）。也可以直接点击 **映射网络驱动器** 手动输入电脑的局域网 IP 进行连接。
4. **SMB 连接提示认证失败或超时？**
   - Windows 10/11 使用微软在线账号登录时，SMB 用户名通常需要填写微软邮箱或本地用户名对应的账户密码，或先在电脑端新建一个专门用于局域网共享的本地账户。
