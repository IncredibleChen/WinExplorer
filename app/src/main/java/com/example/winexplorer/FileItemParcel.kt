package com.example.winexplorer

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.runtime.Immutable

/**
 * 跨进程文件元数据模型（通过 AIDL 在 Shizuku 特权进程与 UI 进程间传递）
 */
@Immutable
data class FileItemParcel(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val isHidden: Boolean = name.startsWith("."),
    /** 创建时间（毫秒）；无法获取时为 0 */
    val createdDate: Long = 0L,
    /** 作者 / 所有者：Office 文档读取创建者元数据，其余文件显示系统所有者 */
    val author: String = ""
) : Parcelable {

    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()

    constructor(parcel: Parcel) : this(
        name = parcel.readString().orEmpty(),
        path = parcel.readString().orEmpty(),
        isDirectory = parcel.readByte() != 0.toByte(),
        size = parcel.readLong(),
        lastModified = parcel.readLong(),
        isHidden = parcel.readByte() != 0.toByte(),
        createdDate = parcel.readLong(),
        author = parcel.readString().orEmpty()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(name)
        parcel.writeString(path)
        parcel.writeByte(if (isDirectory) 1 else 0)
        parcel.writeLong(size)
        parcel.writeLong(lastModified)
        parcel.writeByte(if (isHidden) 1 else 0)
        parcel.writeLong(createdDate)
        parcel.writeString(author)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<FileItemParcel> {
        override fun createFromParcel(parcel: Parcel): FileItemParcel = FileItemParcel(parcel)
        override fun newArray(size: Int): Array<FileItemParcel?> = arrayOfNulls(size)
    }
}
