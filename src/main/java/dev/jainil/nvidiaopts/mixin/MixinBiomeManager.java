package dev.jainil.nvidiaopts.mixin;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.BiomeCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeManager.class)
public class MixinBiomeManager {

    @Inject(
        method = "getBiome",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void nvidiaopts_checkBiomeCache(BlockPos pos, CallbackInfoReturnable<Holder<Biome>> cir) {
        if (!NvidiaModConfig.enableBiomeCache || pos == null) return;
        Holder<Biome> cached = BiomeCache.get(this, pos);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(
        method = "getBiome",
        at = @At("RETURN"),
        require = 0
    )
    private void nvidiaopts_storeBiomeCache(BlockPos pos, CallbackInfoReturnable<Holder<Biome>> cir) {
        if (!NvidiaModConfig.enableBiomeCache || pos == null) return;
        BiomeCache.put(this, pos, cir.getReturnValue());
    }
}
