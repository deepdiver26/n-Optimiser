package dev.jainil.nvidiaopts.util;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Detects system hardware (RAM, CPU) and writes a recommended
 * JVM flags file to the game directory on first launch.
 */
public class HardwareInfo {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static long getTotalRamMB() {
        return Runtime.getRuntime().maxMemory() / (1024 * 1024);
    }

    public static int getCpuThreads() {
        return Runtime.getRuntime().availableProcessors();
    }

    public static String getOsName() {
        return System.getProperty("os.name", "Unknown");
    }

    /**
     * Writes a recommended JVM flags file to the .minecraft folder.
     * Users can copy these into their launcher's JVM arguments.
     */
    public static void writeJvmReport(Path gameDir) {
        long ramMB = getTotalRamMB();
        int threads = getCpuThreads();

        // Recommend allocating ~60% of available RAM to Minecraft heap
        long recommendedHeapMB = Math.min((long)(ramMB * 0.6), 8192);

        StringBuilder sb = new StringBuilder();
        sb.append("# NvidiaOpts — Recommended JVM Flags\n");
        sb.append("# Copy these into your launcher's JVM arguments field.\n");
        sb.append("# Generated for your hardware: ")
          .append(ramMB).append(" MB RAM, ")
          .append(threads).append(" CPU threads\n\n");

        sb.append("-Xmx").append(recommendedHeapMB).append("m\n");
        sb.append("-Xms").append(recommendedHeapMB / 2).append("m\n");
        sb.append("-XX:+UseG1GC\n");
        sb.append("-XX:+ParallelRefProcEnabled\n");
        sb.append("-XX:MaxGCPauseMillis=200\n");
        sb.append("-XX:+UnlockExperimentalVMOptions\n");
        sb.append("-XX:+DisableExplicitGC\n");
        sb.append("-XX:+AlwaysPreTouch\n");
        sb.append("-XX:G1NewSizePercent=30\n");
        sb.append("-XX:G1MaxNewSizePercent=40\n");
        sb.append("-XX:G1HeapRegionSize=8M\n");
        sb.append("-XX:G1ReservePercent=20\n");
        sb.append("-XX:G1HeapWastePercent=5\n");
        sb.append("-XX:G1MixedGCCountTarget=4\n");
        sb.append("-XX:InitiatingHeapOccupancyPercent=15\n");
        sb.append("-XX:G1MixedGCLiveThresholdPercent=90\n");
        sb.append("-XX:G1RSetUpdatingPauseTimePercent=5\n");
        sb.append("-XX:SurvivorRatio=32\n");
        sb.append("-XX:+PerfDisableSharedMem\n");
        sb.append("-XX:MaxTenuringThreshold=1\n");

        // Extra hint for many-core CPUs
        if (threads >= 8) {
            sb.append("-XX:ConcGCThreads=").append(threads / 4).append("\n");
        }

        Path reportPath = gameDir.resolve("nvidiaopts-jvm-flags.txt");
        try (BufferedWriter w = new BufferedWriter(new FileWriter(reportPath.toFile()))) {
            w.write(sb.toString());
            LOGGER.info("[NvidiaOpts] JVM report written to: {}", reportPath);
        } catch (IOException e) {
            LOGGER.warn("[NvidiaOpts] Could not write JVM report: {}", e.getMessage());
        }
    }
}
