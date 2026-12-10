package com.example.winexplorer

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.runtime.Immutable

/**
 * 跨进程存储卷信息模型（内部存储、TF/SD 卡、USB OTG 设备）
 */
@Immutable
data class StorageVolumeParcel(
    val id: String,
    val label: String,
    val path: String,
    val totalBytes: Long,
    val availableBytes: Long,
    val isPrimary: Boolean,
    val isRemovable: Boolean
) : Parcelable {

    val usedBytes: Long
        get() = if (totalBytes > 0L) {
            (totalBytes - availableBytes.coerceIn(0L, totalBytes)).coerceAtLeast(0L)
        } else {
            0L
        }

    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f

    constructor(parcel: Parcel) : this(
        id = parcel.readString().orEmpty(),
        label = parcel.readString().orEmpty(),
        path = parcel.readString().orEmpty(),
        totalBytes = parcel.readLong(),
        availableBytes = parcel.readLong(),
        isPrimary = parcel.readByte() != 0.toByte(),
        isRemovable = parcel.readByte() != 0.toByte()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(id)
        parcel.writeString(label)
        parcel.writeString(path)
        parcel.writeLong(totalBytes)
        parcel.writeLong(availableBytes)
        parcel.writeByte(if (isPrimary) 1 else 0)
        parcel.writeByte(if (isRemovable) 1 else 0)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<StorageVolumeParcel> {
        override fun createFromParcel(parcel: Parcel): StorageVolumeParcel = StorageVolumeParcel(parcel)
        override fun newArray(size: Int): Array<StorageVolumeParcel?> = arrayOfNulls(size)
    }
}
