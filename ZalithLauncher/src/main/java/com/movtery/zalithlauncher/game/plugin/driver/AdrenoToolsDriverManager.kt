/*
 * TurnipMC (Unofficial fork of Zalith Launcher 2)
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and TurnipMC contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.plugin.driver

import android.content.Context
import android.net.Uri
import android.os.Build
import com.google.gson.annotations.SerializedName
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.GSON
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

private const val TAG = "AdrenoToolsDriverManager"
private const val ZIP_DRIVER_ID_PREFIX = "adrenotools:"
private const val META_JSON_FILE = "meta.json"

/**
 * Standard AdrenoTools driver package metadata (used by Mesa Turnip, Winlator, Yuzu, Eden, Dolphin).
 */
data class AdrenoToolsMeta(
    @SerializedName("schemaVersion")
    val schemaVersion: Int = 1,
    @SerializedName("name")
    val name: String = "",
    @SerializedName("description")
    val description: String = "",
    @SerializedName("author")
    val author: String = "",
    @SerializedName("packageVersion")
    val packageVersion: String = "",
    @SerializedName("vendor")
    val vendor: String = "",
    @SerializedName("driverVersion")
    val driverVersion: String = "",
    @SerializedName("minApi")
    val minApi: Int = 28,
    @SerializedName("libraryName")
    val libraryName: String = ""
)

/**
 * Manages AdrenoTools-compatible .zip GPU drivers (e.g. Mesa Turnip v26.x for Adreno 825/830/7xx/6xx,
 * Qualcomm Adreno proprietary drivers) imported directly into TurnipMC's private executable storage.
 */
object AdrenoToolsDriverManager {

    private fun driversRootDir(): File {
        val dir = PathManager.DIR_ADRENO_DRIVERS
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Scans all extracted AdrenoTools .zip drivers and converts them to [Driver] entries.
     */
    fun loadInstalledZipDrivers(context: Context): List<Driver> {
        val root = driversRootDir()
        val entries = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        val result = mutableListOf<Driver>()

        for (dir in entries.sortedBy { it.name }) {
            val metaFile = File(dir, META_JSON_FILE)
            val meta = runCatching {
                if (metaFile.isFile) {
                    GSON.fromJson(metaFile.readText(), AdrenoToolsMeta::class.java)
                } else {
                    null
                }
            }.getOrNull()

            val libraryName = resolveLibraryName(dir, meta) ?: continue
            val libFile = File(dir, libraryName)
            if (!libFile.isFile) continue

            // Ensure read-only + executable permissions for Android 14/15+ linker compatibility
            ensureExecutablePermissions(libFile)

            val displayName = meta?.name?.takeIf { it.isNotBlank() } ?: dir.name
            val versionTag = meta?.driverVersion?.takeIf { it.isNotBlank() }
                ?: meta?.packageVersion?.takeIf { it.isNotBlank() }
                ?: ""
            val summaryParts = buildList {
                add(context.getString(R.string.turnipmc_driver_zip_badge))
                if (versionTag.isNotBlank()) add(versionTag)
                if (!meta?.author.isNullOrBlank()) add(meta.author)
                add(libraryName)
            }

            result.add(
                Driver(
                    id = "$ZIP_DRIVER_ID_PREFIX${dir.name}",
                    appName = displayName,
                    appVersion = versionTag,
                    name = displayName,
                    summary = summaryParts.joinToString(" • "),
                    path = dir.absolutePath,
                    isLauncher = false,
                    libraryName = libraryName,
                    isZipDriver = true
                )
            )
        }

        return result
    }

    /**
     * Imports a standard AdrenoTools .zip driver package from a content [Uri].
     * Returns the newly imported [Driver] on success.
     */
    fun importDriverZip(context: Context, uri: Uri, fallbackFileName: String? = null): Result<Driver> {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("Unable to open driver archive stream")
            stream.use { importDriverStream(context, it, fallbackFileName).getOrThrow() }
        }
    }

    /**
     * Imports a standard AdrenoTools .zip driver package (or DroidDeck Android+Linux bundle) from a local [File].
     */
    fun importDriverFile(context: Context, archiveFile: File, fallbackFileName: String? = null): Result<Driver> {
        return runCatching {
            archiveFile.inputStream().use {
                importDriverStream(context, it, fallbackFileName ?: archiveFile.name).getOrThrow()
            }
        }
    }

    private fun importDriverStream(
        context: Context,
        input: java.io.InputStream,
        fallbackFileName: String?
    ): Result<Driver> {
        return runCatching {
            val folderId = "drv_${UUID.randomUUID().toString().take(8)}"
            val targetDir = File(driversRootDir(), folderId)
            if (!targetDir.mkdirs()) {
                error("Failed to create driver directory: ${targetDir.absolutePath}")
            }

            try {
                val canonicalRoot = targetDir.canonicalPath + File.separator
                ZipInputStream(input.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val normalizedEntry = entry.name.replace('\\', '/').lowercase()
                            // Skip Linux glibc binaries in dual Android+Linux bundles (e.g. DroidDeck all-in-one zip)
                            val isLinuxBundleEntry = normalizedEntry.startsWith("linux/") || normalizedEntry.contains("/linux/")
                            if (!isLinuxBundleEntry) {
                                val baseName = File(entry.name).name
                                if (baseName.endsWith(".so") || baseName.equals(META_JSON_FILE, ignoreCase = true)) {
                                    val outFile = File(targetDir, baseName)
                                    val canonicalOut = outFile.canonicalPath
                                    if (!canonicalOut.startsWith(canonicalRoot)) {
                                        throw SecurityException("Blocked zip path traversal: ${entry.name}")
                                    }
                                    FileOutputStream(outFile).use { fos ->
                                        zis.copyTo(fos)
                                    }
                                    if (baseName.endsWith(".so")) {
                                        ensureExecutablePermissions(outFile)
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                val metaFile = File(targetDir, META_JSON_FILE)
                var meta = runCatching {
                    if (metaFile.isFile) GSON.fromJson(metaFile.readText(), AdrenoToolsMeta::class.java)
                    else null
                }.getOrNull()

                val libraryName = resolveLibraryName(targetDir, meta)
                    ?: error(context.getString(R.string.turnipmc_driver_import_no_so))

                if (meta != null && meta.minApi > Build.VERSION.SDK_INT) {
                    Logger.warning(
                        TAG,
                        "Imported driver '${meta.name}' targets minApi=${meta.minApi}, device API=${Build.VERSION.SDK_INT}"
                    )
                }

                // If archive had no meta.json, synthesize one so display name & libraryName persist cleanly
                if (meta == null) {
                    val cleanName = fallbackFileName
                        ?.removeSuffix(".zip")
                        ?.removeSuffix(".adpkg")
                        ?.takeIf { it.isNotBlank() }
                        ?: libraryName.removeSuffix(".so")
                    meta = AdrenoToolsMeta(
                        name = cleanName,
                        description = "Imported Vulkan driver archive",
                        libraryName = libraryName
                    )
                    metaFile.writeText(GSON.toJson(meta))
                } else if (meta.libraryName.isBlank()) {
                    meta = meta.copy(libraryName = libraryName)
                    metaFile.writeText(GSON.toJson(meta))
                }

                DriverPluginManager.reloadZipDrivers(context)
                val importedId = "$ZIP_DRIVER_ID_PREFIX$folderId"
                DriverPluginManager.getDriverList().find { it.id == importedId }
                    ?: error("Imported driver failed to register")
            } catch (e: Throwable) {
                targetDir.deleteRecursively()
                throw e
            }
        }
    }

    /**
     * Deletes an imported AdrenoTools .zip driver by its [driverId].
     */
    fun deleteDriver(context: Context, driverId: String): Boolean {
        if (!driverId.startsWith(ZIP_DRIVER_ID_PREFIX)) return false
        val folderName = driverId.removePrefix(ZIP_DRIVER_ID_PREFIX)
        val dir = File(driversRootDir(), folderName)
        val deleted = if (dir.exists()) dir.deleteRecursively() else false
        DriverPluginManager.reloadZipDrivers(context)
        return deleted
    }

    private fun resolveLibraryName(dir: File, meta: AdrenoToolsMeta?): String? {
        val metaLib = meta?.libraryName?.trim()?.takeIf { it.isNotEmpty() }
        if (metaLib != null && File(dir, metaLib).isFile) {
            return metaLib
        }
        val soFiles = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".so") } ?: return null
        return soFiles.firstOrNull {
            it.name.contains("vulkan", ignoreCase = true) ||
                it.name.contains("freedreno", ignoreCase = true) ||
                it.name.contains("adreno", ignoreCase = true)
        }?.name ?: soFiles.firstOrNull()?.name
    }

    private fun ensureExecutablePermissions(file: File) {
        runCatching {
            file.setReadable(true, false)
            file.setExecutable(true, false)
            file.setWritable(false, false)
        }
    }
}
