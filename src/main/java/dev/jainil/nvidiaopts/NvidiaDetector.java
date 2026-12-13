package dev.jainil.nvidiaopts;

import com.mojang.logging.LogUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;

/**
 * Detects whether the system is running an NVIDIA GPU
 * by querying the OpenGL renderer string via LWJGL safely on the render thread.
 */
public class NvidiaDetector {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static Boolean cachedResult = null;

    /**
     * Returns true if the current GPU is NVIDIA.
     * Result is cached after first call.
     */
    public static boolean isNvidiaGpu() {
        if (cachedResult != null) return cachedResult;

        try {
            // Guard: verify an active OpenGL context exists on this thread before invoking native GL
            if (GL.getCapabilities() == null) {
                return false;
            }

            String renderer = GL11.glGetString(GL11.GL_RENDERER);
            String vendor   = GL11.glGetString(GL11.GL_VENDOR);

            LOGGER.info("[N-Optimizer] GPU Renderer: {}", renderer);
            LOGGER.info("[N-Optimizer] GPU Vendor:   {}", vendor);

            if (renderer != null && renderer.toUpperCase().contains("NVIDIA")) {
                cachedResult = true;
            } else if (vendor != null && vendor.toUpperCase().contains("NVIDIA")) {
                cachedResult = true;
            } else {
                cachedResult = false;
            }
        } catch (Throwable t) {
            LOGGER.warn("[N-Optimizer] Could not query GPU info (GL context not ready on this thread): {}", t.getMessage());
            return false;
        }

        return cachedResult != null ? cachedResult : false;
    }

    /** Returns the raw GPU renderer string, or "Unknown". */
    public static String getRendererString() {
        try {
            if (GL.getCapabilities() == null) {
                return "Unknown";
            }
            String r = GL11.glGetString(GL11.GL_RENDERER);
            return r != null ? r : "Unknown";
        } catch (Throwable t) {
            return "Unknown";
        }
    }
}
