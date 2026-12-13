package dev.jainil.nvidiaopts;

import com.mojang.logging.LogUtils;
import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.lwjgl.opengl.ARBParallelShaderCompile;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GLCapabilities;
import org.slf4j.Logger;

/**
 * Applies NVIDIA-specific OpenGL and Minecraft rendering optimisations.
 *
 * Techniques used:
 *  - Disable hardware dithering on 32-bit truecolor framebuffers (frees fragment ALU cycles)
 *  - Set optimal polygon and line smooth hints (GL_FASTEST)
 *  - Enable seamless cubemap filtering (reduces seam artifacts, slight GPU win)
 *  - Set optimal swap interval hint (vsync timing)
 *  - Log GPU capability info for debugging
 */
public class NvidiaOptimizer {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile long lastVramPollMs = 0L;
    private static volatile boolean vramPressured = false;

    /**
     * Cached (2s poll) NVIDIA VRAM pressure check via NVX_gpu_memory_info.
     * Returns true when free VRAM drops below 450 MB to prevent PCIe spill.
     */
    public static boolean isVramPressured() {
        long now = System.currentTimeMillis();
        if (now - lastVramPollMs >= 2000L) {
            lastVramPollMs = now;
            int free = getFreeVramMB();
            vramPressured = (free > 0 && free < 450);
        }
        return vramPressured;
    }

    public static void applyAll() {
        if (!NvidiaModConfig.enableOpenGLTweaks) return;
        dev.jainil.nvidiaopts.vulkan.VulkanNvidiaOptimizer.init();
        applyOpenGLTweaks();
        applyMinecraftOptions();
        logGpuCapabilities();
    }

    // -------------------------------------------------------------------------
    // OpenGL-level tweaks (safe to call after context is created)
    // -------------------------------------------------------------------------

    private static void applyOpenGLTweaks() {
        try {
            // Seamless cubemap filtering: eliminates visible seams on skybox/env maps.
            GL32.glEnable(GL32.GL_TEXTURE_CUBE_MAP_SEAMLESS);
            LOGGER.info("[N-Optimizer] GL_TEXTURE_CUBE_MAP_SEAMLESS enabled.");
        } catch (Throwable e) {
            LOGGER.warn("[N-Optimizer] Could not enable seamless cubemap: {}", e.getMessage());
        }

        try {
            // Hint driver to prefer performance over quality for perspective correction.
            GL11.glHint(GL11.GL_PERSPECTIVE_CORRECTION_HINT, GL11.GL_FASTEST);
            LOGGER.info("[N-Optimizer] GL_PERSPECTIVE_CORRECTION_HINT set to GL_FASTEST.");
        } catch (Throwable e) {
            LOGGER.warn("[N-Optimizer] Could not set perspective hint: {}", e.getMessage());
        }

        try {
            // Disable 16-bit hardware dithering on 32-bit truecolor displays.
            // Eliminates redundant ALU dithering passes in GPU fragment pipelines.
            GL11.glDisable(GL11.GL_DITHER);
            LOGGER.info("[N-Optimizer] GL_DITHER disabled (freed fragment shader ALU cycles).");
        } catch (Throwable e) {
            LOGGER.warn("[N-Optimizer] Could not disable GL_DITHER: {}", e.getMessage());
        }

        try {
            // Set primitive smooth hints to GL_FASTEST to avoid driver anti-aliasing overhead.
            GL11.glHint(GL11.GL_LINE_SMOOTH_HINT, GL11.GL_FASTEST);
            GL11.glHint(GL11.GL_POLYGON_SMOOTH_HINT, GL11.GL_FASTEST);
            GL11.glHint(0x8192, GL11.GL_FASTEST); // GL_GENERATE_MIPMAP_HINT
            GL11.glHint(0x84EF, GL11.GL_FASTEST); // GL_TEXTURE_COMPRESSION_HINT
            LOGGER.info("[N-Optimizer] Primitive, mipmap, and texture compression hints set to GL_FASTEST.");
        } catch (Throwable e) {
            LOGGER.warn("[N-Optimizer] Could not set primitive smooth hints: {}", e.getMessage());
        }

        try {
            // Enable multi-threaded shader compilation on NVIDIA drivers if supported
            GLCapabilities caps = GL.getCapabilities();
            if (caps != null && caps.GL_ARB_parallel_shader_compile) {
                int shaderThreads = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
                ARBParallelShaderCompile.glMaxShaderCompilerThreadsARB(shaderThreads);
                LOGGER.info("[N-Optimizer] ARB_parallel_shader_compile enabled ({} threads).", shaderThreads);
            }
            if (caps != null && caps.GL_NV_mesh_shader) {
                LOGGER.info("[N-Optimizer] GL_NV_mesh_shader supported (Turing+ GPU-driven mesh/task culling capable).");
            }
            dev.jainil.nvidiaopts.util.BindlessTextureManager.isSupported();
        } catch (Throwable ignored) {}

        try {
            // Enforce swap interval 0 when VSync is off (prevents NVIDIA Optimus windowed triple-buffer lock)
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null && !mc.options.enableVsync().get()) {
                Class.forName("org.lwjgl.glfw.GLFW").getMethod("glfwSwapInterval", int.class).invoke(null, 0);
                LOGGER.info("[N-Optimizer] Enforced glfwSwapInterval(0) for low-latency NVIDIA frame pacing.");
            }
        } catch (Throwable ignored) {}
    }

    // -------------------------------------------------------------------------
    // Minecraft option tweaks
    // -------------------------------------------------------------------------

    private static void applyMinecraftOptions() {
        try {
            Minecraft mc = Minecraft.getInstance();
            Options opts = mc.options;

            // Enable entity shadows if disabled (handled cheaply on modern GPU)
            if (!opts.entityShadows().get()) {
                opts.entityShadows().set(true);
                LOGGER.info("[N-Optimizer] Entity shadows enabled.");
            }

            mc.options.save();
        } catch (Throwable e) {
            LOGGER.warn("[N-Optimizer] Could not apply Minecraft options: {}", e.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // Diagnostic logging
    // -------------------------------------------------------------------------

    public static int getTotalVramMB() {
        try {
            if (!NvidiaDetector.isNvidiaGpu()) return -1;
            int kb = GL11.glGetInteger(0x9048); // GL_GPU_MEMORY_INFO_TOTAL_AVAILABLE_MEMORY_NVX
            return kb > 0 ? kb / 1024 : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static int getFreeVramMB() {
        try {
            if (!NvidiaDetector.isNvidiaGpu()) return -1;
            int kb = GL11.glGetInteger(0x9049); // GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX
            return kb > 0 ? kb / 1024 : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void logGpuCapabilities() {
        try {
            String renderer = GL11.glGetString(GL11.GL_RENDERER);
            String version  = GL11.glGetString(GL11.GL_VERSION);
            String glslVer  = GL11.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION);
            int totalVram = getTotalVramMB();
            int freeVram = getFreeVramMB();

            LOGGER.info("[N-Optimizer] ---- GPU Capabilities ----");
            LOGGER.info("[N-Optimizer] Renderer : {}", renderer);
            LOGGER.info("[N-Optimizer] GL Version: {}", version);
            LOGGER.info("[N-Optimizer] GLSL      : {}", glslVer);
            if (totalVram > 0) {
                LOGGER.info("[N-Optimizer] VRAM (NVX): {} MB free / {} MB total", freeVram, totalVram);
            }
            LOGGER.info("[N-Optimizer] -------------------------");
        } catch (Throwable e) {
            LOGGER.warn("[N-Optimizer] Could not log GPU capabilities: {}", e.getMessage());
        }
    }
}
