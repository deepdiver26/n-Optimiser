package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.FogHorizonManager;
import dev.jainil.nvidiaopts.general.PlayerLocomotionTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Proactive Particle Culling:
 * Drops newly spawned particles before allocation/queuing if they are
 * behind the player, >30 blocks below the player, or distant during fast travel.
 */
@Mixin(ParticleEngine.class)
public class MixinParticleEngine {

    private static final double MIN_SAFE_PARTICLE_DIST_SQ = 16.0 * 16.0;
    private static final double TRANSIT_PARTICLE_DIST_SQ = 24.0 * 24.0;

    @Inject(
        method = "add",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void nvidiaopts_cullDistantOrRearParticles(Particle particle, CallbackInfo ci) {
        if (!NvidiaModConfig.enableParticleLimiter || particle == null) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        Vec3 pPos = particle.getPos();
        double dx = pPos.x - mc.player.getX();
        double dy = pPos.y - mc.player.getY();
        double dz = pPos.z - mc.player.getZ();
        double distSq = dx * dx + dy * dy + dz * dz;

        // Always allow particles within 16 blocks (or 12 blocks if NVIDIA VRAM or GPU time is pressured)
        boolean pressured = dev.jainil.nvidiaopts.NvidiaOptimizer.isVramPressured()
                || dev.jainil.nvidiaopts.util.GpuFrameTimer.isGpuPressured();
        double safeDistSq = pressured ? 144.0 : MIN_SAFE_PARTICLE_DIST_SQ;
        if (distSq <= safeDistSq) {
            return;
        }

        // During high-speed travel, drop particles beyond 24 blocks
        if (PlayerLocomotionTracker.isClientInTransitMode() && distSq > TRANSIT_PARTICLE_DIST_SQ) {
            ci.cancel();
            return;
        }

        // Drop particles in Zone 3 (deep fog behind player or Y < playerY - 30)
        int renderDist = mc.options.renderDistance().get();
        FogHorizonManager.FogZone zone = FogHorizonManager.getZone(
                mc.player, pPos.x, pPos.y, pPos.z, renderDist
        );
        if (zone == FogHorizonManager.FogZone.ZONE_3_DEEP_FOG) {
            ci.cancel();
        }
    }
}
