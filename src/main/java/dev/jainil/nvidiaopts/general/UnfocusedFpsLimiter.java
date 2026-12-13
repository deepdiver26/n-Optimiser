package dev.jainil.nvidiaopts.general;

import dev.jainil.nvidiaopts.config.NvidiaModConfig;
import net.minecraft.client.Minecraft;

/**
 * Throttles frame rate to 15 FPS when Minecraft is unfocused (alt-tabbed),
 * sparing GPU power and preventing laptop thermal throttling before tabbing back in.
 */
public class UnfocusedFpsLimiter {

    private static final int UNFOCUSED_FPS_CAP = 15;
    private static boolean isThrottled = false;
    private static int savedFpsLimit = 120;

    public static void update(Minecraft mc) {
        if (mc == null || mc.options == null) return;

        if (!NvidiaModConfig.enableUnfocusedThrottle) {
            if (isThrottled) {
                mc.options.framerateLimit().set(savedFpsLimit);
                isThrottled = false;
            }
            return;
        }

        boolean focused = mc.isWindowActive();
        if (!focused) {
            if (!isThrottled) {
                int current = mc.options.framerateLimit().get();
                if (current > UNFOCUSED_FPS_CAP) {
                    savedFpsLimit = current;
                    mc.options.framerateLimit().set(UNFOCUSED_FPS_CAP);
                    isThrottled = true;
                }
            }
        } else if (isThrottled) {
            mc.options.framerateLimit().set(savedFpsLimit);
            isThrottled = false;
        }
    }

    public static void restoreIfNeeded(Minecraft mc) {
        if (isThrottled && mc != null && mc.options != null) {
            mc.options.framerateLimit().set(savedFpsLimit);
            isThrottled = false;
        }
    }
}
