package dev.jainil.nvidiaopts.general;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/**
 * Thread-local 16-slot direct-mapped Biome lookup cache.
 * Kept outside the mixin package so SpongeMixin never throws IllegalClassLoadError.
 */
public final class BiomeCache {

    private static final int CACHE_SIZE = 16;
    private static final int CACHE_MASK = CACHE_SIZE - 1;

    private static final class Slot {
        int managerId;
        long posKey;
        Holder<Biome> biome;
    }

    private static final ThreadLocal<Slot[]> CACHE = ThreadLocal.withInitial(() -> {
        Slot[] slots = new Slot[CACHE_SIZE];
        for (int i = 0; i < CACHE_SIZE; i++) {
            slots[i] = new Slot();
        }
        return slots;
    });

    public static Holder<Biome> get(Object manager, BlockPos pos) {
        long key = pos.asLong();
        int idx = (int) ((key ^ (key >>> 32)) & CACHE_MASK);
        Slot slot = CACHE.get()[idx];
        int selfId = System.identityHashCode(manager);
        if (slot.biome != null && slot.managerId == selfId && slot.posKey == key) {
            return slot.biome;
        }
        return null;
    }

    public static void put(Object manager, BlockPos pos, Holder<Biome> biome) {
        if (biome == null) return;
        long key = pos.asLong();
        int idx = (int) ((key ^ (key >>> 32)) & CACHE_MASK);
        Slot slot = CACHE.get()[idx];
        slot.managerId = System.identityHashCode(manager);
        slot.posKey = key;
        slot.biome = biome;
    }
}
