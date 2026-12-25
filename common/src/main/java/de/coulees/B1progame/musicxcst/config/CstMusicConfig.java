package de.coulees.B1progame.musicxcst.config;

/** {@code config/musicxcst.json}. Keys keep their old names; keys that no longer exist are ignored. */
public final class CstMusicConfig {
    public long maxFileSizeBytes = 25L * 1024L * 1024L;
    public long maxStoragePerPlayerBytes = 250L * 1024L * 1024L;
    public long maxTotalServerStorageBytes = 2L * 1024L * 1024L * 1024L;
    public String serverImportFolder = "music-import";
    public String serverNormalizedAudioFolder = "music-normalized";
    public boolean maxMusicDurationEnabled = true;
    public int maxMusicDurationSeconds = 600;
    public boolean maxMusicFilesPerPlayerEnabled = false;
    public int maxMusicFilesPerPlayer = 10;
    /** confirm_delete_oldest, auto_delete_oldest or block_new_upload */
    public String playerLimitMode = "confirm_delete_oldest";
    public int playbackRadiusBlocks = 96;
    /** Download speed to each player. */
    /** Films (picture and sound) on TVs. An admin can switch them off with /cstmusic admin films off. */
    public boolean filmsEnabled = true;
    /** Longest film, in seconds (songs have their own limit). */
    public int maxFilmDurationSeconds = 4 * 3600;
    public long maxFilmSizeBytes = 200L * 1024L * 1024L;
    public int transferBytesPerSecond = 4 * 1024 * 1024;
}
