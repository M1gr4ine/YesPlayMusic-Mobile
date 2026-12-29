package dev.yesplaymusic.probe;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.atomic.AtomicReference;

/**
 * 标题：跨曲库播放缓存验证
 * 功能：核对已开播映射的恢复、失效和版本检查。
 * 作者：Codex
 * 创建日期：2026-12-29 14:48:05
 */
final class RecordingCacheTest {
    static void run() throws Exception {
        savedMappings();
        verifyNeteaseRecordingDetail();
    }

    private static void savedMappings() throws Exception {
        AtomicReference<String> saved = new AtomicReference<>();
        RecordingCache cache = new RecordingCache(new JSONArray(), saved::set);
        Track netease = track("700", "Canvas");
        Track qq = track("qq:AbCd", "Canvas");
        cache.remember(netease, "AbCd");
        cache.remember(qq, "700");
        cache = new RecordingCache(new JSONArray(saved.get()), saved::set);
        Check.that("AbCd".equals(cache.find(netease)), "NetEase song keeps a QQ hint after reopening");
        Check.that("700".equals(cache.find(qq)), "QQ song keeps a NetEase hint after reopening");
        Check.that(cache.find(track("700", "Canvas (Live)")).isEmpty(),
                "a changed version under the same catalog ID requires a new search");
        Check.that(!saved.get().contains("https://"), "stream URLs are never persisted in the recording cache");

        cache.remember(qq, "701");
        cache.forget(qq, "700");
        Check.that("701".equals(cache.find(qq)), "an invalidated old match cannot erase its replacement");
        cache.forget(qq, "701");
        cache = new RecordingCache(new JSONArray(saved.get()), saved::set);
        Check.that(cache.find(qq).isEmpty(), "an invalidated recording hint stays removed after reopening");

        for (int id = 1; id <= RecordingCache.MAX_ENTRIES; id++) {
            cache.remember(track(String.valueOf(id), "Canvas"), "EfGh");
        }
        Check.that(cache.find(netease).isEmpty(), "old hints are evicted when the cache reaches the limit");
        Check.that("EfGh".equals(cache.find(track(String.valueOf(RecordingCache.MAX_ENTRIES), "Canvas"))),
                "new mappings remain usable at the cache limit");
    }

    private static boolean matches(Track track, String id, JSONObject response) throws Exception {
        return MusicApi.matchesNeteaseDetail(track, id, MusicApi.neteaseDetail(id, response),
                (key, song) -> { throw new AssertionError("unexpected album lookup"); });
    }

    private static void verifyNeteaseRecordingDetail() throws Exception {
        Track qq = track("qq:AbCd", "Canvas");
        JSONObject song = new JSONObject()
                .put("id", 700).put("name", "Canvas")
                .put("album", new JSONObject().put("name", "Sketches"))
                .put("artists", new JSONArray().put(new JSONObject().put("name", "Aster")))
                .put("duration", 220_000);
        JSONObject response = new JSONObject().put("code", 200).put("songs", new JSONArray().put(song));
        Check.that(matches(qq, "700", response),
                "the same recording is accepted from real song detail fields");
        Check.that(!matches(qq, "701", response),
                "a different song ID cannot validate the cached mapping");
        song.put("name", "Canvas (Live)");
        Check.that(!matches(qq, "700", response),
                "a live recording returned for the cached ID contradicts a studio request");

        try {
            MusicApi.neteaseDetail("700", new JSONObject().put("code", 401));
            throw new AssertionError("expired login must remain visible");
        } catch (MusicApi.ResolveException expired) {
            Check.that("netease_auth_expired".equals(expired.code),
                    "expired login does not masquerade as a recording mismatch");
        }
    }

    private static Track track(String id, String title) throws Exception {
        return Track.fromJson(new JSONObject().put("id", id).put("title", title)
                .put("artist", "Aster").put("album", "Sketches").put("duration", 220_000)
                .put("url", "https://example.invalid/audio.mp3"));
    }
}
