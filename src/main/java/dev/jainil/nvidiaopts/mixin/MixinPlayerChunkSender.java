package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.FovRenderBias;
import dev.jainil.nvidiaopts.general.PlayerLocomotionTracker;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Accelerates chunk delivery on local singleplayer (memoryConnection) servers
 * by raising the per-tick chunk batch quota and prioritizing chunks in front
 * of the player's camera cone first.
 */
@Mixin(PlayerChunkSender.class)
public class MixinPlayerChunkSender {

    @Shadow @Final private boolean memoryConnection;
    @Shadow private float desiredChunksPerTick;
    @Shadow private float batchQuota;
    @Shadow private int maxUnacknowledgedBatches;

    @Unique
    private ServerPlayer nvidiaopts_activePlayer;

    @Inject(
        method = "sendNextChunks",
        at = @At("HEAD"),
        require = 0
    )
    private void nvidiaopts_boostLocalChunkStreaming(ServerPlayer player, CallbackInfo ci) {
        this.nvidiaopts_activePlayer = player;
        if (!NvidiaModConfig.enableFastChunkGen || !this.memoryConnection || player == null) return;

        boolean inTransit = PlayerLocomotionTracker.isTransitMode(player);
        float targetRate = inTransit ? 32.0f : 20.0f;

        if (this.desiredChunksPerTick < targetRate) {
            this.desiredChunksPerTick = targetRate;
        }
        if (this.batchQuota < targetRate) {
            this.batchQuota = targetRate;
        }
        int targetBatches = inTransit ? 16 : 12;
        if (this.maxUnacknowledgedBatches < targetBatches) {
            this.maxUnacknowledgedBatches = targetBatches;
        }
    }

    @Inject(
        method = "sendNextChunks",
        at = @At("RETURN"),
        require = 0
    )
    private void nvidiaopts_clearActivePlayer(ServerPlayer player, CallbackInfo ci) {
        this.nvidiaopts_activePlayer = null;
    }

    @Inject(
        method = "collectChunksToSend",
        at = @At("RETURN"),
        cancellable = true,
        require = 0
    )
    private void nvidiaopts_sortForwardChunksFirst(ChunkMap chunkMap, ChunkPos playerChunk, CallbackInfoReturnable<List<LevelChunk>> cir) {
        if (!NvidiaModConfig.enableFastChunkGen || this.nvidiaopts_activePlayer == null) return;
        List<LevelChunk> chunks = cir.getReturnValue();
        if (chunks == null || chunks.size() <= 1) return;

        ServerPlayer player = this.nvidiaopts_activePlayer;
        // collectChunksToSend returns an immutable List (Stream.toList()), so copy before sorting
        java.util.List<LevelChunk> sorted = new java.util.ArrayList<>(chunks);
        sorted.sort((a, b) -> {
            ChunkPos pa = a.getPos();
            ChunkPos pb = b.getPos();
            double dotA = FovRenderBias.calculateDot(player, (pa.x() << 4) + 8.0, (pa.z() << 4) + 8.0);
            double dotB = FovRenderBias.calculateDot(player, (pb.x() << 4) + 8.0, (pb.z() << 4) + 8.0);
            return Double.compare(dotB, dotA);
        });
        cir.setReturnValue(sorted);
    }
}
