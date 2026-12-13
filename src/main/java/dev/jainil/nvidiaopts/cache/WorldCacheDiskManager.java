package dev.jainil.nvidiaopts.cache;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * World Cache Disk System
 *
 * Persists snoozed static chunk signatures into a binary 'world.cache' file.
 * When returning to static chunks, the game loads the pre-baked cache directly,
 * bypassing recalculations.
 *
 * Micro-optimizations:
 *  - Save debouncing: prevents simultaneous multi-dimension (Overworld/Nether/End) disk save thrashing.
 *  - Dirty flag tracking: avoids writing to disk if no new chunks were snoozed.
 */
public class WorldCacheDiskManager {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAGIC_HEADER = 0x4E4F5054; // 'NOPT'
    private static final int CACHE_VERSION = 1;

    // In-memory set of validated static chunk keys loaded from disk
    private static final Set<Long> PERSISTED_STATIC_CHUNKS = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean DIRTY = new AtomicBoolean(false);
    private static final AtomicBoolean SAVE_IN_FLIGHT = new AtomicBoolean(false);
    private static volatile Path currentCacheFile = null;
    private static volatile long lastSaveTimestamp = 0;

    /**
     * Called when a world loads to read the world.cache file.
     */
    public static void initForWorld(Path worldDir) {
        PERSISTED_STATIC_CHUNKS.clear();
        DIRTY.set(false);
        currentCacheFile = worldDir.resolve("world.cache");

        if (Files.exists(currentCacheFile)) {
            loadFromDisk(currentCacheFile);
        } else {
            LOGGER.info("[N-Optimizer] No previous world.cache found; starting fresh cache.");
        }
    }

    /**
     * Checks if a chunk is present in the static disk cache.
     */
    public static boolean isChunkCached(long chunkKey) {
        return PERSISTED_STATIC_CHUNKS.contains(chunkKey);
    }

    public static void cacheChunk(long chunkKey) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableWorldCache) return;
        if (PERSISTED_STATIC_CHUNKS.add(chunkKey)) {
            DIRTY.set(true);
        }
    }

    public static void invalidateChunk(long chunkKey) {
        if (PERSISTED_STATIC_CHUNKS.remove(chunkKey)) {
            DIRTY.set(true);
        }
    }

    private static void loadFromDisk(Path file) {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            int magic = in.readInt();
            if (magic != MAGIC_HEADER) {
                LOGGER.warn("[N-Optimizer] Invalid world.cache header. Rebuilding.");
                return;
            }
            int version = in.readInt();
            if (version != CACHE_VERSION) {
                LOGGER.info("[N-Optimizer] Cache version mismatch. Resetting cache.");
                return;
            }

            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                long key = in.readLong();
                PERSISTED_STATIC_CHUNKS.add(key);
            }

            LOGGER.info("[N-Optimizer] Loaded {} static snoozed chunks from world.cache!", count);
        } catch (Exception e) {
            LOGGER.warn("[N-Optimizer] Could not read world.cache: {}", e.getMessage());
        }
    }

    /**
     * Schedules an asynchronous cache write so autosaves never stall the Server thread.
     */
    public static void saveToDiskAsync() {
        Path targetFile = currentCacheFile;
        if (targetFile == null || PERSISTED_STATIC_CHUNKS.isEmpty() || !DIRTY.get()) return;

        long now = System.currentTimeMillis();
        if (now - lastSaveTimestamp < 5000) {
            return; // Debounce duplicate autosaves within 5 seconds
        }
        if (!SAVE_IN_FLIGHT.compareAndSet(false, true)) {
            return; // Another async save is already running
        }
        lastSaveTimestamp = now;

        // Snapshot keys quickly on caller thread, then perform all disk I/O off-thread
        long[] snapshot = PERSISTED_STATIC_CHUNKS.stream().mapToLong(Long::longValue).toArray();
        DIRTY.set(false);

        CompletableFuture.runAsync(() -> {
            try {
                writeSnapshotToDisk(targetFile, snapshot);
            } finally {
                SAVE_IN_FLIGHT.set(false);
            }
        });
    }

    /**
     * Synchronous save used only on world unload so shutdown completes cleanly.
     */
    public static synchronized void saveToDisk() {
        Path targetFile = currentCacheFile;
        if (targetFile == null || PERSISTED_STATIC_CHUNKS.isEmpty() || !DIRTY.get()) return;
        long[] snapshot = PERSISTED_STATIC_CHUNKS.stream().mapToLong(Long::longValue).toArray();
        DIRTY.set(false);
        writeSnapshotToDisk(targetFile, snapshot);
    }

    private static synchronized void writeSnapshotToDisk(Path targetFile, long[] snapshot) {
        try {
            Path parent = targetFile.getParent();
            if (parent != null) Files.createDirectories(parent);

            Path tempFile = targetFile.resolveSibling("world.cache.tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tempFile)))) {
                out.writeInt(MAGIC_HEADER);
                out.writeInt(CACHE_VERSION);
                out.writeInt(snapshot.length);

                for (long key : snapshot) {
                    out.writeLong(key);
                }
            }

            // Atomic move
            Files.move(tempFile, targetFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOGGER.info("[N-Optimizer] Saved {} static chunk records to world.cache.", snapshot.length);
        } catch (Exception e) {
            LOGGER.warn("[N-Optimizer] Failed to write world.cache: {}", e.getMessage());
        }
    }

    @SubscribeEvent
    public void onLevelSave(LevelEvent.Save event) {
        if (!event.getLevel().isClientSide() && event.getLevel() instanceof ServerLevel level) {
            // Only trigger on Overworld save to avoid 3x duplicate writes on dimension save
            if (level.dimension() == Level.OVERWORLD) {
                saveToDiskAsync();
            }
        }
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide() && event.getLevel() instanceof ServerLevel level) {
            if (level.dimension() == Level.OVERWORLD) {
                saveToDisk();
                PERSISTED_STATIC_CHUNKS.clear();
                ChunkAgeTracker.clear();
            }
        }
    }
}
