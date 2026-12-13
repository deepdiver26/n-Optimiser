<div align="center">

<img src="src/main/resources/logo.png" alt="N-Optimizer Logo" width="220" />

# N-Optimizer

**Next-gen NVIDIA GPU & multi-tier simulation optimization mod for Minecraft (NeoForge).**

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%20%7C%2026.3-brightgreen?style=flat-square)](https://www.minecraft.net/)
[![Loader](https://img.shields.io/badge/Loader-NeoForge-orange?style=flat-square)](https://neoforged.net/)
[![Side](https://img.shields.io/badge/Side-Client--Only-blue?style=flat-square)](#installation)
[![License](https://img.shields.io/badge/License-MIT-lightgrey?style=flat-square)](#license)

</div>

---

## ✨ Key Features

### 🟢 NVIDIA Hardware & Driver Optimizations
- **Real-Time VRAM Telemetry (`GL_NVX_gpu_memory_info`)**: Monitors dedicated VRAM usage, flags VRAM pressure (`< 450 MB` free) to prevent PCIe spill, and displays live stats in the built-in HUD.
- **GPU Frame Timer (`GL_ARB_timer_query`)**: Double-buffered hardware GPU frame-time profiler for accurate GPU vs. CPU bottleneck tracking.
- **Multi-Threaded Shader Compilation (`ARB_parallel_shader_compile`)**: Offloads shader compilation across multiple driver threads to eliminate main-thread stutters.
- **Bindless Texture & Mesh Shader Support**:
  - `GL_ARB_bindless_texture` 64-bit resident texture handle manager (`BindlessTextureManager`).
  - `GL_NV_mesh_shader` capability detection for Turing+ (GTX 16xx / RTX 20xx+) GPUs.
- **Minecraft 26.2+ Native Vulkan (`renderpearl`)**:
  - Safe capability detection for **NVIDIA Reflex + Boost (`VK_NV_low_latency2`)**, **Vulkan Mesh Shaders (`VK_EXT_mesh_shader`)**, and **Hardware Ray Tracing (`VK_KHR_ray_tracing_pipeline`)**.
- **Optimus Laptop VSync Fix & `GL_FASTEST` Hints**: Prevents iGPU/dGPU swap-interval micro-stutters and sets fast driver hints for mipmaps, perspective correction, and primitive smoothing.

### ⚡ Multi-Tier Simulation & Rendering Optimizations
- **Dynamic Render Distance & Transit Mode**: Automatically scales render distance and entity/particle budgets during fast travel or heavy GPU load.
- **Smart Occlusion & Fog Horizon Culling**: Skips redundant hidden-face/entity/block-entity work in deep fog and occluded zones.
- **Mob AI & Particle Throttling**: Reduces distant simulation overhead without affecting nearby gameplay.
- **Built-In Live HUD & Diagnostics**: Toggleable overlay showing live VRAM usage, GPU frame time, and 1% low FPS.

---

## 🤝 Mod Compatibility
- **Client-Side Only**: Drop it into your `mods/` folder — works on vanilla and modded servers without server installation.
- **Sodium / Iris / Distant Horizons**: Automatically detects Sodium/Iris and yields conflicting terrain passes so everything runs smoothly together.

---

## 📦 Installation
1. Install **NeoForge** (`21.1.x` for MC 1.21.1, or `26.3.x` for MC 26.3).
2. Download the matching `noptimizer-1.0.0.jar` and place it in your `.minecraft/mods/` folder.
3. Launch the game — N-Optimizer activates automatically!

---

## 🛠️ Building from Source
Requires **Java 21**.

```bash
./gradlew build
```

Output JAR: `build/libs/noptimizer-1.0.0.jar`

Run in development:
```bash
./gradlew runClient
```

---

## 📄 License
MIT License — see [neoforge.mods.toml](src/main/resources/META-INF/neoforge.mods.toml) for details.
