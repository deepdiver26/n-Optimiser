package dev.jainil.nvidiaopts.general;

import net.minecraft.world.entity.player.Player;

/**
 * Optimized Oval / Cone FOV Render Bias
 *
 * Dynamically reshapes rendering distance from a uniform circle into
 * an asymmetric forward-facing ellipse / teardrop cone.
 *
 * Micro-optimizations:
 *  - Caches trigonometric look vectors (sin/cos) per frame so they are not
 *    recomputed thousands of times per second.
 *  - Uses reciprocal distance multiplication to reduce CPU division stalls.
 */
public class FovRenderBias {

    // Thread-local look vector cache: prevents data races between Client Render Thread
    // and Integrated Server Thread (MobAIThrottler) mutating shared static fields.
    private static final class LookCache {
        float lastYaw = Float.NaN;
        double lookX = 0.0;
        double lookZ = 1.0;
    }

    private static final ThreadLocal<LookCache> LOOK_CACHE = ThreadLocal.withInitial(LookCache::new);

    /**
     * Calculates the directional dot product between the player's horizontal
     * look vector and the vector to the target coordinate.
     *
     * Thread-safe cached trigonometric look vector ensures O(1) evaluation per entity/section.
     */
    public static double calculateDot(Player player, double targetX, double targetZ) {
        if (player == null) return 1.0;

        LookCache cache = LOOK_CACHE.get();
        float yaw = player.getYRot();
        if (yaw != cache.lastYaw) {
            cache.lastYaw = yaw;
            double yawRad = Math.toRadians(yaw);
            cache.lookX = -Math.sin(yawRad);
            cache.lookZ =  Math.cos(yawRad);
        }

        double dx = targetX - player.getX();
        double dz = targetZ - player.getZ();
        double distSq = dx * dx + dz * dz;
        if (distSq < 0.0001) return 1.0;

        double invDist = 1.0 / Math.sqrt(distSq);
        return (dx * cache.lookX + dz * cache.lookZ) * invDist;
    }

    /**
     * Returns the distance scaling factor based on the look angle.
     * Ranges from 0.50 (behind player) to 1.30 (directly in front).
     */
    public static double getDistanceScale(double dot) {
        if (dot > 0.5) {
            // Forward cone: +30% view distance
            return 1.30;
        } else if (dot > -0.1) {
            // Periphery: 100% standard distance
            return 1.00;
        } else {
            // Behind player: 50% distance
            return 0.50;
        }
    }
}
