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

package com.movtery.zalithlauncher.game.support.voxy

import com.movtery.zalithlauncher.game.plugin.driver.DriverPluginManager
import com.movtery.zalithlauncher.game.plugin.natives.NativePluginManager
import com.movtery.zalithlauncher.game.renderer.renderers.KopperZinkRenderer
import com.movtery.zalithlauncher.game.version.installed.GraphicsApi
import com.movtery.zalithlauncher.game.version.installed.SettingState
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionConfig
import com.movtery.zalithlauncher.utils.device.isAdrenoGPU
import java.io.File
import java.util.zip.ZipFile

data class ShaderVoxyStatus(
    val fileName: String,
    val supportsVoxy: Boolean
)

data class VoxyDiagnosticReport(
    val hasVoxy: Boolean,
    val hasVoxygen: Boolean,
    val hasAndroidCompatMod: Boolean,
    val hasRocksDbNative: Boolean,
    val isAdrenoDevice: Boolean,
    val isSystemVulkanOverridingTurnip: Boolean,
    val isUsingDesktopGlRenderer: Boolean,
    val shaderStatuses: List<ShaderVoxyStatus>
) {
    val isReadyForVoxy: Boolean
        get() = hasVoxy &&
            hasAndroidCompatMod &&
            hasRocksDbNative &&
            (!isAdrenoDevice || !isSystemVulkanOverridingTurnip) &&
            isUsingDesktopGlRenderer
}

/**
 * Diagnostics and one-tap preset helper for running Voxy & Voxygen (LOD rendering + background chunk gen)
 * on Android (Minecraft 1.21.x / 26.1+ Fabric).
 */
object VoxyCompatHelper {

    /**
     * Scans a Minecraft [Version] instance directory for Voxy, Voxygen, Android compatibility patches,
     * RocksDB native libraries, driver/renderer configuration, and Voxy-aware shaderpacks.
     */
    fun inspectVersion(version: Version): VoxyDiagnosticReport {
        val gameDir = version.getGameDir()
        val modsDir = File(gameDir, "mods")
        val modFiles = modsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
            ?: emptyList()

        val hasVoxy = modFiles.any { file ->
            val lower = file.name.lowercase()
            lower.startsWith("voxy-") || (lower.contains("voxy") && !lower.contains("voxygen") && !lower.contains("worldgen") && !lower.contains("compat"))
        }
        val hasVoxygen = modFiles.any { file ->
            val lower = file.name.lowercase()
            lower.contains("voxygen") || lower.contains("voxy-worldgen") || lower.contains("voxyworldgen")
        }
        val hasCompatMod = modFiles.any { file ->
            val lower = file.name.lowercase()
            lower.contains("voxy-android-compat") || lower.contains("voxy_android_compat") || lower.startsWith("poxy")
        }

        val hasRocksDb = NativePluginManager.hasRocksDbNative()
        val isAdreno = runCatching { isAdrenoGPU() }.getOrDefault(false)
        val systemVulkanOn = version.isZinkPreferSystemDriverEnabled()

        val rendererId = version.getRenderer()
        val isDesktopGl = rendererId == KopperZinkRenderer.getUniqueIdentifier() ||
            rendererId.contains("zink", ignoreCase = true) ||
            rendererId.contains("kopper", ignoreCase = true)

        val shaderStatuses = scanShaderpacksForVoxy(File(gameDir, "shaderpacks"))

        return VoxyDiagnosticReport(
            hasVoxy = hasVoxy,
            hasVoxygen = hasVoxygen,
            hasAndroidCompatMod = hasCompatMod,
            hasRocksDbNative = hasRocksDb,
            isAdrenoDevice = isAdreno,
            isSystemVulkanOverridingTurnip = systemVulkanOn,
            isUsingDesktopGlRenderer = isDesktopGl,
            shaderStatuses = shaderStatuses
        )
    }

    /**
     * Scans shaderpack .zip files in [shaderpacksDir] for `voxy.json` or `voxy_opaque.glsl`,
     * which Iris + Voxy require in order to render LOD terrain when shaders are enabled.
     */
    fun scanShaderpacksForVoxy(shaderpacksDir: File): List<ShaderVoxyStatus> {
        if (!shaderpacksDir.isDirectory) return emptyList()
        val archives = shaderpacksDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()

        return archives.map { archive ->
            val supportsVoxy = runCatching {
                ZipFile(archive).use { zip ->
                    val entries = zip.entries()
                    var found = false
                    while (entries.hasMoreElements()) {
                        val entryName = entries.nextElement().name.lowercase()
                        if (entryName.endsWith("voxy.json") || entryName.endsWith("voxy_opaque.glsl")) {
                            found = true
                            break
                        }
                    }
                    found
                }
            }.getOrDefault(false)
            ShaderVoxyStatus(fileName = archive.name, supportsVoxy = supportsVoxy)
        }
    }

    /**
     * Applies recommended settings for Voxy + Voxygen + Iris to a [VersionConfig]:
     * - Renderer: Kopper Zink (Desktop OpenGL 4.6)
     * - Graphics API: OpenGL (required for Voxy on MC 26.2+)
     * - Disables "Prefer system Vulkan driver" on Adreno so Turnip is used
     * - Selects the first imported AdrenoTools .zip Turnip driver if one is installed
     */
    fun applyVoxyPreset(config: VersionConfig) {
        config.renderer = KopperZinkRenderer.getUniqueIdentifier()
        config.graphicsApi = GraphicsApi.DEFAULT_OPENGL

        val isAdreno = runCatching { isAdrenoGPU() }.getOrDefault(false)
        if (isAdreno) {
            config.zinkPreferSystemDriver = SettingState.DISABLE
            if (config.driver.isBlank()) {
                val preferredZip = DriverPluginManager.getDriverList().firstOrNull { it.isZipDriver }
                if (preferredZip != null) {
                    config.driver = preferredZip.id
                }
            }
        }
    }
}
