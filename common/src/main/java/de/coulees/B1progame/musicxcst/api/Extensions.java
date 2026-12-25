package de.coulees.B1progame.musicxcst.api;

import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * For add-on mods: a block that extends {@code SpeakerBlock} and uses {@code SpeakerBlockEntity} is a full music
 * device (disc slots, window, playback) once it is registered here, after its block entity type exists.
 */
public final class Extensions {
    private static final Map<Block, BlockEntityType<SpeakerBlockEntity>> ENTITY = new HashMap<>();
    private static final Map<Block, Item> ITEM = new HashMap<>();
    private static final Map<Block, String> KIND = new HashMap<>();
    private static final Set<Block> LEADER = new HashSet<>();

    private Extensions() {
    }

    /**
     * @param kind   a short name the window uses to draw the device; "dj" has its own look
     * @param leader whether empty speakers near it, and linked ones, play along with it
     */
    public static void register(Block block, BlockEntityType<SpeakerBlockEntity> entity, Item item, String kind, boolean leader) {
        ENTITY.put(block, entity);
        ITEM.put(block, item);
        KIND.put(block, kind);
        if (leader) {
            LEADER.add(block);
        }
    }

    public static BlockEntityType<SpeakerBlockEntity> entity(BlockState state) {
        return ENTITY.get(state.getBlock());
    }

    public static Item item(BlockState state) {
        return ITEM.get(state.getBlock());
    }

    public static String kind(BlockState state) {
        return state == null ? "" : KIND.getOrDefault(state.getBlock(), "");
    }

    public static boolean leader(BlockState state) {
        return LEADER.contains(state.getBlock());
    }
}
