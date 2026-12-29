package dev.yesplaymusic.probe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Timed lyric lines for the media session; mirrors assets/lyrics.js without translations. */
public final class LrcLines {
    public static final LrcLines EMPTY = new LrcLines(new long[0], new String[0]);

    private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET = Pattern.compile("(?im)^\\[offset:([+-]?\\d+)\\]");
    private static final Pattern METADATA = Pattern.compile("(?i)^(?:\\[(?:ti|ar|al|au|by|offset|re|ve|length|tool):[^\\]\\r\\n]*\\]\\s*)+");

    private final long[] times;
    private final String[] texts;

    private LrcLines(long[] times, String[] texts) {
        this.times = times;
        this.texts = texts;
    }

    public static LrcLines parse(String source) {
        if (source == null || source.isEmpty()) return EMPTY;
        String text = source.replace("\r", "");
        long offset = 0L;
        Matcher offsetMatch = OFFSET.matcher(text);
        if (offsetMatch.find()) {
            try { offset = Long.parseLong(offsetMatch.group(1).replace("+", "")); }
            catch (NumberFormatException ignored) { }
        }
        Map<Long, String> byTime = new TreeMap<>();
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher stamps = STAMP.matcher(line);
            List<Long> found = new ArrayList<>();
            while (stamps.find()) found.add(stampMs(stamps) + offset);
            if (found.isEmpty()) continue;
            String lyric = METADATA.matcher(stamps.replaceAll("").trim()).replaceFirst("").trim();
            if (lyric.isEmpty()) continue;
            for (long time : found) {
                long at = Math.max(0L, time);
                String existing = byTime.get(at);
                byTime.put(at, existing == null ? lyric : existing + " " + lyric);
            }
        }
        if (byTime.isEmpty()) return EMPTY;
        long[] times = new long[byTime.size()];
        String[] texts = new String[byTime.size()];
        int i = 0;
        for (Map.Entry<Long, String> entry : byTime.entrySet()) {
            times[i] = entry.getKey();
            texts[i++] = entry.getValue();
        }
        return new LrcLines(times, texts);
    }

    private static long stampMs(Matcher match) {
        String fraction = match.group(3) == null ? "0" : match.group(3);
        long millis = Long.parseLong(fraction);
        if (fraction.length() == 1) millis *= 100L;
        else if (fraction.length() == 2) millis *= 10L;
        return (Long.parseLong(match.group(1)) * 60L + Long.parseLong(match.group(2))) * 1000L + millis;
    }

    public boolean isEmpty() {
        return times.length == 0;
    }

    /** Index of the last line starting at or before the position, or -1 before the first line. */
    public int indexAt(long positionMs) {
        int hit = Arrays.binarySearch(times, positionMs);
        // For a miss the library returns -insertionPoint - 1. Select its predecessor.
        return hit >= 0 ? hit : -hit - 2;
    }

    public String text(int index) {
        return index >= 0 && index < texts.length ? texts[index] : null;
    }

    /** Start time of the line after the index, or -1 when it is the last line. */
    public long nextTime(int index) {
        return index + 1 < times.length ? times[index + 1] : -1L;
    }
}
