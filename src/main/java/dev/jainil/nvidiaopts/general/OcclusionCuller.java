package dev.jainil.nvidiaopts.general;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fast software occlusion culler with per-frame raycast budget.
 *
 * Micro-optimizations:
 *  - Per-frame raycast limiter (max 8 raycasts/frame) completely prevents
 *    frame drops when turning into view of dozens of new entities/chests.
 *  - Extended cache lifespans: 16 ticks (~0.8s) for entities, 40 ticks (2s) for static chests.
 *  - Primitive long-packed cache entries (bit 62 = occluded flag, bits 0-61 = expiry tick).
 *  - Short-circuit raycasting: skips center raycast if eye raycast is clear.
 */
public class OcclusionCuller {

    private static final Map<Integer, Long> ENTITY_CACHE = new ConcurrentHashMap<>();
    private static final Map<Long, Long> BLOCK_ENTITY_CACHE = new ConcurrentHashMap<>();

    private static final int ENTITY_CACHE_EXPIRY_TICKS = 16;
    private static final int BLOCK_ENTITY_CACHE_EXPIRY_TICKS = 40;
    private static final int MAX_CACHE_ENTRIES = 1024;
    private static final int MAX_RAYCASTS_PER_FRAME = 8;

    private static final long OCCLUDED_MASK = 1L << 62;
    private static final long EXPIRY_MASK = 0x3FFFFFFFFFFFFFFFL;

    private static int frameRaycastCount = 0;

    /**
     * Called once per frame in LevelRenderer.setupRender to reset the raycast budget.
     */
    public static void resetFrameBudget() {
        frameRaycastCount = 0;
    }

    private static long pack(boolean occluded, long expiryTick) {
        return (occluded ? OCCLUDED_MASK : 0L) | (expiryTick & EXPIRY_MASK);
    }

    private static boolean unpackOccluded(long packed) {
        return (packed & OCCLUDED_MASK) != 0;
    }

    private static long unpackExpiry(long packed) {
        return packed & EXPIRY_MASK;
    }

    /**
     * Determines whether an entity is occluded by solid blocks.
     */
    public static boolean isEntityOccluded(Entity entity, Camera camera) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableOcclusionCulling) return false;
        if (dev.jainil.nvidiaopts.util.ModCompatDetector.isEntityCullingLoaded()) return false;
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || entity == null || camera == null) return false;

        // Never cull player, mounted entities, or glowing targets
        if (entity == mc.player || entity.hasGlowingTag() || entity.isPassenger()) {
            return false;
        }

        // Within 6 blocks, keep rendering to avoid any pop-in during fast turns
        Vec3 camPos = camera.position();
        double distSq = entity.distanceToSqr(camPos);
        if (distSq < 36.0) { // 6 blocks
            return false;
        }

        long currentTick = entity.tickCount;
        int entityId = entity.getId();
        Long packed = ENTITY_CACHE.get(entityId);
        if (packed != null && unpackExpiry(packed) > currentTick) {
            return unpackOccluded(packed);
        }

        // Budget guard: if we already hit the frame raycast limit during a fast turn,
        // do NOT stall the render thread with extra raycasts. Assume visible for 3 ticks.
        if (frameRaycastCount >= MAX_RAYCASTS_PER_FRAME) {
            return false;
        }
        frameRaycastCount++;

        // Raycast 1: camera to eye position
        Vec3 eyePos = entity.getEyePosition();
        boolean eyeBlocked = isRayBlocked(level, camPos, eyePos);

        // Short-circuit: if eye is visible, entity is not fully occluded
        boolean fullyOccluded = false;
        if (eyeBlocked) {
            Vec3 centerPos = entity.position().add(0, entity.getBbHeight() / 2.0, 0);
            fullyOccluded = isRayBlocked(level, camPos, centerPos);
        }

        if (ENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
            pruneEntityCache(currentTick);
        }

        ENTITY_CACHE.put(entityId, pack(fullyOccluded, currentTick + ENTITY_CACHE_EXPIRY_TICKS));
        return fullyOccluded;
    }

    /**
     * Determines whether a block entity (e.g. chest, furnace) is occluded by solid blocks.
     */
    public static boolean isBlockEntityOccluded(BlockEntity blockEntity, Camera camera) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableOcclusionCulling) return false;
        if (dev.jainil.nvidiaopts.util.ModCompatDetector.isEntityCullingLoaded()) return false;
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || blockEntity == null || camera == null) return false;

        BlockPos pos = blockEntity.getBlockPos();
        Vec3 camPos = camera.position();
        double distSq = pos.distToCenterSqr(camPos.x, camPos.y, camPos.z);

        // Within 5 blocks, always render
        if (distSq < 25.0) {
            return false;
        }

        long posKey = pos.asLong();
        long gameTime = level.getGameTime();
        Long packed = BLOCK_ENTITY_CACHE.get(posKey);
        if (packed != null && unpackExpiry(packed) > gameTime) {
            return unpackOccluded(packed);
        }

        // Budget guard: chests are static, never stall render frames
        if (frameRaycastCount >= MAX_RAYCASTS_PER_FRAME) {
            return false;
        }
        frameRaycastCount++;

        Vec3 centerPos = Vec3.atCenterOf(pos);
        boolean blocked = isRayBlocked(level, camPos, centerPos);

        if (BLOCK_ENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
            pruneBlockEntityCache(gameTime);
        }

        BLOCK_ENTITY_CACHE.put(posKey, pack(blocked, gameTime + BLOCK_ENTITY_CACHE_EXPIRY_TICKS));
        return blocked;
    }

    private static boolean isRayBlocked(Level level, Vec3 from, Vec3 to) {
        BlockHitResult hit = level.clip(new ClipContext(
                from,
                to,
                ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,
                Minecraft.getInstance().player
        ));

        return hit.getType() == HitResult.Type.BLOCK;
    }

    private static void pruneEntityCache(long currentTick) {
        ENTITY_CACHE.entrySet().removeIf(entry -> unpackExpiry(entry.getValue()) <= currentTick);
        if (ENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
            ENTITY_CACHE.clear();
        }
    }

    private static void pruneBlockEntityCache(long currentGameTime) {
        BLOCK_ENTITY_CACHE.entrySet().removeIf(entry -> unpackExpiry(entry.getValue()) <= currentGameTime);
        if (BLOCK_ENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
            BLOCK_ENTITY_CACHE.clear();
        }
    }

    public static void clearCache() {
        ENTITY_CACHE.clear();
        BLOCK_ENTITY_CACHE.clear();
        frameRaycastCount = 0;
    }
}
