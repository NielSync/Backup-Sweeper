package com.danimorph.backupsweeper.kotlin.platform

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Checks and requests storage access and reports the browsable storage roots.
 * All actual file work happens on plain filesystem paths once access is
 * granted — the direct-Kotlin replacement of the Flutter app's
 * `backup_sweeper/storage` MethodChannel.
 *
 * - Android 11+ (R): "All files access" (MANAGE_EXTERNAL_STORAGE), granted
 *   by a toggle in system settings.
 * - Android 6-10: runtime WRITE_EXTERNAL_STORAGE permission plus the legacy
 *   storage flag from the manifest (requested via the Activity result API).
 * - Below M: granted at install time.
 */
object StorageAccess {

    fun hasStorageAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    /**
     * Launches the "All files access" system settings page. Returns whether
     * an intent launched; the caller re-checks on resume, mirroring the
     * original channel's contract. Pre-R devices use the runtime permission
     * dialog from the UI layer instead.
     */
    fun launchAllFilesSettings(context: Context): Boolean {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                continue
            }
        }
        return false
    }

    fun storageRoots(): List<String> {
        val roots = mutableListOf<String>()
        val primary = Environment.getExternalStorageDirectory()
        if (primary != null) roots.add(primary.absolutePath)
        File("/storage").listFiles()?.forEach { entry ->
            val path = entry.absolutePath
            if (entry.isDirectory && path != primary?.absolutePath &&
                entry.name != "emulated" && entry.name != "self"
            ) {
                roots.add(path)
            }
        }
        return roots
    }
}
