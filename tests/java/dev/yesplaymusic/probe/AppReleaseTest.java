package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 标题：应用更新测试
 * 功能：验证新版筛选、安装包来源、下载进度和完整性校验。
 * 作者：Codex
 * 创建日期：2026-12-29 13:18:05
 */
final class AppReleaseTest {
    private static final String APK_NAME = "YesPlayMusic-Mobile-v0.2.10.apk";
    private static final String APK_URL =
            "https://github.com/M1gr4ine/YesPlayMusic-Mobile/releases/download/v0.2.10/" + APK_NAME;
    private static final String APK_DIGEST =
            "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private AppReleaseTest() {}

    static void run() throws Exception {
        JSONObject apk = apkAsset();
        JSONObject release = releaseWith(apk);
        AppRelease update = AppRelease.fromLatest(release, "0.2.9");
        that(update != null && "0.2.10".equals(update.version),
                "a newer release is selected using numeric version ordering");
        that(APK_URL.equals(update.downloadUrl) && update.size == 3,
                "the updater uses the matching APK from the official release");
        that("启动时检查更新。".equals(update.summary),
                "the prompt uses the first nonempty release note after the heading");
        that(AppRelease.fromLatest(release, "0.2.10") == null,
                "the installed version does not prompt for an update");
        that(AppRelease.fromLatest(release, "0.3.0") == null,
                "a newer installed version does not prompt for a downgrade");
        that(AppRelease.fromLatest(releaseWith(apk).put("draft", true), "0.2.9") == null,
                "draft releases are ignored even with a matching APK");
        that(AppRelease.fromLatest(releaseWith(apk).put("prerelease", true), "0.2.9") == null,
                "prereleases are ignored even with a matching APK");

        expectIoFailure(() -> AppRelease.fromLatest(releaseWith(apk).put("tag_name", "0.2.10"), "0.2.9"),
                "a release tag without the version prefix is invalid");
        expectIoFailure(() -> AppRelease.fromLatest(releaseWith(), "0.2.9"),
                "a new release without the corresponding APK cannot be offered");
        expectIoFailure(() -> AppRelease.fromLatest(releaseWith(apkAsset().put("state", "new")), "0.2.9"),
                "an unfinished APK upload cannot be offered");
        expectIoFailure(() -> AppRelease.fromLatest(releaseWith(apkAsset()
                .put("browser_download_url", "https://example.test/" + APK_NAME)), "0.2.9"),
                "an APK URL outside this repository is rejected");
        expectIoFailure(() -> AppRelease.fromLatest(releaseWith(apkAsset().put("digest", JSONObject.NULL)), "0.2.9"),
                "an APK without a GitHub-provided checksum is rejected");

        byte[] content = {'a', 'b', 'c'};
        ByteArrayOutputStream downloaded = new ByteArrayOutputStream();
        List<Integer> progress = new ArrayList<>();
        update.copyApk(new ByteArrayInputStream(content), downloaded, progress::add);
        that(Arrays.equals(content, downloaded.toByteArray()),
                "a matching APK is copied without changing its bytes");
        that(!progress.isEmpty() && progress.get(progress.size() - 1) == 100
                        && progress.stream().allMatch(value -> value >= 0 && value <= 100),
                "the successful transfer ends at 100 percent");
        expectIoFailure(() -> update.copyApk(new ByteArrayInputStream(new byte[]{'a', 'b', 'd'}),
                new ByteArrayOutputStream(), progress::add), "same-size APK data with a different checksum is rejected");
        AppRelease wrongSize = AppRelease.fromLatest(releaseWith(apkAsset().put("size", 4)), "0.2.9");
        expectIoFailure(() -> wrongSize.copyApk(new ByteArrayInputStream(content),
                new ByteArrayOutputStream(), progress::add), "truncated APK data fails even with the expected checksum");
    }

    private static JSONObject apkAsset() throws Exception {
        return new JSONObject().put("name", APK_NAME).put("state", "uploaded").put("size", 3)
                .put("digest", APK_DIGEST).put("browser_download_url", APK_URL);
    }

    private static JSONObject releaseWith(JSONObject... assets) throws Exception {
        JSONArray publishedAssets = new JSONArray().put(new JSONObject().put("name", "SHA256SUMS.txt"));
        for (JSONObject asset : assets) publishedAssets.put(asset);
        return new JSONObject().put("tag_name", "v0.2.10").put("draft", false).put("prerelease", false)
                .put("body", "# 更新说明\r\n\r\n启动时检查更新。\r\n其他说明。").put("assets", publishedAssets);
    }

    private static void expectIoFailure(ReleaseOperation operation, String message) throws Exception {
        try {
            operation.run();
        } catch (IOException expected) {
            that(true, message);
            return;
        }
        that(false, message);
    }

    private interface ReleaseOperation {
        void run() throws Exception;
    }
}
