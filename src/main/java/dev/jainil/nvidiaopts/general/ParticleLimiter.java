package dev.jainil.nvidiaopts.general;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.server.level.ParticleStatus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Caps the number of active particles to prevent particle-heavy
 * situations (explosions, mob farms, rain) from tanking FPS.
 *
 * Micro-optimizations & Quality Fixes:
 *  - Respects user's manual Video Settings (never forces ALL if user prefers DECREASED or MINIMAL).
 *  - Precompiled static regex pattern.
 *  - 20-tick polling interval (~1 second) to eliminate tick overhead.
 */
public class ParticleLimiter {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Pattern DIGIT_PATTERN = Pattern.compile("\\d+");
    private static final int MAX_PARTICLES = 4000;
    private static final int CHECK_INTERVAL = 20;

    private int tickCounter = 0;
    private boolean temporarilyLimited = false;
    private ParticleStatus userPreferredStatus = ParticleStatus.ALL;

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        if (!dev.jainil.nvidiaopts.config.NvidiaModConfig.enableParticleLimiter) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        ParticleStatus current = mc.options.particles().get();

        // If the mod is not currently limiting, update the user's preferred status
        if (!temporarilyLimited) {
            userPreferredStatus = current;
        }

        if (++tickCounter < CHECK_INTERVAL) {
            return;
        }
        tickCounter = 0;

        ParticleEngine engine = mc.particleEngine;

        try {
            String raw = engine.countParticles();
            int count = 0;
            Matcher m = DIGIT_PATTERN.matcher(raw);
            if (m.find()) {
                count = Integer.parseInt(m.group());
            }

            if (count > MAX_PARTICLES) {
                if (!temporarilyLimited) {
                    LOGGER.info("[N-Optimizer] Particle count {} exceeds cap {}. Temporarily limiting to MINIMAL.", count, MAX_PARTICLES);
                    temporarilyLimited = true;
                    mc.options.particles().set(ParticleStatus.MINIMAL);
                }
            } else if (count < MAX_PARTICLES / 2) {
                if (temporarilyLimited) {
                    // Restore back to what the user originally chose
                    mc.options.particles().set(userPreferredStatus);
                    temporarilyLimited = false;
                    LOGGER.info("[N-Optimizer] Particle count normalized ({}). Restored to {}.", count, userPreferredStatus);
                }
            }
        } catch (Exception e) {
            // Silently ignore if particle engine API varies
        }
    }
}
