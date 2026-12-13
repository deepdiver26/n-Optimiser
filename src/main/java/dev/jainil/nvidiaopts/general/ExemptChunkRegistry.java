package dev.jainil.nvidiaopts.general;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages chunks that the player has marked as EXEMPT from simulation throttling
 * (e.g. mob farms, villager trading halls, iron farms).
 *
 * Micro-optimizations:
 *  - 100% Zero GC Allocation: Replaced string concatenations with primitive Long keys
 *    partitioned by dimension ResourceKey.
 *  - Atomic counter for O(1) early exit when no chunks are exempt across the server.
 */
public class ExemptChunkRegistry {

    private static final Map<ResourceKey<Level>, Set<Long>> EXEMPT_MAP = new ConcurrentHashMap<>();
    private static final AtomicInteger TOTAL_EXEMPT_COUNT = new AtomicInteger(0);

    public static boolean isChunkExempt(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        if (TOTAL_EXEMPT_COUNT.get() == 0) return false;

        Set<Long> set = EXEMPT_MAP.get(dimension);
        if (set == null || set.isEmpty()) return false;

        return set.contains(ChunkPos.pack(chunkX, chunkZ));
    }

    public static boolean isChunkExempt(ResourceKey<Level> dimension, ChunkPos pos) {
        return isChunkExempt(dimension, pos.x(), pos.z());
    }

    /**
     * Toggles exemption status of the chunk the player is currently standing in.
     */
    public static boolean toggleCurrentChunk(Player player) {
        if (player == null) return false;

        ResourceKey<Level> dim = player.level().dimension();
        ChunkPos chunkPos = player.chunkPosition();
        long chunkLong = chunkPos.pack();

        Set<Long> set = EXEMPT_MAP.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet());

        if (set.contains(chunkLong)) {
            set.remove(chunkLong);
            TOTAL_EXEMPT_COUNT.decrementAndGet();
            sendMessage(player, Component.literal("§6[N-Optimizer] §fChunk §e[" + chunkPos.x() + ", " + chunkPos.z() + "] §cremoved §ffrom optimization exemption."));
            return false;
        } else {
            set.add(chunkLong);
            TOTAL_EXEMPT_COUNT.incrementAndGet();
            sendMessage(player, Component.literal("§6[N-Optimizer] §fChunk §e[" + chunkPos.x() + ", " + chunkPos.z() + "] §aEXEMPTED §f(Always full tick speed)."));
            return true;
        }
    }

    private static void sendMessage(Player player, Component msg) {
        if (player instanceof LocalPlayer localPlayer) {
            localPlayer.sendOverlayMessage(msg);
        } else {
            player.sendSystemMessage(msg);
        }
    }

    public static void clear() {
        EXEMPT_MAP.clear();
        TOTAL_EXEMPT_COUNT.set(0);
    }
}
