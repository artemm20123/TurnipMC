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
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.path.PathManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class DriverRepoSource(
    val id: String,
    val title: String,
    val subtitle: String,
    val owner: String,
    val repo: String,
    val preferAssetKeyword: String? = null
)

data class RemoteDriverAsset(
    val releaseTag: String,
    val releaseName: String,
    val assetName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val publishedAt: String
)

/**
 * Fetches and downloads AdrenoTools-compatible Turnip/Qualcomm .zip GPU drivers directly from
 * curated GitHub release repositories.
 */
object TurnipDriverDownloader {

    val SOURCES: List<DriverRepoSource> = listOf(
        DriverRepoSource(
            id = "stevenmxz",
            title = "StevenMXZ Turnip (A6xx/A7xx/A8xx)",
            subtitle = "Unified Mesa Turnip v27.x / Gen8 — best for Adreno 825 (Poco F7) & 830/840",
            owner = "StevenMXZ",
            repo = "Adreno-Tools-Drivers"
        ),
        DriverRepoSource(
            id = "droiddeck",
            title = "DroidDeck Turnip (DD-Turnip-Emu)",
            subtitle = "Weekly Mesa main builds with fresh Adreno 8xx/7xx/6xx patches",
            owner = "Droid-Deck",
            repo = "Drivers",
            preferAssetKeyword = "Emu"
        ),
        DriverRepoSource(
            id = "banner",
            title = "Banner's Turnip",
            subtitle = "Community Turnip builds with Adreno 8xx stability fixes",
            owner = "The412Banner",
            repo = "Banners-Turnip"
        ),
        DriverRepoSource(
            id = "mrpurple",
            title = "MrPurple Turnip",
            subtitle = "Performance-tuned Mesa Turnip builds (A6xx/A7xx/A8xx)",
            owner = "MrPurple666",
            repo = "purple-turnip"
        ),
        DriverRepoSource(
            id = "k11mch1",
            title = "K11MCH1 AdrenoTools",
            subtitle = "Classic Mesa Turnip & Qualcomm proprietary Adreno drivers",
            owner = "K11MCH1",
            repo = "AdrenoToolsDrivers"
        )
    )

    suspend fun fetchReleases(source: DriverRepoSource, limit: Int = 10): Result<List<RemoteDriverAsset>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val apiUrl = "https://api.github.com/repos/${source.owner}/${source.repo}/releases?per_page=$limit"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "TurnipMC-Android-Launcher")
                }

                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("GitHub API HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val jsonArray = JsonParser.parseString(body).asJsonArray
                    val items = mutableListOf<RemoteDriverAsset>()

                    for (el in jsonArray) {
                        val releaseObj = el.asJsonObject
                        val tag = releaseObj.get("tag_name")?.takeIf { !it.isJsonNull }?.asString ?: ""
                        val name = releaseObj.get("name")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() } ?: tag
                        val publishedAt = releaseObj.get("published_at")?.takeIf { !it.isJsonNull }?.asString?.take(10) ?: ""
                        val assets = releaseObj.getAsJsonArray("assets") ?: continue

                        val zipAssets = mutableListOf<RemoteDriverAsset>()
                        for (assetEl in assets) {
                            val assetObj = assetEl.asJsonObject
                            val assetName = assetObj.get("name")?.takeIf { !it.isJsonNull }?.asString ?: continue
                            val lower = assetName.lowercase()
                            if (!lower.endsWith(".zip") && !lower.endsWith(".adpkg")) continue
                            if (lower.contains("source") || lower.contains("debug") || lower.endsWith(".sha256")) continue

                            val downloadUrl = assetObj.get("browser_download_url")?.takeIf { !it.isJsonNull }?.asString ?: continue
                            val size = assetObj.get("size")?.takeIf { !it.isJsonNull }?.asLong ?: 0L

                            zipAssets.add(
                                RemoteDriverAsset(
                                    releaseTag = tag,
                                    releaseName = name,
                                    assetName = assetName,
                                    downloadUrl = downloadUrl,
                                    sizeBytes = size,
                                    publishedAt = publishedAt
                                )
                            )
                        }

                        // If a source specifies a preferred asset keyword (e.g. DD-Turnip-Emu), prioritize those
                        val keyword = source.preferAssetKeyword
                        val filtered = if (keyword != null) {
                            zipAssets.filter { it.assetName.contains(keyword, ignoreCase = true) }.ifEmpty { zipAssets }
                        } else {
                            zipAssets
                        }
                        items.addAll(filtered)
                    }

                    items
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun downloadAndInstall(
        context: Context,
        asset: RemoteDriverAsset
    ): Result<Driver> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(PathManager.DIR_CACHE, "turnip_downloads")
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val tempFile = File(cacheDir, asset.assetName.replace(Regex("[^A-Za-z0-9._-]"), "_"))

            try {
                val conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 60000
                    setRequestProperty("User-Agent", "TurnipMC-Android-Launcher")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("Download failed (HTTP $code)")
                    }
                    conn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                AdrenoToolsDriverManager.importDriverFile(
                    context = context,
                    archiveFile = tempFile,
                    fallbackFileName = asset.assetName
                ).getOrThrow()
            } finally {
                tempFile.delete()
            }
        }
    }
}
