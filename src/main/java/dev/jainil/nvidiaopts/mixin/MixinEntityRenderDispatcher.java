package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.CameraMotionPredictor;
import dev.jainil.nvidiaopts.general.FogHorizonManager;
import dev.jainil.nvidiaopts.general.OcclusionCuller;
import dev.jainil.nvidiaopts.general.PlayerLocomotionTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin into EntityRenderDispatcher to intercept and cull entities
 * outside view, during high-speed transit, or deep within fog.
 */
@Mixin(EntityRenderDispatcher.class)
public class MixinEntityRenderDispatcher {

    private static final double TRANSIT_MOB_DIST_SQ = 16.0 * 16.0;

    @Inject(
        method = "shouldRender",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private <E extends Entity> void nvidiaopts_shouldRender(
            E entity,
            Frustum frustum,
            double camX,
            double camY,
            double camZ,
            float partialTick,
            CallbackInfoReturnable<Boolean> cir
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || entity == null) return;

        // Never cull player itself, vehicle, or boss mobs
        if (entity == mc.player || entity == mc.player.getVehicle() || entity instanceof EnderDragon || entity instanceof WitherBoss) {
            return;
        }

        double distSq = entity.distanceToSqr(mc.player);

        // Transit Mode: cull non-boss entities beyond 16m
        if (PlayerLocomotionTracker.isClientInTransitMode()) {
            if (distSq > TRANSIT_MOB_DIST_SQ) {
                cir.setReturnValue(false);
                return;
            }
        }

        // Cone in Fog: Zone 3 (Deep Fog / Y < playerY - 30) culling
        int renderDist = mc.options.renderDistance().get();
        FogHorizonManager.FogZone zone = FogHorizonManager.getZone(
                mc.player, entity.getX(), entity.getY(), entity.getZ(), renderDist
        );
        if (zone == FogHorizonManager.FogZone.ZONE_3_DEEP_FOG) {
            cir.setReturnValue(false);
            return;
        }

        // Predictive Turn Culling
        if (!CameraMotionPredictor.isTargetInViewOrTurnBuffer(entity.getX(), entity.getZ())) {
            cir.setReturnValue(false);
            return;
        }

        // Software Occlusion Culling
        if (mc.gameRenderer != null && mc.gameRenderer.mainCamera() != null) {
            if (OcclusionCuller.isEntityOccluded(entity, mc.gameRenderer.mainCamera())) {
                cir.setReturnValue(false);
            }
        }
    }
}
