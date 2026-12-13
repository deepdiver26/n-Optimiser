package dev.jainil.nvidiaopts.client.gui;

import dev.jainil.nvidiaopts.client.shader.RayTraceShaderManager;
import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Modern in-game Configuration GUI Screen for N-Optimizer.
 * Accessible from the NeoForge Mods Menu -> Config.
 */
public class NvidiaConfigScreen extends Screen {

    private final Screen parentScreen;

    public NvidiaConfigScreen(Screen parentScreen) {
        super(Component.literal("§a§lN-Optimizer §fEngine Settings"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();

        int startY = 36;
        int rowHeight = 24;
        int col1X = this.width / 2 - 155;
        int col2X = this.width / 2 + 5;

        // Row 1: Ray Tracing & Cone in Fog
        this.addRenderableWidget(Button.builder(
                getRayTraceComponent(),
                btn -> {
                    NvidiaModConfig.enableRayTracing = !NvidiaModConfig.enableRayTracing;
                    RayTraceShaderManager.setRayTracing(Minecraft.getInstance(), NvidiaModConfig.enableRayTracing);
                    btn.setMessage(getRayTraceComponent());
                }
        ).bounds(col1X, startY, 150, 20).build());

        this.addRenderableWidget(Button.builder(
                getConeInFogComponent(),
                btn -> {
                    NvidiaModConfig.enableConeInFog = !NvidiaModConfig.enableConeInFog;
                    NvidiaModConfig.save();
                    btn.setMessage(getConeInFogComponent());
                }
        ).bounds(col2X, startY, 150, 20).build());

        // Row 2: Transit Mode & Turn Predictor
        this.addRenderableWidget(Button.builder(
                getTransitModeComponent(),
                btn -> {
                    NvidiaModConfig.enableTransitMode = !NvidiaModConfig.enableTransitMode;
                    NvidiaModConfig.save();
                    btn.setMessage(getTransitModeComponent());
                }
        ).bounds(col1X, startY + rowHeight, 150, 20).build());

        this.addRenderableWidget(Button.builder(
                getTurnPredictorComponent(),
                btn -> {
                    NvidiaModConfig.enableTurnPredictor = !NvidiaModConfig.enableTurnPredictor;
                    NvidiaModConfig.save();
                    btn.setMessage(getTurnPredictorComponent());
                }
        ).bounds(col2X, startY + rowHeight, 150, 20).build());

        // Row 3: Occlusion Culling & Fast Shadows
        this.addRenderableWidget(Button.builder(
                getOcclusionComponent(),
                btn -> {
                    NvidiaModConfig.enableOcclusionCulling = !NvidiaModConfig.enableOcclusionCulling;
                    NvidiaModConfig.save();
                    btn.setMessage(getOcclusionComponent());
                }
        ).bounds(col1X, startY + rowHeight * 2, 150, 20).build());

        this.addRenderableWidget(Button.builder(
                getShadowComponent(),
                btn -> {
                    NvidiaModConfig.enableShadowOptimization = !NvidiaModConfig.enableShadowOptimization;
                    NvidiaModConfig.save();
                    btn.setMessage(getShadowComponent());
                }
        ).bounds(col2X, startY + rowHeight * 2, 150, 20).build());

        // Row 4: World Cache & Dynamic Distance
        this.addRenderableWidget(Button.builder(
                getWorldCacheComponent(),
                btn -> {
                    NvidiaModConfig.enableWorldCache = !NvidiaModConfig.enableWorldCache;
                    NvidiaModConfig.save();
                    btn.setMessage(getWorldCacheComponent());
                }
        ).bounds(col1X, startY + rowHeight * 3, 150, 20).build());

        this.addRenderableWidget(Button.builder(
                getDynamicDistanceComponent(),
                btn -> {
                    NvidiaModConfig.enableDynamicRenderDistance = !NvidiaModConfig.enableDynamicRenderDistance;
                    NvidiaModConfig.save();
                    btn.setMessage(getDynamicDistanceComponent());
                }
        ).bounds(col2X, startY + rowHeight * 3, 150, 20).build());

        // Row 5: Particle Limiter & GPU OpenGL Tweaks
        this.addRenderableWidget(Button.builder(
                getParticleLimiterComponent(),
                btn -> {
                    NvidiaModConfig.enableParticleLimiter = !NvidiaModConfig.enableParticleLimiter;
                    NvidiaModConfig.save();
                    btn.setMessage(getParticleLimiterComponent());
                }
        ).bounds(col1X, startY + rowHeight * 4, 150, 20).build());

        this.addRenderableWidget(Button.builder(
                getGlTweaksComponent(),
                btn -> {
                    NvidiaModConfig.enableOpenGLTweaks = !NvidiaModConfig.enableOpenGLTweaks;
                    NvidiaModConfig.save();
                    btn.setMessage(getGlTweaksComponent());
                }
        ).bounds(col2X, startY + rowHeight * 4, 150, 20).build());

        // Row 6: Animated Texture Throttling & Fast Chunk Gen
        this.addRenderableWidget(Button.builder(
                getAnimTextureComponent(),
                btn -> {
                    NvidiaModConfig.enableAnimatedTextureThrottling = !NvidiaModConfig.enableAnimatedTextureThrottling;
                    NvidiaModConfig.save();
                    btn.setMessage(getAnimTextureComponent());
                }
        ).bounds(col1X, startY + rowHeight * 5, 150, 20).build());

        this.addRenderableWidget(Button.builder(
                getFastChunkGenComponent(),
                btn -> {
                    NvidiaModConfig.enableFastChunkGen = !NvidiaModConfig.enableFastChunkGen;
                    NvidiaModConfig.save();
                    btn.setMessage(getFastChunkGenComponent());
                }
        ).bounds(col2X, startY + rowHeight * 5, 150, 20).build());

        // --- Bottom Actions ---
        int bottomY = Math.min(this.height - 24, startY + rowHeight * 6 + 6);

        // Reset to Recommended
        this.addRenderableWidget(Button.builder(
                Component.literal("§eReset Recommended"),
                btn -> {
                    NvidiaModConfig.resetToRecommended();
                    RayTraceShaderManager.setRayTracing(Minecraft.getInstance(), true);
                    this.rebuildWidgets();
                }
        ).bounds(col1X, bottomY, 150, 20).build());

        // Done / Close
        this.addRenderableWidget(Button.builder(
                Component.literal("§aDone"),
                btn -> this.onClose()
        ).bounds(col2X, bottomY, 150, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractMenuBackground(extractor);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        // Title and Subtitle
        extractor.textRenderer().accept(TextAlignment.CENTER, this.width / 2, 10, this.title);
        extractor.textRenderer().accept(TextAlignment.CENTER, this.width / 2, 22, Component.literal("§7Engine & Ray Tracing Pipeline Controls"));
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(this.parentScreen);
        }
    }

    // --- Component Helpers ---

    private Component getRayTraceComponent() {
        return Component.literal("Ray Tracing: " + status(NvidiaModConfig.enableRayTracing));
    }

    private Component getConeInFogComponent() {
        return Component.literal("Cone in Fog: " + status(NvidiaModConfig.enableConeInFog));
    }

    private Component getTransitModeComponent() {
        return Component.literal("Transit Mode: " + status(NvidiaModConfig.enableTransitMode));
    }

    private Component getTurnPredictorComponent() {
        return Component.literal("Turn Predictor: " + status(NvidiaModConfig.enableTurnPredictor));
    }

    private Component getOcclusionComponent() {
        return Component.literal("Occlusion Cull: " + status(NvidiaModConfig.enableOcclusionCulling));
    }

    private Component getShadowComponent() {
        return Component.literal("Fast Shadows: " + status(NvidiaModConfig.enableShadowOptimization));
    }

    private Component getWorldCacheComponent() {
        return Component.literal("World Cache: " + status(NvidiaModConfig.enableWorldCache));
    }

    private Component getDynamicDistanceComponent() {
        return Component.literal("Dynamic Distance: " + status(NvidiaModConfig.enableDynamicRenderDistance));
    }

    private Component getParticleLimiterComponent() {
        return Component.literal("Particle Limiter: " + status(NvidiaModConfig.enableParticleLimiter));
    }

    private Component getGlTweaksComponent() {
        return Component.literal("GPU Tweaks: " + status(NvidiaModConfig.enableOpenGLTweaks));
    }

    private Component getAnimTextureComponent() {
        return Component.literal("Anim Textures: " + status(NvidiaModConfig.enableAnimatedTextureThrottling));
    }

    private Component getFastChunkGenComponent() {
        return Component.literal("Fast Chunk Gen: " + status(NvidiaModConfig.enableFastChunkGen));
    }

    private String status(boolean enabled) {
        return enabled ? "§a[ON]" : "§c[OFF]";
    }
}
