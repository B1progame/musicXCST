# Changelog

## 1.1.0

Minecraft `26.3`, Fabric and NeoForge. Every player and the server must update together.

### Changed

- The empty subwoofer window no longer has its text under the Bass slider.
- Less lag with many speakers behind walls, Loop button and sound finder numbers no longer cut off or on top of each other, album editor AI studio and photo previews tidied.
- Sound now finds its way through doors, windows and tunnels: it gets quieter and duller with the detour and seems to come from the opening.
- Speakers, soundbars and subwoofers swell and shake with the bass while they play, new settings screen, Range button label updates on the DJ table, the stand on top is only for the subwoofer, sound through floors and walls is a bit louder.
- Loop button on every device, real photos for album pages (AI studio), a film only shows on the screen that holds it, floating notes above blocks that play, clearer disc numbers in the album.
- Left and right clicks fixed in all screens, DJ dials turn in circles, effects and sound pads on the DJ table, only the portable speaker is picked up by sneaking, songs stay quiet after a reload in the paused game, new album book and album editor with AI studio.
- Walls and water muffle songs, distance is clearly heard, DJ knobs answer within a second, Cinema Projector with huge picture, more projector settings, background pictures for album pages (also drawn by an AI), subwoofer top and tower light fixed.
- Films convert faster (sound and picture side by side), lighter sound processing for many boxes, a new finish on every screen.
- The Sound Finder is a 3D radar.
- Low devices grow a tiny speaker up to whatever is stacked on them; the big TV is placed around the block you click; records in the album are drawn flat and round.
- Forty and more boxes can play together; a box joining a song no longer restarts the others.
- Breaking a device drops its discs; only the small speaker (and albums) keep what is inside.
- Bars to drag through songs and films, a bass strength slider on the subwoofer, DJ hot cues, beat repeat, kill switches and drag and drop onto the decks.
- Every album page can have its own colour and print; a new album editor with a guide.
- A placed subwoofer fills its block, so a speaker on top no longer floats above it.
- Songs keep their direction and come back at once with Sound Physics Perfected installed; a long song is joined without decoding it from the start.
- Album editor: copy one prompt for any AI and paste its answer to fill the whole book.
- Album pages can be written: one song and its story per double page, four papers, and a browser editor with optional AI help from your own model.
- Every screen playing the film shows it; speakers are louder in front; new Sound Finder shows where sound comes from; album book has a one-disc-per-page view; DJ knobs drag up and down; missing item names added.
- Devices and the big TV now face you when placed, in steps of 15 degrees.
- Right click with an album opens it as a book with turning pages; albums are upgraded at the smithing table without losing discs; five album advancements.
- New albums (copper 3, iron 9, gold 12, diamond 18, netherite 30 discs) that play in random order in every device and jukebox; paint their cover in the CD Writer.
- A linked speaker or turntable no longer takes the film picture away from the projector or TV.
- The CD Writer offers only resolutions and fps the film has; converting uses the graphics card if possible and uploading is faster.
- DJ table: drag the record to scratch, drag the bar, mouse wheel to skip, right click for a cue point.
- The song card no longer covers menus.
- Items look right in the main hand and off hand; the CD Writer and remote face the player.
- Films are never decoded bigger than the film itself (much less lag at high quality) and show from farther away.
- The soundbar on the big TV now uses the real soundbar model.
- Rewritten playback: songs go through Minecraft's own sound engine, so volume sliders, pausing and audio mods apply to them.
- Servers only tell players when something changes, and send files in the background with a speed limit.
- Songs are converted on the player's computer; the server needs no FFmpeg.
- Every new song is made equally loud (converting takes a fraction of a second longer).
- The server does much less work on the game thread: saving the song list and sending songs happen in the background.
- Commands are colourful, with clickable buttons and suggestions while you type.
- Songs are already running when you walk into hearing range: no more wait or restart.
- Redrawn lower part of the CD Writer screen. The colour picker is gone: a disc takes its colour from its picture.
- A jukebox or placed speaker keeps its song running in time while nobody is near.
- The CD Writer shows how much of a song has been uploaded.
- CD Writer and jukebox screens in the hand drawn design, with a modern design as a switch.
- New web editor: shapes, text, move and scale, mirror, zoom, pictures up to 2048 px.
- Three disc looks to choose from; erased parts of a picture disc are see-through.
- New CD Writer turntable: the record turns and the arm moves while a disc is in it.

### Added

- Jukebox player with song position and equalizer.
- Portable speaker: a playlist of up to nine discs, volume and range; plays while carried, on the floor or placed; sneak and right click picks it up.
- Soundbar: a wide speaker with nine disc slots. Empty speakers within 16 blocks play along from where they stand, in step, for real stereo sound around the room.
- TV: put a film disc in and the picture plays on the screen, in step for everyone, with sound from the TV and from speakers near it. Any video file (MP4, WEBM, MKV, MOV) written in the CD Writer becomes a film disc; the picture is made small (480 x 270). Server admins can switch films off with `/cstmusic admin films off` and set a size limit (`maxFilmSizeBytes`, default 200 MB).
- New picture window for the TV, big TV, video block and projector: a large preview, brightness, and the shape (fit, fill, stretch). The projector also has picture width (2 to 8 blocks), distance, height and mirror.
- The DJ table (two decks, mixer with crossfader, dials, presets) and the remote control are part of this one mod now; the separate add-on is retired. The remote has a new 3D model.
- Wrench shows a coloured box over devices (green chosen, blue linked, yellow can link, red cannot). CD Writer: film resolution up to 4K and 60 fps with time and size estimates. Films now keep showing pictures on slow computers. Achievement "Music Lover" for 2 hours of music.
- Redstone pulse on every beat from placed devices, Party button (watch party with a 10 second countdown), searchable song list in the CD Writer, and a song/time tooltip when you look at a playing device.
- New standing soundbar (one block high, leads speakers like the flat one). The small TV can no longer be crafted (placed ones still work). DJ table: echo dial, Drop button (build up, then release), fifth preset.
- The wrench has a 3D model now. Films can be uploaded and shown up to 1440p (360p, 480p, 720p, 1080p, 1440p in the settings; 15, 24 or 30 pictures a second). The settings apply to the next film you upload.
- Fixed: Minecraft's own background music now stops while one of our songs can be heard.
- Fixed: films on TVs no longer have a red wash (the picture was drawn with the red hurt-flash overlay).
- Fixed: the wrench now really connects devices (the speaker window used to open instead of the wrench getting the click); it also works on any part of the big TV.
- Only one player at a time can have a device window open; others see who is using it.
- Mixer engine for add-ons: eight knobs per device, a bass / treble / filter sound shaper that changes live for everyone who hears it, and a second deck that plays at the same time (volume = master x channel fader x crossfader). Used by the DJ Table.
- Add-on hook (`de.coulees.B1progame.musicxcst.api.Extensions`): other mods can add music devices that use the speaker block and window. Used by MusicXCST Extra.
- Wrench lights: with a wrench in the hand, lights run along every link, and the chosen device glows green.
- Wrench: right click a device to choose it, then right click the other devices (even 64 blocks away). They play along from where they stand, so one disc plays on all of them. Sneak and right click cuts a link. The device you choose must hold the disc; linked devices must be empty.
- Every device has its own window display: soundbar grille, subwoofer cone that pumps with the bass, and a picture screen for the TV, big TV, video block and projector. The window also shows how many devices play along.
- Video block: a whole block that is a screen. It shows a picture of the film on its disc, and the film itself while it plays.
- Big TV (3 x 2 blocks): craft it from a TV and iron. The picture is spread over six blocks; click any of them.
- Films can be up to four hours long (`maxFilmDurationSeconds`); songs keep their own limit.
- The CD Writer shows how far converting and uploading is, and about how long is left.
- Bass shake: a subwoofer at high volume makes the screen tremble a little when you stand near it (can be switched off in the settings).
- Subwoofer: a bass box. Put it near a playing soundbar, TV or projector and it plays only the deep sounds, so the room gets real bass. Also in black.
- Portable projector: the same as the TV, but the film hangs in the air in front of it, 4 blocks wide.
- Black versions of the speaker, soundbar, TV and projector: craft the normal one with black dye (white dye turns it back).
- Copying a disc onto a blank one in the CD Writer.
- Web editor: unfinished drawings are kept, ready-made patterns, text that curves round the disc.
- Now playing popup like Minecraft's music popup, or a card that stays in the corner; progress bar can be hidden.
- Settings in the mod list (NeoForge: Config, Fabric: Mod Menu).

### Removed

- The title screen FFmpeg banner, Design IDs, song previews.
- `/cstmusic upload`, `createupload`, `download auto`, `admin ffmpeg`, `admin repairindex`.

## 0.1.7

Release for Minecraft `26.1.2` on Fabric.

### Added

- Added high-resolution custom disc design support with new `MXC2` Design IDs for larger square canvases.
- Added editor feedback after successful import with a blocking success overlay, progress bar, and auto-close countdown.
- Added editor bootstrap loading so large custom designs reopen in the browser editor without hitting Windows URL length limits.
- Added drag-and-drop reference-image loading in the Reference tab of the web editor.
- Added colorful command help formatting so `/cstmusic help` and the admin help entries are easier to scan in chat without changing the command wording.

### Changed

- Custom disc data now stores design width, height, format version, and editor/import metadata instead of assuming every design is fixed `16x16`.
- CD Writer and custom item rendering now recognize larger design sizes, and the in-block preview can display normalized high-resolution designs.
- Final PNG export in the web editor now follows the actual exported design size instead of always forcing `16x16`.
- Blueprint CD renderer placement is now tunable per canvas size in code, making it easier to hand-adjust `16x16`, `32x32`, `64x64`, and `128x128` pixel scale/offset profiles.
- Styled more command output, warnings, and status updates through the shared chat feedback formatter, including upload start/finish messages and FFmpeg/admin status feedback.
- Upload actionbar progress now highlights the percentage and ETA with richer colors while keeping the existing wording.
- Added local fake-platform `runClient` helper scripts to `.gitignore`.

### Fixed

- Fixed imported and editor-created custom disc designs falling back to inconsistent rendering paths.
- Fixed the redesigned browser editor failing to reopen large designs because the full Design ID was being passed through the browser launch URL.
- Fixed oversized `MXC2` Design IDs crashing item sync/world save NBT serialization by avoiding unsafe large Design ID strings in item stack data.
- Fixed CD Writer status checks showing the wrong “place a Blueprint CD” message when the real blocker was the occupied output slot.
- Fixed the Reference tab lacking the same image drag-and-drop workflow available in the import/convert area.
- Command errors triggered from `/cstmusic` subcommands now route through MusicXCST's styled error output instead of falling back to plainer raw exception text.

## 0.1.6

Release for Minecraft `26.1.2` on Fabric.

### Added

- Server is now operable without FFmpeg installed. When FFmpeg is not available the server accepts and operates on OGG Vorbis files only: duration probing, previews, and playback use a pure-Java OGG container probe and simple file-copy previews.

### Changed

- FFmpeg is now optional. Server-side transcoding will only run when an FFmpeg executable is available and configured. If server-side transcoding is requested but FFmpeg is missing, uploads requiring conversion are rejected with a clear message instructing to convert on the client or install FFmpeg.

### Fixed

- Added a robust OGG-only duration probe fallback to determine track duration when FFmpeg is absent.


## 0.1.5

Release for Minecraft `26.1.2` on Fabric.

### Fixed

- Fixed managed FFmpeg download using outdated SHA-256: The managed downloader was downloading the latest FFmpeg release but verifying it against a hardcoded old SHA value, causing verification failures. Now dynamically fetches the newest BtbN/FFmpeg-Builds release and verifies the archive using the checksum from that exact same release.
- Fixed managed FFmpeg detection after installation: Installed FFmpeg was extracted to a `bin/` subdirectory containing ffmpeg.exe and all required runtime DLLs (avcodec, swscale, etc.), but the detection logic was looking for ffmpeg.exe in the root directory. This caused the CD Writer to always show the FFmpeg setup screen even after successful installation. Now correctly detects managed FFmpeg in the `bin/` subdirectory.

### Changed

- Improved managed FFmpeg installer: Extracts complete `bin/` directory with all runtime dependencies instead of just the executable, ensuring FFmpeg runs without missing DLL errors.
- Managed FFmpeg now queries GitHub API for latest verified release instead of using a hardcoded moving URL.
- Enhanced connection handling with timeouts and proper resource cleanup.
- SHA-256 verification remains mandatory and is now tied to the actual downloaded release, not a stale hardcoded value.

## 0.1.4

Release for Minecraft `26.1.2` on Fabric.

### Changed

- `/cstmusic storage` now shows whether the per-player music file limit is enabled, the active file count, and the configured limit mode.
- Per-player music file limits now count active tracks only, so missing, invalid, or deleted entries no longer block new uploads.
- `/cstmusic list` now shows only currently available music.
- Player music commands now use uploaded file names where possible instead of forcing players to copy music IDs.
- Command output is now color-coded for easier reading.
- CD Writer uploads now keep the original imported file name for uploaded music suggestions.

### Fixed

- Fixed `/cstmusic info` and `/cstmusic delete` without a music ID showing Minecraft's raw incomplete-command error instead of useful usage and the player's music list.
- Fixed the CD Writer so previously uploaded music can be selected from suggestions and written again without re-uploading it.
- Fixed uploaded music suggestions to show up to 6 matching files.
- Fixed deleting music so it removes the stored playback files and the reusable uploaded file.
- Fixed delete messages and suggestions so they show uploaded names instead of player UUID folders or raw IDs.
- Fixed deleting duplicate uploaded names by selecting the newest matching active entry instead of failing.
- Fixed uploaded-disc creation creating an extra duplicate file in the `created` folder.
- Fixed invalid Blueprint CDs rendering with extra custom color or texture overlays.

## 0.1.3

Release for Minecraft `26.1.2` on Fabric.

### Added

- Added a server-backed FFmpeg setup request for the dedicated setup GUI, so the GUI download uses the same managed FFmpeg install logic as the admin command.
- Added FFmpeg setup GUI progress details including download percentage, received size, speed, ETA, and the current install step.
- Added per-jukebox volume control support for normal Minecraft music discs as well as MusicXCST Blueprint CDs.
- Added loop support for normal Minecraft music discs through the MusicXCST jukebox controls.

### Changed

- The FFmpeg setup GUI now keeps server download status across screen reopenings instead of tying the task to the temporary screen.
- The title-screen FFmpeg setup notice now remains available until the player explicitly acknowledges a setup option, even if system FFmpeg exists locally.
- The advanced disc texture editor now opens from Minecraft through a local `127.0.0.1` editor page instead of a `file://` page, making the browser-to-Minecraft import callback more reliable.

### Fixed

- Fixed the dedicated FFmpeg setup GUI downloading/configuring FFmpeg only on the client instead of configuring the server.
- Fixed managed FFmpeg setup progress/result messages being unavailable to the GUI.
- Fixed normal Minecraft discs being blocked from the MusicXCST jukebox controls.
- Fixed normal Minecraft disc volume changes not applying through the MusicXCST jukebox slider.
- Fixed MusicXCST jukebox loop and volume settings not being saved across server reloads.
- Fixed the CD Writer texture preview not loading the stored design from an inserted written Blueprint CD.
- Removed a noisy Blueprint CD renderer bounds log line from normal runtime output.
- Removed the crashing sound interface mixin and replaced it with a sound-engine volume hook.

## 0.1.2

Release for Minecraft `26.1.2` on Fabric.

- Removed bundled FFmpeg executables from the mod jar.
- Added explicit FFmpeg setup options: system, path, managed download, or OGG-only mode.
- Added a title-screen FFmpeg setup notice and server admin FFmpeg commands.
- Added release jar checks to prevent native executable binaries from being packaged.
- Fixed FFmpeg setup prompts so valid system/path configs stop asking.

## 0.1.1

Release for Minecraft `26.1.2` on Fabric.

- Added the advanced custom disc texture editor workflow.
- Fixed custom disc designs so they render correctly on written Blueprint CDs.

## 0.1.0

Initial public development release for Minecraft `26.1.2` on Fabric.

- Writable Blueprint CDs.
- CD Writer block and GUI.
- Local client upload/conversion workflow.
- Custom disc names, colors, and 16x16 design data.
- Jukebox playback through MusicXCST's custom audio engine.
- Server music index with ownership metadata.
- Normalized OGG Vorbis storage.
- Client audio cache with SHA-256 validation.
- Admin commands for importing, inspecting, deleting, playing, reloading, and repairing entries.
- Configurable upload, storage, duration, and per-player file limits.
- Optional system/path FFmpeg support.
