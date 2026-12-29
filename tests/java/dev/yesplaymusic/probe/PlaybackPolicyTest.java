package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;
import static dev.yesplaymusic.probe.PlaybackService.nextAfterBlock;
import static dev.yesplaymusic.probe.PlaybackService.CallModeAction.NONE;
import static dev.yesplaymusic.probe.PlaybackService.CallModeAction.PAUSE_FOR_CALL;
import static dev.yesplaymusic.probe.PlaybackService.CallModeAction.RESUME_AFTER_CALL;

import android.media.AudioManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Checks queue advancement, source errors, lyric identity and call interruptions. */
final class PlaybackPolicyTest {
    private PlaybackPolicyTest() {}

    static void run() throws Exception {
        testSelectFilteredIndexRemapsAfterInvalidRows();
        testChooseAutoFailureCodePrioritizesActionableErrors();
        testSkipBlockedTracks();
        testBuildLyricTargetsAndTransientStripping();
        testCallModeDecisionStateMachine();
    }

    private static void testSelectFilteredIndexRemapsAfterInvalidRows() throws Exception {
        String[] ids = {"101", "qq:S2", "103", "qq:S4"};
        for (int mask = 0; mask < 1 << ids.length; mask++) {
            JSONArray requested = new JSONArray();
            List<String> surviving = new ArrayList<>();
            for (int row = 0; row < ids.length; row++) {
                boolean valid = (mask & (1 << row)) != 0;
                requested.put(valid ? new JSONObject().put("id", ids[row]) : new JSONObject());
                if (valid) surviving.add(ids[row]);
            }
            for (int start = -1; start <= ids.length; start++) {
                List<Track> kept = new ArrayList<>();
                int mapped = PlaybackService.selectFilteredIndex(requested, start, kept);
                String context = "queue mask=" + mask + " start=" + start;
                List<String> actual = new ArrayList<>();
                for (Track track : kept) actual.add(track.id);
                that(actual.equals(surviving), context + " filters rows while retaining order");
                if (surviving.isEmpty()) {
                    that(mapped == -1, context + " selects no track from an empty queue");
                } else {
                    String selected = surviving.get(0);
                    for (String id : Arrays.copyOfRange(ids, Math.max(0, start), ids.length)) {
                        if (!surviving.contains(id)) continue;
                        selected = id;
                        break;
                    }
                    that(kept.get(mapped).id.equals(selected), context + " selects the next valid ID, wrapping to the first");
                }
            }
        }
        JSONArray oversized = new JSONArray().put(new JSONObject().put("id", "101"));
        for (int i = 1; i < 499; i++) oversized.put(new JSONObject());
        oversized.put(new JSONObject().put("id", "499")).put(new JSONObject().put("id", "500"));
        for (int start : new int[]{498, 499, 500}) {
            List<Track> kept = new ArrayList<>();
            int mapped = PlaybackService.selectFilteredIndex(oversized, start, kept);
            that(kept.size() == 2 && kept.get(1).id.equals("499"), "queue excludes rows at and above index 500");
            that(kept.get(mapped).id.equals(start < 500 ? "499" : "101"),
                    "queue index " + start + " resolves within the capped prefix");
        }
    }

    private static void testChooseAutoFailureCodePrioritizesActionableErrors() {
        String[] priority = {"qq_auth_expired", "netease_auth_expired", "qq_region_locked",
                "qq_rights_unavailable", "netease_rate_limited", "network_error", "player_error"};
        for (String provider : new String[]{"netease", "qq"}) {
            for (int rank = 0; rank < priority.length; rank++) {
                String higher = priority[rank];
                for (String lower : Arrays.copyOfRange(priority, rank, priority.length)) {
                    that(higher.equals(PlaybackService.chooseAutoFailureCode(provider, higher, lower))
                                    && higher.equals(PlaybackService.chooseAutoFailureCode(provider, lower, higher)),
                            higher + " takes priority over " + lower + " on either source (" + provider + ")");
                }
            }
            for (String fallback : new String[]{"qq_auth_required", "match_not_found"}) {
                that(fallback.equals(PlaybackService.chooseAutoFailureCode(provider, "trial_unavailable", fallback)),
                        "specific fallback error supersedes the primary trial error (" + provider + ")");
            }
            for (String fallback : new String[]{"qq_rights_unavailable", "stream_unavailable", null}) {
                that("trial_unavailable".equals(PlaybackService.chooseAutoFailureCode(provider, "trial_unavailable", fallback)),
                        "trial error survives fallback " + fallback + " (" + provider + ")");
            }
            that("network_error".equals(PlaybackService.chooseAutoFailureCode(provider, "network_error", "stream_unavailable")),
                    "network error survives generic fallback (" + provider + ")");
        }
    }

    private static void testSkipBlockedTracks() {
        BitSet blocked = new BitSet();
        for (String error : new String[]{"network_error", "netease_rate_limited", "qq_auth_required",
                "qq_auth_expired", "netease_auth_expired", "qq_region_locked"}) {
            String combined = PlaybackService.chooseAutoFailureCode("netease", error, "match_not_found");
            that(error.equals(combined) && nextAfterBlock(combined, true, 0, 3, null, true, blocked) == -1,
                    "a missing alternate does not skip the queue on " + error);
        }
        for (String error : new String[]{"trial_unavailable", "stream_unavailable", "player_error"}) {
            that(nextAfterBlock(error, true, 0, 3, null, true, blocked) == -1, error + " alone does not skip");
            String combined = PlaybackService.chooseAutoFailureCode("netease", error, "match_not_found");
            that(nextAfterBlock(combined, true, 0, 3, null, false, blocked) == 1,
                    "rejected alternate advances after " + error);
            blocked.clear();
        }
        that(nextAfterBlock("match_not_found", false, 0, 3, null, true, blocked) == -1 && blocked.isEmpty(),
                "a late rejection after pause cannot start the next song");
        that(nextAfterBlock("netease_id_mismatch", true, 1, 3, null, false, blocked) == 2,
                "a wrong catalog ID never stalls the next track");
        that(nextAfterBlock("match_not_found", true, 2, 3, null, false, blocked) == -1,
                "without repeat-all the last track cannot wrap");

        List<Integer> shuffled = Arrays.asList(2, 0, 3, 1);
        for (int size : new int[]{1, 2, 4, 110, 500}) {
            for (int start : new int[]{0, size / 2, size - 1}) {
                blocked.clear();
                int position = start;
                for (int count = 0; count < size; count++) {
                    position = nextAfterBlock("match_not_found", true, position, size,
                            size == 4 ? shuffled : null, true, blocked);
                    that(blocked.cardinality() == count + 1 && (position == -1) == (count + 1 == size),
                            "repeat-all visits each queue entry exactly once if all are blocked");
                }
            }
        }
        blocked.clear();
        nextAfterBlock("match_not_found", true, 0, 4, null, true, blocked);
        int next = nextAfterBlock("match_not_found", true, 0, 4, shuffled, true, blocked);
        that(shuffled.get(next) == 3, "switching to shuffle skips the previously rejected queue entry");
    }

    private static void testBuildLyricTargetsAndTransientStripping() throws Exception {
        Track neteaseWithLegacyMid = Track.fromJson(new JSONObject()
                .put("id", "2640855415")
                .put("provider", "netease")
                .put("title", "Like Him")
                .put("artist", "Tyler, The Creator")
                .put("qqMid", "000wrongLegacy")
                .put("qqMidVersion", 0));

        // Opening QQ stream with verified activeAttempt exposes [netease catalog, verified qq] and ignores unverified legacy MID.
        List<PlaybackService.LyricTarget> targets = PlaybackService.buildLyricTargets(
                neteaseWithLegacyMid, "qq", "001iCu2X0UNowl", "", true);
        that(targets.size() == 2, "expected 2 ordered lyric targets");
        that("netease:2640855415".equals(targets.get(0).key()), "catalog NetEase ID comes first");
        that("qq:001iCu2X0UNowl".equals(targets.get(1).key()), "verified active QQ MID comes second");

        Track previous = neteaseWithLegacyMid.withVerifiedQqMid("staleMid", "staleFile");
        that(PlaybackService.buildLyricTargets(previous, "", "", "", false).size() == 1,
                "a cached MID cannot supply lyrics while its recording is being checked");
        List<PlaybackService.LyricTarget> replaced = PlaybackService.buildLyricTargets(
                previous, "qq", "freshMid", "", true);
        that(replaced.size() == 2 && "qq:freshMid".equals(replaced.get(1).key()),
                "only the current, checked recording can add a secondary lyrics target");

        for (boolean verified : new boolean[]{false, true}) {
            for (String mid : new String[]{"001iCu2X0UNowl", "2640855415", ""}) {
                List<PlaybackService.LyricTarget> candidate = PlaybackService.buildLyricTargets(
                        neteaseWithLegacyMid, "qq", mid, "", verified);
                boolean usable = verified && "001iCu2X0UNowl".equals(mid);
                that(candidate.size() == (usable ? 2 : 1) && "netease:2640855415".equals(candidate.get(0).key()),
                        "catalog first, followed only by a verified song MID (" + mid + ", " + verified + ")");
            }
        }

        // QQ catalog track bridged to NetEase stream exposes [qq catalog, matched neteaseId].
        Track qqTrack = Track.fromJson(new JSONObject()
                .put("id", "qq:001iCu2X0UNowl")
                .put("provider", "qq")
                .put("title", "Like Him")
                .put("artist", "Tyler, The Creator")
                .put("mediaMid", "003mediaOnlyMid"));
        List<PlaybackService.LyricTarget> qqBridged = PlaybackService.buildLyricTargets(
                qqTrack, "netease", "", "2640855415", false);
        that(qqBridged.size() == 2, "QQ catalog bridged to NetEase has 2 targets");
        that("qq:001iCu2X0UNowl".equals(qqBridged.get(0).key()), "QQ catalog MID comes first");
        that("netease:2640855415".equals(qqBridged.get(1).key()), "matched NetEase ID comes second");

        // Transient live-only lyricsTargets must be stripped before saving to SharedPreferences.
        JSONObject live = new JSONObject()
                .put("source", "qq").put("playWhenReady", true)
                .put("lyricsTargets", PlaybackService.lyricTargetsJson(targets));
        that(live.has("lyricsTargets") && live.getJSONArray("lyricsTargets").length() == 2,
                "live state carries lyricsTargets");
        PlaybackService.stripTransientStateFields(live);
        that(!live.has("lyricsTargets") && !live.has("playWhenReady") && "qq".equals(live.optString("source")),
                "saved state strips live intent and lyric targets while keeping durable fields");
    }

    private static void testCallModeDecisionStateMachine() {
        List<Integer> callModes = Arrays.asList(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL,
                AudioManager.MODE_CALL_SCREENING, AudioManager.MODE_CALL_REDIRECT);
        int[] modes = {AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_CALL_SCREENING,
                AudioManager.MODE_CALL_REDIRECT, AudioManager.MODE_NORMAL, AudioManager.MODE_IN_COMMUNICATION,
                AudioManager.MODE_COMMUNICATION_REDIRECT, AudioManager.MODE_CURRENT, AudioManager.MODE_INVALID};
        // States index by wasInCall, playing and pausedForCall in descending bit order.
        PlaybackService.CallModeAction[] inCallActions = {
                NONE, NONE, PAUSE_FOR_CALL, PAUSE_FOR_CALL, NONE, NONE, PAUSE_FOR_CALL, PAUSE_FOR_CALL
        };
        PlaybackService.CallModeAction[] outOfCallActions = {
                NONE, NONE, NONE, NONE, NONE, RESUME_AFTER_CALL, NONE, RESUME_AFTER_CALL
        };
        for (int mode : modes) {
            boolean call = callModes.contains(mode);
            that(PlaybackService.isSystemCallAudioMode(mode) == call, "system call classification of mode " + mode);
            for (int state = 0; state < inCallActions.length; state++) {
                boolean inCall = (state & 4) != 0;
                boolean playing = (state & 2) != 0;
                boolean pausedForCall = (state & 1) != 0;
                PlaybackService.CallModeAction expected = (call ? inCallActions : outOfCallActions)[state];
                String context = "mode=" + mode + " inCall=" + inCall + " playing=" + playing
                        + " pausedForCall=" + pausedForCall;
                that(PlaybackService.decideCallModeAction(true, inCall, mode, playing, pausedForCall) == expected,
                        context + " simultaneous playback action");
                that(PlaybackService.decideCallModeAction(false, inCall, mode, playing, pausedForCall) == NONE,
                        context + " standard focus mode leaves interruptions to Android");
            }
        }
    }
}
