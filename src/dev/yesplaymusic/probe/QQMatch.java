package dev.yesplaymusic.probe;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cross-catalog recording selection shared by playback and NetEase library actions. */
public final class QQMatch {
    private QQMatch() {}

    /** Maximum duration gap allowed when selecting a cross-source recording. */
    public static final long UNM_DURATION_MS = 5000;
    private static final int CLOSE_DURATION_SCORE = 20;

    // Traditional Chinese / Japanese shinjitai forms that NetEase keeps but QQ often lists in simplified form
    // (米津玄師 vs 米津玄师, 宇多田 titles, 桜 vs 樱). Index-aligned: FOLD_FROM[i] becomes FOLD_TO[i].
    private static final String FOLD_FROM =
            "粵臺閩場風颯飄師戀愛夢東樂楽聲時間語見會來説說傳伝長開門話電國學體氣気歲歳鳥書紅綠緑藍黃雲戰戦櫻桜憶獨歡戲劇線經経結給終繪絵續続練編聽聴誰讀読變変淚涙輝達遠運過還進邊辺邉鐘銀鏡陽陰隣鄰際難願顔顏題飛館魚鳴麗黒實実對対歸帰廣広應応惡悪搖揺晩樣様歩滿満燒焼發発髪髮竜龍緣縁藥薬覺覚觀観譯訳讓譲贈輕軽轉転鐵鉄錄録黙島嶋橋濱浜澤沢齋斎髙優宮葉華慶賀謝從従鬥闘舊壽圓円團団圍爾彌禮顯顕頭頂順須領頼賴騎驗験驚鬱鷹鶴黨齒歯龜亀蟲螢蛍衛裝複覇親觸計記許詩試詞認誕調談請論諾謎講識議護讃讚豐豊貝負貨貴買賣売費資賞質趙跡車軌軍輪辭農這連週遊遙適選遺鄉郷酔釋釈針鈴鋼錯鍵鎖閃閉閑關関陣陸險険隱隠雖雙雞離靈霊靜響頁飯飲養餘馬駆驅騒騷驛駅鳳鴉鶯鷲齢齡罵羅義習聖聞聯職脳腦臉興舉挙艦莊荘萬葉蓮蔵處処號補製規視覽覧約紙級純細紡統絆絡縛織繋繫纏罰網綺総總緒緊綿縦縱績樹權権歷歴殘殺淨浄涼淺減測湯溫漢潔澀渋灣濃灑為爲無煙熱燈營営爭牽狀獄獅現環產産畫當疊畳療癒盜盡監盤眞砕確禍禪稱種穩穏積窓竊競筆節範築簡籠糧紀納紋紛組絃絕絶絲継繼縮後裡裏個們嗎麼與劍剣帶帯獸獣";
    private static final String FOLD_TO =
            "粤台闽场风飒飘师恋爱梦东乐乐声时间语见会来说说传传长开门话电国学体气气岁岁鸟书红绿绿蓝黄云战战樱樱忆独欢戏剧线经经结给终绘绘续续练编听听谁读读变变泪泪辉达远运过还进边边边钟银镜阳阴邻邻际难愿颜颜题飞馆鱼鸣丽黑实实对对归归广广应应恶恶摇摇晚样样步满满烧烧发发发发龙龙缘缘药药觉觉观观译译让让赠轻轻转转铁铁录录默岛岛桥滨滨泽泽斋斋高优宫叶华庆贺谢从从斗斗旧寿圆圆团团围尔弥礼显显头顶顺须领赖赖骑验验惊郁鹰鹤党齿齿龟龟虫萤萤卫装复霸亲触计记许诗试词认诞调谈请论诺谜讲识议护赞赞丰丰贝负货贵买卖卖费资赏质赵迹车轨军轮辞农这连周游遥适选遗乡乡醉释释针铃钢错键锁闪闭闲关关阵陆险险隐隐虽双鸡离灵灵静响页饭饮养余马驱驱骚骚驿驿凤鸦莺鹫龄龄骂罗义习圣闻联职脑脑脸兴举举舰庄庄万叶莲藏处处号补制规视览览约纸级纯细纺统绊络缚织系系缠罚网绮总总绪紧绵纵纵绩树权权历历残杀净净凉浅减测汤温汉洁涩涩湾浓洒为为无烟热灯营营争牵状狱狮现环产产画当叠叠疗愈盗尽监盘真碎确祸禅称种稳稳积窗窃竞笔节范筑简笼粮纪纳纹纷组弦绝绝丝继继缩后里里个们吗么与剑剑带带兽兽";
    // ASCII boundaries rather than \b: Android's ICU regex treats Han characters as word chars,
    // which would hide tags glued to CJK names like "陈君豪Remix".
    static final Pattern LATIN_TAG = Pattern.compile(
            "(?<![a-z0-9])(live|remix|instrumental|acoustic|sped[ -]up|cover|flip|mix|edit|demo|dj|slowed|nightcore|bootleg|mashup|karaoke|unplugged|acapella|a[ -]cappella|cantonese|mandarin|japanese|korean|english)(?![a-z0-9])");
    private static final String[] CJK_TAGS = {
            "伴奏", "翻唱", "纯音乐", "现场", "演唱会", "清唱", "小样", "混音", "加速", "降调", "电音",
            "粤语", "广东话", "白话", "国语", "普通话", "闽南语", "台语", "日语", "日文", "英语", "英文", "韩语", "韩文",
            "女版", "男版", "女声", "男声", "女生版", "男生版", "烟嗓", "片段", "高潮版", "铃声", "戏腔"
    };
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]");
    private static final Pattern SYMBOL_CHAR = Pattern.compile("\\p{S}");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final String SYMBOL_PREFIX = "\u0000";
    private static final Pattern ARTIST_SPLIT = Pattern.compile(
            "(?i)\\s+/\\s+|\\s*[、;；]\\s*|\\s+(?:feat\\.?|ft\\.?|featuring|with|vs\\.?)\\s+");
    private static final Pattern BRACKET = Pattern.compile("[（(\\[【]([^）)\\]】]+)[）)\\]】]");
    private static final Pattern BENIGN = Pattern.compile(
            "(?i)^(?:explicit|clean|album version|single version|remaster(?:ed)?(?: (?:\\d{4}|version))?|\\d{4} remaster(?:ed)?|原版|完整版|专辑版|正式版)$");
    private static final Pattern ATTRIBUTION = Pattern.compile(
            "(?i)^(?:(?:from|feat|ft|featuring|with|theme\\s+from|prod\\s+by)\\s+|(?:feat|ft|prod)\\.\\s*\\S|(?:original\\s+soundtrack|ost)(?![a-z0-9]))");
    private static final Pattern LANGUAGE_SEGMENT = Pattern.compile(
            "^(?:cantonese|mandarin|japanese|korean|english|粤语|广东话|白话|国语|普通话|闽南语|台语|日语|日文|英语|英文|韩语|韩文)$");
    private static final Set<String> LANGUAGE_TAGS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "cantonese", "mandarin", "japanese", "korean", "english", "白话", "闽南语", "台语")));
    private static final Pattern CJK = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]");
    private static final Pattern LATIN_SUBTITLE = Pattern.compile("[\\p{IsLatin}][\\p{IsLatin}\\p{M}\\p{P} ]*");
    private static final Pattern EDITION = Pattern.compile(
            "\\d|(?<![a-z0-9])(?:pt|part|vol|chapter|disc|ver|version|edition|reprise|intro|outro|"
                    + "short|extended|tv|radio|size|piano|strings|orchestral|arrange|inst|vocal|concert|tour|session|"
                    + "solo|duet|take|recording|deluxe|bonus|rework|dub|remake|movement|overture|finale|"
                    + "ii|iii|iv)(?![a-z0-9])|^[上下中前后]$|第.+[部章话]|巡演|公演|再录|"
                    + "ライブ|カバー|カラオケ|オルゴール|弾き語り|インスト|ピアノ|钢琴|纯音|演奏|伴唱");

    private static final Pattern CONTENT = Pattern.compile("[（(\\[【|]\\s*(clean|explicit)\\s*(?=[）)\\]】|])");
    private static final Pattern MASTER = Pattern.compile("(\\d{4}) remaster(?:ed)?|remaster(?:ed)? (\\d{4})");
    private static final Pattern ALBUM_EDITION = Pattern.compile(
            "(?<![a-z0-9])(?:live(?: at| in| from| recording| version|$|[)\\]])|concert|remix(?:es)?|mix|"
                    + "karaoke|instrumental|piano|unplugged|acoustic|demo)(?![a-z0-9])"
                    + "|现场|演唱会|伴奏|钢琴|混音|纯音乐|ライブ|カラオケ");
    private static final Pattern COVER_ALBUM = Pattern.compile("(?<![a-z0-9])covers?(?![a-z0-9])|翻唱");
    private static final Pattern NAMED_MIX = Pattern.compile("(?<![a-z0-9])(?:remix|mix)(?![a-z0-9])|混音");
    private static final Pattern GENERIC_MIX = Pattern.compile("original|album|single|club");

    /** Normalize the target once, including the lead's own aliases, never a guest's aliases. */
    static final class Song {
        final String title;
        final String qqOriginalTitle;
        final String artist;
        final String album;
        final Set<String> lead;
        final String name, subtitleBase, release, content, master;
        final Set<String> tags;
        final boolean editionAlbum, coverAlbum;
        final long duration;

        Song(String title, String artist, String album, List<String> artistAliases,
             List<ArtistAliases.Member> artistMembers, long duration) {
            this(title, artist, album, artistAliases, artistMembers, duration, "");
        }

        Song(String title, String artist, String album, List<String> artistAliases,
             List<ArtistAliases.Member> artistMembers, long duration, String qqOriginalTitle) {
            this.title = title;
            this.qqOriginalTitle = qqOriginalTitle;
            this.artist = artist;
            this.album = album == null ? "" : album;
            this.duration = duration;
            lead = leadArtistTokens(artist, artistAliases, artistMembers);
            name = mainTitle(title);
            String base = hasSubtitle(title) ? cleanSearchTitle(title) : title;
            subtitleBase = !base.equals(title) && title.startsWith(base) && !mainTitle(base).equals(name) ? base : "";
            release = mainTitle(this.album);
            tags = versionTags(title);
            String metadata = fold(title + " " + this.album);
            Matcher label = CONTENT.matcher(metadata);
            content = label.find() ? label.group(1) : "";
            Matcher year = MASTER.matcher(metadata);
            master = year.find() ? year.group().replaceAll("[^0-9]", "") : "";
            String albumText = fold(this.album);
            editionAlbum = ALBUM_EDITION.matcher(albumText).find();
            coverAlbum = COVER_ALBUM.matcher(albumText).find();
        }

        static Song of(Track track) {
            return new Song(track.title, track.artist, track.album,
                    track.artistAliases, track.artistMembers, track.duration, track.qqOriginalTitle);
        }

        boolean sameLead(Song other) {
            return !Collections.disjoint(lead, other.lead);
        }

        boolean hasNamedVersion() {
            Matcher parts = BRACKET.matcher(fold(title));
            while (parts.find()) {
                for (String part : parts.group(1).split("\\|")) {
                    if (namedVersion(part.trim())) return true;
                }
            }
            int suffix = title.lastIndexOf(" - ");
            return suffix > 0 && namedVersion(fold(title.substring(suffix + 3)).trim());
        }

        private static boolean namedVersion(String label) {
            if (BENIGN.matcher(label).matches()) return false;
            boolean edition = label.endsWith("版");
            String stem = edition ? label.substring(0, label.length() - 1) : label;
            Matcher mix = NAMED_MIX.matcher(stem);
            if (mix.find()) {
                stem = mix.replaceAll("").trim();
                if (GENERIC_MIX.matcher(stem).matches()) return false;
            } else if (!edition || Arrays.asList(CJK_TAGS).contains(label)) {
                return false;
            }
            return !normalize(stem).isEmpty() && versionTags(stem).isEmpty() && !EDITION.matcher(stem).find();
        }

        boolean hasVersionLabel() {
            Matcher parts = BRACKET.matcher(title);
            while (parts.find()) {
                if (!versionTags(parts.group(1)).isEmpty()) return true;
            }
            int suffix = title.lastIndexOf(" - ");
            return suffix > 0 && !versionTags(title.substring(suffix + 3)).isEmpty();
        }

        boolean conflictsWith(Song other) {
            return (!content.isEmpty() && !other.content.isEmpty() && !content.equals(other.content))
                    || (!master.isEmpty() && !other.master.isEmpty() && !master.equals(other.master));
        }

        boolean matchesDetail(Song detail) {
            return sameLead(detail) && sameAlbumTrack(detail);
        }

        boolean sameAlbumTrack(Song detail) {
            return name.equals(detail.name) && tags.equals(detail.tags)
                    && release.equals(detail.release) && !conflictsWith(detail)
                    && duration / 1000 == detail.duration / 1000;
        }
    }

    private static String fold(String text) {
        String folded = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(folded.length());
        for (int i = 0; i < folded.length(); i++) {
            char c = folded.charAt(i);
            int index = c < 0x3400 ? -1 : FOLD_FROM.indexOf(c);
            result.append(index < 0 ? c : FOLD_TO.charAt(index));
        }
        return result.toString();
    }

    private static String normalize(String text) {
        return NON_WORD.matcher(fold(text)).replaceAll("");
    }

    static String normalizeArtistToken(String text) {
        String normalized = normalize(text);
        if (!normalized.isEmpty()) return normalized;
        String collapsed = WHITESPACE.matcher(fold(text)).replaceAll("");
        if (!collapsed.isEmpty() && SYMBOL_CHAR.matcher(collapsed).find()) {
            return SYMBOL_PREFIX + collapsed;
        }
        return "";
    }

    static boolean hasSubtitle(String title) {
        return BRACKET.matcher(title).find() && CJK.matcher(title).find();
    }

    private static String cleanSearchTitle(String title) {
        String raw = title.trim();
        if (raw.isEmpty()) return "";
        Matcher brackets = BRACKET.matcher(raw);
        StringBuffer result = new StringBuffer();
        while (brackets.find()) {
            String head = raw.substring(0, brackets.start());
            List<String> kept = new ArrayList<>();
            for (String part : brackets.group(1).split("[|｜]")) {
                String segment = fold(part).trim();
                if (ignorableSegment(segment, head, false, true)) continue;
                kept.add(part.trim());
            }
            String replacement = kept.isEmpty() ? "" : "(" + String.join("|", kept) + ")";
            brackets.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        brackets.appendTail(result);
        String cleaned = WHITESPACE.matcher(result.toString()).replaceAll(" ").trim();
        return cleaned.isEmpty() ? raw : cleaned;
    }

    static TreeSet<String> versionTags(String value) {
        String text = fold(value);
        Matcher latin = LATIN_TAG.matcher(text);
        TreeSet<String> tags = new TreeSet<>();
        while (latin.find()) tags.add(latin.group(1).replace(' ', '-'));
        for (String tag : CJK_TAGS) {
            if (!text.contains(tag)) continue;
            if ("现场".equals(tag) || "演唱会".equals(tag)) tags.add("live");
            else if ("粤语".equals(tag) || "广东话".equals(tag)) tags.add("cantonese");
            else if ("国语".equals(tag) || "普通话".equals(tag)) tags.add("mandarin");
            else if ("日语".equals(tag) || "日文".equals(tag)) tags.add("japanese");
            else if ("英语".equals(tag) || "英文".equals(tag)) tags.add("english");
            else if ("韩语".equals(tag) || "韩文".equals(tag)) tags.add("korean");
            else tags.add(tag);
        }
        Matcher brackets = BRACKET.matcher(text);
        while (brackets.find()) {
            for (String part : brackets.group(1).split("\\|")) {
                String segment = part.trim();
                if (segment.endsWith("版") && !BENIGN.matcher(segment).matches()) {
                    tags.add("ver:" + normalize(segment));
                }
            }
        }
        return tags;
    }

    /** Main title with ignorable bracket segments removed; QQ joins subtitles as "(Pt. 2|Explicit)". */
    private static String mainTitle(String title) {
        return mainTitle(title, false);
    }

    private static String mainTitle(String title, boolean stripLanguage) {
        String text = fold(title);
        Matcher brackets = BRACKET.matcher(text);
        StringBuilder result = new StringBuilder();
        int last = 0;
        while (brackets.find()) {
            result.append(text, last, brackets.start());
            last = brackets.end();
            List<String> kept = new ArrayList<>();
            for (String segment : brackets.group(1).split("\\|")) {
                String trimmed = segment.trim();
                if (!trimmed.isEmpty() && !ignorableSegment(trimmed, result, stripLanguage, false)) kept.add(trimmed);
            }
            if (!kept.isEmpty()) result.append('(').append(String.join("|", kept)).append(')');
        }
        result.append(text.substring(last));
        return normalize(result.toString());
    }

    /** Edition markers, attributions, CJK translations and a repeat of the title's own ending carry no recording identity. */
    private static boolean ignorableSegment(String segment, CharSequence titleSoFar, boolean stripLanguage,
                                            boolean stripLatinSubtitle) {
        if (BENIGN.matcher(segment).matches()) return true;
        if (stripLanguage && LANGUAGE_SEGMENT.matcher(segment).matches()) return true;
        if (!versionTags(segment).isEmpty()) return false;
        if (ATTRIBUTION.matcher(segment).lookingAt()) {
            return !segment.startsWith("with ") || !EDITION.matcher(segment).find();
        }
        if (!segment.endsWith("版") && !EDITION.matcher(segment).find()) {
            if (CJK.matcher(segment).find()) return true;
            if (stripLatinSubtitle && CJK.matcher(titleSoFar).find() && LATIN_SUBTITLE.matcher(segment).matches()) return true;
        }
        String head = normalize(titleSoFar.toString()), tail = normalize(segment);
        return !tail.isEmpty() && head.length() > tail.length() && head.endsWith(tail);
    }

    static boolean sameRecordingTitle(String left, String right) {
        String a = mainTitle(left), b = mainTitle(right);
        return !a.isEmpty() && a.equals(b) && versionTags(left).equals(versionTags(right));
    }

    private static boolean sameTitleExceptLanguage(Song left, Song right) {
        Set<String> leftOther = new LinkedHashSet<>(left.tags);
        Set<String> rightOther = new LinkedHashSet<>(right.tags);
        boolean leftHasLang = leftOther.removeAll(LANGUAGE_TAGS);
        boolean rightHasLang = rightOther.removeAll(LANGUAGE_TAGS);
        if (leftHasLang == rightHasLang || !leftOther.equals(rightOther)) return false;
        String name = mainTitle(left.title, true);
        return !name.isEmpty() && name.equals(mainTitle(right.title, true));
    }

    /** UNM search keyword: "title - artist1 / artist2". */
    public static String keyword(String title, String artist) {
        String name = title.trim();
        String names = artist.trim();
        return names.isEmpty() ? name : name + " - " + names;
    }

    /** Keep the original spelling and version markers when searching by lead artist. */
    static String fallbackKeyword(String title, String artist) {
        String cleanedTitle = cleanSearchTitle(title);
        String rawArtist = artist.trim();
        int separator = rawArtist.indexOf(" / ");
        String lead = separator > 0 ? rawArtist.substring(0, separator).trim() : rawArtist;
        if (!lead.isEmpty()) {
            String stripped = WHITESPACE.matcher(BRACKET.matcher(lead).replaceAll(" ")).replaceAll(" ").trim();
            if (!stripped.isEmpty()) lead = stripped;
        }
        return keyword(cleanedTitle, lead);
    }

    /** Search hints have no playback authority until the catalog details verify them. */
    static final class Selection<T> {
        final List<T> matches = new ArrayList<>();
        final List<T> unconfirmed = new ArrayList<>();
        T detail;

        T releaseToCheck() {
            return matches.isEmpty() && unconfirmed.size() == 1 ? unconfirmed.get(0) : null;
        }
    }

    private static final class Ranked<T> {
        final T item;
        final int score;
        final boolean inferredLanguage;
        final boolean sameLead;

        Ranked(T item, int score, boolean inferredLanguage, boolean sameLead) {
            this.item = item;
            this.score = score;
            this.inferredLanguage = inferredLanguage;
            this.sameLead = sameLead;
        }
    }

    static <T> List<T> select(Song target, List<T> candidates, Function<T, Song> toSong, boolean reverse) {
        return rank(target, candidates, toSong, reverse).matches;
    }

    /** Rank only independent matches. A denied grant must never promote a conflicting version. */
    static <T> Selection<T> rank(Song target, List<T> candidates, Function<T, Song> toSong, boolean reverse) {
        Selection<T> result = new Selection<>();
        if (target.name.isEmpty()) return result;
        List<Ranked<T>> eligible = new ArrayList<>();
        Set<String> languages = new LinkedHashSet<>();
        boolean foundLead = false;
        int detailScore = 0;
        for (T item : candidates) {
            Song hit = toSong.apply(item);
            int duration = durationScore(target.duration, hit.duration);
            if (duration < 0 || target.conflictsWith(hit)) continue;
            boolean album = !target.release.isEmpty() && target.release.equals(hit.release);
            boolean lead = target.sameLead(hit);
            boolean exact = target.name.equals(hit.name) && target.tags.equals(hit.tags);
            if (!album && (target.editionAlbum || hit.editionAlbum || target.coverAlbum || hit.coverAlbum)) {
                // Album titles can be localized. QQ reports whole seconds, rounded down.
                if (exact && lead && target.editionAlbum == hit.editionAlbum && target.coverAlbum == hit.coverAlbum
                        && target.duration > 0 && hit.duration > 0 && target.duration / 1000 == hit.duration / 1000) {
                    result.unconfirmed.add(item);
                }
                continue;
            }
            boolean oneSidedLanguage = !exact && album && lead && sameTitleExceptLanguage(target, hit);
            if (!exact && !oneSidedLanguage) {
                // Either catalog may append a translation. Never erase two different subtitles.
                if (duration != CLOSE_DURATION_SCORE || target.subtitleBase.isEmpty() == hit.subtitleBase.isEmpty()) continue;
                boolean targetTranslated = !target.subtitleBase.isEmpty();
                Song translated = targetTranslated ? target : hit;
                Song plain = targetTranslated ? hit : target;
                if (!sameRecordingTitle(translated.subtitleBase, plain.title)) continue;
                Song qq = reverse ? target : hit;
                boolean qqTranslated = translated == qq;
                if (qqTranslated && translated.qqOriginalTitle.isEmpty()) {
                    int evidence = (lead ? 25 : 0) + (album ? 15 : 0);
                    if (!reverse && evidence > detailScore) {
                        result.detail = item;
                        detailScore = evidence;
                    }
                    continue;
                }
                if (!lead) continue;
                boolean confirmedBase = qqTranslated && translated.subtitleBase.equals(qq.qqOriginalTitle);
                if (qqTranslated && !confirmedBase && !translated.title.equals(translated.qqOriginalTitle)) continue;
                if ((reverse || !confirmedBase) && (!album || !normalize(target.album).equals(normalize(hit.album)))) continue;
            }
            // A renamed singer can be recognized for playback by the album, exact song and timing.
            // That exception must never authorize a reverse match used to modify the library.
            if (!lead && (reverse || !exact || !album || duration != CLOSE_DURATION_SCORE || target.hasNamedVersion())) continue;
            int score = (exact ? 35 : 30) + (lead ? 25 : 0) + duration + (album ? 15 : 0)
                    + (target.artist.equalsIgnoreCase(hit.artist) && lead ? 5 : 0);
            boolean inferredLanguage = oneSidedLanguage && !Collections.disjoint(hit.tags, LANGUAGE_TAGS);
            if (inferredLanguage) {
                for (String tag : hit.tags) {
                    if (LANGUAGE_TAGS.contains(tag)) languages.add(tag);
                }
            }
            foundLead |= lead;
            eligible.add(new Ranked<>(item, score, inferredLanguage, lead));
        }
        eligible.sort((a, b) -> Integer.compare(b.score, a.score));
        for (Ranked<T> match : eligible) {
            if (foundLead && !match.sameLead) continue;
            if (languages.size() > 1 && match.inferredLanguage) continue;
            result.matches.add(match.item);
        }
        return result;
    }

    /** Playback only. Callers merge the full named-version search by catalog ID before testing uniqueness. */
    static <T> T uniqueVersion(Song target, Collection<T> candidates, Function<T, Song> toSong) {
        if (!target.hasNamedVersion() || target.duration <= 0) return null;
        String title = WHITESPACE.matcher(fold(target.title)).replaceAll("");
        T selected = null;
        for (T item : candidates) {
            Song hit = toSong.apply(item);
            if (!title.equals(WHITESPACE.matcher(fold(hit.title)).replaceAll(""))) continue;
            if (hit.duration <= 0 || Math.abs(hit.duration - target.duration) > 1000 || target.conflictsWith(hit)) continue;
            if ((target.editionAlbum || hit.editionAlbum) && !target.release.equals(hit.release)) continue;
            // A failed same-artist check cannot fall back to the cross-credit rule.
            if (target.sameLead(hit) || selected != null) return null;
            selected = item;
        }
        return selected;
    }

    /** Short previews cannot substitute even when the source did not report a duration. */
    private static int durationScore(long expected, long actual) {
        if (expected <= 0 || actual <= 0) return expected <= 0 && actual == 30_000 ? -1 : 0;
        long gap = Math.abs(expected - actual);
        if (gap <= UNM_DURATION_MS) return CLOSE_DURATION_SCORE;
        return Math.min(expected, actual) >= 60_000 && gap <= Math.min(15_000, expected / 10) ? 10 : -1;
    }

    static void addCreditTokens(Set<String> tokens, String credit) {
        if (credit.isEmpty()) return;
        for (String part : ARTIST_SPLIT.split(credit)) addAtomTokens(tokens, part);
    }

    private static Set<String> leadArtistTokens(String artist, List<String> aliases, List<ArtistAliases.Member> members) {
        Set<String> tokens = new LinkedHashSet<>();
        String[] credits = ARTIST_SPLIT.split(artist, 2);
        addAtomTokens(tokens, credits[0]);
        if (credits.length == 1 && members.size() <= 1) {
            for (String alias : aliases) addAtomTokens(tokens, alias);
        }
        if (!members.isEmpty()) {
            ArtistAliases.Member lead = members.get(0);
            if (lead.name.equals(credits[0].trim())) {
                for (String alias : lead.aliases) addAtomTokens(tokens, alias);
            }
        }
        return tokens;
    }

    private static void addAtomTokens(Set<String> tokens, String text) {
        if (text.isEmpty()) return;
        String folded = fold(text);
        Matcher brackets = BRACKET.matcher(folded);
        StringBuffer base = new StringBuffer();
        while (brackets.find()) {
            addKnownToken(tokens, brackets.group(1));
            brackets.appendReplacement(base, "");
        }
        brackets.appendTail(base);
        addKnownToken(tokens, base.toString());
    }

    private static void addKnownToken(Set<String> tokens, String text) {
        String token = normalizeArtistToken(text);
        if (token.isEmpty() || isUnknownArtist(token)) return;
        tokens.add(token);
    }

    private static boolean isUnknownArtist(String token) {
        return "unknown".equals(token) || "unknownartist".equals(token)
                || "未知".equals(token) || "未知歌手".equals(token) || "未知艺术家".equals(token)
                || "variousartists".equals(token) || "群星".equals(token);
    }
}
