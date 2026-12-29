package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** NetEase response handling and catalog identity checks for account operations. */
final class MusicApiTest {
    private MusicApiTest() {}

    static void run() throws Exception {
        testExtractPlayableItemMatchesExactId();
        testExtractPlayableItemRejectsCrossTalk();
        testExtractPlayableItemClassifiesCodesAndTrials();
        testApplySetCookiesRotationAndDeletion();
        testReverseCatalogMatch();
        testRequestedVersionPlayback();
        testReleaseIdentity();
        testTranslatedCatalogMatch();
        testStreamHosts();
    }

    private static void testExtractPlayableItemMatchesExactId() throws Exception {
        JSONObject response = new JSONObject()
                .put("code", 200)
                .put("data", new JSONArray()
                        .put(new JSONObject().put("id", 7).put("code", 200)
                                .put("url", "http://m8.music.126.net/wrong.mp3").put("time", 200000))
                        .put(new JSONObject().put("id", 409736441).put("code", 200)
                                .put("url", "http://m8.music.126.net/fml.mp3").put("time", 236120).put("br", 320000).put("type", "mp3")));
        JSONObject item = MusicApi.extractPlayableItem(response, "409736441");
        that("409736441".equals(item.getString("id")), "selects the matching track id even when second");
        that("https://m8.music.126.net/fml.mp3".equals(item.getString("url")), "normalizes to https");
        that(!item.getBoolean("trial"), "full stream is not marked trial");
        that(item.getLong("br") == 320_000L && "mp3".equals(item.getString("type")),
                "the granted NetEase bitrate and codec reach the source comparison");
    }

    private static void testExtractPlayableItemRejectsCrossTalk() throws Exception {
        JSONObject response = new JSONObject()
                .put("code", 200)
                .put("data", new JSONArray()
                        .put(new JSONObject().put("id", 7).put("code", 200)
                                .put("url", "https://m8.music.126.net/wrong.mp3").put("time", 200000)));
        expectResolveCode(response, "42", "netease_id_mismatch", "rejects mismatched id in data[0]");
    }

    private static void testExtractPlayableItemClassifiesCodesAndTrials() throws Exception {
        expectResolveCode(new JSONObject().put("code", 301), "42", "netease_auth_expired", "301 means auth expired");
        expectResolveCode(new JSONObject().put("code", -462), "42", "netease_rate_limited", "-462 means rate limited");

        JSONObject trial = new JSONObject().put("code", 200).put("data", new JSONArray()
                .put(new JSONObject().put("id", 42).put("code", 200)
                        .put("url", "https://m8.music.126.net/preview.mp3")
                        .put("freeTrialInfo", new JSONObject().put("start", 30).put("end", 60))));
        expectResolveCode(trial, "42", "trial_unavailable", "freeTrialInfo is rejected");

        JSONObject emptyUrl = new JSONObject().put("code", 200).put("data", new JSONArray()
                .put(new JSONObject().put("id", 42).put("code", -110).put("url", JSONObject.NULL)));
        expectResolveCode(emptyUrl, "42", "netease_rights_unavailable", "null url reports rights unavailable");

        JSONObject untrustedHost = new JSONObject().put("code", 200).put("data", new JSONArray()
                .put(new JSONObject().put("id", 42).put("code", 200).put("url", "https://evil.example/song.mp3")));
        expectResolveCode(untrustedHost, "42", "stream_unavailable", "untrusted host is rejected");
    }

    private static void expectResolveCode(JSONObject response, String id, String expectedCode, String message)
            throws Exception {
        try {
            MusicApi.extractPlayableItem(response, id);
            that(false, message + " (expected " + expectedCode + ")");
        } catch (MusicApi.ResolveException error) {
            that(expectedCode.equals(error.code), message + " (got " + error.code + ")");
        }
    }

    private static void testApplySetCookiesRotationAndDeletion() {
        LinkedHashMap<String, String> cookies = new LinkedHashMap<>();
        cookies.put("MUSIC_U", "old_token");
        cookies.put("__csrf", "csrf1");
        long now = 1_800_000_000_000L;

        boolean changed = MusicApi.applySetCookies(cookies,
                Collections.singletonList("MUSIC_U=new_token; Path=/; HttpOnly"), now);
        that(changed && "new_token".equals(cookies.get("MUSIC_U")), "rotates MUSIC_U and marks change");

        boolean deletedByMaxAge = MusicApi.applySetCookies(cookies,
                Collections.singletonList("MUSIC_U=stale_val; Max-Age=0; Path=/"), now);
        that(deletedByMaxAge && !cookies.containsKey("MUSIC_U"), "Max-Age=0 deletes cookie even with non-empty value");

        cookies.put("MUSIC_U", "temp");
        boolean deletedByExpires = MusicApi.applySetCookies(cookies,
                Collections.singletonList("MUSIC_U=temp; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"), now);
        that(deletedByExpires && !cookies.containsKey("MUSIC_U"), "past Expires deletes cookie");

        boolean keptFuture = MusicApi.applySetCookies(cookies,
                Collections.singletonList("MUSIC_U=fresh; Max-Age=3600; Path=/"), now);
        that(keptFuture && "fresh".equals(cookies.get("MUSIC_U")), "positive Max-Age keeps cookie");
    }

    private static void testReverseCatalogMatch() throws Exception {
        JSONObject kanye = new JSONObject().put("id", 37520).put("name", "Kanye West");
        JSONObject rihanna = new JSONObject().put("id", 72724).put("name", "Rihanna");
        JSONObject album = new JSONObject().put("id", 34565008).put("name", "The Life Of Pablo");
        JSONObject famousNoAlias = new JSONObject().put("id", 409736434).put("name", "Famous").put("dt", 196040)
                .put("al", album).put("ar", new JSONArray().put(kanye));

        // A renamed lead requires cross-catalog alias evidence for an account mapping.
        JSONObject soloQq = new JSONObject().put("title", "Famous (Explicit)").put("artist", "Ye (侃爷)")
                .put("duration", 196000);
        JSONObject unmatched = MusicApi.matchTrack(soloQq, query -> new JSONArray().put(famousNoAlias));
        that(!unmatched.getBoolean("matched") && !unmatched.has("id"),
                "reverse match returns no account ID without a verified lead artist");

        // When NetEase search result carries alias "ye", fallback keyword matches cleanly.
        JSONObject kanyeWithAlias = new JSONObject(kanye.toString()).put("alias", new JSONArray().put("ye"));
        JSONObject famous = new JSONObject().put("id", 409736434).put("name", "Famous").put("dt", 196040)
                .put("al", album).put("ar", new JSONArray().put(kanyeWithAlias).put(rihanna));
        JSONObject preview = new JSONObject(famous.toString()).put("id", 989).put("dt", 30000);
        JSONObject live = new JSONObject(famous.toString()).put("id", 988).put("name", "Famous (Live)");
        List<String> queries = new ArrayList<>();
        JSONObject matched = MusicApi.matchTrack(soloQq, query -> {
            queries.add(query);
            return "Famous - Ye".equals(query) ? new JSONArray().put(preview).put(live).put(famous) : new JSONArray();
        });
        that(queries.equals(Arrays.asList("Famous (Explicit) - Ye (侃爷)", "Famous - Ye")),
                "reverse match tries UNM keyword then cleaned fallback keyword");
        that(matched.getBoolean("matched") && "409736434".equals(matched.getString("id"))
                        && "Kanye West / Rihanna".equals(matched.getString("artist")),
                "skips 30s preview and live version and returns matched NetEase track");

        JSONObject collabQq = new JSONObject().put("title", "Famous").put("artist", "Ye (侃爷) / Rihanna")
                .put("album", "The Life Of Pablo").put("duration", 196000);
        JSONObject sharedGuestOnly = new JSONObject(famous.toString()).put("id", 408440464)
                .put("ar", new JSONArray().put(kanye).put(rihanna));
        JSONObject wrongLead = MusicApi.matchTrack(collabQq, query -> new JSONArray().put(sharedGuestOnly));
        that(!wrongLead.getBoolean("matched") && !wrongLead.has("id"),
                "same title, album, duration and guest cannot establish a NetEase account ID without the lead");

        JSONObject unknownDuration = new JSONObject().put("id", 408440465).put("name", "Famous").put("dt", 0)
                .put("al", album).put("ar", new JSONArray().put(kanyeWithAlias).put(rihanna));
        List<String> collabQueries = new ArrayList<>();
        JSONObject fallbackDuration = MusicApi.matchTrack(collabQq, query -> {
            collabQueries.add(query);
            return new JSONArray().put(sharedGuestOnly).put(preview).put(unknownDuration);
        });
        that(collabQueries.equals(Collections.singletonList("Famous - Ye (侃爷) / Rihanna")),
                "matching on primary query avoids fallback search");
        that(fallbackDuration.getBoolean("matched") && "408440465".equals(fallbackDuration.getString("id")),
                "a verified lead with unknown duration beats a known-duration track with the wrong lead");

        JSONObject requestedMix = new JSONObject(collabQq.toString()).put("title", "Famous (Nova Remix)");
        JSONObject anotherMix = new JSONObject(famous.toString()).put("id", 501).put("name", "Famous (Other Remix)");
        JSONObject sameMix = new JSONObject(famous.toString()).put("id", 502).put("name", "Famous (Nova REMIX)");
        JSONArray mixes = new JSONArray().put(famous).put(anotherMix);
        that(!MusicApi.matchTrack(requestedMix, query -> mixes).getBoolean("matched"),
                "reverse matching cannot replace a requested remix with the original or an unrelated mix");
        mixes.put(sameMix);
        that("502".equals(MusicApi.matchTrack(requestedMix, query -> mixes).getString("id")),
                "reverse matching selects the requested remix even when the studio track comes first");

        // Empty artist never matches in reverse direction.
        JSONObject missingArtist = new JSONObject().put("title", "Famous").put("artist", "").put("duration", 196000);
        that(!MusicApi.matchTrack(missingArtist, query -> new JSONArray().put(famous)).getBoolean("matched"),
                "missing artist returns matched:false for reverse match");

        // Reverse match forwards album so same-album NetEase recording beats compilation and supports language tags.
        JSONObject eason = new JSONObject().put("id", 2116).put("name", "陈奕迅");
        JSONObject pianoTrack = new JSONObject().put("id", 9001).put("name", "K歌之王").put("dt", 221000)
                .put("al", new JSONObject().put("id", 1).put("name", "英皇钢琴热恋系列 陈奕迅"))
                .put("ar", new JSONArray().put(eason));
        JSONObject originalTrack = new JSONObject().put("id", 67467).put("name", "K歌之王").put("dt", 222400)
                .put("al", new JSONObject().put("id", 2).put("name", "打得火热"))
                .put("ar", new JSONArray().put(eason));
        JSONObject qqKSong = new JSONObject().put("title", "K歌之王 (粤语)").put("artist", "陈奕迅")
                .put("album", "打得火热").put("duration", 222000);
        JSONObject reverseAlbum = MusicApi.matchTrack(qqKSong,
                query -> new JSONArray().put(pianoTrack).put(originalTrack));
        that(reverseAlbum.getBoolean("matched") && "67467".equals(reverseAlbum.getString("id")),
                "reverse match prefers same-album NetEase original over earlier compilation");
    }

    private static MusicApi.PlaybackMatch searchPlayback(Track track, String excludedId, MusicApi.SongSearch search)
            throws Exception {
        return MusicApi.matchNeteaseId(track, excludedId, (query, limit) -> search.search(query),
                (id, song) -> { throw new AssertionError("unexpected album lookup"); });
    }

    private static void testReleaseIdentity() throws Exception {
        JSONObject source = new JSONObject().put("id", "qq:demo").put("title", "星光 (Live)")
                .put("artist", "Artist").put("album", "Orbit Concert").put("duration", 210000);
        Track track = Track.fromJson(source);
        JSONObject candidate = new JSONObject().put("id", 782).put("name", "星光(Live)").put("dt", 210345)
                .put("ar", new JSONArray().put(new JSONObject().put("name", "Artist")))
                .put("al", new JSONObject().put("name", "星轨演唱会"));
        JSONArray hits = new JSONArray().put(candidate);
        JSONObject detail = new JSONObject().put("id", 782).put("name", "星光(Live)").put("no", 6)
                .put("duration", 210345).put("artists", candidate.getJSONArray("ar"))
                .put("album", new JSONObject().put("name", "星轨演唱会").put("publishTime", 1278000000000L));
        JSONObject qq = new JSONObject().put("mid", "demo").put("title", track.title).put("version", 3)
                .put("singer", candidate.getJSONArray("ar")).put("interval", 210).put("index_album", 6)
                .put("album", new JSONObject().put("name", track.album).put("time_public", "2010-07-02"));
        MusicApi.ReleaseCheck check = (id, song) -> QQSource.confirmRelease(id, song, detail, track, qq) != null;
        MusicApi.PlaybackMatch match = MusicApi.matchNeteaseId(track, "", (q, n) -> hits, check);
        that(match != null && match.verified && "782".equals(match.id)
                        && MusicApi.matchesNeteaseDetail(track, match.id, detail, check),
                "reverse playback and cache agree when the catalog release is confirmed");
        qq.put("index_album", 7);
        that(!MusicApi.matchesNeteaseDetail(track, match.id, detail, check)
                        && MusicApi.matchNeteaseId(track, "", (q, n) -> hits, check) == null,
                "a change in track number invalidates both the cached and searched identity");
        that(!MusicApi.matchTrack(source, q -> hits).getBoolean("matched"),
                "playback evidence does not change the catalog identity used for favorites");
    }

    private static void testRequestedVersionPlayback() throws Exception {
        String title = "画布 (R&B唱腔版)";
        JSONObject requested = new JSONObject().put("id", "qq:CanvasRB").put("title", title)
                .put("artist", "微光").put("duration", 217_999);
        Track version = Track.fromJson(requested);
        JSONObject recording = new JSONObject().put("id", 212).put("name", title).put("dt", 217_000)
                .put("ar", new JSONArray().put(new JSONObject().put("name", "纸飞机")))
                .put("al", new JSONObject().put("name", "翻唱集"));
        JSONObject original = new JSONObject(recording.toString()).put("id", 213).put("name", "画布");
        List<String> queries = new ArrayList<>();
        MusicApi.PlaybackMatch match = searchPlayback(version, "", query -> {
            queries.add(query);
            return new JSONArray().put(original).put(recording);
        });
        that(match != null && "212".equals(match.id) && !match.verified,
                "an explicitly selected version can play with unique title and close length despite different credits");
        that(queries.equals(Arrays.asList(title + " - 微光", title)),
                "the full version title is searched once and repeated catalog IDs count once");
        that(!MusicApi.matchTrack(requested, query -> new JSONArray().put(recording)).getBoolean("matched"),
                "the same weaker evidence cannot authorize a favorite or playlist mapping");

        JSONObject copy = new JSONObject(recording.toString()).put("id", 214);
        that(searchPlayback(version, "",
                query -> new JSONArray().put(title.equals(query) ? copy : recording)) == null,
                "different recordings from separate searches keep the named version ambiguous");
        JSONArray crowded = new JSONArray().put(recording);
        for (int id = 216; id < 220; id++) crowded.put(new JSONObject(original.toString()).put("id", id));
        crowded.put(copy);
        that(searchPlayback(version, "", query -> title.equals(query) ? crowded : new JSONArray()) == null,
                "another same-length named version at result six prevents an ambiguous playback match");
        JSONObject longer = new JSONObject(recording.toString()).put("dt", 219_000);
        that(searchPlayback(version, "", query -> new JSONArray().put(longer)) == null,
                "weak evidence stops at one second of duration difference");

        JSONObject confirmed = new JSONObject(recording.toString()).put("id", 215)
                .put("ar", new JSONArray().put(new JSONObject().put("name", "微光")));
        confirmed.remove("al");
        queries.clear();
        MusicApi.PlaybackMatch strict = searchPlayback(version, "", query -> {
            queries.add(query);
            return new JSONArray().put(recording).put(confirmed);
        });
        that(strict != null && "215".equals(strict.id) && strict.verified && queries.size() == 1,
                "a verified recording takes precedence without a second search");
        that(searchPlayback(version, "215", query -> new JSONArray().put(confirmed).put(recording)) == null,
                "after a verified candidate fails, its replacement must meet the same standard");

        Track plain = Track.fromJson(requested.put("title", "画布"));
        queries.clear();
        that(searchPlayback(plain, "", query -> {
            queries.add(query);
            return new JSONArray().put(original);
        }) == null && queries.equals(Collections.singletonList("画布 - 微光")),
                "a plain title never uses the weaker matching path");
    }

    private static void testTranslatedCatalogMatch() throws Exception {
        String band = "ずっと真夜中でいいのに。";
        JSONObject qq = new JSONObject().put("title", "綺羅キラー (Kira Killer)")
                .put("qqOriginalTitle", "綺羅キラー")
                .put("artist", band + " / Mori Calliope").put("album", "綺羅キラー").put("duration", 253000);
        JSONObject song = new JSONObject().put("id", 101).put("name", "綺羅キラー (feat. Mori Calliope)")
                .put("ar", new JSONArray().put(new JSONObject().put("name", band))
                        .put(new JSONObject().put("name", "森カリオペ")))
                .put("al", new JSONObject().put("name", "綺羅キラー")).put("dt", 253400);
        JSONObject wrongLead = new JSONObject(song.toString()).put("id", 102).put("ar", new JSONArray()
                .put(new JSONObject().put("name", "Other")).put(new JSONObject().put("name", "Mori Calliope")));
        that(!MusicApi.matchTrack(qq, q -> new JSONArray().put(wrongLead)).getBoolean("matched"),
                "a shared guest alone cannot validate a translated title for favorites");
        JSONObject noEvidence = new JSONObject(qq.toString());
        noEvidence.remove("qqOriginalTitle");
        that(!MusicApi.matchTrack(noEvidence, q -> new JSONArray().put(song)).getBoolean("matched"),
                "an unverified subtitle alone cannot authorize a favorite mapping");
        JSONObject differentAlbum = new JSONObject(qq.toString()).put("album", "綺羅キラー (豪华专辑)");
        that(!MusicApi.matchTrack(differentAlbum, q -> new JSONArray().put(song)).getBoolean("matched"),
                "reverse translated-title match requires the same album");
        Track queued = Track.fromJson(qq.put("id", "qq:single")).withVerifiedQqMid("single", "audio");
        String stored = RecentPlaybackStore.fromTrack(queued, 100L).toJsonString();
        JSONObject recent = RecentPlaybackStore.decode("[" + stored + "]").get(0).toJson();
        JSONObject result = MusicApi.matchTrack(recent, q -> ("綺羅キラー - " + band).equals(q)
                ? new JSONArray().put(wrongLead).put(song) : new JSONArray());
        that(result.getBoolean("matched") && "101".equals(result.getString("id")),
                "reverse lookup removes the translation from the query and validates the lead artist");
    }

    private static void testStreamHosts() {
        that("https://ws.stream.qqmusic.qq.com/a.mp3".equals(
                StreamHosts.normalizeStreamUrl("http://ws.stream.qqmusic.qq.com/a.mp3", "qq")),
                "qqmusic stream host allowed and upgraded to https");
        that("https://aqqmusic.tc.qq.com/b.m4a".equals(
                StreamHosts.normalizeStreamUrl("https://aqqmusic.tc.qq.com/b.m4a", "qq")),
                "tc.qq.com stream host allowed");
        that(StreamHosts.normalizeStreamUrl("https://www.qq.com/not-audio", "qq").isEmpty(),
                "generic qq.com host is not allowed as audio stream");
        that(StreamHosts.normalizeStreamUrl("https://evil.example/a.mp3", "netease").isEmpty(),
                "unrelated host rejected for netease");
        that("https://m701.music.126.net/x.mp3".equals(
                StreamHosts.normalizeStreamUrl("http://m701.music.126.net/x.mp3", "netease")),
                "music.126.net allowed for netease");
    }
}
