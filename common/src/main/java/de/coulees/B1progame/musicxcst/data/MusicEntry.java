package de.coulees.B1progame.musicxcst.data;

public final class MusicEntry {
    public String musicId;
    public String displayName;
    public String originalFileName;
    public String safeRelativePath;
    public String ownerUuid;
    public String ownerName;
    public long createdAtEpochMillis;
    public long fileSizeBytes;
    public String sha256;
    public String normalizedRelativePath;
    public long normalizedSizeBytes;
    public String normalizedSha256;
    public long durationMillis;
    public String previewRelativePath;
    public long previewSizeBytes;
    public String previewSha256;
    public String artHash;
    /** Hash of the small video of a film disc, or null. */
    public String videoHash;
    public String normalizedFormat;
    public int normalizedSampleRate;
    public String normalizedBitrate;
    public String status;
    public String hexColor;
    public String designId;
    public int schemaVersion;
}
