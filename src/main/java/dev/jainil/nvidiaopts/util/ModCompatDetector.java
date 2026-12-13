package dev.jainil.nvidiaopts.util;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * Detects overlapping optimization mods (Sodium, Embeddium, EntityCulling, Iris)
 * so N-Optimizer can automatically yield redundant client/rendering hooks to them
 * while keeping its unique server, AI, and chunk-streaming optimizations active.
 */
public class ModCompatDetector {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static boolean initialized = false;
    private static boolean sodiumLoaded = false;
    private static boolean embeddiumLoaded = false;
    private static boolean entityCullingLoaded = false;
    private static boolean irisLoaded = false;

    public static void init() {
        if (initialized) return;
        initialized = true;

        try {
            ModList modList = ModList.get();
            if (modList != null) {
                sodiumLoaded = modList.isLoaded("sodium");
                embeddiumLoaded = modList.isLoaded("embeddium");
                entityCullingLoaded = modList.isLoaded("entityculling");
                irisLoaded = modList.isLoaded("iris");
            }
        } catch (Throwable t) {
            LOGGER.warn("[N-Optimizer] Could not query ModList for compatibility detection: {}", t.getMessage());
        }

        if (isSodiumOrEmbeddiumLoaded() || entityCullingLoaded || irisLoaded) {
            LOGGER.info("[N-Optimizer] Compatibility detected -> Sodium:{}, Embeddium:{}, EntityCulling:{}, Iris:{} (yielding overlapping client hooks).",
                    sodiumLoaded, embeddiumLoaded, entityCullingLoaded, irisLoaded);
        }
    }

    public static boolean isSodiumOrEmbeddiumLoaded() {
        if (!initialized) init();
        return sodiumLoaded || embeddiumLoaded;
    }

    public static boolean isEntityCullingLoaded() {
        if (!initialized) init();
        return entityCullingLoaded;
    }

    public static boolean isIrisLoaded() {
        if (!initialized) init();
        return irisLoaded;
    }
}
