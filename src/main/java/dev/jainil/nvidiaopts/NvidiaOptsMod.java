package dev.jainil.nvidiaopts;

import com.mojang.logging.LogUtils;
import dev.jainil.nvidiaopts.cache.ChunkAgeTracker;
import dev.jainil.nvidiaopts.cache.WorldCacheDiskManager;
import dev.jainil.nvidiaopts.general.DynamicRenderDistance;
import dev.jainil.nvidiaopts.general.HardwareAutoConfig;
import dev.jainil.nvidiaopts.general.MobAIThrottler;
import dev.jainil.nvidiaopts.general.ParticleLimiter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.nio.file.Paths;

@Mod(NvidiaOptsMod.MOD_ID)
public class NvidiaOptsMod {

    public static final String MOD_ID = "noptimizer";
    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean renderThreadInitialized = false;

    public NvidiaOptsMod(IEventBus modEventBus, ModContainer modContainer) {
        dev.jainil.nvidiaopts.config.NvidiaModConfig.load();

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::clientSetup);
        modEventBus.addListener(dev.jainil.nvidiaopts.client.KeybindingHandler::registerKeys);

        // Register in-game Mod Config Screen
        modContainer.registerExtensionPoint(
                net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                (container, screen) -> new dev.jainil.nvidiaopts.client.gui.NvidiaConfigScreen(screen)
        );
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // Register server-side event listeners
        NeoForge.EVENT_BUS.register(new MobAIThrottler());
        NeoForge.EVENT_BUS.register(new ChunkAgeTracker());
        NeoForge.EVENT_BUS.register(new WorldCacheDiskManager());
        NeoForge.EVENT_BUS.register(new dev.jainil.nvidiaopts.util.NOptimizerDiagnostics());

        // World load / save hooks for the World Cache system
        NeoForge.EVENT_BUS.addListener((LevelEvent.Load e) -> {
            if (!e.getLevel().isClientSide() && e.getLevel() instanceof ServerLevel serverLevel) {
                if (serverLevel.dimension() == Level.OVERWORLD) {
                    Path worldDir = serverLevel.getServer().getWorldPath(LevelResource.ROOT);
                    WorldCacheDiskManager.initForWorld(worldDir);
                }
            }
        });

        LOGGER.info("[N-Optimizer] Core server optimizations & World Cache registered.");
    }

    private void clientSetup(final FMLClientSetupEvent event) {
        dev.jainil.nvidiaopts.util.ModCompatDetector.init();

        // Register client-side event listeners
        NeoForge.EVENT_BUS.register(new DynamicRenderDistance());
        NeoForge.EVENT_BUS.register(new ParticleLimiter());
        NeoForge.EVENT_BUS.register(new dev.jainil.nvidiaopts.client.KeybindingHandler());
        NeoForge.EVENT_BUS.register(new dev.jainil.nvidiaopts.client.gui.NOptimizerHudOverlay());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            dev.jainil.nvidiaopts.general.OcclusionCuller.clearCache();
            dev.jainil.nvidiaopts.general.UnfocusedFpsLimiter.restoreIfNeeded(net.minecraft.client.Minecraft.getInstance());
            dev.jainil.nvidiaopts.util.NOptimizerDiagnostics.flushAsync();
        });

        // Per-frame camera, locomotion, and culling budget updates on the Render Thread
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();

            // Run GPU detection & OpenGL optimizations once on the active render thread
            if (!renderThreadInitialized) {
                renderThreadInitialized = true;
                try {
                    boolean isNvidia = NvidiaDetector.isNvidiaGpu();
                    if (isNvidia) {
                        LOGGER.info("[N-Optimizer] NVIDIA GPU detected — applying optimizations...");
                        NvidiaOptimizer.applyAll();
                    } else {
                        LOGGER.info("[N-Optimizer] Non-NVIDIA GPU — skipping hardware-specific tweaks.");
                    }

                    Path gameDir = Paths.get(".").toAbsolutePath();
                    HardwareAutoConfig.applyIfFirstLaunch(gameDir);

                    String gpuName = "Unknown";
                    try { gpuName = org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER); } catch (Throwable ignored) {}
                    dev.jainil.nvidiaopts.util.NOptimizerDiagnostics.logSessionStart(gpuName);
                } catch (Throwable t) {
                    LOGGER.warn("[N-Optimizer] Initialization error on render thread: {}", t.getMessage());
                }
            }

            dev.jainil.nvidiaopts.general.UnfocusedFpsLimiter.update(mc);
            dev.jainil.nvidiaopts.client.gui.NOptimizerHudOverlay.recordFrame();
            if (mc.player == null || mc.level == null) return;
            dev.jainil.nvidiaopts.util.GpuFrameTimer.onFrameStart();
            dev.jainil.nvidiaopts.util.NOptimizerDiagnostics.onClientFrame();
            dev.jainil.nvidiaopts.general.OcclusionCuller.resetFrameBudget();
            dev.jainil.nvidiaopts.general.CameraMotionPredictor.update(mc.player.getYRot(), mc.player.getXRot());
            dev.jainil.nvidiaopts.general.PlayerLocomotionTracker.updateClientFrame();
        });

        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> {
            dev.jainil.nvidiaopts.util.GpuFrameTimer.onFrameEnd();
        });

        LOGGER.info("[N-Optimizer] Client setup registered.");
    }
}
