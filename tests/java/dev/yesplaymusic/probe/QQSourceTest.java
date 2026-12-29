package dev.yesplaymusic.probe;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static dev.yesplaymusic.probe.Check.that;

/** Exercises QQ lookup through the catalog and playback boundaries with synthetic grants. */
final class QQSourceTest {
    private QQSourceTest() {}

    static void run() throws Exception {
        String wx = "uin=o00999; wxuin=o00123; login_type=2; qqmusic_key=W_X_test; qqrefresh_token=unused";
        that("123".equals(QQSource.credentials(wx).uin), "WeChat music account takes precedence");
        that(!QQSource.credentials(wx).canRefresh, "WeChat token never enters QQ refresh");
        that(QQSource.sessionCookie(wx).contains("uin=o00999"), "preserve distinct QQ account field");
        that("456".equals(QQSource.credentials("uin=invalid; wxuin=o00456; qm_keyst=test").uin),
                "invalid primary account falls back to valid alternate");
        that(!QQSource.credentials("uin=o00123; qqmusic_key=bad\r\nX-Injected:1").loggedIn
                && QQSource.sessionCookie("uin=o00123; qqmusic_key=bad\r\nX-Injected:1").isEmpty(),
                "CRLF header injection in cookie values is rejected");
        transientSearch();
        providerCodes();
        filterResults();
        matching();
        translatedRecordings();
        cachedAndNative();
        vkeyAndHosts();
        denialsAndCancellation();
        lyrics();
    }

    private static void transientSearch() throws Exception {
        int[] calls = {0};
        JSONObject page = new JSONObject();
        JSONObject result = QQSource.searchWithRetry(() -> {
            if (++calls[0] == 1) throw new QQSource.ResolveException("stream_unavailable", "2001");
            return page;
        });
        that(result == page && calls[0] == 2, "a transient QQ search failure retries once");
        calls[0] = 0;
        try {
            QQSource.searchWithRetry(() -> {
                calls[0]++;
                throw new QQSource.ResolveException("stream_unavailable", "2001");
            });
            throw new AssertionError("repeated refusal must be reported");
        } catch (QQSource.ResolveException expected) {
            that(calls[0] == 2, "a persistent 2001 is bounded to one retry");
        }
        calls[0] = 0;
        try {
            QQSource.searchWithRetry(() -> {
                calls[0]++;
                throw new QQSource.ResolveException("qq_region_locked", "104003");
            });
            throw new AssertionError("expected search refusal");
        } catch (QQSource.ResolveException expected) {
            that(calls[0] == 1 && "qq_region_locked".equals(expected.code), "permanent search refusal is surfaced immediately");
        }
    }

    private static void providerCodes() throws Exception {
        that(QQSource.providerCode(new JSONObject().put("result", "104009"), "result") == 104009,
                "numeric provider status strings keep their original value");
        for (Object value : Arrays.asList("invalid", JSONObject.NULL, 0.5)) {
            try {
                QQSource.providerCode(new JSONObject().put("result", value), "result");
                throw new AssertionError("malformed result cannot grant a file");
            } catch (QQSource.ResolveException expected) {
                that("stream_unavailable".equals(expected.code), "malformed status is not a grant");
            }
        }
    }

    private static Track target() throws Exception {
        return Track.fromJson(new JSONObject().put("id", "409736441").put("title", "FML")
                .put("artist", "Kanye West / The Weeknd").put("album", "The Life Of Pablo")
                .put("duration", 236120).put("artistRefs", new JSONArray()
                        .put(new JSONObject().put("id", "37520").put("name", "Kanye West"))));
    }

    private static Track single() throws Exception {
        return Track.fromJson(new JSONObject().put("id", "99").put("title", "Song")
                .put("artist", "Artist").put("album", "Album").put("duration", 200000));
    }

    private static JSONObject song(String mid, String file, String title, String artist, String album, int seconds) throws Exception {
        return song(mid, file, title, new String[]{artist}, album, seconds);
    }

    private static JSONObject song(String mid, String file, String title, String[] singers, String album, int seconds) throws Exception {
        JSONArray singerArray = new JSONArray();
        for (int i = 0; i < singers.length; i++) {
            singerArray.put(new JSONObject().put("mid", "singer" + i).put("name", singers[i]));
        }
        return new JSONObject().put("mid", mid).put("file", new JSONObject().put("media_mid", file))
                .put("title", title).put("singer", singerArray)
                .put("album", new JSONObject().put("name", album)).put("interval", seconds);
    }

    private static void filterResults() throws Exception {
        JSONObject good = song("song1", "file1", "Song", "Artist", "Album", 200);
        JSONArray filtered = QQSource.filterSearchResults(new JSONArray().put(good).put(JSONObject.NULL)
                .put(song("", "file2", "Song", "Artist", "Album", 200))
                .put(song("song3", "", "Song", "Artist", "Album", 200))
                .put(song("bad/slash", "file4", "Song", "Artist", "Album", 200))
                .put(new JSONObject().put("mid", 123).put("file", new JSONObject().put("media_mid", "file"))));
        that(filtered.length() == 1 && filtered.getJSONObject(0) == good,
                "search filters malformed song and file identities without altering valid rows");
    }

    private static void matching() throws Exception {
        // FML must not be replaced by same-artist, similar-duration Flashing Lights (237s).
        Fake flashingOnly = new Fake();
        flashingOnly.results.put("FML - Kanye West / The Weeknd", new JSONArray()
                .put(song("flashing", "flashingfile", "Flashing Lights (Explicit)", "Ye", "Graduation", 237)));
        expectError(target(), flashingOnly, "0", "match_not_found", null);
        that(flashingOnly.requests.isEmpty(), "Flashing Lights never triggers a vkey request for FML");
        that(flashingOnly.queries.equals(Arrays.asList("FML - Kanye West / The Weeknd", "FML - Kanye West")),
                "searches UNM keyword then first-artist fallback without bare-title search");

        // Renamed artist (Ye (侃爷) vs Kanye West) still resolves in QQ order on the first search without aliases.
        Fake fml = new Fake();
        fml.results.put("FML - Kanye West / The Weeknd", new JSONArray()
                .put(song("flashing", "flashingfile", "Flashing Lights (Explicit)", "Ye", "Graduation", 237))
                .put(song("0005toRJ3QqtAx", "003mHViD1MfUDY", "FML (Explicit)", "Ye (侃爷)", "The Life Of Pablo (Explicit)", 236)));
        List<JSONObject> fmlResolved = QQSource.lookupAttempts(target(), fml, "0");
        that("0005toRJ3QqtAx".equals(fmlResolved.get(0).getString("qqMid")),
                "FML resolves to Ye (侃爷) despite mismatched artist credit");
        that(fml.queries.equals(Collections.singletonList("FML - Kanye West / The Weeknd")) && fml.requests.size() == 1,
                "resolves in one search and one vkey request");

        // Fallback search strips benign Explicit annotation and keeps only the first artist.
        Track explicitCollab = Track.fromJson(new JSONObject().put("id", "409736441").put("title", "FML (Explicit)")
                .put("artist", "Kanye West / The Weeknd").put("duration", 236120));
        Fake fallback = new Fake();
        fallback.results.put("FML - Kanye West", new JSONArray()
                .put(song("0005toRJ3QqtAx", "003mHViD1MfUDY", "FML (Explicit)", "Ye (侃爷)", "The Life Of Pablo", 236)));
        that("0005toRJ3QqtAx".equals(QQSource.lookupAttempts(explicitCollab, fallback, "0").get(0).getString("qqMid"))
                        && fallback.queries.equals(Arrays.asList("FML (Explicit) - Kanye West / The Weeknd", "FML - Kanye West")),
                "fallback retries once without Explicit and with lead artist only");

        // Only the first 5 playable results (with mid and media_mid) are examined.
        Fake capped = new Fake();
        capped.results.put("Song - Artist", new JSONArray()
                .put(song("unplayable", "", "Song", "Artist", "Album", 200))
                .put(song("other1", "f1", "Other 1", "Artist", "Album", 200))
                .put(song("other2", "f2", "Other 2", "Artist", "Album", 200))
                .put(song("other3", "f3", "Other 3", "Artist", "Album", 200))
                .put(song("other4", "f4", "Other 4", "Artist", "Album", 200))
                .put(song("other5", "f5", "Other 5", "Artist", "Album", 200))
                .put(song("sixth", "f6", "Song", "Artist", "Album", 200)));
        expectError(single(), capped, "0", "match_not_found", null);
        that(capped.requests.isEmpty(), "sixth playable result is outside the top-5 window");

        // Famous excludes 30s snippet; overlapping artist goes first; no_purl falls back to next candidate (max 3).
        Track famousNetease = Track.fromJson(new JSONObject()
                .put("id", "409736434").put("title", "Famous")
                .put("artist", "Kanye West / Rihanna").put("duration", 196040));
        JSONArray famousHits = new JSONArray()
                .put(song("0023yUmC3Ss6Xm", "file30s", "Famous", new String[]{"Kanye West", "Rihanna"}, "Famous", 30))
                .put(song("002XelTe31rBEE", "fileAlbum", "Famous (Explicit)", new String[]{"Ye (侃爷)"}, "The Life Of Pablo", 196))
                .put(song("003Z0JlC3c9Jwx", "fileCollab", "Famous", new String[]{"Ye (侃爷)", "Rihanna"}, "Famous", 195));
        Fake famous = new Fake();
        famous.results.put("Famous - Kanye West / Rihanna", famousHits);
        that("003Z0JlC3c9Jwx".equals(QQSource.lookupAttempts(famousNetease, famous, "0").get(0).getString("qqMid"))
                        && famous.requests.size() == 1,
                "overlapping Rihanna credit takes priority and 30s preview is ignored");

        Fake famousFallback = new Fake();
        famousFallback.results.put("Famous - Kanye West / Rihanna", famousHits);
        famousFallback.noPurl.add("003Z0JlC3c9Jwx");
        that("002XelTe31rBEE".equals(QQSource.lookupAttempts(famousNetease, famousFallback, "0").get(0).getString("qqMid"))
                        && famousFallback.requests.size() == 2
                        && !"0023yUmC3Ss6Xm".equals(famousFallback.requests.get(0).getJSONArray("songmid").getString(0))
                        && !"0023yUmC3Ss6Xm".equals(famousFallback.requests.get(1).getJSONArray("songmid").getString(0)),
                "falls back to second matching candidate after no_purl without ever requesting 30s preview");

        Fake maxThree = new Fake();
        maxThree.results.put("Song - Artist", new JSONArray()
                .put(song("m1", "f1", "Song", "Artist", "Album", 200))
                .put(song("m2", "f2", "Song", "Artist", "Album", 200))
                .put(song("m3", "f3", "Song", "Artist", "Album", 200))
                .put(song("m4", "f4", "Song", "Artist", "Album", 200)));
        maxThree.noPurl.addAll(Arrays.asList("m1", "m2", "m3", "m4"));
        expectError(single(), maxThree, "0", "qq_rights_unavailable", "no_purl");
        that(maxThree.requests.size() == 3, "vkey tries at most three candidates");

        // Acapella and HOOLIGANS VERSION are rejected; studio version succeeds.
        Track carnival = Track.fromJson(new JSONObject()
                .put("id", "2125735002").put("title", "CARNIVAL")
                .put("artist", "¥$ / Kanye West / Ty Dolla $ign").put("duration", 264000));
        Fake badVersions = new Fake();
        badVersions.results.put("CARNIVAL - ¥$ / Kanye West / Ty Dolla $ign", new JSONArray()
                .put(song("badAca", "fAca", "CARNIVAL (Acapella)", new String[]{"¥$", "Ye (侃爷)", "Ty Dolla $ign"}, "VULTURES 1", 264))
                .put(song("badHool", "fHool", "CARNIVAL (HOOLIGANS VERSION)", new String[]{"¥$", "Ye (侃爷)", "Ty Dolla $ign"}, "VULTURES 1", 264)));
        expectError(carnival, badVersions, "0", "match_not_found", null);
        that(badVersions.requests.isEmpty(), "Acapella and HOOLIGANS VERSION never request a vkey");

        Fake durationCases = new Fake();
        durationCases.results.put("Song - Artist", new JSONArray()
                .put(song("wrongLen", "fWrong", "Song", "Artist", "Album", 120)));
        expectError(single(), durationCases, "0", "match_not_found", null);

        Fake unknownDuration = new Fake();
        unknownDuration.results.put("Song - Artist", new JSONArray()
                .put(song("wrongLen", "fWrong", "Song", "Artist", "Album", 120))
                .put(song("noLen", "fNoLen", "Song", "Artist", "Album", 0)));
        that("noLen".equals(QQSource.lookupAttempts(single(), unknownDuration, "0").get(0).getString("qqMid")),
                "candidate without duration acts as fallback when known durations mismatch");

        // Recorded QQ results for the 2019 remaster: the same master is 8.3 seconds shorter on QQ.
        Track remaster = Track.fromJson(new JSONObject().put("id", "1411495700").put("title", "粤语残片")
                .put("artist", "陈奕迅").put("album", "What's Going On...? (Remastered 2019)").put("duration", 280264));
        Fake remasterApi = new Fake();
        remasterApi.results.put("粤语残片 - 陈奕迅", new JSONArray()
                .put(song("000J9BOC3sAUqd", "003BGqJ14ak5uu", "粤语残片", "陈奕迅", "What's Going On...? (Remastered 2019)", 272))
                .put(song("0028qpYH1uolzX", "003254o74ZDKtG", "白色球鞋", "陈奕迅", "认了吧", 278))
                .put(song("003oAh0u3RTCv3", "0044VTIY1sLCbW", "粤语残片 (Live)", "陈奕迅", "Eason Moving On Stage 1 (Live)", 277))
                .put(song("000iAWdB3V89ZR", "000iAWdB3V89ZR", "粤语残片 (2025 FEAR and DREAMS世界巡回演唱会澳门站)", "陈奕迅", "", 269))
                .put(song("001LyLbL26SHYQ", "001LyLbL26SHYQ", "粤语残片 (2007香港Eason's Moving On Stage 1 演唱会片段)", "陈奕迅歌迷汇", "", 19)));
        that("000J9BOC3sAUqd".equals(QQSource.lookupAttempts(remaster, remasterApi, "0").get(0).getString("qqMid"))
                        && remasterApi.requests.size() == 1,
                "粤语残片 remaster resolves to the same QQ master despite an 8.3-second drift, skipping live versions");

        // Recorded QQ results: the original repeats "Pt. 2" inside "(Pt. 2|Explicit)".
        Track psycho = Track.fromJson(new JSONObject().put("id", "440208643").put("title", "Psycho, Pt. 2")
                .put("artist", "Russ").put("album", "Psycho, Pt. 2").put("duration", 161985));
        Fake psychoApi = new Fake();
        psychoApi.results.put("Psycho, Pt. 2 - Russ", new JSONArray()
                .put(song("000WdUWo1p4MAt", "001GfIKU1EKxmv", "Psycho,Pt. 2 (Pt. 2|Explicit)", "Russ", "Psycho, Pt. 2 (Explicit)", 161))
                .put(song("004F3gRV4dFN9O", "004F3gRV4dFN9O", "Psycho (Pt. 2) (Live)", "Russ", "Psycho", 255))
                .put(song("003dwGzr3Q52m2", "003dwGzr3Q52m2", "Psycho, Pt. 2 (片段版)", "Russ", "", 15))
                .put(song("000hEbaC1Adsmm", "000hEbaC1Adsmm", "Psycho,Pt. 2 (慢速版片段)", "Russ", "", 25))
                .put(song("003B1uop09uw90", "002GVt9j3mJR8w", "Psycho (Remix)", "HeRo.H", "Psycho", 150)));
        that("000WdUWo1p4MAt".equals(QQSource.lookupAttempts(psycho, psychoApi, "0").get(0).getString("qqMid"))
                        && psychoApi.requests.size() == 1,
                "Psycho, Pt. 2 resolves to the QQ original titled \"Psycho,Pt. 2 (Pt. 2|Explicit)\"");

        // Recorded QQ results for K歌之王: same-album Cantonese original beats piano version and rejects Remix/Mandarin.
        Track kSong = Track.fromJson(new JSONObject().put("id", "67467").put("title", "K歌之王")
                .put("artist", "陈奕迅").put("album", "打得火热").put("duration", 222400));
        Fake kSongApi = new Fake();
        kSongApi.results.put("K歌之王 - 陈奕迅", new JSONArray()
                .put(song("001vBLzI374yHI", "fPiano", "K歌之王", "陈奕迅", "英皇钢琴热恋系列 陈奕迅", 221))
                .put(song("003fW8xX0ROTNn", "fCover1", "K歌之王-陈奕迅 (国)", "PEIBULIAO", "", 218))
                .put(song("003hjhJP0C1Gxh", "fOrig", "K歌之王 (粤语)", "陈奕迅", "打得火热", 222))
                .put(song("002gtS881BvYkc", "fCover2", "K歌之王 - 陈奕迅", "胖 哥", "", 261))
                .put(song("0049bTOJ3yvgUt", "fMandarin", "K歌之王 (国语)", "陈奕迅", "反正是我", 218)));
        that("003hjhJP0C1Gxh".equals(QQSource.lookupAttempts(kSong, kSongApi, "0").get(0).getString("qqMid"))
                        && kSongApi.requests.size() == 1,
                "K歌之王 selects same-album Cantonese original over piano compilation");

        Fake kSongWithRemix = new Fake();
        kSongWithRemix.results.put("K歌之王 - 陈奕迅", new JSONArray()
                .put(song("003S7ZJ327W0ym", "fRemix", "K歌之王 (陈君豪Remix)", "陈奕迅", "打得火热", 212))
                .put(song("001vBLzI374yHI", "fPiano", "K歌之王", "陈奕迅", "英皇钢琴热恋系列 陈奕迅", 221))
                .put(song("003hjhJP0C1Gxh", "fOrig", "K歌之王 (粤语)", "陈奕迅", "打得火热", 222)));
        that("003hjhJP0C1Gxh".equals(QQSource.lookupAttempts(kSong, kSongWithRemix, "0").get(0).getString("qqMid"))
                        && kSongWithRemix.requests.size() == 1,
                "K歌之王 rejects 陈君豪Remix even on the same album and picks original");

        // Recorded QQ results for A Rusty Dream: attribution "(from ...)" in NetEase title matches bare QQ title.
        Track rusty = Track.fromJson(new JSONObject().put("id", "3422762511")
                .put("title", "A Rusty Dream (from Cyberpunk: Edgerunners 2)")
                .put("artist", "DOUDOU").put("album", "A Rusty Dream (from Cyberpunk: Edgerunners 2)")
                .put("duration", 301500));
        Fake rustyApi = new Fake();
        rustyApi.results.put("A Rusty Dream (from Cyberpunk: Edgerunners 2) - DOUDOU", new JSONArray()
                .put(song("002lAtXr0JYgEn", "fRusty", "A Rusty Dream", "DOUDOU",
                        "A Rusty Dream (from Cyberpunk: Edgerunners 2)", 301)));
        that("002lAtXr0JYgEn".equals(QQSource.lookupAttempts(rusty, rustyApi, "0").get(0).getString("qqMid"))
                        && rustyApi.requests.size() == 1,
                "A Rusty Dream (from ...) resolves to bare QQ title in one vkey request");
    }

    private static void translatedRecordings() throws Exception {
        // QQ displays the translation on the single and folds other releases into grp.
        String band = "ずっと真夜中でいいのに。";
        String[] singers = {band, "Mori Calliope"};
        Track kira = Track.fromJson(new JSONObject().put("id", "101")
                .put("title", "綺羅キラー (feat. Mori Calliope)").put("artist", band + " / 森カリオペ")
                .put("album", "綺羅キラー").put("duration", 253400));
        JSONObject original = song("single", "audio", "綺羅キラー (Kira Killer)", singers, "綺羅キラー", 253)
                .put("name", "綺羅キラー").put("version", 0);
        Fake api = new Fake();
        api.results.put("綺羅キラー (feat. Mori Calliope) - " + band + " / 森カリオペ", new JSONArray()
                .put(song("live", "concert", "綺羅キラー (LIVE)", band, "綺羅キラー", 253).put("name", "綺羅キラー"))
                .put(original));
        JSONObject selected = QQSource.lookupAttempts(kira, api, "0").get(0);
        that("single".equals(selected.getString("qqMid")) && "audio".equals(selected.getString("mediaMid"))
                        && api.queries.size() == 1 && api.requests.size() == 1,
                "featured credit and Latin subtitle identify the single without trying the concert");

        Track flowers = Track.fromJson(new JSONObject().put("id", "102").put("title", "花も騒めく")
                .put("artist", "ヨルシカ").put("album", "二人称").put("duration", 220900));
        JSONObject album = song("album", "master", "花も騒めく (The flowers are also noisy)", "ヨルシカ", "二人称", 220)
                .put("name", "花も騒めく").put("version", 0);
        Fake first = new Fake();
        first.results.put("花も騒めく - ヨルシカ", new JSONArray().put(album));
        that("album".equals(QQSource.lookupAttempts(flowers, first, "0").get(0).getString("qqMid")),
                "English translation does not hide the original Japanese album track");
        Track chinese = Track.fromJson(new JSONObject().put("id", "103").put("title", "星空")
                .put("artist", "乐队").put("artistAliases", new JSONArray().put("Band")).put("duration", 200000));
        Fake bilingual = new Fake();
        bilingual.results.put("星空 - 乐队", new JSONArray().put(song("stars", "f", "星空（Starry Sky｜Explicit）",
                "Band", "Album", 200).put("name", "星空").put("version", 0)));
        that("stars".equals(QQSource.lookupAttempts(chinese, bilingual, "0").get(0).getString("qqMid")),
                "full-width translated titles also match through an official artist alias");
        Fake saved = new Fake();
        saved.details.put("album", album);
        Track restored = Track.fromJson(flowers.toJson(false).put("qqMid", "album"));
        that("legacy_reverified".equals(QQSource.lookupAttempts(restored, saved, "0").get(0).getString("matchReason"))
                        && saved.queries.isEmpty(), "old queue rechecks the translated title before using its MID");

        for (String tag : new String[]{"Live", "Kira Killer|Remix", "ライブ", "オルゴール", "with Strings",
                "Short ver.", "Part II", "Solo", "伴奏", "日本語版", "钢琴版", "再録", "第2章"}) {
            Fake alternate = new Fake();
            alternate.results.put("花も騒めく - ヨルシカ", new JSONArray().put(new JSONObject(album.toString())
                    .put("title", "花も騒めく (" + tag + ")")));
            expectError(flowers, alternate, "0", "match_not_found", null);
            that(alternate.requests.isEmpty(), "a shared catalog name does not erase " + tag);
        }
        Fake conflicts = new Fake();
        conflicts.results.put("花も騒めく - ヨルシカ", new JSONArray()
                .put(new JSONObject(album.toString()).put("mid", "other").put("name", "別の歌"))
                .put(new JSONObject(album.toString()).put("mid", "concert").put("version", 3))
                .put(new JSONObject(album.toString()).put("mid", "unknown").put("interval", 0))
                .put(new JSONObject(album.toString()).put("mid", "wrongArtist")
                        .put("singer", new JSONArray().put(new JSONObject().put("name", "Other")))));
        expectError(flowers, conflicts, "0", "match_not_found", null);
        that(conflicts.requests.isEmpty(), "catalog, version, duration and lead artist must corroborate the translation");

        Fake exact = new Fake();
        exact.results.put("花も騒めく - ヨルシカ", new JSONArray().put(album)
                .put(song("exact", "exactFile", "花も騒めく", "ヨルシカ", "二人称", 220)));
        that("exact".equals(QQSource.lookupAttempts(flowers, exact, "0").get(0).getString("qqMid")),
                "a direct title match wins over an inferred translation on the same album");

        Fake grouped = new Fake();
        grouped.results.put("花も騒めく - ヨルシカ", new JSONArray().put(album.put("grp", new JSONArray()
                .put(song("album", "master", "花も騒めく", "ヨルシカ", "二人称", 220).put("version", 0))
                .put(song("cover", "other", "花も騒めく", "Other", "Mix", 220).put("version", 0))
                .put(song("live", "stage", "花も騒めく", "ヨルシカ", "二人称", 220).put("version", 3))
                .put(song("preview", "short", "花も騒めく", "ヨルシカ", "Mix", 30).put("version", 0))
                .put(song("mix", "mixFile", "花も騒めく", "ヨルシカ", "Mix", 220).put("version", 0)))));
        grouped.noPurl.add("album");
        that("mix".equals(QQSource.lookupAttempts(flowers, grouped, "0").get(0).getString("qqMid"))
                        && grouped.requests.size() == 2
                        && "album".equals(grouped.requests.get(0).getJSONArray("songmid").getString(0)),
                "original album first, then an independently verified unique release from the group");

        Fake fallback = new Fake();
        fallback.results.put("綺羅キラー - " + band, new JSONArray().put(song("missing", "", "綺羅キラー",
                band, "綺羅キラー", 253).put("grp", new JSONArray()
                .put(song("albumCut", "audio2", "綺羅キラー", singers, "沈香学", 253).put("version", 0)))));
        that("albumCut".equals(QQSource.lookupAttempts(kira, fallback, "0").get(0).getString("qqMid"))
                        && fallback.queries.size() == 2, "cleaned lead-artist search keeps playable children of a missing file");
        Track noDuration = Track.fromJson(kira.toJson(false).put("duration", 0));
        expectError(noDuration, fallback, "0", "match_not_found", null);
        that(fallback.requests.size() == 1, "unknown duration cannot grant a grouped release");
    }

    private static void cachedAndNative() throws Exception {
        JSONObject base = single().toJson(false);
        base.put("qqMid", "wrong");
        Fake stale = new Fake();
        stale.details.put("wrong", song("wrong", "wrongFile", "Different", "Someone", "Album", 200));
        stale.results.put("Song - Artist", new JSONArray().put(song("right", "rightFile", "Song", "Artist", "Album", 200)));
        that("right".equals(QQSource.lookupAttempts(Track.fromJson(base), stale, "0").get(0).getString("qqMid")),
                "legacy MID with mismatching detail title is searched again");
        that(stale.requests.size() == 1 && "right".equals(stale.requests.get(0).getJSONArray("songmid").getString(0)),
                "wrong cached MID is never sent for vkey");

        Fake wrongDuration = new Fake();
        wrongDuration.details.put("short", song("short", "shortFile", "Song", "Artist", "Album", 30));
        wrongDuration.results.put("Song - Artist", new JSONArray().put(song("right", "rightFile", "Song", "Artist", "Album", 200)));
        base.put("qqMid", "short");
        that("right".equals(QQSource.lookupAttempts(Track.fromJson(base), wrongDuration, "0").get(0).getString("qqMid"))
                        && wrongDuration.requests.size() == 1,
                "legacy MID with mismatching detail duration is searched again");

        Fake unavailable = new Fake();
        unavailable.details.put("old", song("old", "oldFile", "Song", "Renamed Artist", "Album", 200));
        unavailable.noPurl.add("old");
        unavailable.results.put("Song - Artist", new JSONArray().put(song("new", "newFile", "Song", "Artist", "Album", 200)));
        base.put("qqMid", "old");
        that("new".equals(QQSource.lookupAttempts(Track.fromJson(base), unavailable, "0").get(0).getString("qqMid")),
                "legacy MID reverified via select still searches after a no-purl response");
        that(unavailable.requests.size() == 2, "old and replacement recordings are each tried once");

        Fake nativeApi = new Fake();
        Track nativeTrack = Track.fromJson(new JSONObject().put("id", "qq:A").put("qqMid", "B")
                .put("mediaMid", "wrongFile").put("duration", 200000));
        List<JSONObject> nativeResult = QQSource.lookupAttempts(nativeTrack, nativeApi, "0");
        JSONObject request = nativeApi.requests.get(0);
        that(nativeApi.detailCalls.equals(Arrays.asList("A")) && nativeApi.queries.isEmpty()
                && "A".equals(request.getJSONArray("songmid").getString(0))
                && "F000A.flac".equals(request.getJSONArray("filename").getString(0))
                && "A".equals(nativeResult.get(0).getString("qqMid")),
                "native catalog ID wins a conflicting cached MID even when detail is unavailable");
    }

    private static void vkeyAndHosts() throws Exception {
        Fake api = new Fake();
        api.details.put("songA", song("songA", "fileA", "Song", "Artist", "Album", 200));
        api.reverse = true;
        api.sips = new JSONArray().put("http://a.qqmusic.qq.com/").put("https://b.qqmusic.qq.com/")
                .put("https://a.qqmusic.qq.com/").put("https://b.qqmusic.qq.com/").put("https://evil.example/");
        List<JSONObject> attempts = QQSource.lookupAttempts(Track.fromJson(new JSONObject().put("id", "qq:songA")), api, "123");
        JSONObject request = api.requests.get(0);
        that(request.opt("guid") instanceof String && request.getString("guid").matches("[1-9][0-9]{9}"),
                "GUID is a ten-digit JSON string");
        that(request.getJSONArray("filename").toString().equals("[\"F000fileA.flac\",\"M800fileA.mp3\",\"M500fileA.mp3\",\"C400fileA.m4a\"]")
                && request.getJSONArray("songmid").toString().equals("[\"songA\",\"songA\",\"songA\",\"songA\"]")
                && request.getJSONArray("songtype").length() == 4,
                "vkey batches all qualities with file MID in filenames and song MID in songmid");
        that(attempts.size() == 8 && "FLAC".equals(attempts.get(0).getString("quality"))
                && attempts.get(0).getString("url").startsWith("https://b.qqmusic.qq.com/F000fileA.flac?")
                && "320k".equals(attempts.get(2).getString("quality"))
                && "128k".equals(attempts.get(4).getString("quality"))
                && "AAC".equals(attempts.get(6).getString("quality")),
                "response order cannot change quality preference; HTTPS endpoints come first and duplicates collapse");
        that("flac".equals(attempts.get(0).getString("type")) && attempts.get(0).getLong("br") == 0L
                && "mp3".equals(attempts.get(2).getString("type")) && attempts.get(2).getLong("br") == 320_000L
                && "mp3".equals(attempts.get(4).getString("type")) && attempts.get(4).getLong("br") == 128_000L
                && "aac".equals(attempts.get(6).getString("type")) && attempts.get(6).getLong("br") == 0L,
                "each authorised QQ file passes its own codec and known bitrate to the player");
        for (JSONObject grant : Arrays.asList(
                new JSONObject().put("result", 104009).put("purl", "F000A.flac"),
                new JSONObject().put("result", 0).put("purl", ""),
                new JSONObject().put("result", 0).put("purl", "M800A.mp3?requested=F000A.flac"),
                new JSONObject().put("result", 0).put("purl", "F000other.flac"),
                new JSONObject().put("result", 0).put("purl", "F000A.mflac"))) {
            Fake limited = new Fake();
            limited.flacRow = grant.put("filename", "F000A.flac").put("songmid", "A");
            List<JSONObject> lossy = QQSource.lookupAttempts(Track.fromJson(new JSONObject().put("id", "qq:A")), limited, "123");
            that(limited.requests.size() == 1 && lossy.size() == 3
                            && "mp3".equals(lossy.get(0).getString("type")) && lossy.get(0).getLong("br") == 320_000L,
                    "a denied, empty, mismatched or protected FLAC entry preserves the authorised MP3 in the same batch");
        }
        Fake mismatched = new Fake(); mismatched.wrongRowMid = true;
        expectError(Track.fromJson(new JSONObject().put("id", "qq:A")), mismatched, "0", "stream_unavailable", "vkey_identity_mismatch");
        Fake absoluteEvil = new Fake(); absoluteEvil.purlOverride = "https://evil.example/steal";
        expectError(Track.fromJson(new JSONObject().put("id", "qq:A")), absoluteEvil, "0", "stream_unavailable", "no_trusted_endpoint");
        Fake malformed = new Fake(); malformed.purlOverride = "http://[invalid";
        expectError(Track.fromJson(new JSONObject().put("id", "qq:A")), malformed, "0", "stream_unavailable", "no_trusted_endpoint");
        Fake unsafe = new Fake();
        unsafe.sips = new JSONArray().put("https://evil.example/").put("https://bad host/").put("not a url");
        expectError(Track.fromJson(new JSONObject().put("id", "qq:A")), unsafe, "0", "stream_unavailable", "no_trusted_endpoint");
    }

    private static void denialsAndCancellation() throws Exception {
        Track nativeTrack = Track.fromJson(new JSONObject().put("id", "qq:A"));
        for (String uin : Arrays.asList("0", "123")) {
            Fake region = new Fake(); region.retcode = 104003;
            expectError(nativeTrack, region, uin, "qq_region_locked", "104003");
            Fake auth = new Fake(); auth.retcode = 104009;
            expectError(nativeTrack, auth, uin, "0".equals(uin) ? "qq_auth_required" : "qq_auth_expired", "104009");
            Fake rowRegion = new Fake(); rowRegion.rowCode = 104003;
            expectError(nativeTrack, rowRegion, uin, "qq_region_locked", "104003");
            Fake rowAuth = new Fake(); rowAuth.rowCode = 104009;
            expectError(nativeTrack, rowAuth, uin, "0".equals(uin) ? "qq_auth_required" : "qq_auth_expired", "104009");
            Fake noPurl = new Fake(); noPurl.noPurl.add("A");
            expectError(nativeTrack, noPurl, uin, "qq_rights_unavailable", "no_purl");
        }
        Fake cancelled = new Fake();
        Thread.currentThread().interrupt();
        boolean interrupted = false;
        try { QQSource.lookupAttempts(nativeTrack, cancelled, "0"); }
        catch (InterruptedException expected) { interrupted = true; }
        finally { Thread.interrupted(); }
        that(interrupted && cancelled.detailCalls.isEmpty() && cancelled.requests.isEmpty(),
                "cancellation stops before provider requests");
        Fake midSearch = new Fake(); midSearch.interruptSearch = true;
        interrupted = false;
        try { QQSource.lookupAttempts(single(), midSearch, "0"); }
        catch (InterruptedException expected) { interrupted = true; }
        finally { Thread.interrupted(); }
        that(interrupted && midSearch.requests.isEmpty(), "cancellation during search stops before vkey");
    }

    private static void expectError(Track track, Fake api, String uin, String code, String detail) throws Exception {
        try {
            QQSource.lookupAttempts(track, api, uin);
            throw new AssertionError("expected " + code);
        } catch (QQSource.ResolveException expected) {
            that(code.equals(expected.code) && (detail == null || detail.equals(expected.detail)),
                    "expected " + code + "/" + detail + ", got " + expected.code + "/" + expected.detail);
        }
    }

    private static void lyrics() throws Exception {
        String original = "[00:00.00]Like Him\n[00:12.40]Second line";
        String translation = "[00:12.40]第二行";
        LyricFake modern = new LyricFake();
        modern.modernResult = new JSONObject().put("lyric", original).put("trans", translation);
        JSONObject result = QQSource.resolveLyrics("qq:000LikeHim", modern);
        assertLyrics(result, original, translation, "modern timed lyrics and translation");
        that(modern.modernCalls == 1 && modern.legacyCalls == 0 && "000LikeHim".equals(modern.lastMid),
                "native prefix is removed before the one modern request");

        modern = new LyricFake();
        modern.modernResult = new JSONObject().put("lyric", "[00:03.00]Verse\n[00:04.00]Chorus");
        assertLyrics(QQSource.resolveLyrics("LikeHim", modern), "[00:03.00]Verse\n[00:04.00]Chorus", "",
                "modern timed original without translation");
        that(modern.legacyCalls == 0, "missing translation does not discard a timed original");

        modern = new LyricFake();
        modern.modernResult = new JSONObject().put("retcode", 0).put("code", 0)
                .put("lyric", "&#91;00&#58;01&#46;00&#93;A &amp; B")
                .put("trans", "WzAwOjAxLjAwXUhlbGxv");
        assertLyrics(QQSource.resolveLyrics("LikeHim", modern), "[00:01.00]A & B", "[00:01.00]Hello",
                "modern sections decode entities and base64");
        that(modern.legacyCalls == 0, "decoded modern timed lyric avoids fallback");

        LyricFake fallback = new LyricFake();
        fallback.modernResult = new JSONObject().put("lyric", "[ar:Like Him]");
        fallback.legacyResult = new JSONObject().put("retcode", 0)
                .put("lyric", "[00:01.00]Legacy");
        assertLyrics(QQSource.resolveLyrics("LikeHim", fallback), "[00:01.00]Legacy", "",
                "metadata alone falls back to timed legacy lyrics");
        that(fallback.modernCalls == 1 && fallback.legacyCalls == 1, "untimed modern result falls back once");

        for (JSONObject badModern : Arrays.asList(
                new JSONObject().put("retcode", 1).put("lyric", "[00:01.00]Bad"),
                new JSONObject().put("code", 1).put("lyric", "[00:01.00]Bad"),
                new JSONObject().put("retcode", 0).put("code", 1).put("lyric", "[00:01.00]Bad"),
                new JSONObject().put("retcode", 1).put("code", 0).put("lyric", "[00:01.00]Bad"),
                new JSONObject().put("retcode", "invalid").put("lyric", "[00:01.00]Bad"))) {
            fallback = new LyricFake();
            fallback.modernResult = badModern;
            fallback.legacyResult = new JSONObject().put("code", 0).put("lyric", "[00:02.00]Good");
            assertLyrics(QQSource.resolveLyrics("LikeHim", fallback), "[00:02.00]Good", "",
                    "unsuccessful modern status falls back");
            that(fallback.legacyCalls == 1, "modern provider status cannot be ignored");
        }

        fallback = new LyricFake();
        fallback.modernError = new QQSource.ResolveException("network_error", "fixture");
        fallback.legacyResult = new JSONObject().put("retcode", 0).put("lyric", "[00:02.00]Recovered");
        assertLyrics(QQSource.resolveLyrics("LikeHim", fallback), "[00:02.00]Recovered", "",
                "modern request failure can recover via legacy");

        for (JSONObject empty : Arrays.asList(new JSONObject().put("retcode", -1901),
                new JSONObject().put("retcode", 0),
                new JSONObject().put("retcode", 0).put("lyric", JSONObject.NULL),
                new JSONObject().put("retcode", 0).put("lyric", ""),
                new JSONObject().put("code", 0).put("lyric", ""))) {
            fallback = new LyricFake();
            fallback.modernResult = new JSONObject().put("lyric", "");
            fallback.legacyResult = empty;
            result = QQSource.resolveLyrics("LikeHim", fallback);
            that(result.getInt("code") == 200 && result.optBoolean("nolyric", false)
                    && result.getJSONObject("lrc").getString("lyric").isEmpty()
                    && result.getJSONObject("tlyric").getString("lyric").isEmpty(),
                    "confirmed empty legacy response is marked as no lyrics");
        }

        for (JSONObject badLegacy : Arrays.asList(new JSONObject(),
                new JSONObject().put("lyric", "[00:01.00]Missing status"),
                new JSONObject().put("retcode", "invalid"),
                new JSONObject().put("retcode", 9),
                new JSONObject().put("retcode", 0).put("lyric", "[ar:Only metadata]"),
                new JSONObject().put("retcode", 0).put("lyric", 42),
                new JSONObject().put("retcode", -1901).put("code", 9),
                new JSONObject().put("retcode", 0).put("code", 9),
                new JSONObject().put("retcode", 9).put("code", 0))) {
            fallback = new LyricFake();
            fallback.modernResult = new JSONObject().put("lyric", "");
            fallback.legacyResult = badLegacy;
            expectLyricError("LikeHim", fallback, "malformed or failed legacy response");
        }
        fallback = new LyricFake();
        fallback.modernResult = new JSONObject().put("lyric", "");
        fallback.legacyError = new QQSource.ResolveException("network_error", "fixture");
        try {
            QQSource.resolveLyrics("LikeHim", fallback);
            throw new AssertionError("legacy failure after empty modern result must remain an error");
        } catch (QQSource.ResolveException expected) {
            that("network_error".equals(expected.code), "legacy network failure retains its typed error");
        }

        for (String id : Arrays.asList(null, "", "123456789", "qq:2640855415", "qq:", "bad/slash", "null")) {
            LyricFake invalid = new LyricFake();
            expectLyricError(id, invalid, "invalid or numeric catalog ID");
            that(invalid.modernCalls == 0 && invalid.legacyCalls == 0, "invalid ID is rejected before network");
        }

        LyricFake cancelled = new LyricFake();
        cancelled.modernInterrupt = true;
        try {
            QQSource.resolveLyrics("LikeHim", cancelled);
            throw new AssertionError("interrupted modern request must propagate");
        } catch (InterruptedException expected) {
            that(cancelled.modernCalls == 1 && cancelled.legacyCalls == 0,
                    "interrupted modern request never invokes legacy");
        } finally { Thread.interrupted(); }

        cancelled = new LyricFake();
        cancelled.modernCancel = true;
        try {
            QQSource.resolveLyrics("LikeHim", cancelled);
            throw new AssertionError("cancelled modern request must propagate");
        } catch (java.util.concurrent.CancellationException expected) {
            that(cancelled.modernCalls == 1 && cancelled.legacyCalls == 0,
                    "runtime cancellation never invokes legacy");
        }

        cancelled = new LyricFake();
        Thread.currentThread().interrupt();
        try {
            QQSource.resolveLyrics("LikeHim", cancelled);
            throw new AssertionError("active interruption must propagate");
        } catch (InterruptedException expected) {
            that(cancelled.modernCalls == 0 && cancelled.legacyCalls == 0,
                    "active interruption stops before provider requests");
        } finally { Thread.interrupted(); }

        cancelled = new LyricFake();
        cancelled.interruptAfterModern = true;
        try {
            QQSource.resolveLyrics("LikeHim", cancelled);
            throw new AssertionError("interruption during modern request must propagate");
        } catch (InterruptedException expected) {
            that(cancelled.modernCalls == 1 && cancelled.legacyCalls == 0,
                    "active interruption after modern prevents fallback");
        } finally { Thread.interrupted(); }

        cancelled = new LyricFake();
        cancelled.interruptDuringLegacy = true;
        try {
            QQSource.resolveLyrics("LikeHim", cancelled);
            throw new AssertionError("interruption during a failed legacy read must propagate");
        } catch (InterruptedException expected) {
            that(cancelled.legacyCalls == 1, "legacy transport failure preserves pending interruption");
        } finally { Thread.interrupted(); }

        lyricTextDecoding();
    }

    private static void lyricTextDecoding() {
        that("[00:01.00]Hello".equals(QQSource.lyricText("WzAwOjAxLjAwXUhlbGxv")),
                "base64 UTF-8 lyrics are decoded");
        that("[00:01.00]你好".equals(QQSource.lyricText("[00:01.00]你好")),
                "raw Unicode lyrics are preserved");
        that("Love".equals(QQSource.lyricText("Love")) && "test".equals(QQSource.lyricText("test")),
                "ambiguous literal words are not corrupted as base64");
        that("Hello".equals(QQSource.lyricText("SGVsbG8=")) && "A".equals(QQSource.lyricText("QQ==")),
                "canonical UTF-8 base64 also covers single-word and single-character lyrics");
        that("QR==".equals(QQSource.lyricText("QR==")), "base64 with nonzero padding bits is preserved");
        that("&#xD800;".equals(QQSource.lyricText("&#xD800;")) && "&#x110000;".equals(QQSource.lyricText("&#x110000;")),
                "out-of-range code points and lone surrogates are preserved");
        that("&#91;".equals(QQSource.lyricText("&amp;#91;")), "entity decoding is single pass");
        that("/w==".equals(QQSource.lyricText("/w==")), "invalid UTF-8 base64 is not decoded lossily");
        that("[00:01.00]A & B\nC".equals(QQSource.lyricText("&#91;00&#58;01&#46;00&#93;A &amp; B&#10;C")),
                "decimal and named HTML entities decode in lyrics");
        that("[00:01.00]Hi".equals(QQSource.lyricText("&#x5b;00&#x3a;01&#x2e;00&#x5d;Hi")),
                "hexadecimal HTML entities decode in lyrics");
        that("".equals(QQSource.lyricText(null)) && "".equals(QQSource.lyricText(JSONObject.NULL))
                && "".equals(QQSource.lyricText(42)), "non-string lyric values are rejected");
    }

    private static void assertLyrics(JSONObject response, String original, String translation, String label) throws Exception {
        that(response.getInt("code") == 200 && !response.optBoolean("nolyric", false)
                && original.equals(response.getJSONObject("lrc").getString("lyric"))
                && translation.equals(response.getJSONObject("tlyric").getString("lyric")), label);
    }

    private static void expectLyricError(String mid, LyricFake api, String label) throws Exception {
        try {
            QQSource.resolveLyrics(mid, api);
            throw new AssertionError(label + " must be reported as an error");
        } catch (QQSource.ResolveException expected) {
            that(expected.code != null && !expected.code.isEmpty(), label + " has a typed error");
        }
    }

    private static final class LyricFake implements QQSource.LyricLookup {
        JSONObject modernResult = new JSONObject(), legacyResult = new JSONObject();
        QQSource.ResolveException modernError, legacyError;
        boolean modernInterrupt, modernCancel, interruptAfterModern, interruptDuringLegacy;
        int modernCalls, legacyCalls;
        String lastMid;

        public JSONObject modern(String mid) throws Exception {
            modernCalls++;
            lastMid = mid;
            if (modernInterrupt) throw new InterruptedException("fixture");
            if (modernCancel) throw new java.util.concurrent.CancellationException("fixture");
            if (interruptAfterModern) Thread.currentThread().interrupt();
            if (modernError != null) throw modernError;
            return modernResult;
        }

        public JSONObject legacy(String mid) throws Exception {
            legacyCalls++;
            lastMid = mid;
            if (interruptDuringLegacy) {
                Thread.currentThread().interrupt();
                throw new QQSource.ResolveException("network_error", "fixture");
            }
            if (legacyError != null) throw legacyError;
            return legacyResult;
        }
    }
    private static final class Fake implements QQSource.Lookup {
        final Map<String, JSONArray> results = new LinkedHashMap<>();
        final Map<String, JSONObject> details = new LinkedHashMap<>();
        final List<String> queries = new ArrayList<>(), detailCalls = new ArrayList<>(), noPurl = new ArrayList<>();
        final List<JSONObject> requests = new ArrayList<>();
        JSONArray sips = new JSONArray().put("https://a.qqmusic.qq.com/");
        int retcode, rowCode;
        boolean reverse, wrongRowMid, interruptSearch;
        String purlOverride;
        JSONObject flacRow;

        public JSONArray search(String query) {
            queries.add(query);
            if (interruptSearch) Thread.currentThread().interrupt();
            return results.getOrDefault(query, new JSONArray());
        }
        public JSONObject detail(String mid) { detailCalls.add(mid); return details.get(mid); }
        public JSONObject vkey(JSONObject params) throws Exception {
            requests.add(new JSONObject(params.toString()));
            String mid = params.getJSONArray("songmid").getString(0);
            JSONArray rows = new JSONArray(), files = params.getJSONArray("filename");
            for (int n = 0; n < files.length(); n++) {
                int i = reverse ? files.length() - 1 - n : n;
                String file = files.getString(i);
                if (flacRow != null && file.endsWith(".flac")) {
                    rows.put(flacRow);
                    continue;
                }
                rows.put(new JSONObject().put("filename", file).put("songmid", wrongRowMid ? "other" : mid)
                        .put("result", rowCode).put("purl", purlOverride != null ? purlOverride
                                : noPurl.contains(mid) ? "" : file + "?vkey=fixture"));
            }
            return new JSONObject().put("retcode", retcode).put("sip", sips).put("midurlinfo", rows);
        }
    }
}
