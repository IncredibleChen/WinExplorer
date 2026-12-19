# WinExplorer — Windows 11-Style File Manager for Android

[简体中文](README.md) | **English**

**WinExplorer** is an Android file manager built with **Kotlin + Jetpack Compose + Material 3**. It recreates the Fluent visuals, flyout motion and keyboard/mouse workflow of **Windows 11 File Explorer**, and combines **Shizuku** privileged access, **SMB2/SMB3** network drive mapping and a built-in **HTTP / WebDAV file sharing server** to deliver a desktop-class file management experience on tablets, desktop-mode devices and large screens.

> Current version: **v4.4** (`versionName 4.4` / `versionCode 31`) · Latest APK available at [Releases](https://github.com/IncredibleChen/WinExplorer/releases/latest)

---

## Download & Installation

- Download the latest APK `WinExplorer-v4.4-release.apk` from [Releases](https://github.com/IncredibleChen/WinExplorer/releases/latest); if the Release page is not yet updated to v4.4, build from source using the instructions below.
- The Release build is optimized with R8 minification and resource shrinking, weighs about **1.95 MB**, and is signed with the debug key (APK Signature Scheme v2/v3) for direct installation.
- Requirements: **Android 8.0+ (minSdk 26)**.

---

## Key Features

### 1. Windows 11 Visuals & Interaction
- **Fluent icon set**: built-in Windows 11-style vector icons for folders, This PC, disks, TF/USB drives, network, Microsoft Word / Excel / PowerPoint / PDF / archives / audio & video / APK (`ui/AppIcons.kt`).
- **Win11 flyouts & dialogs**: dropdown menus, context menus and submenus share 8dp rounded corners, 1dp borders, 12–16dp shadows and Fluent deceleration enter/exit animations (`Win11Flyout.kt`, `Win11Menus.kt`); dialogs finish their exit animation before being removed. Every legacy dialog has been migrated to Win11-styled controls (`Win11Controls.kt`) with focus underlines, hover/press color transitions, press-scale feedback and expand/collapse form animations.
- **Complete layout**: command toolbar, tab bar, back/forward/up/refresh and breadcrumb address bar, live search box, left navigation pane (Quick Access / external devices / Network), file area, right details/preview pane and status bar.
- **Light / dark themes**: colors come from the Win11 design tokens in `ui/theme/Color.kt`.

### 2. Tabs & Multi-Window
- In-app tabs: create, switch, close and context menus, with a placeholder exit animation when closing.
- Windows 11 style tab dragging (drag any tab with mouse/touch past touch slop to start system DragAndDrop):
  - Drop on another WinExplorer window's tab bar: the left/right half of the tab under the cursor (32% edge zones) decides insertion before or after that tab, with a 2dp accent insertion indicator while hovering. Releasing merges the tab into the target window, activates it and shows its content while both windows' tabs appear in the tab bar; the source window removes the tab or closes itself if it was the only tab.
  - Leaving the original position by the detach distance while dragging (72dp vertically out of the tab strip): the system drag ends immediately and the tab pops out into its own window, without dragging outside the window or releasing first.
  - Releasing without an accepting window: if the drag left the source window, or the release position is at least 72dp away from the original position (any direction), the tab pops out into a separate window (migrating full tab state; multi-tab source removes the tab, single-tab source moves and closes).
  - Releasing near the original position or cancelling: the tab stays unchanged and the indicator clears; the context menu "Open tab in new window" and `Ctrl+N` remain available.
- Tab state is preserved across windows: path, items, back/forward stacks, selection, search query and view settings travel with the tab; same-origin tabs are deduplicated.
- Multiple windows share the same manager instances, with reference-counted Shizuku client lifecycle; standard fullscreen mode launches a new task, while freeform/desktop mode shows floating windows.

### 3. Views & Column Management
- **8 view modes**: extra-large icons, large icons, medium icons, small icons, list, details, tiles and content; plus compact view, item checkboxes, show file extensions, show hidden files and other display options.
- **Sorting & grouping**: sort by name, date modified, type or size ascending/descending, and group by column.
- **Details columns**: **Name, Date modified, Type, Size, Date created, Author** (6 columns); resize adjacent columns with 8dp drag handles, double-click to auto-fit the left column; right-click/long-press the header to choose visible columns (Name is always visible).
  - **Date created**: reads the file system status timestamp (`st_ctime`) with NIO `creationTime` fallback; SMB uses the remote `creationTime`.
  - **Author**: Office documents (docx / xlsx / pptx) read `dc:creator` from `docProps/core.xml`; other files show the system owner (`root` / `system` / `media_rw` / `u0_aXXX`, etc.). Properties dialog and the right details pane display both fields as well.
- **"Fit columns to content"**: supports fitting a single column or all columns, with a 240ms Fluent-curve transition; dragging stays instant.
- **Narrow-screen adaptation**: hides the Type column when space is insufficient, collapses toolbar/address bar into compact layouts and turns Quick Access into a drawer.

### 4. File Operations & Creation
- Create folders, blank files and Word / Excel / PowerPoint template documents (opened via WPS after creation).
- Cut, copy, paste, copy path, rename, delete (with confirmation), properties, Open with, set default app.
- Opening a file: when a default app is set for the extension it launches directly with that app; otherwise the "Open with" dialog lists available apps with a "Set as default" checkbox (checked on first open) and a confirm action to set default and open or open once; a stale default is cleared automatically and falls back to the picker.
- **Built-in text / code editor**: right-click a text file → "Edit text"; monospace editor with basic syntax highlighting (comments / strings / keywords / numbers; Kotlin, Java, C-family, JS/TS, Python, Shell, JSON, XML/HTML, Markdown, YAML, SQL); detects and preserves UTF-8 / UTF-8 BOM / UTF-16 / GBK when saving; files over 2 MB open read-only with the first 256 KB, very long text disables highlighting to stay smooth; remote files open read-only.
- **Archive browsing & selective extraction**: right-click an archive → "Browse archive" to inspect the tree without full extraction (ZIP / 7Z / TAR / RAR, directories first, filterable), preview text entries inline, then extract only the selected files/folders (structure preserved) into the archive's folder with progress, cancel, Zip-Slip protection and an LRU index cache.
- **Built-in terminal / ADB Shell**: toolbar "Terminal" button or blank-area context menu "Open in terminal", starting in the current directory; runs commands through Shizuku Shell with a dark monospace terminal, quick commands, clear, 15 s timeout and 256 KB output cap.
- **Space analysis & duplicate finder**: "··· → Space analysis" or blank-area context menu; shows total usage, category ratio bars, top 30 largest files with filter (name / path / extension / category) and locate; "Find duplicates" hashes only same-size candidates with SHA-256, keeps the first of each group by default, lets you select and confirm-delete the other copies.
- **More remote protocols & unified connection management**: new WebDAV client (PROPFIND listing / GET / PUT / MKCOL / DELETE / MOVE, Keystore AES-GCM credentials); the Network page adds "Connection manager" for SMB and WebDAV connections (add / edit / delete / test / open); WebDAV locations can be browsed, previewed, uploaded to, downloaded from, renamed, deleted, created and navigated via breadcrumbs.
- Cross-filesystem copy, cut, paste, rename and delete between local storage, external storage and SMB network paths.
- `Ctrl+Click` multi-select, `Shift+Click` range select, select all and clear selection.

### 5. Archive & Extraction
- **Create archives**: ZIP, 7Z, TAR.
- **Extract**: ZIP, 7Z, TAR, RAR (RAR extraction only; creating RAR is not supported).
- Built-in Zip Slip path traversal protection, UTF-8 / GBK filename fallback, rollback on failure, supporting local / Shizuku / SAF / SMB sources.

### 6. Right Preview Pane
- Zoomable image preview, direct text preview and embedded video playback.
- **Word / Excel / PowerPoint** native parsing preview: docx heading levels and paragraphs, xlsx spreadsheet grid, pptx slide cards.
- **PDF** paged rendering via system `PdfRenderer` with page navigation.
- The preview pane collapses to a 34dp strip and expands again on click.

### 7. Custom Fonts
- Import `.ttf` / `.otf` / `.ttc` fonts; view name, size, modified date and delete fonts in the Font List tab.
- Configure Chinese and Latin fonts separately, combined with `FontFamily + CustomFallbackBuilder` fallback.
- Live preview; applied fonts affect main UI text as well as dropdown/context menus.
- Font files are stored in the app's private `files/fonts/` directory; settings persist in `winexplorer_fonts`.

### 8. Folder Options
- **General**: startup location, browse folders in the same/different window, single- or double-click to open, privacy (recent files, common folders, clear history).
- **View**: apply to all folders, reset folders, navigation pane, compact view, item checkboxes, hide protected items, hide extensions and other advanced display settings.
- **Search**: live filename filtering; optional "Always search file names and contents" covers text/code/config files (auto-detecting UTF-8, UTF-16 and GBK, local ≤32 MB) and Office Open XML documents (docx / xlsx / pptx text extraction, local ≤32 MB). Restricted folders are read as streams through Shizuku / SAF, while SMB paths download candidate files ≤4 MB before searching.

### 9. This PC & Storage Devices
- Combines Android `StorageManager`, SAF grants and Shizuku privileged mount probing to detect internal storage, TF/SD cards, USB OTG devices and network locations.
- Listens to external storage mount/unmount broadcasts for live volume refresh; supports ejecting external volumes through Shizuku (`sm unmount`).

### 10. Shizuku Privileged File Management
- Binds an isolated privileged process (`FileUserService`) via AIDL (`IFileService.aidl`) and `Shizuku.UserService`, allowing access without Root to:
  - `/storage/emulated/0/Android/data`
  - `/storage/emulated/0/Android/obb`
  - system root `/` (controlled access)
- Streams large directories and files through `ParcelFileDescriptor` to avoid Binder transaction buffer overflow.

### 11. Networking (SMB Mapping / LAN Discovery / File Sharing)
- **LAN device discovery**: NSD/mDNS (`_smb._tcp.` / `_http._tcp.`) plus `/24` port probing (445 / 5280).
- **Map network drive**: SMB2/SMB3 client built on `smbj:0.15.0`, supporting drive letters, `\\192.168.1.10\Share` path parsing, username/password/domain/guest login, connection test and persisted profiles.
- **LAN file sharing**: built-in multi-threaded HTTP/1.1 + WebDAV server (default port `5280`):
  - Mountable from Windows Explorer or any browser (`OPTIONS` / `PROPFIND` / `GET` / `PUT` / `MKCOL` / `DELETE` / `MOVE`);
  - Read-only / read-write switching and optional Basic Auth password protection;
  - Share the current folder or multiple selected files/folders;
  - System share via `FileProvider` and the Android share sheet.

### 12. Architecture & State Management
- **ViewModel + StateFlow**: `ExplorerViewModel` (`AndroidViewModel`) holds `ExplorerUiState`, the tab list, active tab and key-request counters in `StateFlow` as the single source of truth; `MainActivity` keeps only lifecycle, permission/SAF launchers, system broadcasts and external app launching, injecting them into the ViewModel through callbacks.
- **Pure state logic**: path normalization, click/Shift/Ctrl selection, checkbox toggling and header sort toggling are extracted into `ExplorerStateLogic` and covered by JVM unit tests (24 tests in total).
- **Feature-split UI**: `CommandToolbar.kt` (toolbar & status banner), `AddressBar.kt` (navigation & search), `SidebarPane.kt` (sidebar), `FileViewport.kt` (file view, headers, blank-area menu), `FileItemViews.kt` (item rows/cards & context menu), `ExplorerStatusBar.kt` (status bar), `PreviewPane.kt` (preview/details pane), `ThisPcPane.kt`, `NetworkPane.kt` / `NetworkDialogs.kt`, `WinExplorerDialogs.kt`, etc. for faster incremental builds and easier maintenance.

### 13. Display Adaptation (4K / High Refresh Rate)
- **4K / high-DPI UI scaling**: "Folder Options → Display" offers "Auto (4K optimized)" plus 360p / 720p / 1080p / 2K / 4K presets. Auto mode scales the UI up to 1.75× when the window's long side is ≥ 3200 px, based on screen pixels and system density; manual presets derive the scale as "window long-side pixels ÷ target resolution long side (360p=640 / 720p=1280 / 1080p=1920 / 2K=2560 / 4K=3840)" clamped to 0.5×–2.0× (e.g. 1080p on a 4K screen gives 2.0×, 4K on a 4K screen gives native 1.0×); scaling applies to both controls and text via `LocalDensity`. All UI icons are vector assets and stay sharp at 4K.
- **Frame rate limit**: System default / 144 / 120 / 90 / 60 / 30 Hz. It prefers the highest display mode of the same physical resolution that does not exceed the target (`preferredDisplayModeId`) and falls back to `preferredRefreshRate` when unavailable. Changes apply immediately and are re-applied when returning to the foreground.

---

## Requirements & Build

### Development Environment
- **Android Studio**: latest version supporting AGP 9.5+
- **JDK**: Java 11 or newer
- **Android Gradle Plugin**: `9.5.3`
- **Kotlin**: `2.2.10`
- **SDK**: `minSdk = 26` (Android 8.0+), `compileSdk = 37`, `targetSdk = 37`

### Key Dependencies
- Jetpack Compose BOM `2026.02.01` + Material 3 + `material-icons-core`
- Shizuku SDK: `dev.rikka.shizuku:api:13.1.5`, `dev.rikka.shizuku:provider:13.1.5`
- SMB2/SMB3 client: `com.hierynomus:smbj:0.15.0`
- Archives: `org.apache.commons:commons-compress:1.27.1`, `org.tukaani:xz:1.10`, `com.github.junrar:junrar:8.1.2`, `org.slf4j:slf4j-nop:2.0.18`

### Build & Install
1. Open the `WinExplorer` project in Android Studio and wait for Gradle Sync.
2. Connect a device and click **Run `app`**, or build from the command line:

```bash
# Debug APK
./gradlew :app:assembleDebug

# Release APK (R8 minification + resource shrinking, unsigned by default)
./gradlew :app:assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk` (sign with `zipalign` + `apksigner` before distribution)

---

## Usage Guide

### 1. Set Up Shizuku (Unlock `Android/data` and System Directories)
1. Install and start **Shizuku** on your phone or tablet (via wireless debugging, ADB or Root).
2. Open **WinExplorer** and grant Shizuku permission when the top banner appears ("Allow all the time").
3. Once the status bar shows `Shizuku 已连接 (Shell UID 2000)`, you can browse and manage `Android/data`, `Android/obb`, external storage and eject external volumes.

### 2. Connect to a Windows Shared Folder (SMB Network Drive)
1. **Enable sharing on Windows**:
   - Right-click the folder → **Properties** → **Sharing** → **Advanced Sharing** → enable "Share this folder" and set permissions.
   - Keep the device and PC on the same LAN and allow "File and Printer Sharing" through the firewall.
2. **Connect from WinExplorer**:
   - Tap **Network** in the left pane, scan the LAN and tap **Connect** on the discovered PC.
   - Or tap **Map network drive**, enter a drive letter (e.g. `Z:`), server IP and share name (you may also paste `\\192.168.1.10\Shared` directly to auto-split).
   - Enter the Windows username and password (check "Use guest/anonymous credentials" for guest shares).
   - Tap **Test connection**, then **Finish & connect** to browse, copy, cut, paste, rename and delete like a local disk.

### 3. Share a Folder from Phone to Windows PC (WebDAV / HTTP)
1. Open the folder to share (or select files first) and tap **Share** in the toolbar (or right-click → **Share...**).
2. In the **File sharing** dialog, set the share name and port (default `5280`), and enable read-write mode and password protection as needed.
3. Tap **Start LAN sharing**; the dialog shows the local URL (e.g. `http://192.168.1.66:5280/`, switching to another port automatically if 5280 is busy) with a **Copy address** button. The address refreshes every 4 seconds while sharing so a Wi-Fi reconnect or DHCP change is reflected; if no Wi-Fi is connected the share card warns that only the phone itself can reach it (`127.0.0.1`).
4. **Access from Windows**:
   - **Option A (browser)**: paste `http://192.168.1.66:5280/` into a browser to browse, download or upload files.
   - **Option B (map as network location)**: open This PC → right-click empty area → **Add a network location** → enter the share URL. You can also tap **Windows mount** on the share card: the dialog runs an on-device HTTP self-check of the share URL, lists all candidate addresses and a loopback self-test URL, and provides a "PC browser cannot open the page" checklist (same subnet / AP isolation / proxy / port) plus a prefilled PC-side port reachability check (`Test-NetConnection` + `curl.exe`) to tell a firewall/isolation block from an HTTP issue before the prefilled "prepare and map" command.
     > **Windows WebDAV tip**: "The folder you entered does not appear to be valid" (or `net use` failing with system error 67 "The network name cannot be found") usually means Windows 11 did not start the WebDAV redirector service (`WebClient`). Run the one-shot "prepare and map" command from the in-app help dialog in an elevated PowerShell (starts `WebClient`, sets `BasicAuthLevel=2` when password protection is on, then runs `net use` with credentials). For manual steps: Run `Set-Service -Name WebClient -StartupType Automatic; Start-Service -Name WebClient` in an elevated PowerShell. If password protection is enabled, also run `reg add "HKLM\SYSTEM\CurrentControlSet\Services\WebClient\Parameters" /v BasicAuthLevel /t REG_DWORD /d 2 /f` and restart the `WebClient` service on a trusted LAN (Basic credentials travel in plaintext over HTTP; use HTTPS or disable the password on untrusted networks). Windows caches failures for about 60 seconds, so retry after a short wait.

### 4. Archive, Extract & Preview
- **Compress**: select files/folders → toolbar "More" or right-click → **Compress to...** → choose ZIP / 7Z / TAR and enter a name.
- **Extract**: select an archive → right-click → **Extract to...**; supports ZIP / 7Z / TAR / RAR with Chinese filename encoding fallback.
- **Preview**: enable the right preview pane (View → Preview pane) and select images, text, video, PDF or docx / xlsx / pptx to inspect; the pane collapses to a strip.

### 5. Custom Fonts & Folder Options
- **Font settings**: toolbar `···` → **Font settings...**; import ttf / otf / ttc, choose Chinese and Latin fonts separately, preview live in the Preview tab and apply to the UI and dropdown menus.
- **Folder options**: toolbar `···` → **Folder options...**; adjust startup location, open behavior, display options and search behavior across General / View / Search tabs, with "Apply to folders" and "Reset folders".

### 6. Keyboard & Mouse Shortcuts (Tablets / External Keyboards)

| Shortcut / Action | Function |
| :--- | :--- |
| `Delete` / `Ctrl + D` / `Shift + Delete` | Delete selected items (confirmation dialog) |
| `F2` | Rename selected item (single selection) |
| `F5` | Refresh current folder / rescan network |
| `Enter` | Open selected item (single selection) |
| `Alt + Enter` | Show properties of selected item (single selection) |
| `Backspace` | Go to parent folder |
| `Alt + ←` / `Alt + →` / `Alt + ↑` | Back / Forward / Up |
| `Ctrl + A` | Select all items in the current folder |
| `Ctrl + C` / `Ctrl + X` / `Ctrl + V` | Copy / Cut / Paste (including local ↔ SMB) |
| `Ctrl + T` / `Ctrl + W` / `Ctrl + Tab` | New tab / Close current tab / Next tab |
| `Ctrl + N` | Open current folder in a new window |
| `Ctrl + Shift + N` | New folder |
| `↑` / `↓` / `PageUp` / `PageDown` / `Home` / `End` | File list keyboard navigation (`Shift + ↑/↓` extends selection, auto-scrolls into view) |
| `Ctrl + F` | Expand and focus the search box |
| `Ctrl + L` | Enter and focus the address bar editor |
| `Esc` | Clear search query; otherwise clear selection; cancel/clear text in inputs |
| `Ctrl + Click` / `Shift + Click` | Multi-select / range select |
| Right-click (item or empty area) | Open Windows-style context menu |

> Hardware shortcuts are handled centrally in `MainActivity.dispatchKeyEvent` and do not rely on Compose focus; when the address or search field is focused, editing keys are passed to the input field automatically.

---

## Project Structure

```text
WinExplorer/
├── app/
│   ├── build.gradle.kts                          # Module config & dependencies (Compose / Shizuku / SMBJ / archives)
│   ├── proguard-rules.pro                        # Release R8 rules
│   └── src/main/
│       ├── AndroidManifest.xml                   # Permissions, FileProvider, ShizukuProvider, LanShareService
│       ├── aidl/com/example/winexplorer/
│       │   ├── IFileService.aidl                 # Shizuku cross-process file service interface
│       │   ├── FileItemParcel.aidl
│       │   └── StorageVolumeParcel.aidl
│       ├── java/com/example/winexplorer/
│       │   ├── MainActivity.kt                   # Activity host: lifecycle, permission/SAF launchers, broadcasts, external app launching & action routing
│       │   ├── ExplorerViewModel.kt              # ViewModel + StateFlow: UI state, tabs, navigation/selection/sorting, directory loading & content search
│       │   ├── TabMergeLogic.kt                  # Cross-window tab merge pure logic: drop-zone resolution, insertion order, dedup, ClipData codec
│       │   ├── TabTransferRegistry.kt            # Cross-window tab handoff registry: pop-out state handoff, drag payload and merge outcome
│       │   ├── ExplorerStateLogic.kt             # Pure state logic (selection / path normalization / sort toggle), JVM-testable
│       │   ├── ExplorerDialogStates.kt           # Open-with / Office-created dialog state (survives config changes)
│       │   ├── DisplaySettingsLogic.kt           # 4K UI scale & frame-rate mode selection pure logic (JVM-testable)
│       │   ├── WinExplorerApp.kt                 # Application: singleton managers & Shizuku ref-counting
│       │   ├── ExplorerModels.kt                 # UI state, sorting/grouping, enums, formatting helpers
│       │   ├── FileItemParcel.kt                 # File item Parcelable model
│       │   ├── StorageVolumeParcel.kt            # Storage volume Parcelable model
│       │   ├── ShizukuServiceManager.kt          # Shizuku lifecycle, volume discovery, streaming I/O wrappers
│       │   ├── FileUserService.kt                # Privileged process file service implementation
│       │   ├── SafVolumeManager.kt               # SAF storage grants & access
│       │   ├── DefaultAppManager.kt              # Open-with & default app persistence
│       │   ├── FolderOptionsManager.kt           # Folder options persistence & DetailsColumnStore for column widths/visibility
│       │   ├── FontSettingsManager.kt            # Custom font import, persistence & FontFamily fallback
│       │   ├── ArchiveManager.kt                 # ZIP/7Z/TAR creation & ZIP/7Z/TAR/RAR extraction
│       │   ├── ContentSearch.kt                  # Content search: streaming text decoding, Office OOXML text extraction
│       │   ├── FileMetadata.kt                   # Creation date & author (Office core.xml / system uid)
│       │   ├── OfficePreviewParser.kt            # docx / xlsx / pptx parsing
│       │   ├── OfficeTemplateHelper.kt           # Create Office templates and open with WPS
│       │   ├── PdfPreviewRenderer.kt             # PDF page-by-page bitmap rendering
│       │   ├── network/
│       │   │   ├── LanDiscoveryManager.kt        # NSD/mDNS + LAN 445/5280 port scanning
│       │   │   ├── SmbClientManager.kt           # SMB2/SMB3 client & connection profile storage
│       │   │   ├── LanShareServer.kt             # Multi-threaded HTTP/1.1 + WebDAV server
│       │   │   └── LanShareService.kt            # Foreground service & coordinator for LAN sharing
│       │   └── ui/
│       │       ├── WinExplorerScreen.kt          # Main screen root layout & dialog state orchestration
│       │       ├── CommandToolbar.kt             # Command toolbar, status banner & menu entries
│       │       ├── AddressBar.kt                 # Navigation bar, breadcrumb address bar & search box
│       │       ├── SidebarPane.kt                # Sidebar & quick-access items
│       │       ├── FileViewport.kt               # File view dispatch, column headers, blank-area menu & pointer handling
│       │       ├── FileItemViews.kt              # Detail rows / list / tiles / content / icon cards & item context menu
│       │       ├── ExplorerStatusBar.kt          # Bottom status bar
│       │       ├── PreviewPane.kt                # Right preview / details pane & file previews
│       │       ├── ThisPcPane.kt                 # "This PC" drive list & capacity cards
│       │       ├── NetworkPane.kt                # Network view, share status cards, drive/host cards
│       │       ├── NetworkDialogs.kt             # Map network drive & file sharing dialogs
│       │       ├── WinExplorerDialogs.kt         # Open-with / compress / text input / delete / properties / Office-created dialogs
│       │       ├── ExplorerTabBar.kt             # Tab bar (create/switch/close/drag merge across windows & insertion indicator)
│       │       ├── DetailsColumns.kt             # Column width model, resize handles, header menu, choose columns
│       │       ├── Win11Flyout.kt                # Win11 flyout menu core (positioning/motion/menu rows)
│       │       ├── Win11Menus.kt                 # DropdownMenu/DropdownMenuItem/AlertDialog compatibility & dialog animation
│       │       ├── Win11Controls.kt              # Win11 text fields/buttons/switches/radios/chips with motion
│       │       ├── FontSettingsDialog.kt         # Font settings dialog & shared Win11 dialog components
│       │       ├── FolderOptionsDialog.kt        # Folder options dialog
│       │       ├── AppIcons.kt                   # Custom ImageVector icons
│       │       └── theme/                        # Color.kt / Theme.kt / Type.kt
│       └── res/
│           ├── drawable/                         # App icon and Fluent vector assets
│           ├── mipmap-*/                         # Launcher icons
│           └── xml/file_paths.xml                # FileProvider share cache paths
├── gradle/libs.versions.toml                     # Version catalog
├── README.html                                   # Offline HTML manual (Chinese)
├── README.md                                     # Chinese README
└── README_EN.md                                  # English README
```
---

## Known Limitations

1. **Multi-window depends on desktop mode**: in standard fullscreen mode a new window is a separate task; floating windows require tablet freeform/desktop mode. Same-screen split is not integrated.
2. **Content search scope**: covers common text/code/config files and docx / xlsx / pptx documents; local read limit is 32 MB, SMB searches only candidate files ≤4 MB; PDF, encrypted documents and other binary formats are not content-matched.
3. **RAR is extraction-only**; creating RAR archives is not supported.
4. **Creation date / author sources**: external storage and SAF document providers may not expose creation time (shown as `-`); for regular files "Date created" may reflect inode status-change time on some file systems; SAF and SMB files may have no author information (shown as `-`).
5. **Custom font compatibility**: some complex `.ttc` fonts may fail to build a platform `FontFamily` on API 29+ and automatically fall back to the system default font.

---

## Version History

| Version | Date | Highlights |
| :--- | :--- | :--- |
| **v4.4** | 2026-12-19 | Enhanced Windows mount troubleshooting: added a prefilled PC-side port reachability command (`Test-NetConnection <host> -Port <port>; curl.exe -v --max-time 5 <url>`) and checklist notes for ping-works-but-TCP-blocked cases (router AP/client isolation, PC security software, VPN or virtual adapters such as natpierce, phone hotspot comparison); 1 new `buildPortTestCommand` unit test (85 total) |
| **v4.3** | 2026-12-19 | Fixed hard-to-diagnose unreachable share URLs: while sharing, the URL list refreshes every 4 seconds from the current network interfaces (Wi-Fi reconnect / DHCP IP change no longer requires restarting the share); interface enumeration skips cellular / VPN / Wi-Fi Direct NICs and prefers `wlan0` / `eth0`; the share card warns when only loopback is available; the "Windows mount" dialog now runs an on-device HTTP self-check, lists multiple candidate URLs and a phone-local test URL (`127.0.0.1:port`), and includes a browser-cannot-connect checklist; 1 new `localLoopbackUrl` unit test (84 total) |
| **v4.2** | 2026-12-19 | Upgraded the "Windows mount" help to fully prefilled commands: a one-shot "prepare and map" elevated command (starts `WebClient`, sets `BasicAuthLevel=2` and restarts the service when password protection is on, then runs `net use` with username/password/drive already filled), a fallback UNC command (`\\host@port\DavWWWRoot`), and troubleshooting for system error 67; enabling "password-protected sharing" now auto-generates a 6-character password (editable) that is embedded into the mount commands; the WebDAV connection form derives its display name from the URL automatically; 6 new `ShareHelpLogic` unit tests (83 total) |
| **v4.1** | 2026-12-19 | Fixed Windows "Add a network location" rejecting the built-in share ("The folder you entered does not appear to be valid"): WebDAV PROPFIND responses now return the full IIS-style property set required by Windows MiniRedirector (`D:resourcetype`, `getcontentlength` including 0 for collections, `getcontenttype`, `getlastmodified` in RFC 1123 GMT, `creationdate` ISO 8601, `getetag`, `supportedlock`, `lockdiscovery`), every element uses an explicit `D:` prefix and `text/xml; charset="utf-8"`, and OPTIONS/LOCK/207/GET/HTML/error responses add `Date`, `MS-Author-Via: DAV` and `Timeout` headers; the network share card adds a "Windows mount" help dialog with copyable address, `net use` command, `WebClient` startup and `BasicAuthLevel=2` commands; default share name shows internal storage for `/storage/emulated/0`; 10 new unit tests for `WebDavXml` and `ShareHelpLogic` (77 total) |
| **v4.0** | 2026-12-19 | Feature expansion & performance: built-in text/code editor (syntax highlighting, UTF-8/UTF-16/GBK detection and save, read-only truncation for large files, highlighting off for huge text); archive browsing & selective extraction (ZIP/7Z/TAR/RAR tree, filter, inline preview, extract selected with progress/cancel/Zip-Slip protection, LRU index cache); built-in terminal/ADB Shell (AIDL `execShellCommand`, toolbar button and blank-area "Open in terminal", current directory default, timeout and output caps); space analysis & duplicate finder (category bars, top 30, filter/locate, SHA-256 on same-size candidates, keep-one-per-group default, confirmed deletion); WebDAV client and unified remote connection manager (Keystore-encrypted credentials, browse/upload/download/rename/delete/mkdir/create/paste); performance (archive cache, read caps, scan caps/throttled progress, terminal output cap, streaming WebDAV with timeouts); 19 new unit tests (67 total) |
| **v3.5** | 2026-12-19 | Upgraded file opening: a previously configured default app (remembered per extension) is used directly; otherwise the "Open with" dialog lists apps with a "Set as default" checkbox (checked on first open) and confirm actions "Set default and open / Open once"; when reopening via "Open with..." with an existing default the checkbox stays unchecked to avoid accidental changes; "Choose default app" mode still only stores the default; added `DefaultAppPickerLogic` and 2 unit tests (48 total) |
| **v3.4** | 2026-12-19 | Fixed stale directory loading state when switching/closing tabs or navigating: switching tabs cancels the pending directory load, a tab snapshot still marked `isLoading` reloads its interrupted directory when restored (`ExplorerStateLogic.resumeTabLoading`), and stale loading flags on virtual roots are cleared; new/close tab and back/forward/navigate clear loading state and cancel the old load job; merging/pop-out restores no longer carry a stale loading flag (2 new unit tests, 46 total) |
| **v3.3** | 2026-12-19 | Fixed missing external USB drive capacity and occasional empty folders after refresh: volume discovery now probes `/mnt/media_rw` mount points via `StatFs` without requiring a readable directory listing (Shizuku service and `/proc/mounts` scan), the app also tries direct `StatFs` on candidate paths, SAF root capacity lookup is hardened (root id trim, fstatvfs on root/dirs/files, larger traversal), and same-path volumes are merged to backfill capacity; `FileUserService.lastError` is now volatile instead of ThreadLocal so errors survive the Binder thread pool, `listDirectorySync` no longer falls back to `listFiles` which could report access failure as an empty folder; local fallback refuses FUSE pseudo-empty listings for Scoped Storage restricted paths (external volumes, Android/data, Android/obb); discovered external volume ids accumulate to avoid re-triggering auto authorization on flapping scans; the drive tile now derives free space from the same used-bytes basis as the bar and wraps to two lines |
| **v3.2** | 2026-12-19 | Upgraded tab detach logic from "release outside the window" to "leaving the original position by a set distance (72dp)": during a drag, moving 72dp vertically out of the tab strip immediately cancels the system drag and pops the tab out into its own window; on release without a merge, detaches if the drag left the source window or ended at least 72dp from the original position (any direction), while releasing near the original position still cancels; horizontal drags along the tab strip do not trigger live detach, preserving cross-window merge; added `TabMergeLogic.shouldDetachDuringDrag` / `shouldDetachOnRelease` and 2 unit tests (43 total) |
| **v3.1** | 2026-12-19 | Fixed cross-window tab merge not triggering at all: in `ACTION_DRAG_STARTED` the platform only provides `ClipDescription` (`ClipData` is null), so the previous `shouldStartDragAndDrop` always rejected the drag; the encoded drag identity is now carried in `ClipDescription.label` and `ACTION_DROP` accepts label or ClipData, restoring source self-tracking and target tab-bar drop/insertion indicator |
| **v3.0** | 2026-12-19 | Windows 11 style cross-window tab drag: dragging any tab past touch slop starts system DragAndDrop; dropping on another window's tab bar inserts before/after the tab under the left/right half with a 2dp accent insertion indicator, merges tabs, activates and shows the dropped tab's content while the source removes it (or closes if it was the only tab); releasing outside the source window falls back to popping out a new window; cancelling inside keeps the tab unchanged; full tab state (path, back/forward stacks, selection, search, view settings) travels with the tab and same-origin tabs are deduplicated; added `TabMergeLogic`, `TabTransferRegistry` and 9 unit tests (41 total) |
| **v2.9** | 2026-12-18 | Manual UI scaling presets changed from percentages to resolution tiers: 360p / 720p / 1080p / 2K / 4K, computed as "window long-side pixels ÷ target resolution long side" (clamped 0.5×–2.0×) while Auto keeps the 4K-optimized logic; updated `DisplaySettingsLogic` and its 8 unit tests |
| **v2.8** | 2026-12-18 | Display adaptation: new "Display" tab in Folder Options with 4K/high-DPI UI scaling (Auto 4K-optimized + 80%–150% manual presets, applied to controls and text via LocalDensity) and frame-rate limit (System / 144 / 120 / 90 / 60 / 30 Hz, selecting same-resolution display modes and persisted); added `DisplaySettingsLogic` with 8 unit tests (32 total) |
| **v2.7** | 2026-12-17 | Stability & consistency fixes: ViewModel initialization now runs once; open-with / Office-created dialog state and temporary URI, WPS path and SAF volume state moved into the ViewModel so tabs and dialogs survive configuration changes (dark mode / font scale); host callbacks cleared when the Activity is destroyed; StateFlow collection is lifecycle-aware (paused while STOPPED); LAN share adds upload limits (2 GB per file, 64 MB free-space reserve) and canonicalPath containment against symlink escapes; all remaining Material buttons/icon buttons replaced with Win11 controls; column resize handle gains accessibility semantics and custom actions |
| **v2.6** | 2026-12-17 | Architecture refactor: `ExplorerUiState`, tabs and key requests moved into `ExplorerViewModel` (`AndroidViewModel` + `StateFlow` single source of truth); `MainActivity` keeps lifecycle/launchers/broadcasts and platform actions; selection, path normalization and header sorting extracted into `ExplorerStateLogic` with 8 new unit tests (24 total); `WinExplorerScreen.kt` split into toolbar/address bar/sidebar/file view/item views/status bar, `WinExplorerDialogs.kt` split out preview pane and This PC pane, network UI split into `NetworkPane.kt` and `NetworkDialogs.kt`; behavior and UI unchanged |
| **v2.5** | 2026-12-17 | Fixed content search results not refreshing (completed `visibleItems` remember keys), stale directory load overwriting the current folder (job cancellation + path guard), and non-cancellable content search; cached `visibleItems` per UiState; Office author resolution moved to async background enrichment; preview images use RGB_565 and text preview detects encoding with 64 KB truncation; added file-list keyboard navigation and Ctrl+F / Ctrl+L; 16 JVM unit tests; dependencies moved to version catalog and lint warnings cleaned up; LAN share bounded thread pool, constant-time password comparison, request line/header limits; accessibility roles/semantics on controls |
| **v2.4** | 2026-12-17 | Adaptive menu width based on widest content (`IntrinsicSize.Max`, 136–272dp) instead of filling max width, reducing trailing whitespace; removed forced `weight(1f)` on menu text, reserving flexible space only for submenu arrows |
| **v2.3** | 2026-12-17 | Windows 11 control proportions & radii: 32dp menu rows, 16dp icons, 13sp text, 200–288dp menu width; 20dp/4dp checkboxes, 20dp radios, 12dp switch thumbs, item checkboxes replaced Material Checkbox; unified Windows radii (4dp controls/list rows, 8dp flyouts/dialogs/cards/tabs, removed 6dp radii) |
| **v2.2** | 2026-12-17 | Details columns gained "Date created" and "Author" (Office creator metadata, SMB creation time, sorting/fit/visibility/properties); all legacy dialog inputs, buttons, switches and radios migrated to Win11 style with motion; content search expanded to more text/code types, docx/xlsx/pptx, GBK/UTF-16, Shizuku/SAF streams and SMB (≤4 MB), local limit raised to 32 MB |
| **v2.1** | 2026-12-17 | Hardware shortcuts centralized in Activity, fixing F2/Delete; added Delete confirmation, Enter open, Alt+Enter properties, Ctrl+Shift+N new folder, Alt+↑ up; full copy/cut/paste shortcuts; input-field editing protection |
| **v2.0** | 2026-12-17 | Dropdown menu text follows custom fonts; fixed blank labels in header menu check items; smooth transition animation for column fit |
| **v1.9** | 2026-12-17 | Dropdown menus unified as Win11 flyouts, dialog enter/exit animations, tab close placeholder animation, narrow-screen sidebar drawer animation |
| **v1.0** | 2026-12-10 | First release: Windows 11-style UI, Shizuku privileged management, SMB network drives, HTTP/WebDAV file sharing, Office template creation |

---

## FAQ

1. **Cannot see `Android/data` or cannot create/paste inside folders?**
   - Make sure Shizuku is running and authorized in WinExplorer; Shizuku must be reactivated after a reboot.
2. **Pressing `Delete` does not delete files?**
   - Select files/folders first; a confirmation dialog appears before permanent deletion. While typing in the search or address field, `Delete` edits text; click the file list or empty area to restore shortcuts.
3. **TF card or USB drive not shown after plugging in?**
   - Verify the system has mounted the external storage, then tap **Refresh** on the This PC page to re-enumerate volumes.
4. **LAN scan cannot find a Windows PC?**
   - Ensure both devices are on the same subnet (no guest/AP isolation), and the PC network profile is "Private" with File and Printer Sharing (TCP 445) enabled. You can also use **Map network drive** with the IP manually.
5. **SMB reports authentication failure or timeout?**
   - With a Microsoft account on Windows 10/11, enter the Microsoft email and its password (or the local account credentials), or create a dedicated local account for LAN sharing.
6. **Imported custom font has no effect?**
   - Choose the Chinese and Latin fonts separately in **Font settings**, then tap Apply or OK; special `.ttc` or corrupted font files may fall back to the system default font.
