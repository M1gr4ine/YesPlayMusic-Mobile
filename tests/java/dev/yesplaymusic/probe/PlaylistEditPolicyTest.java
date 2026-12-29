package dev.yesplaymusic.probe;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Contract tests for safe account-owned playlist edits. */
final class PlaylistEditPolicyTest {
    private PlaylistEditPolicyTest() { }

    static void run() throws Exception {
        for (String owner : new String[]{"42", "43", ""}) {
            for (int flags = 0; flags < 4; flags++) {
                JSONObject playlist = new JSONObject().put("id", "700").put("userId", "42");
                if (!owner.isEmpty()) playlist.put("creator", new JSONObject().put("userId", owner));
                if ((flags & 1) != 0) playlist.put("specialType", 5);
                if ((flags & 2) != 0) playlist.put("subscribed", true);
                Check.that(PlaylistEditPolicy.isOwnedPlaylist(playlist, "42") == (flags == 0 && owner.equals("42")),
                        "only a signed-in creator's regular playlist is editable (owner=" + owner + ", flags=" + flags + ")");
                Check.that(!PlaylistEditPolicy.isOwnedPlaylist(playlist, "0"), "guest may never edit");
            }
        }

        JSONArray validIds = new JSONArray().put("101").put("202");
        List<String> parsed = PlaylistEditPolicy.requirePositiveIds(validIds, 2);
        Check.that(parsed.equals(Arrays.asList("101", "202")), "batch IDs retain their supplied order");
        expectInvalidIds(new JSONArray().put("0"), 10, "zero is not a song ID");
        expectInvalidIds(new JSONArray().put("101").put("bad"), 10, "malformed batch IDs are rejected");
        expectInvalidIds(new JSONArray(), 10, "an empty batch is rejected");
        expectInvalidIds(new JSONArray().put("101").put("202"), 1, "a batch over its limit is rejected");
        expectInvalidIds(new JSONArray().put("101").put("101"), 10, "duplicate batch IDs are rejected");

        for (int size : new int[]{1, 3, 499, 500, 501}) {
            List<String> expected = new ArrayList<>();
            JSONArray ids = new JSONArray();
            for (int i = 1; i <= size; i++) {
                String id = String.valueOf(i);
                expected.add(id);
                ids.put(new JSONObject().put("id", id));
            }
            JSONObject detail = new JSONObject().put("trackCount", size).put("trackIds", ids)
                    .put("tracks", new JSONArray().put(ids.getJSONObject(0)));
            if (size <= 500) {
                List<String> current = PlaylistEditPolicy.completeTrackIds(detail, 500);
                Check.that(current.equals(expected), "uses the complete ID list with partial metadata, size=" + size);
                Collections.rotate(expected, 1);
                Check.that(PlaylistEditPolicy.sameTrackIds(current, expected), "reorder allows permutation, size=" + size);
                expected.remove(0);
                Check.that(!PlaylistEditPolicy.sameTrackIds(current, expected), "reorder rejects missing ID, size=" + size);
                expected.add("999");
                Check.that(!PlaylistEditPolicy.sameTrackIds(current, expected), "reorder rejects replacement ID, size=" + size);
            } else {
                expectInvalidDetail(detail, 500, "playlists above the supported full-list limit are rejected");
            }
            ids.remove(size - 1);
            expectInvalidDetail(detail, 500, "truncated provider track IDs are rejected, size=" + size);
        }
        removalReadbackMustRetainEveryUnselectedTrack();
    }

    private static void removalReadbackMustRetainEveryUnselectedTrack() {
        List<String> before = Arrays.asList("11", "22", "33", "44");
        for (int mask = 1; mask < 1 << before.size(); mask++) {
            List<String> removed = new ArrayList<>();
            List<String> remaining = new ArrayList<>();
            for (int i = 0; i < before.size(); i++) {
                ((mask & (1 << i)) == 0 ? remaining : removed).add(before.get(i));
            }
            Collections.reverse(remaining);
            String context = "removing " + removed;
            Check.that(PlaylistEditPolicy.removalMatches(before, removed, remaining), context + " confirms an exact remainder");
            remaining.add(removed.get(0));
            Check.that(!PlaylistEditPolicy.removalMatches(before, removed, remaining), context + " rejects a remaining selected ID");
            remaining.set(remaining.size() - 1, "55");
            Check.that(!PlaylistEditPolicy.removalMatches(before, removed, remaining), context + " rejects a new ID");
            if (remaining.size() > 1) {
                remaining.remove(remaining.size() - 1);
                remaining.remove(0);
                Check.that(!PlaylistEditPolicy.removalMatches(before, removed, remaining), context + " rejects a missing survivor");
                remaining.add("55");
                Check.that(!PlaylistEditPolicy.removalMatches(before, removed, remaining), context + " rejects a same-length substitution");
            }
        }
    }

    private static void expectInvalidIds(JSONArray ids, int limit, String message) {
        try {
            PlaylistEditPolicy.requirePositiveIds(ids, limit);
            throw new AssertionError(message);
        } catch (IllegalArgumentException expected) {
            Check.that(true, message);
        }
    }

    private static void expectInvalidDetail(JSONObject playlist, int limit, String message) {
        try {
            PlaylistEditPolicy.completeTrackIds(playlist, limit);
            throw new AssertionError(message);
        } catch (IllegalArgumentException expected) {
            Check.that(true, message);
        }
    }
}
