package dev.yesplaymusic.probe;

import java.util.Locale;

/**
 * 标题：可播音源的音质
 * 功能：按实际授权的编码和码率比较音质，码率为零表示平台未提供可比较的值。
 * 作者：Codex
 * 创建日期：2026-12-29 10:51:24
 */
final class StreamQuality {
    private final String codec;
    private final long kbps;

    StreamQuality(String type, long bitrate) {
        String normalized = type.trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "flac":
            case "mp3":
            case "aac":
                codec = normalized;
                break;
            default:
                codec = "";
                break;
        }
        kbps = bitrate > 0L ? Math.round(bitrate / 1000.0) : 0L;
    }

    boolean isMp3() {
        return "mp3".equals(codec);
    }

    boolean isLossless() {
        return "flac".equals(codec);
    }

    boolean isBetterThan(StreamQuality other) {
        if (codec.isEmpty() || other.codec.isEmpty()) return false;
        if (isLossless()) return !other.isLossless();
        // Compare lossy bitrates only within a codec. FLAC bitrate depends on the recording.
        return codec.equals(other.codec) && other.kbps > 0L && kbps > other.kbps;
    }

    String label() {
        if (codec.isEmpty()) return "";
        String format = codec.toUpperCase(Locale.ROOT);
        if (kbps == 0L || isLossless()) return format;
        return kbps + " kbps " + format;
    }
}
