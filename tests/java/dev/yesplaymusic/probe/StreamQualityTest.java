package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;
import static dev.yesplaymusic.probe.PlaybackService.SourceChoice.FAIL;
import static dev.yesplaymusic.probe.PlaybackService.SourceChoice.PRIMARY;
import static dev.yesplaymusic.probe.PlaybackService.SourceChoice.RESTART;
import static dev.yesplaymusic.probe.PlaybackService.SourceChoice.SECONDARY;
import static dev.yesplaymusic.probe.PlaybackService.SourceChoice.WAIT;
import static dev.yesplaymusic.probe.PlaybackService.chooseInitialSource;
import static dev.yesplaymusic.probe.PlaybackService.shouldRetryAlternateResolution;

import java.util.Collections;

/**
 * 标题：自动音源选择测试
 * 功能：核对音质、手选变更、比较超时与自动回退的首播行为。
 * 作者：Codex
 * 创建日期：2026-12-29 10:51:26
 */
final class StreamQualityTest {
    private StreamQualityTest() { }

    static void run() {
        StreamQuality mp3Low = new StreamQuality("mp3", 128_000L);
        StreamQuality mp3High = new StreamQuality("MP3", 320_000L);
        StreamQuality aac = new StreamQuality("aac", 0L);
        StreamQuality lossless = new StreamQuality("flac", 0L);
        StreamQuality unknownCodec = new StreamQuality("", 320_000L);
        StreamQuality unknownBitrate = new StreamQuality("mp3", 0L);

        that(mp3High.isBetterThan(mp3Low) && !mp3Low.isBetterThan(mp3High),
                "same-codec 320 kbps MP3 beats 128 kbps MP3 in either source order");
        that(lossless.isBetterThan(mp3High) && lossless.isBetterThan(aac)
                        && !mp3High.isBetterThan(lossless),
                "identified lossless stream beats known lossy formats even without a bitrate");
        that(!mp3High.isBetterThan(new StreamQuality("mp3", 319_950L))
                        && !new StreamQuality("flac", 945_000L).isBetterThan(lossless),
                "rounded nominal MP3 ties and different FLAC bitrates do not change the source");
        that(!mp3High.isBetterThan(aac) && !aac.isBetterThan(mp3High)
                        && !new StreamQuality("aac", 96_000L).isBetterThan(mp3Low),
                "different lossy codecs do not yield a reliable comparison");
        that(!lossless.isBetterThan(unknownCodec) && !unknownCodec.isBetterThan(mp3Low)
                        && !mp3High.isBetterThan(unknownBitrate) && !unknownBitrate.isBetterThan(mp3Low),
                "missing codec or MP3 bitrate gives no reason to switch");
        that("320 kbps MP3".equals(mp3High.label()) && "FLAC".equals(lossless.label())
                        && "AAC".equals(aac.label()) && "".equals(unknownCodec.label()),
                "quality labels show the known format and bitrate");

        testInitialSource(mp3Low, mp3High, aac, lossless);
    }

    private static void testInitialSource(StreamQuality mp3Low, StreamQuality mp3High,
                                          StreamQuality aac, StreamQuality lossless) {
        PlaybackService.SourceResolution neteaseLow = playable("netease", mp3Low);
        PlaybackService.SourceResolution neteaseHigh = playable("netease", mp3High);
        PlaybackService.SourceResolution neteaseLossless = playable("netease", lossless);
        PlaybackService.SourceResolution qqHigh = playable("qq", mp3High);
        PlaybackService.SourceResolution qqLossless = playable("qq", lossless);
        PlaybackService.SourceResolution qqAac = playable("qq", aac);
        PlaybackService.SourceResolution failed = new PlaybackService.SourceResolution(
                Collections.emptyList(), "network_error");

        that(SECONDARY == chooseInitialSource("auto", "auto", "netease", neteaseLow, qqHigh, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "qq", qqHigh, neteaseLow, false),
                "auto opens the higher MP3 quality for either catalog provider");
        that(SECONDARY == chooseInitialSource("auto", "auto", "qq", qqHigh, neteaseLossless, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseLossless, qqHigh, false),
                "auto opens the lossless stream regardless of the catalog provider");
        that(SECONDARY == chooseInitialSource("auto", "auto", "netease", neteaseHigh, qqLossless, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "qq", qqLossless, neteaseHigh, false),
                "QQ FLAC beats NetEase 320k in both catalog directions");
        that(PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseLossless, qqLossless, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "qq", qqLossless, neteaseLossless, false),
                "two lossless grants keep the original catalog");
        that(WAIT == chooseInitialSource("auto", "auto", "netease", neteaseHigh, null, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseHigh, null, true)
                        && PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseLossless, null, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "qq", qqLossless, null, false)
                        && WAIT == chooseInitialSource("auto", "auto", "qq", qqHigh, null, false),
                "skip the comparison delay only when the other provider cannot improve on the original stream");
        that(PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseHigh, qqHigh, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseHigh, qqAac, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "qq", qqAac, neteaseHigh, false),
                "same quality or unknown AAC bitrate keeps the catalog source");
        that(WAIT == chooseInitialSource("auto", "auto", "netease", neteaseLow, null, false)
                        && WAIT == chooseInitialSource("auto", "auto", "netease", null, qqHigh, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseLow, null, true)
                        && SECONDARY == chooseInitialSource("auto", "auto", "netease", null, qqHigh, true),
                "the first playable source waits for comparison only until the window elapses");
        that(WAIT == chooseInitialSource("auto", "auto", "netease", failed, null, false)
                        && SECONDARY == chooseInitialSource("auto", "auto", "netease", failed, qqHigh, false)
                        && PRIMARY == chooseInitialSource("auto", "auto", "netease", neteaseLow, failed, false)
                        && FAIL == chooseInitialSource("auto", "auto", "netease", failed, failed, false),
                "provider failure leaves the remaining result usable and dual failure is terminal");
        that(PRIMARY == chooseInitialSource("auto", "netease", "netease", neteaseLow, qqHigh, false)
                        && SECONDARY == chooseInitialSource("auto", "qq", "netease", null, qqHigh, false)
                        && WAIT == chooseInitialSource("auto", "netease", "netease", null, qqHigh, true)
                        && FAIL == chooseInitialSource("auto", "netease", "netease", failed, qqHigh, false),
                "a manual choice during auto resolution only considers the requested provider");
        that(RESTART == chooseInitialSource("qq", "netease", "netease", null, null, false)
                        && RESTART == chooseInitialSource("qq", "netease", "netease", null, qqHigh, false)
                        && RESTART == chooseInitialSource("qq", "auto", "netease", null, qqHigh, false)
                        && SECONDARY == chooseInitialSource("qq", "qq", "netease", null, qqHigh, false),
                "a pending manual request restarts with the latest choice before opening its stream");

        PlaybackService.SourceResolution missing = new PlaybackService.SourceResolution(
                Collections.emptyList(), "match_not_found");
        that(shouldRetryAlternateResolution(failed, false) && !shouldRetryAlternateResolution(failed, true)
                        && !shouldRetryAlternateResolution(missing, false)
                        && !shouldRetryAlternateResolution(null, false)
                        && !shouldRetryAlternateResolution(qqHigh, false),
                "fallback re-resolves only a completed prefetch network failure and only once");
    }

    private static PlaybackService.SourceResolution playable(String source, StreamQuality quality) {
        PlaybackService.Attempt attempt = new PlaybackService.Attempt("https://stream.test/audio", source,
                200_000L, "", "", false, "", quality, "test", "stream.test");
        return new PlaybackService.SourceResolution(Collections.singletonList(attempt), null);
    }
}
