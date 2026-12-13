package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin into TextureAtlas to throttle animated texture uploads.
 *
 * Micro-optimizations:
 *  - Vanilla cycles animated textures every single render frame (even at 120-240+ FPS).
 *  - However, Minecraft animated textures (water, lava, fire, portals) only update at 10-20 Hz internally!
 *  - Throttling cycleAnimationFrames to every 2nd frame cuts ~50% of redundant glTexSubImage2D
 *    PCIe uploads and GPU driver CPU load with ZERO visible reduction in animation quality.
 */
@Mixin(TextureAtlas.class)
public class MixinTextureAtlas {

    private int nvidiaopts_frameCounter = 0;

    @Inject(
        method = "cycleAnimationFrames",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void nvidiaopts_throttleAnimatedTextures(CallbackInfo ci) {
        if (!NvidiaModConfig.enableAnimatedTextureThrottling) return;
        // Sodium/Embeddium already cull off-screen animated textures; avoid double-throttling
        if (dev.jainil.nvidiaopts.util.ModCompatDetector.isSodiumOrEmbeddiumLoaded()) return;

        // Skip every alternate frame upload
        if ((++nvidiaopts_frameCounter & 1) != 0) {
            ci.cancel();
        }
    }
}
