package com.example.winexplorer;

import android.os.ParcelFileDescriptor;
import com.example.winexplorer.FileItemParcel;
import com.example.winexplorer.StorageVolumeParcel;

/**
 * Shizuku 特权进程文件操作 AIDL 接口
 */
interface IFileService {
    /** 列出已挂载的存储卷（内部存储、TF/SD 卡、USB OTG 设备） */
    List<StorageVolumeParcel> listStorageVolumes();

    /** 列出指定目录的直接子项（适用于中小目录） */
    List<FileItemParcel> listFiles(String path);

    /** 通过管道流式传输大目录列表，规避 Binder 1MB TransactionTooLargeException 限制 */
    ParcelFileDescriptor listFilesStream(String path);

    /** 获取单个文件或目录的元数据（避免全目录遍历 N+1 开销） */
    FileItemParcel statFile(String path);

    /** 重命名文件或目录 */
    boolean renameFile(String path, String newName);

    /** 删除文件或递归删除目录 */
    boolean deleteFile(String path);

    /** 复制文件或目录到目标目录（自动处理同名冲突） */
    boolean copyFile(String srcPath, String destDirPath);

    /** 移动文件或目录到目标目录（自动处理同名冲突） */
    boolean moveFile(String srcPath, String destDirPath);

    /** 将文件或目录移动到指定目标父目录并命名为 destName（用于 WebDAV 跨目录 MOVE） */
    boolean movePathTo(String srcPath, String destParentDirPath, String destName, boolean overwrite);

    /** 将文件或目录复制到指定目标父目录并命名为 destName（用于 WebDAV COPY） */
    boolean copyPathTo(String srcPath, String destParentDirPath, String destName, boolean overwrite);

    /** 在指定父目录下创建新文件夹 */
    boolean createDirectory(String parentPath, String name);

    /** 在指定父目录下创建空白文件 */
    boolean createFile(String parentPath, String name);

    /** 打开只读文件描述符，供 UI 进程将受限目录文件安全复制到本地缓存预览 */
    ParcelFileDescriptor openReadFd(String path);

    /** 打开只写文件描述符，供跨网络/SMB 下载或局域网上传写入受限目录 */
    ParcelFileDescriptor openWriteFd(String path);

    /** 获取当前调用线程最近一次失败操作的错误信息 */
    String getLastError();

    /** 获取当前特权服务进程 UID（用于状态栏诊断显示，0=Root, 2000=Shell） */
    int getServerUid();

    /** 通过 Shizuku 特权进程为指定包名自动授予所有文件访问权限及运行时存储/通知权限 */
    boolean grantPackageStoragePermissions(String packageName);

    /** 卸载（弹出）指定卷 ID 的外置存储卷（U 盘 / SD 卡），失败原因通过 getLastError 获取 */
    boolean unmountStorageVolume(String volumeId);

    /** 在 Shizuku 特权进程中执行 shell 命令（工作目录 workingDir），返回 "EXIT:<code>\n<输出>" */
    String execShellCommand(String command, String workingDir);

    /** 销毁特权服务进程 */
    void destroy();
}
