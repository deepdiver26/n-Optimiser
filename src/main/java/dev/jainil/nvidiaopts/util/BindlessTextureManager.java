package dev.jainil.nvidiaopts.util;

import com.mojang.logging.LogUtils;
import org.lwjgl.opengl.ARBBindlessTexture;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.slf4j.Logger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages NVIDIA/OpenGL Bindless Texture handles (GL_ARB_bindless_texture).
 *
 * When supported by the GPU/driver (and when Sodium is not replacing the backend),
 * textures can be converted into 64-bit resident handles so shaders/passes can
 * reference them without binding/unbinding texture slots every draw call.
 */
public final class BindlessTextureManager {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<Integer, Long> residentHandles = new ConcurrentHashMap<>();
    private static Boolean supported = null;

    private BindlessTextureManager() {}

    /**
     * Returns true if GL_ARB_bindless_texture is supported on the current GL context.
     */
    public static boolean isSupported() {
        if (supported != null) return supported;
        try {
            GLCapabilities caps = GL.getCapabilities();
            supported = (caps != null && caps.GL_ARB_bindless_texture);
            if (supported) {
                LOGGER.info("[N-Optimizer] GL_ARB_bindless_texture supported (64-bit resident texture handles available).");
            }
        } catch (Throwable t) {
            supported = false;
        }
        return supported;
    }

    /**
     * Returns a 64-bit resident bindless handle for the given OpenGL texture ID,
     * making it resident if not already. Returns 0L if unsupported or on error.
     */
    public static long getOrMakeResident(int textureId) {
        if (textureId <= 0 || !isSupported()) return 0L;

        Long existing = residentHandles.get(textureId);
        if (existing != null) return existing;

        try {
            long handle = ARBBindlessTexture.glGetTextureHandleARB(textureId);
            if (handle != 0L) {
                if (!ARBBindlessTexture.glIsTextureHandleResidentARB(handle)) {
                    ARBBindlessTexture.glMakeTextureHandleResidentARB(handle);
                }
                residentHandles.put(textureId, handle);
            }
            return handle;
        } catch (Throwable t) {
            LOGGER.debug("[N-Optimizer] Failed to make texture {} resident: {}", textureId, t.getMessage());
            return 0L;
        }
    }

    /**
     * Releases all tracked resident handles (e.g. on resource reload or shutdown).
     */
    public static void releaseAll() {
        if (!isSupported() || residentHandles.isEmpty()) {
            residentHandles.clear();
            return;
        }
        for (Long handle : residentHandles.values()) {
            try {
                if (handle != null && handle != 0L && ARBBindlessTexture.glIsTextureHandleResidentARB(handle)) {
                    ARBBindlessTexture.glMakeTextureHandleNonResidentARB(handle);
                }
            } catch (Throwable ignored) {}
        }
        residentHandles.clear();
    }

    public static int getResidentCount() {
        return residentHandles.size();
    }
}
