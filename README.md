<div align="center">

# musicXCST

**Put your own music on Minecraft discs.**
Write a song and a picture onto a disc, play it in a jukebox, or carry it around in a speaker.

[![Modrinth](https://img.shields.io/modrinth/dt/musicxcst?logo=modrinth&label=Modrinth)](https://modrinth.com/mod/musicxcst)
[![CurseForge](https://cf.way2muchnoise.eu/full_1563663_downloads.svg)](https://www.curseforge.com/minecraft/mc-mods/musicxcst)
[![Source](https://img.shields.io/badge/GitHub-Source-181717?logo=github)](https://github.com/B1progame/musicXCST)
![Minecraft 26.3](https://img.shields.io/badge/Minecraft-26.3-3a7d44)
![Fabric and NeoForge](https://img.shields.io/badge/Loaders-Fabric%20%7C%20NeoForge-8c5a3c)

<img src="docs/gallery/1-room.png" alt="The CD Writer, the portable speaker and a jukebox in a small room" width="860">

</div>

## What it does

| | |
|---|---|
| **Write discs** | Drop in a song and a picture, press Print. Every disc has its own look. |
| **Draw them** | A web editor opens in your browser: 16 to 2048 px, patterns, text that curves round the disc. |
| **Play anywhere** | Jukebox, or the portable speaker that plays while carried, dropped or placed. |
| **Insert the discs** | The speaker has nine slots. Put discs in like in a chest, it plays them one after the other. |
| **Fast** | Songs start while they are still arriving, and a server does almost no work for them. |
| **Seamless** | Walk away and come back: the song has moved on, and starts at once. |

<table>
<tr>
<td width="50%"><img src="docs/gallery/2-write-discs.png" alt="The CD Writer"><br><sub>The CD Writer, drawn by hand.</sub></td>
<td width="50%"><img src="docs/gallery/3-web-editor.png" alt="The web editor"><br><sub>The web editor for disc art.</sub></td>
</tr>
<tr>
<td><img src="docs/gallery/4-speaker.png" alt="The portable speaker"><br><sub>The portable speaker.</sub></td>
<td><img src="docs/gallery/7-jukebox.png" alt="The jukebox player"><br><sub>The jukebox player, with equalizer.</sub></td>
</tr>
</table>

## Requirements

The server and every player need the mod. Players without it can still join, they just hear nothing.

| | Version |
|---|---|
| Minecraft | 26.3 |
| Fabric | Loader 0.20.1+, Fabric API, GeckoLib 5.5.7+ |
| NeoForge | 26.3.0.119+, GeckoLib 5.5.7+ |

## Getting started

1. Put a **CD Writer** down and a blank **Blueprint CD** into its slot.
2. Choose a song, or drop an audio file on the screen.
3. Optionally add a picture, or press **WEB** to draw the disc in your browser. A drawing you have not sent yet is still there next time.
4. Press **Write**, take the disc and put it in a jukebox.

To copy a disc, put the written disc in the writer without choosing a song, keep a blank one in your inventory and press **Copy** (**PRINT** in the drawn design).

A jukebox keeps its song running while nobody is near, so you come back to it further along. Sneak and use a jukebox to open its player: song, time, equalizer, volume and looping.

## The portable speaker

Craft it from a note block, planks and iron.

* **Right click** a placed speaker with an empty hand, or **sneak and right click** one in your hand, to open its window.
* The window has **nine disc slots**. Put discs in, take them out, or shift click them from your inventory. Click a lamp to choose a song, or use the previous, play and next buttons.
* **Volume** and **range** are set in the same window. Shift and right click a placed speaker picks it up, discs and all.
* A disc in your other hand and a right click puts it in the first free slot.

It plays while you carry it, while it lies on the floor and while it stands as a block.

## Soundbar and linked speakers

Craft a **soundbar** from a note block, planks and iron. It works like the speaker (nine disc slots), but it is made to stand on a shelf or under a screen. Any **empty portable speaker** within 16 blocks of a playing soundbar plays along from where it stands, exactly in step. Put speakers left and right of you and you hear the music in stereo around the room.

## TV and films

Craft a **TV** (iron, glass panes, redstone). Write any video file with the CD Writer and you get a film disc: put it in the TV and the picture shows on the screen, in step for everyone nearby, while the sound comes from the TV and from speakers around it. The picture is made small (480 x 270) on your own computer, so FFmpeg is needed. Server admins can switch films off with `/cstmusic admin films off`.

## Wrench

The **wrench** (iron and redstone) links devices. Right click the device that holds the disc, then right click every device that should play along, up to 64 blocks away. They play in step from where they stand. Sneak and right click cuts a link.

## Video block and big TV

The **video block** is a whole block that is a screen: it shows a picture of the film on its disc, and the film while it plays. The **big TV** is three blocks wide and two high (craft it from a TV and iron); click any block of it. A loud **subwoofer** makes the screen shake a little when you are close (switch it off in the settings).

## Subwoofer

Craft a **subwoofer** (planks, iron, note block) and put it within 16 blocks of a playing soundbar, TV or projector: it plays only the deep sounds, while empty speakers play the rest.

## Projector and black versions

The **portable projector** works like the TV, but shows the film as a big picture hanging in the air in front of it. The speaker, soundbar, TV and projector also come in **black**: put the normal one in the crafting grid with black dye (white dye changes it back).

## Music notes

Little notes rise from a speaker or jukebox while it plays, and more of them when the bass hits. Turn them off in the settings (Mod Menu on Fabric, Config on NeoForge).

## Settings

The popup that slides in when a song starts, its progress bar, the music notes and the look of the screens (hand drawn or modern) can all be changed in the mod's settings. The button on every screen switches the look at once.

## FFmpeg

OGG files work as they are. For MP3, WAV, FLAC, M4A, AAC, MP4, WEBM and AVI, and to give every song the same loudness, FFmpeg is needed **on the player's computer only**. The server never needs it. The mod uses the `ffmpeg` on your PATH; if there is none, the CD Writer offers to download it (checksum verified, stored in `config/musicxcst/ffmpeg/`). A different executable can be set as `ffmpegPath` in `config/musicxcst-client.json`.

The mod jar contains no FFmpeg binaries. See `THIRD_PARTY_NOTICES.md`.

## Commands

```text
/cstmusic help
/cstmusic list
/cstmusic info <song>
/cstmusic delete <song>
/cstmusic storage
/cstmusic download all
```

Operators:

```text
/cstmusic create <name> <color> <file.ogg>   (file from <world>/music-import)
/cstmusic admin list|storage|info|delete|play|reload
```

## Server settings

`config/musicxcst.json`: `maxFileSizeBytes`, `maxStoragePerPlayerBytes`, `maxTotalServerStorageBytes`, `maxMusicDurationEnabled`, `maxMusicDurationSeconds`, `maxMusicFilesPerPlayerEnabled`, `maxMusicFilesPerPlayer`, `playerLimitMode`, `playbackRadiusBlocks`, `transferBytesPerSecond`, `serverImportFolder`, `serverNormalizedAudioFolder`.

Songs are stored in `<world>/music-normalized/`, the list and the disc art in `<world>/data/musicxcst/`. Players cache what they heard in `config/musicxcst/cache/` (up to 1 GB).

Worlds from 0.1.x keep their songs, discs and jukebox settings. The old song list is backed up as `music-index.json.before-1.0`.

## Building

```text
./gradlew build
```

The jars are in `fabric/build/libs/` and `neoforge/build/libs/`.

## Credits

- Created by B1progame.
- Built for Fabric and NeoForge.
- Uses GeckoLib for animated block rendering.
- Uses FFmpeg as an optional external media executable.
- Plays through Minecraft's own sound engine.

## License

MusicXCST source code, artwork, models, sounds, and original project files are all rights reserved unless a file states otherwise. See `LICENSE`.

MusicXCST does not bundle FFmpeg executables in the public release jar. FFmpeg, when installed separately or through managed setup, is covered by its own upstream licenses. See `THIRD_PARTY_NOTICES.md` and `licenses/ffmpeg/`.
