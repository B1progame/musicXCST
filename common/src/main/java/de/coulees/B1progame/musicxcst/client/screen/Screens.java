package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.api.Extensions;
import de.coulees.B1progame.musicxcst.menu.SpeakerMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.HashMap;
import java.util.Map;

/** Picks the window of a device: its own, if an add-on registered one for its kind, else the speaker window. */
public final class Screens {
    public interface Maker {
        AbstractContainerScreen<SpeakerMenu> create(SpeakerMenu menu, Inventory inventory, Component title);
    }

    private static final Map<String, Maker> MAKERS = new HashMap<>();

    private Screens() {
    }

    /** For add-ons: the window for devices registered in {@link Extensions} with this kind. */
    public static void register(String kind, Maker maker) {
        MAKERS.put(kind, maker);
    }

    public static AbstractContainerScreen<SpeakerMenu> create(SpeakerMenu menu, Inventory inventory, Component title) {
        var level = Minecraft.getInstance().level;
        if (level != null && !menu.held()) {
            Maker maker = MAKERS.get(Extensions.kind(level.getBlockState(menu.pos())));
            if (maker != null) {
                return maker.create(menu, inventory, title);
            }
        }
        return new SpeakerScreen(menu, inventory, title);
    }
}
