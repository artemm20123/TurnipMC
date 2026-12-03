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

package com.movtery.zalithlauncher.ui.screens.content.settings

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.plugin.Plugin
import com.movtery.zalithlauncher.game.plugin.driver.AdrenoToolsDriverManager
import com.movtery.zalithlauncher.game.plugin.driver.Driver
import com.movtery.zalithlauncher.game.plugin.driver.DriverPluginManager
import com.movtery.zalithlauncher.game.plugin.natives.NativePluginManager
import com.movtery.zalithlauncher.game.renderer.ConfigurableRenderer
import com.movtery.zalithlauncher.game.renderer.LoadedRenderer
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.renderer.config.RendererConfigChanges
import com.movtery.zalithlauncher.game.renderer.loadRenderer
import com.movtery.zalithlauncher.game.version.installed.GraphicsApi
import com.movtery.zalithlauncher.path.URL_CLOUD_DRIVE_DRIVER_PLUGINS
import com.movtery.zalithlauncher.path.URL_CLOUD_RENDERER_PLUGINS
import com.movtery.zalithlauncher.path.URL_GITHUB_DRIVER_PLUGINS
import com.movtery.zalithlauncher.path.URL_GITHUB_RENDERER_PLUGINS
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedColumn
import com.movtery.zalithlauncher.ui.components.IntInputField
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.IntSliderSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.ListSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SwitchSettingsCard
import com.movtery.zalithlauncher.utils.animation.getAnimateTween
import com.movtery.zalithlauncher.utils.customResolutionRange
import com.movtery.zalithlauncher.utils.device.checkVulkanSupport
import com.movtery.zalithlauncher.utils.ensureCustomResolutionInitialized
import com.movtery.zalithlauncher.utils.getRealScreenSize
import com.movtery.zalithlauncher.utils.isAdrenoGPU
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.sendDLPlugin

@Composable
fun RendererSettingsScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?,
    eventViewModel: EventViewModel,
) {
    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.Renderer, settingsScreenKey, false)
    ) { isVisible ->
        AnimatedColumn(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollWithBar(state = rememberScrollState())
                .padding(all = 12.dp),
            isVisible = isVisible
        ) {
            AnimatedItem { ctx ->
                SettingsCardColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                ) {
                    val currentRendererId = RendererSettings.renderer.state
                    val currentRenderer = remember(currentRendererId) {
                        Renderers.getRenderers()
                            .find { it.getUniqueIdentifier() == currentRendererId }
                    }
                    val configurableRenderer = remember(currentRenderer) {
                        (currentRenderer as? ConfigurableRenderer)
                            ?.takeIf { it.configSpec.entries.isNotEmpty() }
                    }
                    var showConfigDialog by remember { mutableStateOf(false) }

                    val configRevision = RendererConfigChanges.revision
                    val loadedRenderers by produceState(
                        initialValue = emptyMap(),
                        key1 = configRevision
                    ) {
                        value = withContext(Dispatchers.IO) {
                            Renderers.getRenderers().associateBy({ it.getUniqueIdentifier() }) { renderer ->
                                loadRenderer(renderer, version = null)
                            }
                        }
                    }

                    ListSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Top,
                        unit = RendererSettings.renderer,
                        items = Renderers.getRenderers(),
                        title = stringResource(R.string.settings_renderer_global_renderer_title),
                        summary = stringResource(R.string.settings_renderer_global_renderer_summary),
                        getItemText = { it.getRendererName() },
                        getItemId = { it.getUniqueIdentifier() },
                        getItemSummary = { renderer ->
                            loadedRenderers[renderer.getUniqueIdentifier()]?.let {
                                RendererSummaryLayout(it)
                            }
                        },
                        trailingIcon = {
                            if (configurableRenderer != null) {
                                IconButton(
                                    onClick = { showConfigDialog = true }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_settings_filled),
                                        contentDescription = stringResource(R.string.settings_renderer_config_title)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    eventViewModel.sendDLPlugin(
                                        githubLink = URL_GITHUB_RENDERER_PLUGINS,
                                        cloudDrives = listOf(
                                            EventViewModel.Event.DownloadPlugins.CloudDrive(
                                                language = "zh",
                                                link = URL_CLOUD_RENDERER_PLUGINS
                                            )
                                        )
                                    )
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download_2_filled),
                                    contentDescription = stringResource(R.string.generic_download)
                                )
                            }
                        }
                    )

                    if (showConfigDialog && configurableRenderer != null) {
                        RendererConfigDialog(
                            renderer = configurableRenderer,
                            onDismissRequest = { showConfigDialog = false }
                        )
                    }

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Middle,
                        unit = RendererSettings.sfpewPluginLayer,
                        enabled = currentRenderer is Plugin,
                        title = stringResource(R.string.settings_renderer_sfpew_plugin_layer_title),
                        summary = stringResource(R.string.settings_renderer_sfpew_plugin_layer_summary)
                    )

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Middle,
                        unit = RendererSettings.sfpewRelaxedContext,
                        enabled = currentRenderer?.let { renderer ->
                            renderer.supportsSfpewByDefault() ||
                            // 如果是插件，需要看是否给插件启用了这个玩意
                            (renderer is Plugin && RendererSettings.sfpewPluginLayer.state)
                        } == true,
                        title = stringResource(R.string.renderer_config_sfpew_relaxed_context_title),
                        summary = stringResource(R.string.renderer_config_sfpew_relaxed_context_desc)
                    )

                    val hasVulkanSupport = checkVulkanSupport(LocalContext.current.packageManager)
                    if (hasVulkanSupport) {
                        var adrenoGPUAlert by remember { mutableStateOf(false) }

                        SwitchSettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Middle,
                            unit = RendererSettings.zinkPreferSystemDriver,
                            title = stringResource(R.string.settings_renderer_vulkan_driver_system_title),
                            summary = stringResource(R.string.settings_renderer_vulkan_driver_system_summary),
                            onCheckedChange = { checked ->
                                if (checked && isAdrenoGPU()) adrenoGPUAlert = true
                            }
                        )

                        if (adrenoGPUAlert) {
                            SimpleAlertDialog(
                                title = stringResource(R.string.generic_warning),
                                text = stringResource(R.string.settings_renderer_zink_driver_adreno),
                                onConfirm = {
                                    RendererSettings.zinkPreferSystemDriver.save(true)
                                    adrenoGPUAlert = false
                                },
                                onDismiss = {
                                    RendererSettings.zinkPreferSystemDriver.save(false)
                                    adrenoGPUAlert = false
                                }
                            )
                        }
                    }

                    val drivers by DriverPluginManager.driversState.collectAsState()
                    ListSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Middle,
                        unit = RendererSettings.vulkanDriver,
                        items = drivers.ifEmpty { DriverPluginManager.getDriverList() },
                        title = stringResource(R.string.settings_renderer_global_vulkan_driver_title),
                        getItemText = { it.name },
                        getItemId = { it.id },
                        getItemSummary = {
                            DriverSummaryLayout(it)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    eventViewModel.sendDLPlugin(
                                        githubLink = URL_GITHUB_DRIVER_PLUGINS,
                                        cloudDrives = listOf(
                                            EventViewModel.Event.DownloadPlugins.CloudDrive(
                                                language = "zh",
                                                link = URL_CLOUD_DRIVE_DRIVER_PLUGINS
                                            )
                                        )
                                    )
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download_2_filled),
                                    contentDescription = stringResource(R.string.generic_download)
                                )
                            }
                        },
                        enabled = !hasVulkanSupport || !RendererSettings.zinkPreferSystemDriver.state
                    )

                    ListSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Bottom,
                        unit = RendererSettings.graphicsApi,
                        items = GraphicsApi.entries,
                        title = stringResource(R.string.settings_game_graphics_api_title),
                        summary = stringResource(R.string.settings_game_graphics_api_summary),
                        getItemText = {
                            when (it) {
                                GraphicsApi.DEFAULT -> stringResource(R.string.settings_game_graphics_api_default)
                                GraphicsApi.DEFAULT_OPENGL -> stringResource(R.string.settings_game_graphics_api_default_opengl)
                                else -> it.displayName
                            }
                        }
                    )
                }
            }

            AnimatedItem { ctx ->
                SettingsCardColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                ) {
                    val context = LocalContext.current

                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // 分辨率规则
                        val resolutionRule = RendererSettings.resolutionRule.state
                        ListSettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Top,
                            unit = RendererSettings.resolutionRule,
                            items = ResolutionRule.entries,
                            title = stringResource(R.string.settings_renderer_resolution_rule_title),
                            summary = stringResource(R.string.settings_renderer_resolution_rule_summary),
                            getItemText = { stringResource(it.nameRes) },
                            onValueChange = { rule ->
                                // 自定义分辨率尚未初始化时，以屏幕真实宽高填充
                                if (rule == ResolutionRule.CUSTOM) {
                                    ensureCustomResolutionInitialized(context)
                                }
                            }
                        )

                        // 百分比分辨率
                        AnimatedVisibility(
                            visible = resolutionRule == ResolutionRule.PERCENTAGE,
                            enter = fadeIn(animationSpec = getAnimateTween()) +
                                    expandVertically(animationSpec = getAnimateTween()),
                            exit = fadeOut(animationSpec = getAnimateTween()) +
                                    shrinkVertically(animationSpec = getAnimateTween())
                        ) {
                            IntSliderSettingsCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                position = CardPosition.Middle,
                                unit = RendererSettings.resolutionRatio,
                                title = stringResource(R.string.settings_renderer_resolution_scale_title),
                                summary = stringResource(R.string.settings_renderer_resolution_scale_summary),
                                valueRange = RendererSettings.resolutionRatio.floatRange,
                                suffix = "%",
                                fineTuningControl = true
                            )
                        }

                        // 自定义分辨率
                        AnimatedVisibility(
                            visible = resolutionRule == ResolutionRule.CUSTOM,
                            enter = fadeIn(animationSpec = getAnimateTween()) +
                                    expandVertically(animationSpec = getAnimateTween()),
                            exit = fadeOut(animationSpec = getAnimateTween()) +
                                    shrinkVertically(animationSpec = getAnimateTween())
                        ) {
                            CustomResolutionSettingsCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                position = CardPosition.Middle
                            )
                        }
                    }

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Bottom,
                        unit = RendererSettings.gameFullScreen,
                        title = stringResource(R.string.settings_renderer_full_screen_title),
                        summary = stringResource(R.string.settings_renderer_full_screen_summary)
                    )
                }
            }

            AnimatedItem { ctx ->
                SettingsCardColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                ) {
                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Top,
                        unit = RendererSettings.sustainedPerformance,
                        title = stringResource(R.string.settings_renderer_sustained_performance_title),
                        summary = stringResource(R.string.settings_renderer_sustained_performance_summary)
                    )

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Middle,
                        unit = RendererSettings.requestMaxRefreshRate,
                        title = stringResource(R.string.settings_renderer_max_refresh_rate_title),
                        summary = stringResource(R.string.settings_renderer_max_refresh_rate_summary)
                    )

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Middle,
                        unit = RendererSettings.vsyncInZink,
                        title = stringResource(R.string.settings_renderer_vsync_in_zink_title),
                        summary = stringResource(R.string.settings_renderer_vsync_in_zink_summary)
                    )

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Bottom,
                        unit = RendererSettings.dumpShaders,
                        title = stringResource(R.string.settings_renderer_shader_dump_title),
                        summary = stringResource(R.string.settings_renderer_shader_dump_summary)
                    )
                }
            }

            AnimatedItem { ctx ->
                TurnipMCDriverAndMesaSection(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }
        }
    }
}

@Composable
private fun TurnipMCDriverAndMesaSection(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val drivers by DriverPluginManager.driversState.collectAsState()
    val zipDrivers = remember(drivers) { drivers.filter { it.isZipDriver } }
    var pendingDeleteDriver by remember { mutableStateOf<Driver?>(null) }
    var showDownloadDialog by remember { mutableStateOf(false) }

    fun queryDisplayName(uri: android.net.Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    val importDriverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = queryDisplayName(uri)
            AdrenoToolsDriverManager.importDriverZip(context, uri, fileName)
                .onSuccess { imported ->
                    RendererSettings.vulkanDriver.save(imported.id)
                    RendererSettings.zinkPreferSystemDriver.save(false)
                    Toast.makeText(
                        context,
                        context.getString(R.string.turnipmc_driver_import_success, imported.name),
                        Toast.LENGTH_LONG
                    ).show()
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.turnipmc_driver_import_failed, err.localizedMessage ?: err.toString()),
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    val importNativeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = queryDisplayName(uri) ?: "native.so"
            NativePluginManager.importLocalNativeLibrary(context, uri, fileName)
                .onSuccess { libs ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.turnipmc_native_import_success, libs.joinToString(", ")),
                        Toast.LENGTH_LONG
                    ).show()
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.turnipmc_native_import_failed, err.localizedMessage ?: err.toString()),
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    SettingsCardColumn(modifier = modifier) {
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(all = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TitleAndSummary(
                    modifier = Modifier.weight(1f),
                    title = stringResource(R.string.turnipmc_driver_download_title),
                    summary = stringResource(R.string.turnipmc_driver_download_summary)
                )
                Button(
                    onClick = { showDownloadDialog = true }
                ) {
                    Text(text = stringResource(R.string.turnipmc_driver_download_button))
                }
            }
        }

        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(all = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TitleAndSummary(
                    modifier = Modifier.weight(1f),
                    title = stringResource(R.string.turnipmc_driver_import_title),
                    summary = stringResource(R.string.turnipmc_driver_import_summary)
                )
                OutlinedButton(
                    onClick = {
                        importDriverLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    }
                ) {
                    Text(text = stringResource(R.string.turnipmc_driver_import_button))
                }
            }
        }

        if (zipDrivers.isNotEmpty()) {
            SettingsCard(
                modifier = Modifier.fillMaxWidth(),
                position = CardPosition.Middle
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(all = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.turnipmc_driver_manage_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    zipDrivers.forEach { driver ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = driver.name, style = MaterialTheme.typography.bodyMedium)
                                DriverSummaryLayout(driver)
                            }
                            TextButton(onClick = { pendingDeleteDriver = driver }) {
                                Text(text = stringResource(R.string.generic_delete))
                            }
                        }
                    }
                }
            }
        }

        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(all = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TitleAndSummary(
                    modifier = Modifier.weight(1f),
                    title = stringResource(R.string.turnipmc_native_import_title),
                    summary = stringResource(R.string.turnipmc_native_import_summary)
                )
                OutlinedButton(
                    onClick = {
                        importNativeLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    }
                ) {
                    Text(text = stringResource(R.string.turnipmc_driver_import_button))
                }
            }
        }

        val tuDebugOptions = remember {
            listOf(
                "" to "Default (Off)",
                "noconform" to "noconform (More GL/Vulkan extensions)",
                "sysmem" to "sysmem (Fix GMEM visual glitches)",
                "gmem" to "gmem (Force GMEM binning)",
                "noconform,sysmem" to "noconform,sysmem (Adreno 8xx / Shaders)"
            )
        }
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = RendererSettings.turnipDebugFlags,
            items = tuDebugOptions,
            title = stringResource(R.string.turnipmc_mesa_tu_debug_title),
            summary = stringResource(R.string.turnipmc_mesa_tu_debug_summary),
            getItemText = { it.second },
            getItemId = { it.first }
        )

        val zinkDescOptions = remember {
            listOf(
                "auto" to "Auto",
                "lazy" to "Lazy (Recommended for shaders)",
                "db" to "Descriptor Buffer (db)"
            )
        }
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = RendererSettings.zinkDescriptorMode,
            items = zinkDescOptions,
            title = stringResource(R.string.turnipmc_mesa_zink_descriptors_title),
            summary = stringResource(R.string.turnipmc_mesa_zink_descriptors_summary),
            getItemText = { it.second },
            getItemId = { it.first }
        )

        val cacheSizeOptions = remember {
            listOf("512M", "1G", "2G", "4G")
        }
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = RendererSettings.mesaShaderCacheSize,
            items = cacheSizeOptions,
            title = stringResource(R.string.turnipmc_mesa_shader_cache_title),
            summary = stringResource(R.string.turnipmc_mesa_shader_cache_summary),
            getItemText = { it },
            getItemId = { it }
        )
    }

    pendingDeleteDriver?.let { target ->
        SimpleAlertDialog(
            title = stringResource(R.string.generic_delete),
            text = stringResource(R.string.turnipmc_driver_delete_confirm, target.name),
            onConfirm = {
                AdrenoToolsDriverManager.deleteDriver(context, target.id)
                if (RendererSettings.vulkanDriver.getValue() == target.id) {
                    RendererSettings.vulkanDriver.save(RendererSettings.vulkanDriver.defaultValue)
                }
                pendingDeleteDriver = null
            },
            onDismiss = { pendingDeleteDriver = null }
        )
    }

    if (showDownloadDialog) {
        TurnipDriverDownloadDialog(
            onDismiss = { showDownloadDialog = false }
        )
    }
}

@Composable
private fun TurnipDriverDownloadDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sources = com.movtery.zalithlauncher.game.plugin.driver.TurnipDriverDownloader.SOURCES
    var selectedSource by remember { mutableStateOf(sources.first()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var assets by remember {
        mutableStateOf<List<com.movtery.zalithlauncher.game.plugin.driver.RemoteDriverAsset>>(emptyList())
    }
    var installingAsset by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(selectedSource) {
        isLoading = true
        errorText = null
        assets = emptyList()
        com.movtery.zalithlauncher.game.plugin.driver.TurnipDriverDownloader.fetchReleases(selectedSource)
            .onSuccess { list ->
                assets = list
                isLoading = false
            }
            .onFailure { err ->
                errorText = err.localizedMessage ?: err.toString()
                isLoading = false
            }
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (installingAsset == null) onDismiss() },
        title = {
            Text(text = stringResource(R.string.turnipmc_driver_download_title))
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    sources.forEach { src ->
                        val isSelected = src.id == selectedSource.id
                        androidx.compose.material3.FilterChip(
                            selected = isSelected,
                            onClick = { if (installingAsset == null) selectedSource = src },
                            label = { Text(text = src.repo.take(18), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text(
                    text = "${selectedSource.title}\n${selectedSource.subtitle}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.alpha(0.8f)
                )

                when {
                    installingAsset != null -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.turnipmc_driver_download_installing, installingAsset ?: ""),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    isLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.turnipmc_driver_download_loading),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    errorText != null -> {
                        Text(
                            text = errorText ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    assets.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.turnipmc_driver_download_empty),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    else -> {
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(assets.size) { idx ->
                                val item = assets[idx]
                                val sizeMb = String.format("%.1f MB", item.sizeBytes / (1024.0 * 1024.0))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.assetName,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = "${item.releaseTag} • ${item.publishedAt} • $sizeMb",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.alpha(0.7f)
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            installingAsset = item.assetName
                                            scope.launch {
                                                com.movtery.zalithlauncher.game.plugin.driver.TurnipDriverDownloader
                                                    .downloadAndInstall(context, item)
                                                    .onSuccess { imported ->
                                                        RendererSettings.vulkanDriver.save(imported.id)
                                                        RendererSettings.zinkPreferSystemDriver.save(false)
                                                        Toast.makeText(
                                                            context,
                                                            context.getString(R.string.turnipmc_driver_import_success, imported.name),
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                        installingAsset = null
                                                        onDismiss()
                                                    }
                                                    .onFailure { err ->
                                                        Toast.makeText(
                                                            context,
                                                            context.getString(R.string.turnipmc_driver_import_failed, err.localizedMessage ?: err.toString()),
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                        installingAsset = null
                                                    }
                                            }
                                        }
                                    ) {
                                        Text(text = stringResource(R.string.turnipmc_driver_download_button))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (installingAsset == null) onDismiss() },
                enabled = installingAsset == null
            ) {
                Text(text = stringResource(R.string.generic_cancel))
            }
        }
    )
}

@Composable
fun RendererSummaryLayout(renderer: LoadedRenderer) {
    FlowRow(
        modifier = Modifier.alpha(0.7f),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        with(renderer.renderer) {
            getRendererSummary()?.let { summary ->
                Text(text = summary, style = MaterialTheme.typography.labelSmall)
            }
        }

        val minVer = renderer.getDisplayMinMCVersion()
        val maxVer = renderer.getDisplayMaxMCVersion()

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (minVer != null || maxVer != null) {
                Text(text = stringResource(R.string.renderer_version_support), style = MaterialTheme.typography.labelSmall)

                minVer?.let {
                    Text(text = ">= $it", style = MaterialTheme.typography.labelSmall)
                }

                maxVer?.let {
                    Text(text = "<= $it", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun DriverSummaryLayout(driver: Driver) {
    with(driver) {
        summary?.let { text ->
            Text(
                modifier = Modifier.alpha(0.7f),
                text = text, style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun CustomResolutionSettingsCard(
    modifier: Modifier = Modifier,
    position: CardPosition = CardPosition.Middle
) {
    val context = LocalContext.current
    val screenSize = remember(context) { getRealScreenSize(context) }

    SettingsCard(
        modifier = modifier,
        position = position
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TitleAndSummary(
                title = stringResource(R.string.settings_renderer_resolution_scale_title),
                summary = stringResource(R.string.settings_renderer_resolution_custom_summary)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IntInputField(
                    modifier = Modifier.weight(1f),
                    value = RendererSettings.customResolutionWidth.state,
                    permitted = customResolutionRange(screenSize.width),
                    label = stringResource(R.string.settings_renderer_resolution_custom_width),
                    onValueChange = { RendererSettings.customResolutionWidth.save(it) }
                )
                IntInputField(
                    modifier = Modifier.weight(1f),
                    value = RendererSettings.customResolutionHeight.state,
                    permitted = customResolutionRange(screenSize.height),
                    label = stringResource(R.string.settings_renderer_resolution_custom_height),
                    onValueChange = { RendererSettings.customResolutionHeight.save(it) }
                )
            }
        }
    }
}