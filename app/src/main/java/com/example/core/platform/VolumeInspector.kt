package com.example.core.platform

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import com.example.core.model.VolumeInfo

/**
 * Queries real mounted storage volumes via Android StorageManager and StatFs.
 * Distinguishes OS-reported volume totals from DiskPrism's accessible scanned files.
 */
class VolumeInspector(private val context: Context) {

  fun inspectVolumes(): List<VolumeInfo> {
    val storageManager = context.getSystemService(StorageManager::class.java)
    val result = mutableListOf<VolumeInfo>()

    val volumes = storageManager?.storageVolumes.orEmpty()
    for ((index, volume) in volumes.withIndex()) {
      if (volume.state != Environment.MEDIA_MOUNTED &&
        volume.state != Environment.MEDIA_MOUNTED_READ_ONLY
      ) {
        continue
      }
      val dir = volume.directory ?: if (volume.isPrimary) Environment.getDataDirectory() else null
      if (dir == null) continue
      val stats = runCatching { StatFs(dir.absolutePath) }.getOrNull() ?: continue
      val total = stats.totalBytes
      val free = stats.availableBytes
      val used = (total - free).coerceAtLeast(0L)
      val isLow = total > 0L && (free.toDouble() / total.toDouble()) < 0.10
      val desc = volume.getDescription(context)?.takeIf { it.isNotBlank() }
        ?: if (volume.isPrimary) "Internal storage" else "Removable volume ${index + 1}"
      result.add(
        VolumeInfo(
          id = volume.uuid ?: if (volume.isPrimary) "primary" else "vol_$index",
          label = desc,
          isPrimary = volume.isPrimary,
          isRemovable = volume.isRemovable,
          totalBytes = total,
          freeBytes = free,
          usedBytes = used,
          isLowStorage = isLow
        )
      )
    }

    if (result.isEmpty()) {
      val fallbackDir = Environment.getDataDirectory()
      val stats = runCatching { StatFs(fallbackDir.absolutePath) }.getOrNull()
      if (stats != null) {
        val total = stats.totalBytes
        val free = stats.availableBytes
        val used = (total - free).coerceAtLeast(0L)
        result.add(
          VolumeInfo(
            id = "primary",
            label = "Internal storage",
            isPrimary = true,
            isRemovable = false,
            totalBytes = total,
            freeBytes = free,
            usedBytes = used,
            isLowStorage = total > 0L && (free.toDouble() / total.toDouble()) < 0.10
          )
        )
      }
    }
    return result
  }

  fun primaryFreeBytes(): Long = inspectVolumes().firstOrNull { it.isPrimary }?.freeBytes ?: 0L

  fun diskPrismCacheBytes(): Long {
    val internal = folderSizeSafe(context.cacheDir)
    val external = context.externalCacheDir?.let { folderSizeSafe(it) } ?: 0L
    return internal + external
  }

  fun clearDiskPrismCache(): Long {
    val before = diskPrismCacheBytes()
    deleteChildrenOnly(context.cacheDir)
    context.externalCacheDir?.let { deleteChildrenOnly(it) }
    val after = diskPrismCacheBytes()
    return (before - after).coerceAtLeast(0L)
  }

  private fun folderSizeSafe(dir: java.io.File): Long {
    if (!dir.exists()) return 0L
    var total = 0L
    val stack = ArrayDeque<java.io.File>()
    stack.add(dir)
    while (stack.isNotEmpty()) {
      val current = stack.removeLast()
      val children = current.listFiles() ?: continue
      for (child in children) {
        if (child.isDirectory) stack.add(child) else total += child.length()
      }
    }
    return total
  }

  private fun deleteChildrenOnly(dir: java.io.File) {
    val children = dir.listFiles() ?: return
    for (child in children) {
      if (child.isDirectory) {
        deleteChildrenOnly(child)
        child.delete()
      } else {
        child.delete()
      }
    }
  }
}
