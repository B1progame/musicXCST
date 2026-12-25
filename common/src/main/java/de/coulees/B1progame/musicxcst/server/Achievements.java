package de.coulees.B1progame.musicxcst.server;

import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** The mod's achievements. Each one is granted from code at the moment it happens. */
public final class Achievements {
    private Achievements() {
    }

    public static void award(Player player, String id) {
        if (player == null) {
            return;
        }
        if (player instanceof ServerPlayer server && server.level().getServer() != null) {
            var holder = server.level().getServer().getAdvancements().get(Musicxcst.id(id));
            if (holder != null) {
                server.getAdvancements().award(holder, "done");
            }
        }
    }
}
