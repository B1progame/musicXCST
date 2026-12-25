package de.coulees.B1progame.musicxcst.init;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.Platform;
import de.coulees.B1progame.musicxcst.block.CdWriterBlock;
import de.coulees.B1progame.musicxcst.block.SpeakerBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.item.SpeakerItem;
import de.coulees.B1progame.musicxcst.block.entity.CdWriterBlockEntity;
import de.coulees.B1progame.musicxcst.item.BlueprintCdItem;
import de.coulees.B1progame.musicxcst.menu.CdWriterMenu;
import de.coulees.B1progame.musicxcst.menu.SpeakerMenu;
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
    public static Item SOUND_FINDER;
    public static final java.util.List<Item> ALBUMS = new java.util.ArrayList<>();
    public static Item CD_WRITER_ITEM;
    public static Block SPEAKER;
    public static Item SPEAKER_ITEM;
    public static Item WRENCH;
    public static Block DJ_TABLE;
    public static Item DJ_ITEM;
    public static Item REMOTE;
    public static Block TOWER;
    public static Item TOWER_ITEM;
    public static BlockEntityType<SpeakerBlockEntity> TOWER_ENTITY;
    public static BlockEntityType<SpeakerBlockEntity> DJ_ENTITY;
    public static Block VIDEO;
    public static Item VIDEO_ITEM;
    public static Item VIDEO_DARK_ITEM;
    public static BlockEntityType<SpeakerBlockEntity> VIDEO_ENTITY;
    public static Block BIGTV;
    public static Item BIGTV_ITEM;
    public static Item BIGTV_DARK_ITEM;
    public static BlockEntityType<SpeakerBlockEntity> BIGTV_ENTITY;
    public static Block SUBWOOFER;
    public static Item SUBWOOFER_ITEM;
    public static Item SUBWOOFER_DARK_ITEM;
    public static BlockEntityType<SpeakerBlockEntity> SUBWOOFER_ENTITY;
    public static Block PROJECTOR;
    public static Block CINEMA;
    public static Item CINEMA_ITEM;

    /** The portable projector or the cinema projector. */
    public static boolean isProjector(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(PROJECTOR) || state.is(CINEMA);
    }
    public static Item PROJECTOR_ITEM;
    public static BlockEntityType<SpeakerBlockEntity> PROJECTOR_ENTITY;
    public static Item SPEAKER_DARK_ITEM;
    public static Item SOUNDBAR_DARK_ITEM;
    public static Item PROJECTOR_DARK_ITEM;
    public static Block SOUNDBAR;
    public static Item SOUNDBAR_ITEM;
    public static BlockEntityType<SpeakerBlockEntity> SOUNDBAR_ENTITY;
    public static BlockEntityType<SpeakerBlockEntity> SPEAKER_ENTITY;
    public static BlockEntityType<CdWriterBlockEntity> CD_WRITER_ENTITY;
    public static MenuType<CdWriterMenu> CD_WRITER_MENU;
    public static MenuType<SpeakerMenu> SPEAKER_MENU;

    private Content() {
    }

    /** True for the black version of a speaker, soundbar, TV or projector. */
    public static boolean isDark(net.minecraft.world.item.ItemStack stack) {
        Item item = stack.getItem();
        return item == SPEAKER_DARK_ITEM || item == SOUNDBAR_DARK_ITEM || item == PROJECTOR_DARK_ITEM || item == SUBWOOFER_DARK_ITEM
                || item == VIDEO_DARK_ITEM || item == BIGTV_DARK_ITEM;
    }

    /** True for either portable speaker item, light or black. */
    public static boolean isSpeakerItem(net.minecraft.world.item.ItemStack stack) {
        return stack.is(SPEAKER_ITEM) || stack.is(SPEAKER_DARK_ITEM);
    }

    /** The block entity type that belongs to a placed block. */
    public static BlockEntityType<SpeakerBlockEntity> entityTypeFor(net.minecraft.world.level.block.state.BlockState state) {
        var extra = de.coulees.B1progame.musicxcst.api.Extensions.entity(state);
        if (extra != null) {
            return extra;
        }
        if (state.is(BIGTV)) {
            return BIGTV_ENTITY;
        }
        if (state.is(VIDEO)) {
            return VIDEO_ENTITY;
        }
        if (state.is(SUBWOOFER)) {
            return SUBWOOFER_ENTITY;
        }
        if (isProjector(state)) {
            return PROJECTOR_ENTITY;
        }
        return state.is(SOUNDBAR) ? SOUNDBAR_ENTITY : SPEAKER_ENTITY;
    }

    /** The item that belongs to a placed block, in its colour. */
    public static Item itemFor(net.minecraft.world.level.block.state.BlockState state) {
        Item extra = de.coulees.B1progame.musicxcst.api.Extensions.item(state);
        if (extra != null) {
            return extra;
        }
        boolean dark = state.hasProperty(SpeakerBlock.DARK) && state.getValue(SpeakerBlock.DARK);
        if (state.is(VIDEO)) {
            return dark ? VIDEO_DARK_ITEM : VIDEO_ITEM;
        }
        if (state.is(BIGTV)) {
            return dark ? BIGTV_DARK_ITEM : BIGTV_ITEM;
        }
        if (state.is(SUBWOOFER)) {
            return dark ? SUBWOOFER_DARK_ITEM : SUBWOOFER_ITEM;
        }
        if (state.is(CINEMA)) {
            return CINEMA_ITEM;
        }
        if (state.is(PROJECTOR)) {
            return dark ? PROJECTOR_DARK_ITEM : PROJECTOR_ITEM;
        }
        if (state.is(SOUNDBAR)) {
            return dark ? SOUNDBAR_DARK_ITEM : SOUNDBAR_ITEM;
        }
        return dark ? SPEAKER_DARK_ITEM : SPEAKER_ITEM;
    }

    public static void sounds(Platform platform) {
        platform.register(BuiltInRegistries.SOUND_EVENT, Musicxcst.id("blueprint_cd_silence"),
                SoundEvent.createVariableRangeEvent(Musicxcst.id("blueprint_cd_silence")));
    }

    public static void blocks(Platform platform) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Musicxcst.id("cd_writer"));
        CD_WRITER = platform.register(BuiltInRegistries.BLOCK, key.identifier(),
                new CdWriterBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).noOcclusion().setId(key)));
        ResourceKey<Block> video = ResourceKey.create(Registries.BLOCK, Musicxcst.id("video"));
        VIDEO = platform.register(BuiltInRegistries.BLOCK, video.identifier(),
                new de.coulees.B1progame.musicxcst.block.VideoBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(video)));
        ResourceKey<Block> bigtv = ResourceKey.create(Registries.BLOCK, Musicxcst.id("bigtv"));
        BIGTV = platform.register(BuiltInRegistries.BLOCK, bigtv.identifier(),
                new de.coulees.B1progame.musicxcst.block.BigTvBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(bigtv)));
        ResourceKey<Block> subwoofer = ResourceKey.create(Registries.BLOCK, Musicxcst.id("subwoofer"));
        SUBWOOFER = platform.register(BuiltInRegistries.BLOCK, subwoofer.identifier(),
                new de.coulees.B1progame.musicxcst.block.SubwooferBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(subwoofer)));
        ResourceKey<Block> projector = ResourceKey.create(Registries.BLOCK, Musicxcst.id("projector"));
        PROJECTOR = platform.register(BuiltInRegistries.BLOCK, projector.identifier(),
                new de.coulees.B1progame.musicxcst.block.ProjectorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(projector)));
        ResourceKey<Block> dj = ResourceKey.create(Registries.BLOCK, Musicxcst.id("dj_table"));
        DJ_TABLE = platform.register(BuiltInRegistries.BLOCK, dj.identifier(),
                new de.coulees.B1progame.musicxcst.block.DjTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(dj)));
        ResourceKey<Block> tower = ResourceKey.create(Registries.BLOCK, Musicxcst.id("soundbar_tower"));
        TOWER = platform.register(BuiltInRegistries.BLOCK, tower.identifier(),
                new de.coulees.B1progame.musicxcst.block.StandingSoundbarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(tower)));
        ResourceKey<Block> soundbar = ResourceKey.create(Registries.BLOCK, Musicxcst.id("soundbar"));
        SOUNDBAR = platform.register(BuiltInRegistries.BLOCK, soundbar.identifier(),
                new de.coulees.B1progame.musicxcst.block.SoundbarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(soundbar)));
        ResourceKey<Block> speaker = ResourceKey.create(Registries.BLOCK, Musicxcst.id("speaker"));
        SPEAKER = platform.register(BuiltInRegistries.BLOCK, speaker.identifier(),
                new SpeakerBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(0.8F).noOcclusion().setId(speaker)));
    }

    public static void items(Platform platform) {
        ResourceKey<Item> disc = ResourceKey.create(Registries.ITEM, Musicxcst.id("blueprint_cd"));
        ResourceKey<JukeboxSong> silence = ResourceKey.create(Registries.JUKEBOX_SONG, Musicxcst.id("blueprint_cd_silence"));
        BLUEPRINT_CD = platform.register(BuiltInRegistries.ITEM, disc.identifier(), new BlueprintCdItem(new Item.Properties()
                .setId(disc).stacksTo(1).rarity(Rarity.UNCOMMON).jukeboxPlayable(silence)));
        ResourceKey<Item> finder = ResourceKey.create(Registries.ITEM, Musicxcst.id("sound_finder"));
        SOUND_FINDER = platform.register(BuiltInRegistries.ITEM, finder.identifier(), new Item(new Item.Properties().setId(finder).stacksTo(1)));
        ResourceKey<Item> album_copper = ResourceKey.create(Registries.ITEM, Musicxcst.id("album_copper"));
        ALBUMS.add(platform.register(BuiltInRegistries.ITEM, album_copper.identifier(), new de.coulees.B1progame.musicxcst.item.AlbumItem(
                new Item.Properties().setId(album_copper).stacksTo(1).jukeboxPlayable(silence), 3)));
        ResourceKey<Item> album_iron = ResourceKey.create(Registries.ITEM, Musicxcst.id("album_iron"));
        ALBUMS.add(platform.register(BuiltInRegistries.ITEM, album_iron.identifier(), new de.coulees.B1progame.musicxcst.item.AlbumItem(
                new Item.Properties().setId(album_iron).stacksTo(1).jukeboxPlayable(silence), 9)));
        ResourceKey<Item> album_gold = ResourceKey.create(Registries.ITEM, Musicxcst.id("album_gold"));
        ALBUMS.add(platform.register(BuiltInRegistries.ITEM, album_gold.identifier(), new de.coulees.B1progame.musicxcst.item.AlbumItem(
                new Item.Properties().setId(album_gold).stacksTo(1).jukeboxPlayable(silence), 12)));
        ResourceKey<Item> album_diamond = ResourceKey.create(Registries.ITEM, Musicxcst.id("album_diamond"));
        ALBUMS.add(platform.register(BuiltInRegistries.ITEM, album_diamond.identifier(), new de.coulees.B1progame.musicxcst.item.AlbumItem(
                new Item.Properties().setId(album_diamond).stacksTo(1).jukeboxPlayable(silence), 18)));
        ResourceKey<Item> album_netherite = ResourceKey.create(Registries.ITEM, Musicxcst.id("album_netherite"));
        ALBUMS.add(platform.register(BuiltInRegistries.ITEM, album_netherite.identifier(), new de.coulees.B1progame.musicxcst.item.AlbumItem(
                new Item.Properties().setId(album_netherite).stacksTo(1).jukeboxPlayable(silence), 30)));
        ResourceKey<Item> writer = ResourceKey.create(Registries.ITEM, Musicxcst.id("cd_writer"));
        CD_WRITER_ITEM = platform.register(BuiltInRegistries.ITEM, writer.identifier(),
                new BlockItem(CD_WRITER, new Item.Properties().setId(writer)));
        ResourceKey<Item> djItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("dj_table"));
        DJ_ITEM = platform.register(BuiltInRegistries.ITEM, djItem.identifier(),
                new BlockItem(DJ_TABLE, new Item.Properties().setId(djItem).stacksTo(1)));
        ResourceKey<Item> remote = ResourceKey.create(Registries.ITEM, Musicxcst.id("remote"));
        REMOTE = platform.register(BuiltInRegistries.ITEM, remote.identifier(),
                new de.coulees.B1progame.musicxcst.item.RemoteItem(new Item.Properties().setId(remote).stacksTo(1)));
        ResourceKey<Item> towerItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("soundbar_tower"));
        TOWER_ITEM = platform.register(BuiltInRegistries.ITEM, towerItem.identifier(),
                new BlockItem(TOWER, new Item.Properties().setId(towerItem).stacksTo(1)));
        ResourceKey<Item> wrench = ResourceKey.create(Registries.ITEM, Musicxcst.id("wrench"));
        WRENCH = platform.register(BuiltInRegistries.ITEM, wrench.identifier(),
                new de.coulees.B1progame.musicxcst.item.WrenchItem(new Item.Properties().setId(wrench).stacksTo(1)));
        ResourceKey<Item> videoItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("video"));
        VIDEO_ITEM = platform.register(BuiltInRegistries.ITEM, videoItem.identifier(),
                new BlockItem(VIDEO, new Item.Properties().setId(videoItem).stacksTo(1)));
        ResourceKey<Item> videoDark = ResourceKey.create(Registries.ITEM, Musicxcst.id("video_dark"));
        VIDEO_DARK_ITEM = platform.register(BuiltInRegistries.ITEM, videoDark.identifier(),
                new BlockItem(VIDEO, new Item.Properties().setId(videoDark).stacksTo(1)));
        ResourceKey<Item> bigtvItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("bigtv"));
        BIGTV_ITEM = platform.register(BuiltInRegistries.ITEM, bigtvItem.identifier(),
                new BlockItem(BIGTV, new Item.Properties().setId(bigtvItem).stacksTo(1)));
        ResourceKey<Item> bigtvDark = ResourceKey.create(Registries.ITEM, Musicxcst.id("bigtv_dark"));
        BIGTV_DARK_ITEM = platform.register(BuiltInRegistries.ITEM, bigtvDark.identifier(),
                new BlockItem(BIGTV, new Item.Properties().setId(bigtvDark).stacksTo(1)));
        ResourceKey<Item> subwooferItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("subwoofer"));
        SUBWOOFER_ITEM = platform.register(BuiltInRegistries.ITEM, subwooferItem.identifier(),
                new BlockItem(SUBWOOFER, new Item.Properties().setId(subwooferItem).stacksTo(1)));
        ResourceKey<Item> subwooferDark = ResourceKey.create(Registries.ITEM, Musicxcst.id("subwoofer_dark"));
        SUBWOOFER_DARK_ITEM = platform.register(BuiltInRegistries.ITEM, subwooferDark.identifier(),
                new BlockItem(SUBWOOFER, new Item.Properties().setId(subwooferDark).stacksTo(1)));
        ResourceKey<Block> cinema = ResourceKey.create(Registries.BLOCK, Musicxcst.id("cinema_projector"));
        CINEMA = platform.register(BuiltInRegistries.BLOCK, cinema.identifier(),
                new de.coulees.B1progame.musicxcst.block.ProjectorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).strength(1.0F).noOcclusion().setId(cinema)));
        ResourceKey<Item> cinemaItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("cinema_projector"));
        CINEMA_ITEM = platform.register(BuiltInRegistries.ITEM, cinemaItem.identifier(),
                new BlockItem(CINEMA, new Item.Properties().setId(cinemaItem).stacksTo(1)));
        ResourceKey<Item> projectorItem = ResourceKey.create(Registries.ITEM, Musicxcst.id("projector"));
        PROJECTOR_ITEM = platform.register(BuiltInRegistries.ITEM, projectorItem.identifier(),
                new BlockItem(PROJECTOR, new Item.Properties().setId(projectorItem).stacksTo(1)));
        ResourceKey<Item> projectorDark = ResourceKey.create(Registries.ITEM, Musicxcst.id("projector_dark"));
        PROJECTOR_DARK_ITEM = platform.register(BuiltInRegistries.ITEM, projectorDark.identifier(),
                new BlockItem(PROJECTOR, new Item.Properties().setId(projectorDark).stacksTo(1)));
        ResourceKey<Item> soundbarDark = ResourceKey.create(Registries.ITEM, Musicxcst.id("soundbar_dark"));
        SOUNDBAR_DARK_ITEM = platform.register(BuiltInRegistries.ITEM, soundbarDark.identifier(),
                new BlockItem(SOUNDBAR, new Item.Properties().setId(soundbarDark).stacksTo(1)));
        ResourceKey<Item> speakerDark = ResourceKey.create(Registries.ITEM, Musicxcst.id("speaker_dark"));
        SPEAKER_DARK_ITEM = platform.register(BuiltInRegistries.ITEM, speakerDark.identifier(),
                new SpeakerItem(SPEAKER, new Item.Properties().setId(speakerDark).stacksTo(1)));
        ResourceKey<Item> soundbar = ResourceKey.create(Registries.ITEM, Musicxcst.id("soundbar"));
        SOUNDBAR_ITEM = platform.register(BuiltInRegistries.ITEM, soundbar.identifier(),
                new BlockItem(SOUNDBAR, new Item.Properties().setId(soundbar).stacksTo(1)));
        ResourceKey<Item> speaker = ResourceKey.create(Registries.ITEM, Musicxcst.id("speaker"));
        SPEAKER_ITEM = platform.register(BuiltInRegistries.ITEM, speaker.identifier(),
                new SpeakerItem(SPEAKER, new Item.Properties().setId(speaker).stacksTo(1)));
    }

    public static void blockEntities(Platform platform) {
        CD_WRITER_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("cd_writer"),
                platform.blockEntityType(CdWriterBlockEntity::new, CD_WRITER));
        VIDEO_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("video"),
                platform.blockEntityType(SpeakerBlockEntity::new, VIDEO));
        BIGTV_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("bigtv"),
                platform.blockEntityType(SpeakerBlockEntity::new, BIGTV));
        SUBWOOFER_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("subwoofer"),
                platform.blockEntityType(SpeakerBlockEntity::new, SUBWOOFER));
        PROJECTOR_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("projector"),
                platform.blockEntityType(SpeakerBlockEntity::new, PROJECTOR, CINEMA));
        TOWER_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("soundbar_tower"),
                platform.blockEntityType(SpeakerBlockEntity::new, TOWER));
        de.coulees.B1progame.musicxcst.api.Extensions.register(TOWER, TOWER_ENTITY, TOWER_ITEM, "tower", true);
        DJ_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("dj_table"),
                platform.blockEntityType(SpeakerBlockEntity::new, DJ_TABLE));
        de.coulees.B1progame.musicxcst.api.Extensions.register(DJ_TABLE, DJ_ENTITY, DJ_ITEM, "dj", true);
        SOUNDBAR_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("soundbar"),
                platform.blockEntityType(SpeakerBlockEntity::new, SOUNDBAR));
        SPEAKER_ENTITY = platform.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Musicxcst.id("speaker"),
                platform.blockEntityType(SpeakerBlockEntity::new, SPEAKER));
    }

    public static void menus(Platform platform) {
        CD_WRITER_MENU = platform.register(BuiltInRegistries.MENU, Musicxcst.id("cd_writer"),
                platform.menuType(CdWriterMenu::new));
        SPEAKER_MENU = platform.register(BuiltInRegistries.MENU, Musicxcst.id("speaker"),
                platform.menuType(SpeakerMenu::new));
    }
}
