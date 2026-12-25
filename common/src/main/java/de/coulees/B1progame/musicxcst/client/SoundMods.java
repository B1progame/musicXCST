package de.coulees.B1progame.musicxcst.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Sound Physics Perfected plays every sound again from a place it works out with rays, with its own volume, and
 * stops working it out when the player is far away. A song then has no clear direction and comes back late.
 * It has a list of sounds to leave alone; the mod's songs go on it (only while the game runs, nothing is saved).
 */
final class SoundMods {
    static final String OWN = "musicxcst-own-sound";

    private SoundMods() {
    }

    static void leaveOurSoundsAlone() {
        try {
            Class<?> config = Class.forName("com.redsmods.sound_physics_perfected.config.Config");
            Object settings = config.getMethod("getInstance").invoke(null);
            var field = config.getDeclaredField("soundBlacklist");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<String> list = (List<String>) field.get(settings);
            if (list == null || !list.contains(OWN)) {
                List<String> longer = list == null ? new ArrayList<>() : new ArrayList<>(list);
                longer.add(OWN);
                field.set(settings, longer);
            }
        } catch (ReflectiveOperationException | RuntimeException notThere) {
            // not installed, or built differently: nothing to do
        }
    }
}
