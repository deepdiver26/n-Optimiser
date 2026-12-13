package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.general.CameraMotionPredictor;
import dev.jainil.nvidiaopts.general.FogHorizonManager;
import dev.jainil.nvidiaopts.general.OcclusionCuller;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin into BlockEntityRenderDispatcher to skip extracting render state for
 * block entities (chests, furnaces, signs) outside view, beyond distance, or in deep fog.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public class MixinBlockEntityRenderDispatcher {

    private static final double MAX_BE_DIST_SQ = 64.0 * 64.0;
    private static final double MIN_SAFE_DIST_SQ = 24.0 * 24.0;

    @Inject(
        method = "tryExtractRenderState",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private <E extends BlockEntity, S extends BlockEntityRenderState> void nvidiaopts_cullDistantBlockEntities(
            E blockEntity,
            float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            boolean b,
            CallbackInfoReturnable<S> cir
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || blockEntity == null) return;

        // Exempt critical beacon beams and End portals from distance culling
        if (blockEntity instanceof BeaconBlockEntity ||
            blockEntity instanceof TheEndPortalBlockEntity ||
            blockEntity instanceof TheEndGatewayBlockEntity) {
            return;
        }

        BlockPos pos = blockEntity.getBlockPos();
        double distSq = pos.distToCenterSqr(
            mc.player.getX(), mc.player.getY(), mc.player.getZ()
        );

        // Beyond 64 blocks, cull standard block entities
        if (distSq > MAX_BE_DIST_SQ) {
            cir.setReturnValue(null);
            return;
        }

        // Vertical Y < playerY - 30 or Beyond-24-block Fog Horizon check
        if (pos.getY() < (mc.player.getY() - 30.0) || distSq > MIN_SAFE_DIST_SQ) {
            int renderDist = mc.options.renderDistance().get();
            FogHorizonManager.FogZone zone = FogHorizonManager.getZone(
                    mc.player, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, renderDist
            );
            if (zone == FogHorizonManager.FogZone.ZONE_3_DEEP_FOG) {
                cir.setReturnValue(null);
                return;
            }
        }

        // Predictive Turn Culling
        if (!CameraMotionPredictor.isTargetInViewOrTurnBuffer(
                pos.getX() + 0.5, pos.getZ() + 0.5)) {
            cir.setReturnValue(null);
            return;
        }

        // Software Occlusion Culling
        if (mc.gameRenderer != null && mc.gameRenderer.mainCamera() != null) {
            if (OcclusionCuller.isBlockEntityOccluded(blockEntity, mc.gameRenderer.mainCamera())) {
                cir.setReturnValue(null);
            }
        }
    }
}
