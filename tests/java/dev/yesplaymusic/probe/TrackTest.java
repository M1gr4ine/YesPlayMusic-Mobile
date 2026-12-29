package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;

import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

/** Checks that queue snapshots preserve catalog identities and verified playback mappings. */
final class TrackTest {
    private TrackTest() {}

    static void run() throws Exception {
        for (String id : new String[]{"123456", "qq:directMid"}) {
            String provider = id.startsWith("qq:") ? "qq" : "netease";
            String resolvedMid = id.startsWith("qq:") ? "directMid" : "resolvedMid";
            for (String savedProvider : new String[]{"qq", "netease", ""}) {
                JSONObject saved = new JSONObject().put("id", id).put("provider", savedProvider).put("qqMid", "staleMid")
                        .put("url", "https://audio.example/play").put("artistIds", new JSONArray().put("17"))
                        .put("artistRefs", new JSONArray().put(new JSONObject().put("id", "7").put("name", "Artist")));
                Track resolved = Track.fromJson(saved).withVerifiedQqMid(resolvedMid, "resolvedFile");
                JSONObject published = resolved.toJson(false);
                Track restored = Track.fromJson(published);
                String context = id + " saved provider " + savedProvider;
                that(id.equals(restored.id) && provider.equals(restored.provider), context + " catalog survives mapping and restore");
                that(resolvedMid.equals(restored.qqMid) && "resolvedFile".equals(restored.mediaMid) && restored.hasVerifiedQqMid(),
                        context + " restores verified song and file MIDs");
                that(restored.withVerifiedQqMid(resolvedMid, "resolvedFile") == restored,
                        context + " repeating the same mapping avoids queue rebuilds");
                that(restored.artistIds.equals(Arrays.asList("7", "17")), context + " restores refs and legacy IDs");
                that(resolved.toJson(true).has("url") && !published.has("url"), context + " stream URL stays ephemeral");
            }
        }

        for (int refsCount : new int[]{0, 1, 15, 16}) {
            JSONArray refs = new JSONArray(), extra = new JSONArray();
            for (int i = 1; i <= refsCount; i++) refs.put(new JSONObject().put("id", String.valueOf(i)));
            for (int i = 17; i <= 32; i++) extra.put(String.valueOf(i));
            Track original = Track.fromJson(new JSONObject().put("id", "101").put("artistRefs", refs).put("artistIds", extra));
            Track roundTrip = Track.fromJson(original.toJson(false));
            that(original.artistIds.size() == refsCount + 16 && original.artistIds.equals(roundTrip.artistIds),
                    "queue round trip retains all additional IDs with " + refsCount + " named artists");
        }

        JSONObject metadata = new JSONObject().put("id", "123456").put("qqMid", "songMid")
                .put("qqMidVersion", 2).put("media_mid", "fileMid").put("albumId", "42")
                .put("artistRefs", new JSONArray().put(new JSONObject().put("id", "7").put("name", "Artist")));
        JSONObject serialized = Track.fromJson(metadata).toJson(false);
        that("fileMid".equals(serialized.optString("mediaMid")), "file MID survives parsing and serialization");
        that(serialized.optInt("qqMidVersion", 0) == 2, "verified mapping version survives serialization");
        that("42".equals(serialized.optString("albumId")) && serialized.optJSONArray("artistRefs") != null,
                "catalog navigation metadata survives serialization");

        Track verified = Track.fromJson(metadata).withVerifiedQqMid("newSong", "newFile");
        that("123456".equals(verified.id) && "netease".equals(verified.provider)
                && "newSong".equals(verified.effectiveQqMid()) && "newFile".equals(verified.mediaMid)
                && verified.hasVerifiedQqMid(), "verified fallback keeps catalog identity and both MIDs");
        Track cleared = verified.clearQqMid();
        that(cleared.qqMid.isEmpty() && cleared.mediaMid.isEmpty() && !cleared.hasVerifiedQqMid()
                && "123456".equals(cleared.id), "clearing a NetEase mapping removes its associated file MID");
        Track old = Track.fromJson(new JSONObject().put("id", "5").put("qqMid", "old"));
        that(!old.hasVerifiedQqMid() && old.qqMidVersion == 0, "legacy fallback mappings need verification");
        Track orphanVersion = Track.fromJson(new JSONObject().put("id", "5").put("qqMidVersion", 2));
        that(!orphanVersion.toJson(false).has("qqMidVersion"), "version is not published without a song MID");
        Track conflict = Track.fromJson(new JSONObject().put("id", "qq:real").put("qqMid", "wrong")
                .put("mediaMid", "wrongFile").put("qqMidVersion", 2));
        that("real".equals(conflict.effectiveQqMid()) && "real".equals(conflict.qqMid)
                && conflict.mediaMid.isEmpty() && !conflict.hasVerifiedQqMid(), "native identity wins over a conflicting cached mapping");
        Track rejected = conflict.withVerifiedQqMid("wrong", "wrongFile");
        that("real".equals(rejected.effectiveQqMid()) && rejected.mediaMid.isEmpty()
                && "real".equals(rejected.clearQqMid().effectiveQqMid()), "native mapping rejects a different song and cannot be cleared");
        that(verified.artistIds.size() == 1 && "7".equals(verified.artistIds.get(0)), "artist IDs derive from refs");
        boolean immutable = false;
        try { verified.artistIds.add("8"); } catch (UnsupportedOperationException expected) { immutable = true; }
        that(immutable, "artist IDs are immutable");

        JSONArray aliases = new JSONArray().put("Sakanaction").put("鱼韵");
        Track aliased = Track.fromJson(new JSONObject().put("id", "1372726248").put("provider", "netease")
                .put("title", "新宝岛").put("artist", "サカナクション").put("artistAliases", aliases));
        JSONObject published = aliased.withVerifiedQqMid("resolvedMid", "resolvedFile").toJson(false);
        that("サカナクション".equals(published.optString("artist")), "aliases never replace the display artist");
        that(aliases.toString().equals(String.valueOf(published.optJSONArray("artistAliases"))),
                "aliases survive parsing and source resolution");
        JSONArray members = new JSONArray().put(new JSONObject().put("name", "Kanye West").put("providerId", "37520")
                .put("aliases", new JSONArray().put("ye"))).put(new JSONObject().put("name", "Rihanna"));
        Track duet = Track.fromJson(new JSONObject().put("id", "409736434").put("artist", "Kanye West / Rihanna")
                .put("artistMembers", members));
        Track restored = Track.fromJson(duet.withVerifiedQqMid("Famous", "albumFile").toJson(false));
        that("37520".equals(restored.artistMembers.get(0).providerId)
                && restored.artistMembers.get(0).aliases.contains("ye") && restored.artistMembers.get(1).aliases.isEmpty(),
                "queue metadata preserves alias ownership");
        that("7".equals(verified.artistMembers.get(0).providerId), "older named NetEase refs restore member identity");
    }
}
