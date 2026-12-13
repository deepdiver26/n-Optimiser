package dev.jainil.nvidiaopts.vulkan;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * NVIDIA-specific Vulkan backend optimizations for Minecraft 26.2+ (renderpearl).
 *
 * Designed to safely coexist with OpenGL mode: all LWJGL Vulkan / extension
 * checks are guarded so that running under OpenGL never throws NoClassDefFoundError.
 *
 * Supports detection and hook scaffolding for:
 *  - VK_NV_low_latency2 (NVIDIA Reflex + Boost)
 *  - VK_EXT_mesh_shader (GPU-driven mesh/task shader culling)
 *  - VK_KHR_ray_tracing_pipeline (Hardware RT cores)
 */
public final class VulkanNvidiaOptimizer {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean initialized = false;
    private static boolean vulkanBackendActive = false;
    private static boolean reflexSupported = false;
    private static boolean meshShaderSupported = false;
    private static boolean rayTracingSupported = false;

    private VulkanNvidiaOptimizer() {}

    /**
     * Initializes Vulkan NVIDIA capability detection.
     * Safe to call on any backend (no-ops cleanly if OpenGL is active).
     */
    public static void init() {
        if (initialized) return;
        initialized = true;

        try {
            // Check if LWJGL Vulkan bindings are present on the classpath
            Class.forName("org.lwjgl.vulkan.VK10");
            Class<?> nvLowLatency = safeLoadClass("org.lwjgl.vulkan.NVLowLatency2");
            Class<?> extMeshShader = safeLoadClass("org.lwjgl.vulkan.EXTMeshShader");
            Class<?> khrRayTracing = safeLoadClass("org.lwjgl.vulkan.KHRRayTracingPipeline");

            reflexSupported = (nvLowLatency != null);
            meshShaderSupported = (extMeshShader != null);
            rayTracingSupported = (khrRayTracing != null);

            LOGGER.info("[N-Optimizer] Vulkan LWJGL bindings detected (Reflex VK_NV_low_latency2={}, MeshShader VK_EXT_mesh_shader={}, RT VK_KHR_ray_tracing_pipeline={}).",
                    reflexSupported, meshShaderSupported, rayTracingSupported);
        } catch (ClassNotFoundException e) {
            LOGGER.debug("[N-Optimizer] LWJGL Vulkan bindings not present on classpath; skipping Vulkan init.");
        } catch (Throwable t) {
            LOGGER.warn("[N-Optimizer] Vulkan capability check failed: {}", t.getMessage());
        }
    }

    /**
     * Marks whether Minecraft's native Vulkan backend (renderpearl) is active.
     */
    public static void setVulkanBackendActive(boolean active) {
        vulkanBackendActive = active;
        if (active) {
            LOGGER.info("[N-Optimizer] Native Vulkan backend (renderpearl) active.");
        }
    }

    public static boolean isVulkanBackendActive() {
        return vulkanBackendActive;
    }

    public static boolean isReflexSupported() {
        return reflexSupported;
    }

    public static boolean isMeshShaderSupported() {
        return meshShaderSupported;
    }

    public static boolean isRayTracingSupported() {
        return rayTracingSupported;
    }

    private static Class<?> safeLoadClass(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
