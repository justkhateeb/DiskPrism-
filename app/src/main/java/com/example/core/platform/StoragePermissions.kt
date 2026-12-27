package com.example.core.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.core.model.MediaAccessLevel
import com.example.core.model.PermissionState

/**
 * Handles API-specific storage & media permission detection cleanly:
 * - API 30–32: READ_EXTERNAL_STORAGE
 * - API 33: Granular READ_MEDIA_IMAGES / VIDEO / AUDIO
 * - API 34+: Adds READ_MEDIA_VISUAL_USER_SELECTED (partial photo/video access)
 * Never requests MANAGE_EXTERNAL_STORAGE, INTERNET, or broad package visibility.
 */
object StoragePermissions {

  fun requiredMediaPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> {
    return when {
      sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
      )
      sdkInt >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO
      )
      else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
  }

  fun queryState(context: Context): PermissionState {
    val sdk = Build.VERSION.SDK_INT
    val persisted = context.contentResolver.persistedUriPermissions
      .filter { it.isReadPermission }
      .map { it.uri.toString() }

    return when {
      sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
        val fullImages = granted(context, Manifest.permission.READ_MEDIA_IMAGES)
        val fullVideo = granted(context, Manifest.permission.READ_MEDIA_VIDEO)
        val audio = granted(context, Manifest.permission.READ_MEDIA_AUDIO)
        val partialSelected = granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        val level = when {
          fullImages || fullVideo || audio -> MediaAccessLevel.GRANTED_FULL_MEDIA
          partialSelected -> MediaAccessLevel.PARTIAL_SELECTED
          else -> MediaAccessLevel.NONE
        }
        PermissionState(
          mediaAccess = level,
          hasImagesAccess = fullImages || partialSelected,
          hasVideoAccess = fullVideo || partialSelected,
          hasAudioAccess = audio,
          isApi34Partial = partialSelected && !fullImages && !fullVideo,
          persistedFolderUris = persisted,
          sdkInt = sdk
        )
      }
      sdk >= Build.VERSION_CODES.TIRAMISU -> {
        val images = granted(context, Manifest.permission.READ_MEDIA_IMAGES)
        val video = granted(context, Manifest.permission.READ_MEDIA_VIDEO)
        val audio = granted(context, Manifest.permission.READ_MEDIA_AUDIO)
        val level = if (images || video || audio) {
          MediaAccessLevel.GRANTED_FULL_MEDIA
        } else {
          MediaAccessLevel.NONE
        }
        PermissionState(
          mediaAccess = level,
          hasImagesAccess = images,
          hasVideoAccess = video,
          hasAudioAccess = audio,
          isApi34Partial = false,
          persistedFolderUris = persisted,
          sdkInt = sdk
        )
      }
      else -> {
        val legacy = granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        PermissionState(
          mediaAccess = if (legacy) MediaAccessLevel.GRANTED_FULL_MEDIA else MediaAccessLevel.NONE,
          hasImagesAccess = legacy,
          hasVideoAccess = legacy,
          hasAudioAccess = legacy,
          isApi34Partial = false,
          persistedFolderUris = persisted,
          sdkInt = sdk
        )
      }
    }
  }

  private fun granted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

  fun buildStorageSettingsIntent(): Intent {
    return Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }
}
