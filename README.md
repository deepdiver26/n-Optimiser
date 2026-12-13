# NvidiaOpts — NVIDIA GPU Optimisation Mod for Minecraft 1.21.1

A NeoForge mod that detects NVIDIA GPUs at runtime and applies targeted OpenGL + Minecraft rendering optimisations.

## Features
- ✅ NVIDIA GPU detection via OpenGL vendor/renderer string
- ✅ Seamless cubemap filtering (reduces skybox seam artifacts)
- ✅ Perspective correction hint set to `GL_FASTEST`
- ✅ Auto-bumps render distance to 12 if currently below that
- ✅ Enables entity shadows (cheap on NVIDIA)
- ✅ Full GPU capability logging on startup

## Requirements
- Minecraft 1.21.1
- NeoForge 21.1.266+
- Java 21

## Building
```bash
./gradlew build
```
Output JAR → `build/libs/nvidiaopts-1.0.0.jar`

## Running in dev
```bash
./gradlew runClient
```
