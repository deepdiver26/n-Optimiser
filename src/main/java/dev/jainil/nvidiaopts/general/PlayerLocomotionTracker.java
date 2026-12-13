package dev.jainil.nvidiaopts.general;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Dual-Mode Locomotion & Transit Tracker
 *
 * Distinguishes between:
 *  - Mode 1: Still / On-Foot (walking, running, idle, fighting)
 *    -> Standard high-fidelity rendering & simulation LOD.
 *
 *  - Mode 2: High-Speed Transit (Elytra flight, ice boats, horses, minecarts, sprint-flight)
 *    -> Aggressive mob render & AI culling beyond 16 blocks, freeing 100% of CPU & GPU
 *       bandwidth exclusively for rapid chunk streaming and world generation.
 */
public class PlayerLocomotionTracker {

    // Threshold: ~0.35 blocks/tick = ~7 m/s (higher than standard on-foot sprint of 0.28)
    private static final double HIGH_SPEED_THRESHOLD_SQ = 0.35 * 0.35;

    // Cached client-side transit flag (updated once per render frame)
    private static volatile boolean clientInTransitMode = false;

    /**
     * Called once per frame on the client render thread to evaluate locomotion state.
     */
    public static void updateClientFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            clientInTransitMode = false;
            return;
        }
        clientInTransitMode = isTransitMode(mc.player);
    }

    public static boolean isClientInTransitMode() {
        return clientInTransitMode;
    }

    /**
     * Determines whether a player is in high-speed travel / transit mode.
     */
    public static boolean isTransitMode(Player player) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableTransitMode || player == null) return false;

        // 1. Elytra gliding
        if (player.isFallFlying()) return true;

        // 2. Riding a mount or vehicle (horse, boat, minecart, camel, strider)
        if (player.isPassenger()) return true;

        // 3. Riptide trident launch
        if (player.isAutoSpinAttack()) return true;

        // 4. Creative flight while sprinting
        if (player.getAbilities().flying && player.isSprinting()) return true;

        // 5. Raw horizontal velocity check
        Vec3 velocity = player.getDeltaMovement();
        double horizVelSq = velocity.x * velocity.x + velocity.z * velocity.z;
        return horizVelSq > HIGH_SPEED_THRESHOLD_SQ;
    }
}
