package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.ExemptChunkRegistry;
import dev.jainil.nvidiaopts.general.FogHorizonManager;
import dev.jainil.nvidiaopts.general.PlayerLocomotionTracker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Throttles background random block ticks (crops, leaves, snow, fluids) in
 * Zone 3 (deep fog behind player) and during high-speed Transit Mode.
 * Frees Server-thread CPU budget so chunk generation and chunk futures finish faster.
 */
@Mixin(ServerLevel.class)
public class MixinServerLevel {

    private static final double TRANSIT_RANDOM_TICK_DIST_SQ = 32.0 * 32.0;

    @Inject(
        method = "tickChunk",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void nvidiaopts_throttleDistantChunkTicks(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        if (!NvidiaModConfig.enableFastChunkGen || chunk == null) return;

        ServerLevel level = (ServerLevel) (Object) this;
        ChunkPos pos = chunk.getPos();

        // Farm chunks always run at 100% speed
        if (ExemptChunkRegistry.isChunkExempt(level.dimension(), pos.x(), pos.z())) {
            return;
        }

        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return;

        double chunkCenterX = (pos.x() << 4) + 8.0;
        double chunkCenterZ = (pos.z() << 4) + 8.0;

        Player closest = players.get(0);
        double closestDistSq = Double.MAX_VALUE;
        if (players.size() == 1) {
            double dx = chunkCenterX - closest.getX();
            double dz = chunkCenterZ - closest.getZ();
            closestDistSq = dx * dx + dz * dz;
        } else {
            for (ServerPlayer p : players) {
                double dx = chunkCenterX - p.getX();
                double dz = chunkCenterZ - p.getZ();
                double dSq = dx * dx + dz * dz;
                if (dSq < closestDistSq) {
                    closestDistSq = dSq;
                    closest = p;
                }
            }
        }

        long gameTime = level.getGameTime();
        long stagger = (pos.x() * 31L) ^ (pos.z() * 17L);

        // High-speed transit: defer random ticks beyond 32 blocks to dedicate Server thread to chunk gen
        if (PlayerLocomotionTracker.isTransitMode(closest) && closestDistSq > TRANSIT_RANDOM_TICK_DIST_SQ) {
            if (((gameTime + stagger) & 7L) != 0L) {
                ci.cancel();
            }
            return;
        }

        // Zone 3 deep fog / behind player: run at 25% rate
        int viewDist = level.getServer().getPlayerList().getViewDistance();
        FogHorizonManager.FogZone zone = FogHorizonManager.getZone(closest, chunkCenterX, chunkCenterZ, viewDist);
        if (zone == FogHorizonManager.FogZone.ZONE_3_DEEP_FOG) {
            if (((gameTime + stagger) & 3L) != 0L) {
                ci.cancel();
            }
        }
    }
}
