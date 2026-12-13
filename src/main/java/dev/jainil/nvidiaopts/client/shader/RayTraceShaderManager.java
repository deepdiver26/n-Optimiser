package dev.jainil.nvidiaopts.client.shader;

import com.mojang.logging.LogUtils;
import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

import java.util.List;

/**
 * Manages the built-in Screen-Space Ray Tracing (SSR + SSAO) post-processing shader.
 */
public class RayTraceShaderManager {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier RAYTRACE_SHADER = Identifier.fromNamespaceAndPath("noptimizer", "shaders/post/raytrace.json");

    private static boolean active = false;

    public static boolean isActive() {
        return active;
    }

    public static void toggle(Minecraft mc) {
        setRayTracing(mc, !active);

        if (mc.player != null) {
            mc.player.sendOverlayMessage(
                    Component.literal("§a§l[N-Optimizer] §fBuilt-in Ray Tracing (SSR + SSAO): " + (active ? "§a§lENABLED" : "§c§lDISABLED"))
            );
        }
    }

    public static void setRayTracing(Minecraft mc, boolean enable) {
        if (mc == null || mc.gameRenderer == null) return;

        try {
            List<Identifier> requested = mc.gameRenderer.getRequestedPostEffects();
            if (enable) {
                if (!requested.contains(RAYTRACE_SHADER)) {
                    requested.add(RAYTRACE_SHADER);
                }
                active = true;
                NvidiaModConfig.enableRayTracing = true;
                LOGGER.info("[N-Optimizer] Ray Tracing shader requested successfully.");
            } else {
                requested.remove(RAYTRACE_SHADER);
                active = false;
                NvidiaModConfig.enableRayTracing = false;
                LOGGER.info("[N-Optimizer] Ray Tracing shader disabled.");
            }
            NvidiaModConfig.save();
        } catch (Throwable t) {
            LOGGER.warn("[N-Optimizer] Could not toggle Ray Tracing shader: {}", t.getMessage());
        }
    }

    public static void checkInitialState(Minecraft mc) {
        if (mc == null || mc.gameRenderer == null || mc.level == null) return;

        if (NvidiaModConfig.enableRayTracing && !active) {
            setRayTracing(mc, true);
        }
    }

    public static void onDisconnect() {
        active = false;
    }
}
