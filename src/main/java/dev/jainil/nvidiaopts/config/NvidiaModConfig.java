package dev.jainil.nvidiaopts.config;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Persistent Configuration Manager for N-Optimizer.
 *
 * Saves and loads lightweight, human-readable settings in config/noptimizer.properties.
 */
public class NvidiaModConfig {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Path CONFIG_PATH = Paths.get("config", "noptimizer.properties");

    // Config flags — stable performance defaults
    public static boolean enableConeInFog = true;
    public static boolean enableTransitMode = true;
    public static boolean enableTurnPredictor = true;
    public static boolean enableWorldCache = true;
    public static boolean enableParticleLimiter = true;
    public static boolean enableShadowOptimization = true;
    public static boolean enableAnimatedTextureThrottling = true;
    public static boolean enableFastChunkGen = true;
    public static boolean enableUnfocusedThrottle = true;
    public static boolean enableBiomeCache = true;
    public static boolean enableHudOverlay = true;

    // Advanced / opt-in flags (disabled by default for maximum stability)
    public static boolean enableOcclusionCulling = false;
    public static boolean enableDynamicRenderDistance = false;
    public static boolean enableOpenGLTweaks = false;
    public static boolean enableRayTracing = false;

    public static void load() {
        if (!Files.exists(CONFIG_PATH)) {
            save(); // Create defaults
            return;
        }

        try (InputStream in = Files.newInputStream(CONFIG_PATH)) {
            Properties props = new Properties();
            props.load(in);

            enableConeInFog = Boolean.parseBoolean(props.getProperty("enableConeInFog", "true"));
            enableTransitMode = Boolean.parseBoolean(props.getProperty("enableTransitMode", "true"));
            enableTurnPredictor = Boolean.parseBoolean(props.getProperty("enableTurnPredictor", "true"));
            enableOcclusionCulling = Boolean.parseBoolean(props.getProperty("enableOcclusionCulling", "false"));
            enableWorldCache = Boolean.parseBoolean(props.getProperty("enableWorldCache", "true"));
            enableDynamicRenderDistance = Boolean.parseBoolean(props.getProperty("enableDynamicRenderDistance", "false"));
            enableParticleLimiter = Boolean.parseBoolean(props.getProperty("enableParticleLimiter", "true"));
            enableOpenGLTweaks = Boolean.parseBoolean(props.getProperty("enableOpenGLTweaks", "false"));
            enableShadowOptimization = Boolean.parseBoolean(props.getProperty("enableShadowOptimization", "true"));
            enableAnimatedTextureThrottling = Boolean.parseBoolean(props.getProperty("enableAnimatedTextureThrottling", "true"));
            enableFastChunkGen = Boolean.parseBoolean(props.getProperty("enableFastChunkGen", "true"));
            enableUnfocusedThrottle = Boolean.parseBoolean(props.getProperty("enableUnfocusedThrottle", "true"));
            enableBiomeCache = Boolean.parseBoolean(props.getProperty("enableBiomeCache", "true"));
            enableHudOverlay = Boolean.parseBoolean(props.getProperty("enableHudOverlay", "true"));
            enableRayTracing = Boolean.parseBoolean(props.getProperty("enableRayTracing", "false"));

            LOGGER.info("[N-Optimizer] Configuration loaded successfully.");
        } catch (Exception e) {
            LOGGER.warn("[N-Optimizer] Failed to read config file, using defaults: {}", e.getMessage());
        }
    }

    public static void save() {
        try {
            if (CONFIG_PATH.getParent() != null) {
                Files.createDirectories(CONFIG_PATH.getParent());
            }

            Properties props = new Properties();
            props.setProperty("enableConeInFog", String.valueOf(enableConeInFog));
            props.setProperty("enableTransitMode", String.valueOf(enableTransitMode));
            props.setProperty("enableTurnPredictor", String.valueOf(enableTurnPredictor));
            props.setProperty("enableOcclusionCulling", String.valueOf(enableOcclusionCulling));
            props.setProperty("enableWorldCache", String.valueOf(enableWorldCache));
            props.setProperty("enableDynamicRenderDistance", String.valueOf(enableDynamicRenderDistance));
            props.setProperty("enableParticleLimiter", String.valueOf(enableParticleLimiter));
            props.setProperty("enableOpenGLTweaks", String.valueOf(enableOpenGLTweaks));
            props.setProperty("enableShadowOptimization", String.valueOf(enableShadowOptimization));
            props.setProperty("enableAnimatedTextureThrottling", String.valueOf(enableAnimatedTextureThrottling));
            props.setProperty("enableFastChunkGen", String.valueOf(enableFastChunkGen));
            props.setProperty("enableUnfocusedThrottle", String.valueOf(enableUnfocusedThrottle));
            props.setProperty("enableBiomeCache", String.valueOf(enableBiomeCache));
            props.setProperty("enableHudOverlay", String.valueOf(enableHudOverlay));
            props.setProperty("enableRayTracing", String.valueOf(enableRayTracing));

            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) {
                props.store(out, "N-Optimizer (OptiMize) Configuration File");
            }
            LOGGER.info("[N-Optimizer] Configuration saved successfully.");
        } catch (Exception e) {
            LOGGER.warn("[N-Optimizer] Failed to save config file: {}", e.getMessage());
        }
    }

    public static void resetToRecommended() {
        enableConeInFog = true;
        enableTransitMode = true;
        enableTurnPredictor = true;
        enableWorldCache = true;
        enableParticleLimiter = true;
        enableShadowOptimization = true;
        enableAnimatedTextureThrottling = true;
        enableFastChunkGen = true;
        enableUnfocusedThrottle = true;
        enableBiomeCache = true;
        enableHudOverlay = true;

        enableOcclusionCulling = false;
        enableDynamicRenderDistance = false;
        enableOpenGLTweaks = false;
        enableRayTracing = false;

        save();
    }
}
