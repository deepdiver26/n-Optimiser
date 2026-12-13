package dev.jainil.nvidiaopts.general;

import com.mojang.logging.LogUtils;
import dev.jainil.nvidiaopts.NvidiaDetector;
import dev.jainil.nvidiaopts.util.HardwareInfo;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * On first launch, detects available RAM and GPU, then sets
 * sensible default Minecraft options for the hardware tier.
 *
 * Writes a marker file so this only runs once.
 */
public class HardwareAutoConfig {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MARKER_FILE = "nvidiaopts-configured.txt";

    public static void applyIfFirstLaunch(Path gameDir) {
        Path marker = gameDir.resolve(MARKER_FILE);
        if (Files.exists(marker)) return; // already configured

        LOGGER.info("[N-Optimizer] First launch detected — applying hardware-based config...");

        Minecraft mc = Minecraft.getInstance();
        Options opts = mc.options;
        long ramMB = HardwareInfo.getTotalRamMB();
        boolean isNvidia = NvidiaDetector.isNvidiaGpu();

        // --- Tiered settings based on available RAM ---

        if (ramMB >= 8192) {
            // High-end: 8 GB+
            opts.renderDistance().set(16);
            opts.simulationDistance().set(12);
            opts.graphicsPreset().set(GraphicsPreset.FANCY);
            opts.entityShadows().set(true);
            opts.ambientOcclusion().set(true);
            LOGGER.info("[N-Optimizer] High-end profile applied ({}MB RAM)", ramMB);

        } else if (ramMB >= 4096) {
            // Mid-range: 4–8 GB
            opts.renderDistance().set(12);
            opts.simulationDistance().set(8);
            opts.graphicsPreset().set(GraphicsPreset.FANCY);
            opts.entityShadows().set(isNvidia); // shadows only on NVIDIA in mid-tier
            opts.ambientOcclusion().set(true);
            LOGGER.info("[N-Optimizer] Mid-range profile applied ({}MB RAM)", ramMB);

        } else {
            // Low-end: <4 GB
            opts.renderDistance().set(8);
            opts.simulationDistance().set(5);
            opts.graphicsPreset().set(GraphicsPreset.FAST);
            opts.entityShadows().set(false);
            opts.ambientOcclusion().set(false);
            LOGGER.info("[N-Optimizer] Low-end profile applied ({}MB RAM)", ramMB);
        }

        opts.save();

        // Write JVM report and marker file
        HardwareInfo.writeJvmReport(gameDir);

        try {
            Files.writeString(marker, "N-Optimizer has configured your settings. Delete this file to re-run auto-config.");
            LOGGER.info("[N-Optimizer] Hardware auto-config complete.");
        } catch (Exception e) {
            LOGGER.warn("[N-Optimizer] Could not write marker file: {}", e.getMessage());
        }
    }
}
