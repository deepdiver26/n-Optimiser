package dev.jainil.nvidiaopts.general;

import net.minecraft.world.entity.player.Player;

/**
 * Cone in a Fog — Dynamic Vision Horizon Manager
 *
 * Replaces static concentric rings with a dynamic vision-cone horizon
 * anchored directly to the player's FOV and Render Distance:
 *
 *  - Zone 1 (Active Vision Cone):
 *    Direct line-of-sight within render distance -> 100% full speed.
 *
 *  - Zone 2 (Fog Transition Fringe):
 *    The fog horizon band (up to +25% dynamic distance into the fog) -> 50% speed / half-rate ticking.
 *
 *  - Zone 3 (Deep Fog Horizon / Outside Cone):
 *    Beyond the fog or behind the player -> LITERALLY PAUSED (0% calculations).
 */
public class FogHorizonManager {

    public enum FogZone {
        ZONE_1_ACTIVE,      // 100% speed
        ZONE_2_TRANSITION,  // 50% speed (half-rate ticking)
        ZONE_3_DEEP_FOG     // 0% paused (complete freeze)
    }

    private static final double BELOW_PLAYER_Y_CUTOFF = 30.0;

    /**
     * Evaluates which Cone-in-Fog zone a target coordinate falls into (2D horizontal overload).
     */
    public static FogZone getZone(Player player, double targetX, double targetZ, int renderDistChunks) {
        if (player == null) return FogZone.ZONE_1_ACTIVE;
        return getZone(player, targetX, player.getY(), targetZ, renderDistChunks);
    }

    /**
     * Evaluates which Cone-in-Fog zone a target 3D coordinate falls into.
     * Includes pitch-aware vertical culling: targets >30 blocks below the player
     * (Y < playerY - 30) are treated as deep fog unless the player is looking downward (>35 deg),
     * sparing GPU/CPU cycles on underground caves without ever cutting off hills or valleys.
     *
     * @param player Reference player (camera or nearest server player)
     * @param targetX Target coordinate X
     * @param targetY Target coordinate Y
     * @param targetZ Target coordinate Z
     * @param renderDistChunks Render distance in chunks
     */
    public static FogZone getZone(Player player, double targetX, double targetY, double targetZ, int renderDistChunks) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableConeInFog || player == null) {
            return FogZone.ZONE_1_ACTIVE;
        }

        // Vertical Y < playerY - 30 cutoff (never affects hills/mountains above player,
        // and bypassed when looking downward >35 deg so valleys below cliffs stay visible)
        if (targetY < (player.getY() - BELOW_PLAYER_Y_CUTOFF) && player.getXRot() <= 35.0f) {
            return FogZone.ZONE_3_DEEP_FOG;
        }

        double dx = targetX - player.getX();
        double dz = targetZ - player.getZ();
        double distSq = dx * dx + dz * dz;

        // Immediate 16-block safety bubble is always 100% active
        if (distSq <= 256.0) { // 16 * 16
            return FogZone.ZONE_1_ACTIVE;
        }

        // Base render distance in blocks (R)
        double R = Math.max(4, renderDistChunks) * 16.0;

        // Directional look dot product (-1.0 to +1.0)
        double dot = FovRenderBias.calculateDot(player, targetX, targetZ);

        double zone1Max;
        double zone2Max;

        if (dot > 0.40) {
            // Forward vision cone: full range in FOV
            zone1Max = R;                  // Up to 100% render distance
            zone2Max = R * 1.25;           // Dynamic +25% fog transition fringe
        } else if (dot > -0.20) {
            // Peripheral vision: moderate range
            zone1Max = R * 0.60;
            zone2Max = R * 0.85;
        } else {
            // Behind player: hidden deep in the rear fog
            zone1Max = Math.min(32.0, R * 0.20);
            zone2Max = Math.min(56.0, R * 0.35);
        }

        double dist = Math.sqrt(distSq);

        if (dist <= zone1Max) {
            return FogZone.ZONE_1_ACTIVE;
        } else if (dist <= zone2Max) {
            return FogZone.ZONE_2_TRANSITION;
        } else {
            return FogZone.ZONE_3_DEEP_FOG;
        }
    }
}
