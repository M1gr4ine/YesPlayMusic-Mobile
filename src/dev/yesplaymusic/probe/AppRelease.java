package dev.yesplaymusic.probe;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * 标题：应用正式版更新
 * 功能：检查 GitHub 最新正式版，下载与版本对应的 APK 并核对大小和 SHA-256。
 * 作者：Codex
 * 创建日期：2026-12-29 13:18:08
 */
final class AppRelease {
    private static final String REPO = "M1gr4ine/YesPlayMusic-Mobile";
    private static final String RELEASE_CERT_SHA256 =
            "50afa37c0a03640052904db80b28594ab70c677b510367d131513c1eb1aa2759";
    private static final String VERSION = "[0-9]{1,9}\\.[0-9]{1,9}\\.[0-9]{1,9}";

    final String version;
    final String summary;
    final String downloadUrl;
    final long size;
    private final String digest;

    private AppRelease(String version, String summary, String downloadUrl, long size, String digest) {
        this.version = version;
        this.summary = summary;
        this.downloadUrl = downloadUrl;
        this.size = size;
        this.digest = digest;
    }

    static AppRelease check(String installedVersion) throws IOException, JSONException {
        HttpURLConnection connection = open("https://api.github.com/repos/" + REPO + "/releases/latest");
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = input.read(buffer)) != -1) {
                if (body.size() + n > 1024 * 1024) throw new IOException("发布信息过大");
                body.write(buffer, 0, n);
            }
            return fromLatest(new JSONObject(body.toString("UTF-8")), installedVersion);
        } finally {
            connection.disconnect();
        }
    }

    private static boolean isNewer(String version, String installedVersion) {
        String[] local = installedVersion.split("\\.");
        String[] remote = version.split("\\.");
        for (int i = 0; i < remote.length; i++) {
            int diff = Integer.compare(Integer.parseInt(remote[i]), Integer.parseInt(local[i]));
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static AppRelease fromLatest(JSONObject release, String installedVersion) throws JSONException, IOException {
        if (release.getBoolean("draft") || release.getBoolean("prerelease")) return null;
        String tag = release.getString("tag_name");
        if (!tag.matches("v" + VERSION) || !installedVersion.matches(VERSION))
            throw new IOException("无法识别版本号");
        String version = tag.substring(1);
        if (!isNewer(version, installedVersion)) return null;

        String name = "YesPlayMusic-Mobile-" + tag + ".apk";
        String url = "https://github.com/" + REPO + "/releases/download/" + tag + "/" + name;
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (!name.equals(asset.getString("name")) || !"uploaded".equals(asset.getString("state"))) continue;
            long size = asset.getLong("size");
            String digest = asset.optString("digest");
            if (!url.equals(asset.getString("browser_download_url")) || size <= 0
                    || !digest.matches("sha256:[0-9a-f]{64}"))
                throw new IOException("安装包信息不完整或来源不匹配");

            String summary = "";
            if (!release.isNull("body")) {
                for (String row : release.getString("body").split("\n")) {
                    String line = row.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    summary = line.length() > 180 ? line.substring(0, 180) + "…" : line;
                    break;
                }
            }
            return new AppRelease(version, summary, url, size, digest);
        }
        throw new IOException("新版尚未提供正式安装包");
    }

    private static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", "YesPlayMusic-Mobile");
        return connection;
    }

    void download(File target, IntConsumer progress) throws IOException {
        HttpURLConnection connection = open(downloadUrl);
        try (InputStream input = connection.getInputStream();
             OutputStream output = new FileOutputStream(target)) {
            copyApk(input, output, progress);
        } finally {
            connection.disconnect();
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new AssertionError(error);
        }
    }

    static boolean isReleaseCertificate(byte[] certificate) {
        return RELEASE_CERT_SHA256.equals(String.format(Locale.ROOT, "%064x",
                new BigInteger(1, sha256().digest(certificate))));
    }

    void copyApk(InputStream input, OutputStream output, IntConsumer progress) throws IOException {
        MessageDigest sha256 = sha256();
        byte[] buffer = new byte[16384];
        long total = 0;
        int n, lastPercent = 0;
        while ((n = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            total += n;
            if (total > size) throw new IOException("安装包超出发布大小");
            sha256.update(buffer, 0, n);
            output.write(buffer, 0, n);
            int percent = (int) (total * 100 / size);
            if (percent > lastPercent) {
                progress.accept(percent);
                lastPercent = percent;
            }
        }
        String actual = String.format(Locale.ROOT, "sha256:%064x", new BigInteger(1, sha256.digest()));
        if (total != size || !actual.equals(digest)) throw new IOException("安装包完整性校验失败");
    }
}
