package dev.jainil.nvidiaopts.client.gui;

import dev.jainil.nvidiaopts.NvidiaOptimizer;
import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.util.GpuFrameTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.Arrays;

/**
 * Lightweight live mini-HUD showing NVIDIA VRAM, GPU frame time (ms),
 * current FPS, and rolling 1% Low FPS.
 */
public class NOptimizerHudOverlay {

    private static final int WINDOW_FRAMES = 120;
    private static final long[] FRAME_TIMES_NS = new long[WINDOW_FRAMES];
    private static final long[] SORT_SCRATCH = new long[WINDOW_FRAMES];
    private static int frameIdx = 0;
    private static int filled = 0;
    private static long lastFrameNs = 0L;

    private static long lastHudUpdateMs = 0L;
    private static String cachedText = "";
    private static int cachedColor = 0xFF76B900; // NVIDIA green

    public static void recordFrame() {
        long now = System.nanoTime();
        if (lastFrameNs != 0L) {
            FRAME_TIMES_NS[frameIdx] = now - lastFrameNs;
            frameIdx = (frameIdx + 1) % WINDOW_FRAMES;
            if (filled < WINDOW_FRAMES) filled++;
        }
        lastFrameNs = now;
    }

    private static int computeOnePercentLowFps() {
        if (filled < 10) return 0;
        System.arraycopy(FRAME_TIMES_NS, 0, SORT_SCRATCH, 0, filled);
        Arrays.sort(SORT_SCRATCH, 0, filled);
        // 99th percentile frame time = 1% low FPS
        int p99Idx = Math.min(filled - 1, (int) (filled * 0.99));
        long p99Ns = SORT_SCRATCH[p99Idx];
        if (p99Ns <= 0L) return 0;
        return (int) Math.min(9999L, 1_000_000_000L / p99Ns);
    }

    @SubscribeEvent
    public void onRenderGui(RenderGuiEvent.Post event) {
        if (!NvidiaModConfig.enableHudOverlay) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long nowMs = System.currentTimeMillis();
        if (nowMs - lastHudUpdateMs >= 250L || cachedText.isEmpty()) {
            lastHudUpdateMs = nowMs;
            int fps = mc.getFps();
            int low1 = computeOnePercentLowFps();
            double gpuMs = GpuFrameTimer.getLastGpuMs();
            int freeVram = NvidiaOptimizer.getFreeVramMB();
            int totalVram = NvidiaOptimizer.getTotalVramMB();

            StringBuilder sb = new StringBuilder(96);
            sb.append("nOptimiser | FPS ").append(fps);
            if (low1 > 0) sb.append(" (1% ").append(low1).append(')');
            if (gpuMs >= 0.0) sb.append(String.format(" | GPU %.1fms", gpuMs));
            if (totalVram > 0) sb.append(" | VRAM ").append(freeVram).append('/').append(totalVram).append("MB");
            if (NvidiaOptimizer.isVramPressured()) sb.append(" [LOW VRAM]");
            else if (GpuFrameTimer.isGpuPressured()) sb.append(" [GPU LOAD]");

            cachedText = sb.toString();
            cachedColor = (NvidiaOptimizer.isVramPressured() || GpuFrameTimer.isGpuPressured())
                    ? 0xFFFFAA00 : 0xFF76B900;
        }

        GuiGraphicsExtractor gg = event.getGuiGraphics();
        int width = mc.font.width(cachedText) + 8;
        gg.fill(4, 4, 4 + width, 16, 0x90000000);
        gg.textRenderer().accept(TextAlignment.LEFT, 8, 6, Component.literal(cachedText).withColor(cachedColor));
    }
}
