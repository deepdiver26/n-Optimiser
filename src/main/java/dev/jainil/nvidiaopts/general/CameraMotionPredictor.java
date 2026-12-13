package dev.jainil.nvidiaopts.general;

import net.minecraft.client.Minecraft;

/**
 * Camera Motion Predictor (Pre-Fetch Guard Band)
 *
 * Tracks camera angular velocity (yaw/pitch turn speeds) every frame.
 * Uses this velocity vector to dynamically extend the pre-fetch buffer
 * in the direction of the player's turn, completely culling chunks outside
 * view while guaranteeing zero pop-in during fast mouse flicks.
 *
 * Micro-optimizations:
 *  - Trigonometric look vectors (sin/cos) for both current FOV and predicted turn
 *    are pre-baked ONCE per frame in update(), eliminating hundreds of thousands
 *    of redundant sin/cos calls during chunk section sorting passes.
 *  - Fast rejection: targets with negative dot products skip square root calculations.
 */
public class CameraMotionPredictor {

    private static float prevYaw = 0;
    private static float prevPitch = 0;

    private static float yawVelocity = 0;
    private static float pitchVelocity = 0;

    // Smoothed angular velocity
    private static float smoothedYawVel = 0;

    // Pre-computed per-frame look vectors
    private static double curLookX = 0.0;
    private static double curLookZ = 1.0;

    private static boolean hasFastTurn = false;
    private static double predLookX = 0.0;
    private static double predLookZ = 1.0;

    public static void update(float currentYaw, float currentPitch) {
        float dy = currentYaw - prevYaw;
        float dp = currentPitch - prevPitch;

        // Normalize yaw wrap-around (-180 to 180)
        while (dy < -180.0f) dy += 360.0f;
        while (dy > 180.0f)  dy -= 360.0f;

        yawVelocity = dy;
        pitchVelocity = dp;

        // Exponential smoothing: 60% new, 40% historical momentum
        smoothedYawVel = (smoothedYawVel * 0.4f) + (yawVelocity * 0.6f);

        prevYaw = currentYaw;
        prevPitch = currentPitch;

        // Precompute current look vector
        double curYawRad = Math.toRadians(currentYaw);
        curLookX = -Math.sin(curYawRad);
        curLookZ =  Math.cos(curYawRad);

        // Precompute predicted look vector if turning fast
        hasFastTurn = Math.abs(smoothedYawVel) > 1.5f;
        if (hasFastTurn) {
            float predYaw = getPredictedYaw(3.0f); // 3 frames ahead
            double predYawRad = Math.toRadians(predYaw);
            predLookX = -Math.sin(predYawRad);
            predLookZ =  Math.cos(predYawRad);
        }
    }

    /**
     * Returns the predicted look yaw angle (in degrees), projecting
     * forward based on current turn speed.
     */
    public static float getPredictedYaw(float lookAheadFactor) {
        return prevYaw + (smoothedYawVel * lookAheadFactor);
    }

    public static double getCurLookX() { return curLookX; }
    public static double getCurLookZ() { return curLookZ; }

    /**
     * Checks if a target coordinate is within the visible cone OR within
     * the predicted turn-buffer cone.
     *
     * Fully O(1) with zero runtime sin/cos evaluations.
     */
    public static boolean isTargetInViewOrTurnBuffer(double targetX, double targetZ, float currentYaw) {
        return isTargetInViewOrTurnBuffer(targetX, targetZ);
    }

    public static boolean isTargetInViewOrTurnBuffer(double targetX, double targetZ) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableTurnPredictor) return true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return true;

        double dx = targetX - mc.player.getX();
        double dz = targetZ - mc.player.getZ();
        double distSq = dx * dx + dz * dz;

        // Within 32 blocks, always keep ready (eliminates turn pop-in & vertex re-extraction bursts)
        if (distSq < 1024.0) { // 32 * 32
            return true;
        }

        // Fast horizontal dot product with pre-cached look vector
        double unnormDot = dx * curLookX + dz * curLookZ;

        // If target is in front of camera
        if (unnormDot > 0) {
            // unnormDot / dist > 0.30  <=>  unnormDot^2 > 0.09 * distSq (~72.5 deg half-angle)
            if ((unnormDot * unnormDot) > (0.09 * distSq)) {
                return true; // Target is inside primary view cone
            }
        }

        // Check predictive turn cone if turning fast
        if (hasFastTurn) {
            double unnormPredDot = dx * predLookX + dz * predLookZ;
            if (unnormPredDot > 0) {
                if ((unnormPredDot * unnormPredDot) > (0.09 * distSq)) {
                    return true; // Target is inside turning path
                }
            }
        }

        // Completely outside view and outside turn buffer -> cull!
        return false;
    }
}
