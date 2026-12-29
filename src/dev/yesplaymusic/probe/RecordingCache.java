package dev.yesplaymusic.probe;

import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 标题：跨曲库播放匹配缓存
 * 功能：保存已开播录音的目标 ID，再用曲库详情核验。
 * 作者：Codex
 * 创建日期：2026-12-29 14:48:05
 */
final class RecordingCache {
    static final int MAX_ENTRIES = 100;
    private static final String CACHE_KEY = "matches_" + Track.CURRENT_QQ_MATCH_VERSION;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Consumer<String> save;

    static RecordingCache open(SharedPreferences preferences) {
        Consumer<String> save = value -> preferences.edit().putString(CACHE_KEY, value).apply();
        try {
            return new RecordingCache(new JSONArray(preferences.getString(CACHE_KEY, "[]")), save);
        } catch (JSONException invalid) {
            Log.w("YPMPlayback", "recording-cache-invalid", invalid);
            return new RecordingCache(save);
        }
    }

    private RecordingCache(Consumer<String> save) {
        this.save = save;
    }

    RecordingCache(JSONArray saved, Consumer<String> save) throws JSONException {
        this(save);
        for (int i = Math.max(0, saved.length() - MAX_ENTRIES); i < saved.length(); i++) {
            JSONArray row = saved.getJSONArray(i);
            entries.put(row.getString(0), new Entry(row.getString(1), row.getString(2)));
        }
    }

    synchronized String find(Track track) {
        Entry entry = entries.get(track.id);
        return entry != null && entry.metadata.equals(metadata(track)) ? entry.destinationId : "";
    }

    synchronized void forget(Track track, String destinationId) {
        if (!destinationId.equals(find(track))) return;
        entries.remove(track.id);
        persist();
    }

    synchronized void remember(Track track, String destinationId) {
        String fingerprint = metadata(track);
        Entry existing = entries.get(track.id);
        if (existing != null && existing.destinationId.equals(destinationId)
                && existing.metadata.equals(fingerprint)) return;
        entries.remove(track.id);
        entries.put(track.id, new Entry(fingerprint, destinationId));
        if (entries.size() > MAX_ENTRIES) entries.remove(entries.keySet().iterator().next());
        persist();
    }

    private void persist() {
        JSONArray saved = new JSONArray();
        for (Map.Entry<String, Entry> row : entries.entrySet()) {
            Entry match = row.getValue();
            saved.put(new JSONArray().put(row.getKey()).put(match.metadata).put(match.destinationId));
        }
        save.accept(saved.toString());
    }

    private static String metadata(Track track) {
        JSONArray members = new JSONArray();
        for (ArtistAliases.Member member : track.artistMembers) {
            members.put(new JSONArray().put(member.name).put(new JSONArray(member.aliases)));
        }
        return new JSONArray().put(track.title).put(track.qqOriginalTitle).put(track.artist)
                .put(track.album).put(track.albumId).put(track.duration)
                .put(new JSONArray(track.artistAliases)).put(members).toString();
    }

    private static final class Entry {
        final String metadata;
        final String destinationId;

        Entry(String metadata, String destinationId) {
            this.metadata = metadata;
            this.destinationId = destinationId;
        }
    }
}
