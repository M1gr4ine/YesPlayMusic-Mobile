package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Checks cache expiry and isolation across accounts and login sessions. */
final class NetEaseLikedTrackCacheTest {
    private NetEaseLikedTrackCacheTest() {}

    static void run() {
        that(NetEaseAuthState.hasPositiveUserId("123456"), "positive ID is a login");
        for (String guest : new String[]{"0", "000", "", "-1", null}) {
            that(!NetEaseAuthState.hasPositiveUserId(guest), "guest ID " + guest + " is not a login");
        }

        NetEaseLikedTrackCache cache = loaded("42", 7L, 1_000L, "100", "200");
        that(cache.isFresh("42", 7L, 1_001L) && cache.contains("100") && !cache.contains("300"), "snapshot is readable");
        that(!cache.isFresh("42", 7L, 999L) && cache.isFresh("42", 7L, 300_999L)
                && !cache.isFresh("42", 7L, 301_000L), "freshness starts at fetch and expires at five minutes");
        long revision = cache.revisionFor("42", 7L);
        for (String user : new String[]{"42", "99"}) {
            for (long generation : new long[]{7L, 8L}) {
                if (user.equals("42") && generation == 7L) continue;
                String stale = user + "@" + generation;
                that(!cache.isFresh(user, generation, 1_001L), stale + " cannot read another session's snapshot");
                that(!cache.markMutationIfCurrent(user, generation, "400", true, 1_300L)
                                && !cache.replaceIfRevision(user, generation, revision, set("400"), 1_300L),
                        stale + " cannot replace or mutate the current snapshot");
            }
        }

        for (boolean initiallyLoaded : new boolean[]{false, true}) {
            for (boolean like : new boolean[]{false, true}) {
                NetEaseLikedTrackCache racing = new NetEaseLikedTrackCache();
                racing.bindAccount("42", 11L);
                Set<String> prior = like ? set("100") : set("100", "200");
                if (initiallyLoaded) racing.replaceIfRevision("42", 11L, racing.revisionFor("42", 11L), prior, 2_000L);
                long staleRead = racing.revisionFor("42", 11L);
                String scenario = "loaded=" + initiallyLoaded + ", like=" + like;
                that(racing.markMutationIfCurrent("42", 11L, "200", like, 2_100L),
                        scenario + " accepts the confirmed mutation");
                that(!racing.replaceIfRevision("42", 11L, staleRead, prior, 2_200L),
                        scenario + " rejects the read from before the mutation");
                that(racing.isFresh("42", 11L, 2_300L) == initiallyLoaded
                                && racing.contains("200") == (initiallyLoaded && like),
                        scenario + " preserves the confirmed value when a snapshot exists");
            }
        }

        NetEaseLikedTrackCache parallel = new NetEaseLikedTrackCache();
        parallel.bindAccount("42", 13L);
        long parallelRevision = parallel.revisionFor("42", 13L);
        that(parallel.replaceIfRevision("42", 13L, parallelRevision, set("400"), 4_000L), "first parallel read commits");
        that(!parallel.replaceIfRevision("42", 13L, parallelRevision, set(), 4_100L) && parallel.contains("400"),
                "a second read from the same revision is dropped");

        cache.clear();
        that(!cache.isFresh("42", 7L, 4_100L) && !cache.contains("100"), "logout clears the snapshot immediately");
        cache.bindAccount("42", 8L);
        that(!cache.replaceIfRevision("42", 7L, revision, set("100"), 4_200L) && !cache.contains("100"),
                "a read started before logout cannot return after signing back into the same account");
    }

    private static NetEaseLikedTrackCache loaded(String userId, long generation, long now, String... ids) {
        NetEaseLikedTrackCache cache = new NetEaseLikedTrackCache();
        cache.bindAccount(userId, generation);
        cache.replaceIfRevision(userId, generation, cache.revisionFor(userId, generation), set(ids), now);
        return cache;
    }

    private static Set<String> set(String... ids) {
        return ids.length == 0 ? Collections.<String>emptySet() : new HashSet<>(Arrays.asList(ids));
    }
}
