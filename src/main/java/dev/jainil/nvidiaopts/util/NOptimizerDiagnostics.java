package dev.jainil.nvidiaopts.util;

import com.mojang.logging.LogUtils;
import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.PlayerLocomotionTracker;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight, zero-blocking Diagnostic & Stutter Listener.
 *
 * Captures only performance anomalies (frame spikes >50ms, server tick stalls >80ms,
 * high heap pressure >88%) and writes them asynchronously to logs/noptimizer-diagnostics.log
 * so stutters can be diagnosed cleanly without bloating or stalling the main threads.
 */
public class NOptimizerDiagnostics {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Path DIAG_LOG = Paths.get("logs", "noptimizer-diagnostics.log");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private static final long FRAME_SPIKE_NS = 50_000_000L;   // > 50ms (< 20 FPS frame)
    private static final long SERVER_STALL_NS = 80_000_000L;  // > 80ms server tick
    private static final long LOG_COOLDOWN_MS = 2_000L;
    private static final long FLUSH_INTERVAL_MS = 5_000L;

    private static final ConcurrentLinkedQueue<String> QUEUE = new ConcurrentLinkedQueue<>();
    private static final AtomicBoolean FLUSHING = new AtomicBoolean(false);
    private static volatile boolean sessionHeaderWritten = false;
    private static volatile long lastFlushMs = 0L;

    // Client frame timing
    private static long lastFrameNs = 0L;
    private static long lastFrameLogMs = 0L;
    private static int suppressedFrameSpikes = 0;
    private static double maxSuppressedFrameMs = 0.0;

    // Server tick timing
    private static long serverTickStartNs = 0L;
    private static long lastServerLogMs = 0L;
    private static int suppressedServerStalls = 0;
    private static double maxSuppressedServerMs = 0.0;

    // Heap & VRAM check cooldowns
    private static long lastHeapLogMs = 0L;
    private static long lastVramLogMs = 0L;

    public static void logSessionStart(String gpuRenderer) {
        if (sessionHeaderWritten) return;
        sessionHeaderWritten = true;

        try {
            Files.createDirectories(DIAG_LOG.getParent());
            Files.writeString(DIAG_LOG, "", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (Exception ignored) {}

        int totalVram = dev.jainil.nvidiaopts.NvidiaOptimizer.getTotalVramMB();
        int freeVram = dev.jainil.nvidiaopts.NvidiaOptimizer.getFreeVramMB();
        String vramInfo = totalVram > 0 ? (freeVram + "/" + totalVram + "MB") : "N/A";

        enqueue("INFO", String.format(
                "Session started | GPU=%s | VRAM=%s | HeapMax=%dMB | Sodium=%s | EntityCulling=%s | Iris=%s | FastChunkGen=%s | ConeInFog=%s | WorldCache=%s",
                gpuRenderer,
                vramInfo,
                HardwareInfo.getTotalRamMB(),
                ModCompatDetector.isSodiumOrEmbeddiumLoaded(),
                ModCompatDetector.isEntityCullingLoaded(),
                ModCompatDetector.isIrisLoaded(),
                NvidiaModConfig.enableFastChunkGen,
                NvidiaModConfig.enableConeInFog,
                NvidiaModConfig.enableWorldCache
        ));
        flushAsync();
    }

    /**
     * Called once per frame from RenderFrameEvent.Pre.
     */
    public static void onClientFrame() {
        long nowNs = System.nanoTime();
        if (lastFrameNs == 0L) {
            lastFrameNs = nowNs;
            return;
        }

        long deltaNs = nowNs - lastFrameNs;
        lastFrameNs = nowNs;

        if (deltaNs > FRAME_SPIKE_NS) {
            double ms = deltaNs / 1_000_000.0;
            long nowMs = System.currentTimeMillis();

            // Ignore initial world-load / pause-screen spikes
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.isPaused()) {
                return;
            }

            if (nowMs - lastFrameLogMs >= LOG_COOLDOWN_MS) {
                String extra = suppressedFrameSpikes > 0
                        ? String.format(" (+%d spikes, max %.1fms)", suppressedFrameSpikes, maxSuppressedFrameMs)
                        : "";
                suppressedFrameSpikes = 0;
                maxSuppressedFrameMs = 0.0;
                lastFrameLogMs = nowMs;

                Runtime rt = Runtime.getRuntime();
                long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
                long maxMb = rt.maxMemory() / (1024 * 1024);

                enqueue("FRAME_SPIKE", String.format(
                        "%.1fms%s | FPS=%d | Transit=%s | Heap=%d/%dMB",
                        ms, extra, mc.getFps(), PlayerLocomotionTracker.isClientInTransitMode(), usedMb, maxMb
                ));
                maybeFlush(nowMs);
            } else {
                suppressedFrameSpikes++;
                if (ms > maxSuppressedFrameMs) maxSuppressedFrameMs = ms;
            }
        } else {
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastVramLogMs >= 10_000L) {
                int freeVram = dev.jainil.nvidiaopts.NvidiaOptimizer.getFreeVramMB();
                if (freeVram > 0 && freeVram < 350) {
                    lastVramLogMs = nowMs;
                    enqueue("LOW_VRAM", String.format("Free VRAM=%d/%dMB",
                            freeVram, dev.jainil.nvidiaopts.NvidiaOptimizer.getTotalVramMB()));
                }
            }
            if (!QUEUE.isEmpty() && nowMs - lastFlushMs >= FLUSH_INTERVAL_MS) {
                maybeFlush(nowMs);
            }
        }
    }

    @SubscribeEvent
    public void onServerTickPre(ServerTickEvent.Pre event) {
        serverTickStartNs = System.nanoTime();
    }

    @SubscribeEvent
    public void onServerTickPost(ServerTickEvent.Post event) {
        if (serverTickStartNs == 0L) return;
        long deltaNs = System.nanoTime() - serverTickStartNs;
        long nowMs = System.currentTimeMillis();

        if (deltaNs > SERVER_STALL_NS) {
            double ms = deltaNs / 1_000_000.0;
            if (nowMs - lastServerLogMs >= LOG_COOLDOWN_MS) {
                String extra = suppressedServerStalls > 0
                        ? String.format(" (+%d stalls, max %.1fms)", suppressedServerStalls, maxSuppressedServerMs)
                        : "";
                suppressedServerStalls = 0;
                maxSuppressedServerMs = 0.0;
                lastServerLogMs = nowMs;

                enqueue("SERVER_STALL", String.format(
                        "Tick took %.1fms%s",
                        ms, extra
                ));
                maybeFlush(nowMs);
            } else {
                suppressedServerStalls++;
                if (ms > maxSuppressedServerMs) maxSuppressedServerMs = ms;
            }
        }

        // Periodic heap pressure check (every 10s max)
        if (nowMs - lastHeapLogMs >= 10_000L) {
            Runtime rt = Runtime.getRuntime();
            long used = rt.totalMemory() - rt.freeMemory();
            long max = rt.maxMemory();
            if (max > 0 && (used * 100L / max) >= 88L) {
                lastHeapLogMs = nowMs;
                enqueue("HIGH_HEAP", String.format("Heap at %d%% (%d/%dMB)",
                        (used * 100L / max), used / (1024 * 1024), max / (1024 * 1024)));
                maybeFlush(nowMs);
            }
        }
    }

    public static void logNote(String tag, String message) {
        enqueue(tag, message);
        maybeFlush(System.currentTimeMillis());
    }

    private static void enqueue(String tag, String message) {
        String ts = LocalTime.now().format(TIME_FMT);
        QUEUE.add("[" + ts + "] [" + tag + "] " + message);
    }

    private static void maybeFlush(long nowMs) {
        if (nowMs - lastFlushMs >= FLUSH_INTERVAL_MS && !QUEUE.isEmpty()) {
            lastFlushMs = nowMs;
            flushAsync();
        }
    }

    public static void flushAsync() {
        if (QUEUE.isEmpty() || !FLUSHING.compareAndSet(false, true)) return;

        CompletableFuture.runAsync(() -> {
            try {
                Path parent = DIAG_LOG.getParent();
                if (parent != null) Files.createDirectories(parent);

                try (BufferedWriter w = Files.newBufferedWriter(DIAG_LOG, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                    String line;
                    while ((line = QUEUE.poll()) != null) {
                        w.write(line);
                        w.newLine();
                    }
                }
            } catch (Exception e) {
                LOGGER.debug("[N-Optimizer] Diagnostics flush notice: {}", e.getMessage());
            } finally {
                FLUSHING.set(false);
            }
        });
    }
}
