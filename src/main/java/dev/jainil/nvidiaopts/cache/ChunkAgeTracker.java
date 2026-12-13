package dev.jainil.nvidiaopts.cache;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.Logger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks the "age" and modification state of chunks.
 *
 * Distinguishes:
 *  - HOT Chunks: Actively placed, broken, or updated by players or redstone.
 *  - COLD (Snoozed) Chunks: Untouched for more than the SNOOZE_THRESHOLD.
 *    These chunks are eligible for persistent disk caching.
 */
public class ChunkAgeTracker {

    private static final Logger LOGGER = LogUtils.getLogger();

    // 4 in-game days = 4 * 24,000 ticks = 96,000 ticks
    public static final long SNOOZE_THRESHOLD_TICKS = 96_000L;

    // Map of Chunk coordinate key -> last modified game tick
    private static final Map<Long, Long> CHUNK_MODIFICATION_TIME = new ConcurrentHashMap<>();

    /**
     * Called whenever a block is placed by an entity or player.
     */
    @SubscribeEvent
    public void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        markChunkModified(event.getPos(), event.getLevel());
    }

    /**
     * Called whenever a block is broken.
     */
    @SubscribeEvent
    public void onBlockBreak(BreakBlockEvent event) {
        markChunkModified(event.getPos(), event.getLevel());
    }

    /**
     * When a chunk unloads, if it has remained untouched, promote it to the static world cache.
     */
    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (!event.getLevel().isClientSide() && event.getLevel() instanceof ServerLevel level) {
            ChunkPos pos = event.getChunk().getPos();
            if (isChunkSnoozed(pos, level)) {
                WorldCacheDiskManager.cacheChunk(pos.pack());
            }
        }
    }

    private void markChunkModified(BlockPos pos, Object levelObj) {
        if (!(levelObj instanceof Level level)) return;
        if (level.isClientSide()) return;

        ChunkPos chunkPos = ChunkPos.containing(pos);
        long chunkKey = chunkPos.pack();
        long currentTick = level.getGameTime();

        // Mark as hot right now
        CHUNK_MODIFICATION_TIME.put(chunkKey, currentTick);

        // Revoke the snooze in the disk cache
        WorldCacheDiskManager.invalidateChunk(chunkKey);
        LOGGER.debug("[N-Optimizer] Revoked snooze for chunk [{}, {}] at tick {}", chunkPos.x(), chunkPos.z(), currentTick);
    }

    /**
     * Checks if a chunk has been untouched long enough to be considered static.
     */
    public static boolean isChunkSnoozed(ChunkPos chunkPos, Level level) {
        long chunkKey = chunkPos.pack();
        Long lastModified = CHUNK_MODIFICATION_TIME.get(chunkKey);

        if (lastModified == null) {
            // Never modified in recorded history -> cold/static chunk
            return true;
        }

        long currentTick = level.getGameTime();
        return (currentTick - lastModified) >= SNOOZE_THRESHOLD_TICKS;
    }

    public static void clear() {
        CHUNK_MODIFICATION_TIME.clear();
    }
}
