package dev.jainil.nvidiaopts.general;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/**
 * Dynamically adjusts render distance based on sustained FPS under heavy load.
 *
 * Micro-optimizations & Stability Safeguards:
 *  - Strict in-game checks (never fires during loading screens, menus, or pause).
 *  - High initial warmup grace period (300 ticks / 15s) so world generation settles.
 *  - Ignores invalid / 0 FPS spikes to prevent cascading view distance drops.
 *  - Generous 15-second cooldown and 3-streak requirement (~45 seconds sustained load).
 *  - Hard floor of 10 chunks to prevent ChunkBuilder thread stopping loops.
 */
public class DynamicRenderDistance {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int LOW_FPS_THRESHOLD  = 24;
    private static final int HIGH_FPS_THRESHOLD = 58;
    private static final int MIN_RENDER_DIST    = 10;
    private static final int COOLDOWN_TICKS     = 300; // 15 seconds cooldown

    private int userMaxRenderDistance = -1;
    private int lastSetDistance = -1;
    private int cooldownTimer = 300; // 15-second initial grace period on startup
    private int lowFpsStreak = 0;

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableDynamicRenderDistance) return;
        Minecraft mc = Minecraft.getInstance();

        // Safety: only evaluate when actively playing in-world (not paused, no screen open)
        if (mc.gui.screen() != null || mc.level == null || mc.player == null || mc.isPaused()) return;

        int current = mc.options.renderDistance().get();

        // Detect if the user manually changed the setting in Video Options
        if (userMaxRenderDistance == -1) {
            userMaxRenderDistance = current;
            lastSetDistance = current;
            cooldownTimer = 300;
        } else if (lastSetDistance != -1 && current != lastSetDistance) {
            // User changed the render distance themselves!
            userMaxRenderDistance = current;
            lastSetDistance = current;
            lowFpsStreak = 0;
            cooldownTimer = COOLDOWN_TICKS;
            LOGGER.info("[N-Optimizer] Detected manual render distance change to {}. Updated user maximum.", current);
            return;
        }

        if (cooldownTimer > 0) {
            cooldownTimer--;
            return;
        }

        int fps = mc.getFps();

        // Ignore 0 or invalid FPS numbers (e.g. during momentary freezes or loading)
        if (fps <= 10) {
            return;
        }

        if (fps < LOW_FPS_THRESHOLD && current > MIN_RENDER_DIST) {
            lowFpsStreak++;
            // Require 3 consecutive low FPS intervals (~45 seconds of sustained heavy load)
            if (lowFpsStreak >= 3) {
                int newDist = Math.max(MIN_RENDER_DIST, current - 1);
                if (newDist != current) {
                    lastSetDistance = newDist;
                    mc.options.renderDistance().set(newDist);
                    LOGGER.info("[N-Optimizer] Sustained load ({} FPS) — gently stepping render distance to {}", fps, newDist);
                }
                lowFpsStreak = 0;
                cooldownTimer = COOLDOWN_TICKS;
            }
        } else if (fps >= HIGH_FPS_THRESHOLD && current < userMaxRenderDistance) {
            lowFpsStreak = 0;
            int newDist = current + 1;
            lastSetDistance = newDist;
            mc.options.renderDistance().set(newDist);
            LOGGER.info("[N-Optimizer] Restoring view distance ({} FPS) -> {}", fps, newDist);
            cooldownTimer = COOLDOWN_TICKS;
        } else {
            lowFpsStreak = 0;
            cooldownTimer = 100;
        }
    }
}
