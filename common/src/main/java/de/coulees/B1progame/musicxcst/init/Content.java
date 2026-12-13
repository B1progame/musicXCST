package de.coulees.B1progame.musicxcst.init;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.Platform;
import de.coulees.B1progame.musicxcst.block.CdWriterBlock;
import de.coulees.B1progame.musicxcst.block.entity.CdWriterBlockEntity;
import de.coulees.B1progame.musicxcst.item.BlueprintCdItem;
import de.coulees.B1progame.musicxcst.menu.CdWriterMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Everything the mod adds to the game. NeoForge registers one registry at a time, hence the separate methods. */
public final class Content {
    public static Block CD_WRITER;
    public static Item BLUEPRINT_CD;
    public static Item CD_WRITER_ITEM;
    public static BlockEntityType<CdWriterBlockEntity> CD_WRITER_ENTITY;
    public static MenuType<CdWriterMenu> CD_WRITER_MENU;

    private Content() {
    }

    public static void sounds(Platform platform) {
        platform.register(BuiltInRegistries.SOUND_EVENT, Musicxcst.id("blueprint_cd_silence"),
                SoundEvent.createVariableRangeEvent(Musicxcst.id("blueprint_cd_silence")));
    }

    public static void blocks(Platform platform) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Musicxcst.id("cd_writer"));
        CD_WRITER = platform.register(BuiltInRegistries.BLOCK, key.identifier(),
                new CdWriterBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).noOcclusion().setId(key)));
    }

    public static void items(Platform platform) {
        ResourceKey<Item> disc = ResourceKey.create(Registries.ITEM, Musicxcst.id("blueprint_cd"));
        ResourceKey<JukeboxSong> silence = ResourceKey.create(Registries.JUKEBOX_SONG, Musicxcst.id("blueprint_cd_silence"));
        BLUEPRINT_CD = platform.register(BuiltInRegistries.ITEM, disc.identifier(), new BlueprintCdItem(new Item.Properties()
                .setId(disc).stacksTo(1).rarity(Rarity.UNCOMMON).jukeboxPlayable(silence)));
        ResourceKey<Item> writer = ResourceKey.create(Registries.ITEM, Musicxcst.id("cd_writer"));
        CD_WRITER_ITEM = platform.register(BuiltInRegistries.ITEM, writer.identifier(),
                new BlockItem(CD_WRITER, new Item.Properties().setId(writer)));
    }

    public static void blockEntities(Platform platform) {
        CD_WRITER_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("cd_writer"),
                platform.blockEntityType(CdWriterBlockEntity::new, CD_WRITER));
    }

    public static void menus(Platform platform) {
        CD_WRITER_MENU = platform.register(BuiltInRegistries.MENU, Musicxcst.id("cd_writer"),
                platform.menuType(CdWriterMenu::new));
    }
}
