package dev.jainil.nvidiaopts.general;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.slf4j.Logger;

import java.util.List;

/**
 * Cone in a Fog — Dynamic Simulation LOD
 *
 * Replaces static concentric rings with a vision-cone fog horizon anchored
 * dynamically to the player's view distance:
 *  - Zone 1: Active Vision Cone -> 100% full speed.
 *  - Zone 2: Fog Transition Fringe (+25% distance) -> 50% speed / half-rate ticking.
 *  - Zone 3: Deep Fog Horizon -> LITERALLY PAUSED (0% calculations).
 */
public class MobAIThrottler {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final double TRANSIT_SIM_DIST_SQ = 16.0 * 16.0;

    @SubscribeEvent
    public void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();

        if (!(entity instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;

        if (isExempt(mob)) return;

        // Zero-allocation integer block coordinates for correct negative chunk math
        int chunkX = mob.getBlockX() >> 4;
        int chunkZ = mob.getBlockZ() >> 4;
        if (ExemptChunkRegistry.isChunkExempt(mob.level().dimension(), chunkX, chunkZ)) {
            return; // 100% full speed in farm chunks!
        }

        Player closestPlayer = getClosestPlayer(mob);
        if (closestPlayer == null) {
            event.setCanceled(true);
            return;
        }

        double dx = mob.getX() - closestPlayer.getX();
        double dz = mob.getZ() - closestPlayer.getZ();
        double horizDistSq = dx * dx + dz * dz;

        // --- High-Speed Transit Mode ---
        // If player is traveling fast (Elytra, ice boat, mounts, sprint flight), freeze all mobs beyond 16m
        if (PlayerLocomotionTracker.isTransitMode(closestPlayer)) {
            if (horizDistSq > TRANSIT_SIM_DIST_SQ) {
                event.setCanceled(true);
                return;
            }
        }

        // --- Cone in a Fog: Dynamic Vision Horizon LOD ---
        int viewDistance = 12; // default fallback
        if (mob.level() instanceof ServerLevel sl) {
            viewDistance = sl.getServer().getPlayerList().getViewDistance();
        }

        FogHorizonManager.FogZone zone = FogHorizonManager.getZone(
                closestPlayer, mob.getX(), mob.getY(), mob.getZ(), viewDistance
        );

        if (zone == FogHorizonManager.FogZone.ZONE_3_DEEP_FOG) {
            // Zone 3: Beyond the fog horizon -> staggered 1/8 trickle rate (87.5% AI savings)
            // Avoids a hard 0% freeze so turning around doesn't cause a thundering-herd wake-up spike.
            if (((mob.tickCount + (mob.getId() & 0x7FFF)) & 7) != 0) {
                event.setCanceled(true);
            }
            return;
        }

        if (zone == FogHorizonManager.FogZone.ZONE_2_TRANSITION) {
            // Zone 2: Fog Transition Fringe -> 50% speed / half-rate ticking (staggered)
            if (((mob.tickCount + (mob.getId() & 0x7FFF)) & 1) != 0) {
                event.setCanceled(true);
            }
            return;
        }

        // Zone 1: Active Vision Cone -> 100% full speed (no throttle)
    }

    private boolean isExempt(Mob mob) {
        if (mob instanceof EnderDragon || mob instanceof WitherBoss) return true;
        if (mob.hasCustomName()) return true;
        if (mob instanceof TamableAnimal tamable && tamable.isTame()) return true;
        if (mob.isLeashed()) return true;
        if (mob.getTarget() instanceof Player) return true; // Aggro'd on player -> 100% full speed!
        return mob.hurtTime > 0; // In combat -> 100% full speed!
    }

    private Player getClosestPlayer(Mob mob) {
        List<? extends Player> players = mob.level().players();
        if (players.isEmpty()) return null;
        if (players.size() == 1) return players.get(0); // Fast path for singleplayer

        Player closest = null;
        double closestDistSq = Double.MAX_VALUE;
        for (Player p : players) {
            double d = mob.distanceToSqr(p);
            if (d < closestDistSq) {
                closestDistSq = d;
                closest = p;
            }
        }
        return closest;
    }
}
