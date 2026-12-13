# MusicXCST

[![Modrinth Downloads](https://img.shields.io/modrinth/dt/musicxcst?logo=modrinth&label=Modrinth%20Downloads)](https://modrinth.com/mod/musicxcst)
[![CurseForge Downloads](https://cf.way2muchnoise.eu/full_1563663_downloads.svg)](https://www.curseforge.com/minecraft/mc-mods/musicxcst)
[![GitHub Source](https://img.shields.io/badge/GitHub-Source-181717?logo=github)](https://github.com/B1progame/musicXCST)

MusicXCST adds writable music discs to Minecraft. Put your own audio on a Blueprint CD with the CD Writer, give the disc your own art, and play it in any jukebox. It works in singleplayer and on servers, on Fabric and NeoForge.

## Requirements

Server and every player need the mod. Players without it can still join, they just hear nothing.

| | Version |
|---|---|
| Minecraft | 26.3 |
| Fabric | Loader 0.20.1+, Fabric API, GeckoLib 5.5.7+ |
| NeoForge | 26.3.0.119+, GeckoLib 5.5.7+ |

## Using it

1. Put a CD Writer down and a blank Blueprint CD into its left slot.
2. Choose a song, or drop an audio file on the screen.
3. Optionally drop a picture on the screen, or open the web editor (the **WEB** button) to draw the disc in your browser (16 to 2048 px, any colour). Without a picture, the song's cover art is used. Choose how the disc looks: a 16 px vinyl, a 32 px vinyl, or a picture disc. Erased parts of a picture disc are see-through.
4. Press **Write**, take the disc and put it in a jukebox.

Sneak and use a jukebox to open its player: song, time, equalizer, volume and looping. When a song starts, a "now playing" popup slides in at the top right, like Minecraft's music popup. In the settings you can use a card that stays in the corner instead.

### Portable speaker

Craft it from a note block, planks and iron. Click a written disc onto it in your inventory (or hold the disc in the other hand and use it). It plays while you carry it, while it lies on the floor and while it stands as a block.

* Right click a placed speaker with an empty hand to take the disc out; sneak and right click to pick the speaker up.
* In the hand, right click switches it on and off, sneak and right click takes the disc out.

The screens use a hand drawn wooden design. The button above them switches to a modern one. The popup, its progress bar and the design can also be set from the mod list (NeoForge: Config; Fabric: Mod Menu).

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
