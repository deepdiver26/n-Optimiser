package dev.jainil.nvidiaopts.util;

import dev.jainil.nvidiaopts.NvidiaDetector;
import org.lwjgl.opengl.ARBTimerQuery;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLCapabilities;

/**
 * Double-buffered NVIDIA/OpenGL GPU frame-time profiler using GL_ARB_timer_query.
 * Reads results asynchronously (only when GL_QUERY_RESULT_AVAILABLE is true) so it
 * never stalls the GPU pipeline.
 */
public final class GpuFrameTimer {

    private static boolean initialized = false;
    private static boolean supported = false;

    private static final int[] startQueries = new int[2];
    private static final int[] endQueries = new int[2];
    private static final boolean[] submitted = new boolean[2];
    private static int activeSlot = 0;

    private static volatile double lastGpuMs = -1.0;

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            if (!NvidiaDetector.isNvidiaGpu()) return;
            GLCapabilities caps = GL.getCapabilities();
            if (caps != null && caps.GL_ARB_timer_query) {
                startQueries[0] = GL15.glGenQueries();
                startQueries[1] = GL15.glGenQueries();
                endQueries[0] = GL15.glGenQueries();
                endQueries[1] = GL15.glGenQueries();
                supported = (startQueries[0] != 0 && endQueries[0] != 0);
            }
        } catch (Throwable ignored) {
            supported = false;
        }
    }

    public static void onFrameStart() {
        if (!initialized) init();
        if (!supported) return;

        int readSlot = activeSlot ^ 1;
        if (submitted[readSlot]) {
            int avail = GL15.glGetQueryObjecti(endQueries[readSlot], GL15.GL_QUERY_RESULT_AVAILABLE);
            if (avail != 0) {
                long startNs = ARBTimerQuery.glGetQueryObjectui64(startQueries[readSlot], GL15.GL_QUERY_RESULT);
                long endNs = ARBTimerQuery.glGetQueryObjectui64(endQueries[readSlot], GL15.GL_QUERY_RESULT);
                if (endNs > startNs) {
                    lastGpuMs = (endNs - startNs) / 1_000_000.0;
                }
                submitted[readSlot] = false;
            }
        }

        ARBTimerQuery.glQueryCounter(startQueries[activeSlot], GL33.GL_TIMESTAMP);
    }

    public static void onFrameEnd() {
        if (!supported) return;
        ARBTimerQuery.glQueryCounter(endQueries[activeSlot], GL33.GL_TIMESTAMP);
        submitted[activeSlot] = true;
        activeSlot ^= 1;
    }

    public static double getLastGpuMs() {
        return lastGpuMs;
    }

    public static boolean isGpuPressured() {
        return lastGpuMs > 14.0;
    }
}
