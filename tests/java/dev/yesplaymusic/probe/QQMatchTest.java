package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Checks recording identity separately from playback-only substitutes. */
final class QQMatchTest {
    private QQMatchTest() {}

    static void run() {
        titleAndVersionMatching();
        keywords();
        durationSelection();
        rankingAndCredits();
        conflictingVersions();
        conflictingLanguages();
        translatedTitles();
    }

    private static void titleAndVersionMatching() {
        for (String[] pair : new String[][]{
                {"晴天", "晴天"}, {"夜 曲", "夜曲"}, {"千本桜", "千本樱"}, {"Alive", "Alive"},
                {"帰ろう", "帰ろう (乘风归去)"}, {"帰ろう", "帰ろう (乘风归去|Explicit)"},
                {"Psycho, Pt. 2", "Psycho,Pt. 2 (Pt. 2|Explicit)"},
                {"Psycho, Pt. 2", "Psycho (Pt. 2|Explicit)"},
                {"粤语残片", "粤语残片"},
                {"A Rusty Dream (from Cyberpunk: Edgerunners 2)", "A Rusty Dream"}
        }) {
            assertTitleMatch(pair[0], pair[1], true);
        }
        for (String[] pair : new String[][]{
                {"FML", "Flashing Lights (Explicit)"}, {"花", "花火"}, {"FML", "My FML Life"},
                {"Alive", "Alive (Live)"}, {"粤语残片", "粤语残片 (白话版)"},
                {"粤语残片", "粤语残片 (国语版)"}, {"富士山下", "富士山下 (国语)"},
                {"Song", "Song (Pt. 2)"}, {"Song", "Song (Part 2)"},
                {"Psycho, Pt. 2", "Psycho, Pt. 2 (片段版)"}, {"Psycho, Pt. 2", "Psycho (Pt. 2) (Live)"}
        }) {
            assertTitleMatch(pair[0], pair[1], false);
        }

        String[] benignAnnotations = {"Explicit", "Clean", "Album Version", "Remastered Version", "Remastered 2011"};
        for (String benign : benignAnnotations) assertTitleMatch("Song", "Song (" + benign + ")", true);
        for (String tag : new String[]{
                "Live", "Remix", "Instrumental", "Acoustic", "Cover", "Flip", "Mix", "Edit", "Demo", "DJ",
                "Slowed", "Nightcore", "Bootleg", "Mashup", "Karaoke", "Unplugged", "Acapella", "HOOLIGANS VERSION",
                "现场", "現場", "翻唱", "伴奏", "純音樂", "演唱會", "清唱", "小樣", "混音", "加速", "降調",
                "女版", "男版", "白话版", "国语版", "普通话版", "粤语版", "片段版", "民谣版",
                "DJ Solstice晦朔版", "白话", "國語", "粵語"
        }) {
            String edition = "Song (" + tag + ")";
            assertTitleMatch("Song", edition, false);
            for (String benign : benignAnnotations) {
                for (String group : Arrays.asList(tag + "|" + benign, benign + "|" + tag)) {
                    String decorated = "Song (" + group + ")";
                    assertTitleMatch(edition, decorated, true);
                    assertTitleMatch("Song", decorated, false);
                }
            }
        }
        assertTitleMatch("Bound 2", "Bound 2 (Album Version|Explicit)", true);

        for (String tag : Arrays.asList("remix", "live", "mix", "dj")) {
            for (String adjacent : Arrays.asList("歌手" + tag, tag + "歌手")) {
                assertTitleMatch("Song", "Song (" + adjacent + ")", false);
                that(QQMatch.LATIN_TAG.matcher(adjacent).find(), "version tag at Han boundary: " + adjacent);
            }
            that(!QQMatch.LATIN_TAG.matcher("x" + tag + "2").find(), "ASCII word still shields tag: " + tag);
        }

        for (String attribution : new String[]{
                "from Soundtrack", "feat. B", "ft. B", "featuring B", "with B",
                "prod. Metro", "prod by Metro", "theme from Series", "Original Soundtrack", "OST"
        }) {
            assertTitleMatch("Song", "Song (" + attribution + ")", true);
            assertTitleMatch("Song", "Song (" + attribution + " Live)", false);
            assertTitleMatch("Song", "Song (" + attribution + ") (Remix)", false);
        }
    }

    private static void assertTitleMatch(String left, String right, boolean matches) {
        that(QQMatch.sameRecordingTitle(left, right) == matches
                        && QQMatch.sameRecordingTitle(right, left) == matches,
                "recording-title match should be " + matches + " in both directions: " + left + " / " + right);
    }

    private static void keywords() {
        that("Song - Artist A / Artist B".equals(QQMatch.keyword("Song", "Artist A / Artist B")),
                "UNM keyword joins title and artists with hyphen");
        that("Song".equals(QQMatch.keyword("Song", "")), "keyword without artist keeps title");
        for (String[] row : new String[][]{
                {"FML (Explicit)", "Kanye West / The Weeknd", "FML - Kanye West"},
                {"Famous (Explicit)", "Ye (侃爷)", "Famous - Ye"},
                {"Bound 2 (Album Version|Explicit)", "Kanye West / Charlie Wilson", "Bound 2 - Kanye West"},
                {"Famous (Live)", "Ye (侃爷)", "Famous (Live) - Ye"},
                {"CARNIVAL (HOOLIGANS VERSION)", "¥$ / Kanye West / Ty Dolla $ign", "CARNIVAL (HOOLIGANS VERSION) - ¥$"},
                {"Back In Black", "AC/DC", "Back In Black - AC/DC"}
        }) {
            that(row[2].equals(QQMatch.fallbackKeyword(row[0], row[1])), "fallback keyword: " + row[2]);
        }
    }

    private static void durationSelection() {
        QQMatch.Song preview = song("Song", "Artist", 30_000);
        QQMatch.Song full = song("Song", "Artist", 210_000);
        that(select(song("Song", "Artist", 0), Arrays.asList(preview, full)).equals(Collections.singletonList(full)),
                "an absent target duration cannot make a 30-second preview eligible");
        that(select(preview, Collections.singletonList(preview)).equals(Collections.singletonList(preview)),
                "a catalog track whose duration is 30 seconds can match a 30-second recording");
        // Both signs exercise each documented tolerance boundary. The input is in reverse tier order.
        for (long[] limits : new long[][]{{100_000, 10_000}, {150_000, 15_000}, {240_000, 15_000}}) {
            long duration = limits[0];
            for (int sign : new int[]{-1, 1}) {
                QQMatch.Song unknown = song("Song", "Artist", 0);
                QQMatch.Song near = song("Song", "Artist", duration + sign * 5_000);
                QQMatch.Song drift = song("Song", "Artist", duration + sign * limits[1]);
                QQMatch.Song pastDrift = song("Song", "Artist", duration + sign * (limits[1] + 1));
                List<QQMatch.Song> pool = Arrays.asList(preview, pastDrift, unknown, drift, near);
                that(select(song("Song", "Artist", duration), pool).equals(Arrays.asList(near, drift, unknown)),
                        "exact, drift and unknown duration tiers: " + duration + " / " + sign);
            }
        }
        for (long[] durations : new long[][]{{65_500, 60_000}, {60_000, 65_500}, {65_499, 59_999}, {59_999, 65_499}}) {
            QQMatch.Song target = song("Song", "Artist", durations[0]);
            QQMatch.Song hit = song("Song", "Artist", durations[1]);
            that(!select(target, Collections.singletonList(hit)).isEmpty() == (Math.min(durations[0], durations[1]) == 60_000),
                    "both recordings must meet the one-minute drift floor: " + Arrays.toString(durations));
        }
        QQMatch.Song shorter = song("Song", "Artist", 100_000);
        QQMatch.Song longer = song("Song", "Artist", 111_000);
        that(select(shorter, Collections.singletonList(longer)).isEmpty()
                        && select(longer, Collections.singletonList(shorter)).equals(Collections.singletonList(shorter)),
                "the drift percentage is relative to the target duration");

    }

    private static void rankingAndCredits() {
        QQMatch.Song target = song("Song", "Lead", "Studio Album", 222_400);
        QQMatch.Song studio = song("Song", "Lead", "Studio Album", 222_000);
        QQMatch.Song renamedLead = song("Song", "New Artist Name", "Studio Album", 222_000);
        for (QQMatch.Song other : Arrays.asList(
                song("Song", "Lead", "Anthology", 222_000),
                song("Song", "Lead", "Studio Album", 211_000))) {
            List<QQMatch.Song> expected = Arrays.asList(studio, other);
            that(select(target, expected).equals(expected)
                            && select(target, Arrays.asList(other, studio)).equals(expected),
                    "a studio recording with all evidence ranks first regardless of provider order");
        }
        List<QQMatch.Song> tied = Arrays.asList(song("Song", "Lead", "Studio Album", 222_000), studio);
        that(select(target, tied).equals(tied), "equal scores preserve provider order");
        that(select(target, Collections.singletonList(renamedLead)).equals(Collections.singletonList(renamedLead)),
                "album and close duration can establish an exact-title playback match for a renamed artist");
        that(select(target, Arrays.asList(renamedLead, studio)).equals(Collections.singletonList(studio)),
                "after finding a verified lead, a conflicting credit cannot become a fallback");
        that(QQMatch.select(target, Arrays.asList(renamedLead, studio), s -> s, true)
                        .equals(Collections.singletonList(studio)),
                "a renamed artist needs a lead alias for an account mapping");

        QQMatch.Song duet = song("Song", "Lead / Guest", "Studio Album", 222_400);
        QQMatch.Song wrongDuet = song("Song", "Other Lead / Guest", "Studio Album", 222_000);
        for (boolean reverse : new boolean[]{false, true}) {
            that(QQMatch.select(duet, Arrays.asList(wrongDuet, studio), s -> s, reverse)
                            .equals(Collections.singletonList(studio)),
                    "a shared guest cannot match two different lead artists");
        }

        QQMatch.Song aliasHit = song("新宝岛", "sakanaction", 305_000);
        QQMatch.Song otherCover = song("新宝岛", "Cover", 305_000);
        for (QQMatch.Song withAlias : Arrays.asList(
                new QQMatch.Song("新宝岛", "サカナクション", "", Arrays.asList("Sakanaction", "鱼韵"),
                        Collections.emptyList(), 305_000),
                new QQMatch.Song("新宝岛", "サカナクション", "", Collections.emptyList(),
                        Collections.singletonList(new ArtistAliases.Member("サカナクション", "artist1",
                                Collections.singletonList("Sakanaction"))), 305_000))) {
            List<QQMatch.Song> pool = Arrays.asList(otherCover, aliasHit);
            that(select(withAlias, pool).equals(Collections.singletonList(aliasHit))
                            && QQMatch.select(withAlias, pool, s -> s, true).equals(Collections.singletonList(aliasHit)),
                    "track and member aliases match the original artist and exclude the cover");
        }
        for (String[] artists : new String[][]{
                {"米津玄師", "米津玄师"}, {"藤井風", "藤井风"}, {"Lead / Guest", "Lead"},
                {"鱼韵", "魚韵"}, {"¥$", "¥$"}
        }) {
            QQMatch.Song matching = song("Song", artists[1], 200_000);
            that(QQMatch.select(song("Song", artists[0], 200_000), Collections.singletonList(matching), s -> s, true)
                            .equals(Collections.singletonList(matching)), "real artist credit overlap: " + Arrays.toString(artists));
        }
        for (String artist : Arrays.asList("", "Unknown Artist", "未知歌手", "Various Artists", "群星")) {
            QQMatch.Song placeholder = song("Song", artist, 200_000);
            List<QQMatch.Song> pool = Collections.singletonList(placeholder);
            that(select(placeholder, pool).isEmpty() && QQMatch.select(placeholder, pool, s -> s, true).isEmpty(),
                    "placeholder artist without an album cannot identify the recording: " + artist);
        }
    }

    private static void conflictingVersions() {
        for (String[] versions : new String[][]{
                {"Song", "Song (Nova Remix)", "Studio Album"},
                {"Song (Nova Remix)", "Song (Other Remix)", "Studio Album"},
                {"Song (Nova Remix)", "Song", "Studio Album"},
                {"Live Today", "Live Today (Live)", "Studio Album"},
                {"Song", "Song", "Live at Civic Hall"},
                {"Song (Clean)", "Song (Explicit)", "Studio Album"},
                {"Song (2011 Remaster)", "Song (2019 Remaster)", "Studio Album"}
        }) {
            QQMatch.Song target = song(versions[0], "Lead", "Studio Album", 220_000);
            QQMatch.Song correct = song(versions[0], "Lead", "Studio Album", 221_000);
            QQMatch.Song wrong = song(versions[1], "Lead", versions[2], 220_000);
            for (boolean reverse : new boolean[]{false, true}) {
                that(QQMatch.select(target, Collections.singletonList(wrong), s -> s, reverse).isEmpty(),
                        "no eligible match when the only result is another version: " + Arrays.toString(versions));
                for (List<QQMatch.Song> pool : Arrays.asList(Arrays.asList(wrong, correct), Arrays.asList(correct, wrong))) {
                    that(QQMatch.select(target, pool, s -> s, reverse).equals(Collections.singletonList(correct)),
                            "a wrong version cannot become a fallback: " + Arrays.toString(versions));
                }
            }
        }
    }

    private static void translatedTitles() {
        for (String[] names : new String[][]{{"微光", "A Little Light"}, {"青い空", "Blue Sky"}}) {
            String name = names[0];
            String display = name + " (" + names[1] + ")";
            QQMatch.Song bare = song(name, "Lead", "Record", 228_000);
            QQMatch.Song translated = song(display, "Lead", "Record", 228_570);
            QQMatch.Song qq = new QQMatch.Song(display, "Lead", "Record", Collections.emptyList(),
                    Collections.emptyList(), 228_570, display);
            for (boolean reverse : new boolean[]{false, true}) {
                QQMatch.Song source = reverse ? bare : translated;
                QQMatch.Song destination = reverse ? translated : bare;
                that(QQMatch.select(source, Collections.singletonList(destination), s -> s, reverse)
                                .equals(Collections.singletonList(destination)),
                        "a NetEase subtitle can identify the same QQ recording in either direction");
                that(QQMatch.select(reverse ? qq : bare, Collections.singletonList(reverse ? bare : qq), s -> s, reverse)
                                .size() == 1, "the same proof applies to a QQ subtitle");
            }
            for (QQMatch.Song conflict : Arrays.asList(
                    song(name, "Other", "Record", 228_000),
                    song(name, "Lead", "Other", 228_000),
                    song(name, "Lead", "Record", 0),
                    song(name, "Lead", "Record", 220_000),
                    song(name + " (Different Light)", "Lead", "Record", 228_000),
                    song(name + " (Live)", "Lead", "Record", 228_000),
                    song(name + " (Nova Remix)", "Lead", "Record", 228_000))) {
                that(select(translated, Collections.singletonList(conflict)).isEmpty()
                                && QQMatch.select(conflict, Collections.singletonList(translated), s -> s, true).isEmpty(),
                        "subtitle cannot erase conflicting or missing recording evidence: " + conflict.title);
            }
            for (String suffix : new String[]{"Movement I", "Overture", "Finale", "Part II", "Live", "Nova Remix"}) {
                QQMatch.Song edition = song(name + " (" + suffix + ")", "Lead", "Record", 228_000);
                that(select(edition, Collections.singletonList(bare)).isEmpty(), "edition must survive: " + suffix);
            }
        }
    }

    private static void conflictingLanguages() {
        QQMatch.Song unmarked = song("K歌之王", "陈奕迅", "打得火热", 222_400);
        QQMatch.Song cantonese = song("K歌之王 (粤语)", "陈奕迅", "打得火热", 222_000);
        QQMatch.Song mandarin = song("K歌之王 (国语)", "陈奕迅", "打得火热", 222_000);
        for (boolean reverse : new boolean[]{false, true}) {
            that(QQMatch.select(unmarked, Collections.singletonList(cantonese), s -> s, reverse)
                            .equals(Collections.singletonList(cantonese)),
                    "one-sided language annotation can match with independent album and lead evidence");
            that(QQMatch.select(cantonese, Arrays.asList(mandarin, unmarked), s -> s, reverse)
                            .equals(Collections.singletonList(unmarked)),
                    "an explicit language rules out a candidate that explicitly names another language");
            for (List<QQMatch.Song> pool : Arrays.asList(Arrays.asList(cantonese, mandarin), Arrays.asList(mandarin, cantonese))) {
                that(QQMatch.select(unmarked, pool, s -> s, reverse).isEmpty(),
                        "same album and duration cannot disambiguate competing languages");
            }
        }
    }

    private static List<QQMatch.Song> select(QQMatch.Song target, List<QQMatch.Song> candidates) {
        return QQMatch.select(target, candidates, s -> s, false);
    }

    private static QQMatch.Song song(String title, String artist, long duration) {
        return song(title, artist, "", duration);
    }

    private static QQMatch.Song song(String title, String artist, String album, long duration) {
        return new QQMatch.Song(title, artist, album, Collections.emptyList(), Collections.emptyList(), duration);
    }
}
