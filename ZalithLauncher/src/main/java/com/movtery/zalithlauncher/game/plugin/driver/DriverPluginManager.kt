/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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
import android.content.pm.ApplicationInfo
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.plugin.ApkPlugin
import com.movtery.zalithlauncher.game.plugin.ApkPluginManager
import com.movtery.zalithlauncher.game.plugin.cacheAppIcon
import com.movtery.zalithlauncher.setting.RendererSettings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * FCL 驱动器插件 + TurnipMC AdrenoTools .zip 驱动管理器
 * [FCL DriverPlugin.kt](https://github.com/FCL-Team/FoldCraftLauncher/blob/main/FCLauncher/src/main/java/com/tungsten/fclauncher/plugins/DriverPlugin.kt)
 */
object DriverPluginManager: ApkPluginManager() {
    private val driverList: MutableList<Driver> = mutableListOf()

    private val _driversState = MutableStateFlow<List<Driver>>(emptyList())
    val driversState: StateFlow<List<Driver>> = _driversState.asStateFlow()

    fun getDriverList(): List<Driver> = driverList.toList()

    fun getDriver(driverId: String): Driver =
        driverList.find { it.id == driverId } ?: driverList[0]

    /**
     * 初始化驱动器（内置 Turnip + 已导入的 AdrenoTools .zip 驱动）
     */
    fun initDriver(context: Context) {
        driverList.clear()
        val applicationInfo = context.applicationInfo
        driverList.add(
            Driver(
                id = RendererSettings.vulkanDriver.defaultValue,
                appName = "",
                appVersion = "",
                name = "Turnip 24.3.4",
                path = applicationInfo.nativeLibraryDir,
                isLauncher = true
            )
        )
        driverList.addAll(AdrenoToolsDriverManager.loadInstalledZipDrivers(context))
        _driversState.update { driverList.toList() }
    }

    /**
     * 重新加载本地导入的 AdrenoTools .zip 驱动（保留内置和 APK 插件驱动）
     */
    fun reloadZipDrivers(context: Context) {
        driverList.removeAll { it.isZipDriver }
        val insertIndex = if (driverList.isNotEmpty()) 1 else 0
        driverList.addAll(insertIndex, AdrenoToolsDriverManager.loadInstalledZipDrivers(context))
        _driversState.update { driverList.toList() }
    }

    /**
     * 通用 FCL 插件
     */
    override fun parseApkPlugin(
        context: Context,
        info: ApplicationInfo,
        loaded: (ApkPlugin) -> Unit
    ) {
        if (info.flags and ApplicationInfo.FLAG_SYSTEM == 0) {
            val metaData = info.metaData ?: return
            if (metaData.getBoolean("fclPlugin", false)) {
                val driver = metaData.getString("driver") ?: return
                val nativeLibraryDir = info.nativeLibraryDir

                val packageManager = context.packageManager
                val packageName = info.packageName
                val appName = info.loadLabel(packageManager).toString()
                val appVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: ""

                val plugin = Driver(
                    id = packageName,
                    appName = appName,
                    appVersion = appVersion,
                    name = driver,
                    summary = context.getString(R.string.settings_renderer_from_plugins, appName),
                    path = nativeLibraryDir,
                    isLauncher = false
                )

                driverList.add(plugin)
                _driversState.update { driverList.toList() }

                runCatching {
                    cacheAppIcon(context, info)
                    loaded(plugin)
                }
            }
        }
    }
}