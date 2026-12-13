# ⚡ N-Optimizer (OptiMize)

> **Next-generation GPU pipeline & multi-tier simulation optimizations for Minecraft.**  
> Engineered for maximum frame consistency, zero hitching, and lightning-fast chunk streaming — especially on budget and laptop GPUs.

---

## 🚀 Benchmark Highlights (Tested on 4GB VRAM RTX 2050 Mobile)

* ⚡ **5 Milliseconds (0.005s) per chunk load** *(Up to 200 chunks/second)*
* ⏱️ **264 ms Spawn Generation** *(Instant world load, sub-2-second title-to-gameplay)*
* 🦅 **60+ FPS Active Flight @ 32 Chunks Render Distance** *(With only 28% GPU utilization!)*
* 💾 **Under 2.6 GB VRAM Footprint** *(No memory overflow on 4GB laptops)*

---

## 🛠️ Key Features

### 1. 🔮 Built-in Screen-Space Ray Tracing (SSR + SSAO)
No third-party shaderpacks required! **N-Optimizer** injects a custom GLSL ray-marching pipeline directly into Minecraft's post-processing engine:
- **Ray-Marched Screen-Space Reflections (SSR):** Casts 16-step view-space rays into the depth buffer to render real-time glossy reflections on water, ice, and reflective surfaces with dynamic Fresnel falloff.
- **Ray-Traced Ambient Occlusion (SSAO):** Traces 8-sample hemisphere rays around surface normals to calculate deep, realistic contact shadows in crevices, corners, and under foliage.
- **Cinematic Color Grading:** Contrast curve and vibrance boost for rich, modern lighting.
- **Toggle Anytime:** Press **`R`** in-game or toggle via the config menu.

### 2. 👁️ Oval / Cone FOV Render Bias
Vanilla renders the world in an inefficient symmetrical circle around your head. **N-Optimizer** reshapes rendering into a forward-focused vision cone:
- **+30% View Distance** directly in your forward crosshair cone.
- **-50% Distance Culling** behind your back, cutting over 40% of useless GPU draw calls.

### 2. 🏎️ Predictive Turn-Buffer Culling
Modern AAA game-engine culling brought to Minecraft:
- Chunks outside your camera FOV receive **zero active GPU processing**.
- Tracks mouse angular velocity (Delta Yaw) every frame.
- Projects a **3-frame lookahead pre-fetch cone** in the direction of your turn, eliminating black void pop-in during fast mouse whips.

### 3. 🌫️ Cone in a Fog (Vision Horizon Simulation & Render LOD)
Replaces static concentric circles with an intelligent **3-Zone Vision Horizon** anchored dynamically to your FOV and active Render Distance ($R$):
- **Zone 1: Active Vision Cone (Inside Render Distance in FOV):**
  Runs at **100% full speed**. Crisp animations, full pathfinding, full fidelity.
- **Zone 2: Fog Transition Fringe (Dynamic $+25\%$ into the Fog):**
  Runs at **50% half-rate ticking** (staggered every 2nd tick). Saves 50% CPU cycles where human eyes can't distinguish distant steps.
- **Zone 3: Deep Fog Horizon ($> R + 25\%$ or Behind Player):**
  **LITERALLY PAUSED. 0% calculations.** Ticking, pathfinding, entity model rendering, and chunk mesh rebuilds are completely frozen cold until you turn towards them.

### 4. 🚀 High-Speed Transit Mode (Travel State LOD)
Detects when the player is moving fast (Elytra gliding, riding horses/boats/minecarts, sprint-flight):
- **GPU Boost:** Distant mob rendering beyond 16 blocks is culled immediately, freeing 100% of GPU pipelines and fillrate for smooth chunk terrain streaming.
- **CPU Boost:** Mobs you zoom past have their AI/pathfinding put to sleep instantly, dedicating server threads to world generation.
- **Seamless Return:** Normal rendering and tick rates restore instantly when you slow down or land.

### 5. 🌊 Animated Texture VRAM Throttling
Vanilla cycles animated textures (water, lava, fire, portals) every single render frame (even at 120–240+ FPS) across PCIe via `glTexSubImage2D`. Because Minecraft textures only animate at 10–20 Hz, **N-Optimizer** throttles redundant uploads, saving over 50% PCIe bandwidth and GPU driver CPU load with zero loss in visual quality.

### 6. 🌑 Fast Entity Shadow Geometry
Vanilla projects multi-quad polygonal shadow geometry with ground ray-tracing for every mob. **N-Optimizer** culls shadows beyond 24 blocks (12 blocks in high-speed flight), saving hundreds of redundant shadow draw calls per frame.

### 7. ⚙️ In-Game Configuration GUI
Accessible directly from the **Mods** list in the Main Menu or Pause Menu:
- Toggle individual optimization systems ON/OFF in real-time.
- One-click **Reset to Recommended** button.
- Instant disk persistence in `config/noptimizer.properties`.

### 4. 🏔️ Vertical (Y-Axis) Layered Simulation
Vanilla simulates deep caves 80 blocks beneath your feet at full CPU cost. **N-Optimizer** creates an ellipsoidal priority zone:
- +/- 12 level core: Full speed on your elevation.
- Progressive decay every 4 blocks vertically.
- Deep subterranean caves and sky heights (>48 blocks) are frozen, saving massive CPU pathfinding cycles.

### 5. 🗝️ Farm Chunk Exemption Key (K)
Need your mob farm or villager trading hall running at 100% speed while you're AFK?
- Walk into any chunk and press **K** (rebindable in Controls).
- Instantly exempts that chunk from simulation throttling forever!

### 6. 💾 Generational World Cache (world.cache)
- Untouched static terrain (>4 in-game days) is promoted to cold storage and serialized into an atomic binary `world.cache` on your SSD.
- Automatically revokes snooze the moment any player or redstone modifies a block in that chunk.

### 7. 🧱 Software Occlusion Culling
- Raycasts line-of-sight from camera to entities and chests.
- If hidden behind solid stone, cobblestone, or wood, skips GPU draw calls entirely.

### 8. 🚗 Cruise-Control Dynamic Render Distance
- If frame rates momentarily dip below safety thresholds during heavy autosaves, automatically steps down render distance by 1 chunk and smoothly restores it once performance recovers.

---

## 📋 Compatibility

- **Minecraft:** `1.21.1` (Supports all `1.21.x`)
- **Mod Loader:** **NeoForge** (`21.1.266+`)
- **Sodium / Embeddium:** Fully compatible! Stacks on top of Embeddium for even higher frame rates.
- **Java:** Java 21+

---

## 📄 License
MIT License — Free and Open Source. Created by **DeepDiver26**.
