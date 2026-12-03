# TurnipMC

> **Unofficial Fork of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2)** (licensed under GNU GPLv3).  
> TurnipMC is an independent community fork and is not affiliated with or endorsed by the upstream Zalith Launcher project.

**TurnipMC** is a Minecraft: Java Edition launcher for Android focused on:
- **PC-emulator GPU driver support (AdrenoTools `.zip`)** — import Mesa Turnip (including v26.x builds for Snapdragon 8s Gen 4 / **Adreno 825**, Snapdragon 8 Elite / **Adreno 830**, and Adreno 6xx/7xx) or Qualcomm AdrenoTools `.zip` archives directly inside the launcher, just like Winlator, Yuzu, or Eden — no need to repackage drivers as separate APKs.
- **Expanded Iris Shader & Desktop OpenGL 4.6 support** — Kopper Zink + custom Turnip driver injection with configurable `TU_DEBUG`, `ZINK_DESCRIPTORS`, and `MESA_SHADER_CACHE_MAX_SIZE` options, while keeping full compatibility and safe fallback (MobileGlues / system Vulkan) for non-Adreno smartphones (Mali / Xclipse / PowerVR).
- **Built-in Voxy & Voxygen workflow (Minecraft 26.1+ / 1.21.x Fabric)**:
  - Direct import of ARM64 native libraries (such as `librocksdbjni-linux64.so` required by Voxy) without installing extra APKs.
  - One-tap **Voxy + Voxygen** profile preset (Desktop OpenGL 4.6 via Kopper Zink, OpenGL API, automatic Turnip override on Adreno).
  - Built-in **Voxy Compatibility Check** that verifies Voxy, Voxygen, Android compat mods (`voxy-android-compat` / `poxy`), RocksDB natives, Turnip driver status, and scans your Iris shaderpacks (`.zip`) for `voxy.json` / `voxy_opaque.glsl`.

---

## Key Changes Over Upstream

1. **Native Vulkan Driver Loader (`egl_bridge.c`, `driver_helper.c`, `Android.mk`)**
   - Supports arbitrary AdrenoTools `libraryName` entries from `meta.json` (e.g. `vulkan.ad07xx.so`, `vulkan.adreno.so`, `libvulkan_freedreno.so`) via `DRIVER_LIBRARY_NAME`.
   - Combines `DRIVER_PATH:APP_NATIVE_LIB_DIR` in the linker namespace so `liblinkerhook.so` and extracted `.zip` drivers load cleanly on Android 11–15+.
   - Fixes missing `-DADRENO_POSSIBLE` on the `vulkan_check` NDK target in `Android.mk`.
2. **AdrenoTools `.zip` Driver Manager (`AdrenoToolsDriverManager.kt`, `DriverPluginManager.kt`)**
   - Imports, validates, extracts (with read-only `0555` permissions for Android 14/15+), lists, and deletes `.zip` GPU drivers in Renderer Settings.
3. **Local Native Library Manager (`NativePluginManager.kt`)**
   - Loads locally imported ARM64 `.so` / `.zip` libraries (e.g. RocksDB for Voxy) alongside APK-based `NativeLibPlugin`s.
4. **Voxy & Voxygen Preset + Diagnostics (`VoxyCompatHelper.kt`, `VersionConfigScreen.kt`)**
   - Per-version preset and pre-flight checker including shaderpack `voxy.json` inspection.

---

## Quick Setup for Voxy + Voxygen (e.g. Poco F7 / Snapdragon 8s Gen 4 / Adreno 825)

1. Open **Renderer Settings** → **Import PC-Emulator GPU Driver (.zip)** and select a Mesa Turnip `.zip` driver for your GPU (for Poco F7 / Adreno 825, use a recent Turnip v26.x Adreno 8xx build).
2. In **Renderer Settings** → **Import Native Library (RocksDB / Voxy)**, import an ARM64 `librocksdbjni-linux64.so` (or `.zip` containing it).
3. Create a **Minecraft 26.1+ (Fabric)** instance and install:
   - `Fabric API`
   - `Sodium` (matching Voxy's required version)
   - `Voxy` + `Voxygen` (optional background LOD generator)
   - `Voxy Android Compatibility` (or `Poxy`)
   - Optional: `Iris` + a Voxy-aware shaderpack (must contain `voxy.json` / `voxy_opaque.glsl`)
4. Open the instance's **Version Settings** → **Voxy & Voxygen Support**:
   - Tap **Apply Voxy + Voxygen Preset**.
   - Tap **Check** to verify all components and shaderpacks before launching.

---

## Building

Requires JDK 21, Android SDK, and Android NDK:

```bash
./gradlew :ZalithLauncher:assembleDebug
```

To build for ARM64 only (smaller APK, recommended for modern phones):

```bash
./gradlew :ZalithLauncher:assembleDebug -Darch=arm64-v8a
```

---

## License & Credits

- Licensed under the **GNU General Public License v3.0** ([LICENSE](LICENSE)).
- Based on **Zalith Launcher 2** by MovTery and contributors (`Copyright (C) 2025-2026 MovTery`).
- Uses PojavLauncher / FCL native bridge architecture, Mesa Turnip / Zink conventions, and AdrenoTools driver package format.