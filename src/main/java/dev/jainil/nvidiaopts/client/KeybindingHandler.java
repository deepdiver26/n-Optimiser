package dev.jainil.nvidiaopts.client;

import dev.jainil.nvidiaopts.client.shader.RayTraceShaderManager;
import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import dev.jainil.nvidiaopts.general.ExemptChunkRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * Handles mod keybindings:
 *  - 'K': Toggle current chunk exemption
 *  - 'R': Toggle Built-in Screen-Space Ray Tracing (SSR + SSAO)
 */
public class KeybindingHandler {

    public static final KeyMapping TOGGLE_CHUNK_KEY = new KeyMapping(
            "key.noptimizer.toggle_chunk",
            75, // 'K' key code
            KeyMapping.Category.MISC
    );

    public static final KeyMapping TOGGLE_RAYTRACE_KEY = new KeyMapping(
            "key.noptimizer.toggle_raytrace",
            82, // 'R' key code
            KeyMapping.Category.MISC
    );

    private int shaderCheckCooldown = 0;

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_CHUNK_KEY);
        event.register(TOGGLE_RAYTRACE_KEY);
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Periodic check to ensure shader is restored on world change / F3+T reload
        if (++shaderCheckCooldown >= 40) { // every 2 seconds
            shaderCheckCooldown = 0;
            if (NvidiaModConfig.enableRayTracing && !RayTraceShaderManager.isActive()) {
                RayTraceShaderManager.checkInitialState(mc);
            }
        }

        while (TOGGLE_CHUNK_KEY.consumeClick()) {
            ExemptChunkRegistry.toggleCurrentChunk(mc.player);
        }

        while (TOGGLE_RAYTRACE_KEY.consumeClick()) {
            RayTraceShaderManager.toggle(mc);
        }
    }

    @SubscribeEvent
    public void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        RayTraceShaderManager.onDisconnect();
    }
}
