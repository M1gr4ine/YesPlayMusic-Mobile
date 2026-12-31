package dev.yesplaymusic.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.format.Formatter;
import android.util.Log;
import android.widget.ProgressBar;
import android.widget.Toast;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;

/**
 * 标题：应用更新提示
 * 功能：启动和手动检查共用一次进行中的请求，用户确认后下载、核对安装包并请求系统安装。
 * 作者：Codex
 * 创建日期：2026-12-29 13:20:01
 */
final class AppUpdater {
    private static final String TAG = "YPMUpdate";
    private static final int SIGNATURE_FLAGS = Build.VERSION.SDK_INT >= 28
            ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    private final Activity activity;
    private final ExecutorService requests;
    private final BooleanSupplier dark;
    private boolean checked, manualCheck, resumed, awaitingPermission;
    private CompletableFuture<AppRelease> checking;
    private Runnable pending;
    private AlertDialog dialog;

    AppUpdater(Activity activity, ExecutorService requests, BooleanSupplier dark) {
        this.activity = activity;
        this.requests = requests;
        this.dark = dark;
    }

    void checkOnce() {
        if (!checked) startCheck();
    }

    CompletableFuture<AppRelease> check() {
        manualCheck = true;
        return startCheck();
    }

    private CompletableFuture<AppRelease> startCheck() {
        if (checking != null) return checking;
        checked = true;
        CompletableFuture<AppRelease> result = new CompletableFuture<>();
        checking = result;
        requests.execute(() -> {
            try {
                PackageInfo installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), SIGNATURE_FLAGS);
                AppRelease release = AppRelease.check(installed.versionName);
                activity.runOnUiThread(() -> {
                    checking = null;
                    result.complete(release);
                    if (release != null) {
                        Signature[] signers = signatures(installed);
                        if (signers == null || signers.length == 0) {
                            pending = () -> error("无法读取当前应用签名，已停止更新。");
                        } else if (signers.length == 1 && AppRelease.isReleaseCertificate(signers[0].toByteArray())) {
                            pending = () -> offer(installed, release);
                        } else if (manualCheck) {
                            pending = () -> error("当前安装包与正式版签名不同，请使用原签名的安装包覆盖更新。请勿直接卸载，以免丢失本地数据。");
                        }
                        showPending();
                    }
                });
            } catch (IOException | JSONException | PackageManager.NameNotFoundException error) {
                Log.w(TAG, "检查更新失败", error);
                activity.runOnUiThread(() -> {
                    checking = null;
                    result.completeExceptionally(error);
                });
            }
        });
        return result;
    }

    void onResume() {
        resumed = true;
        if (awaitingPermission) {
            awaitingPermission = false;
            pending = () -> install(false);
        }
        showPending();
    }

    void onPause() { resumed = false; }

    void onDestroy() {
        if (dialog != null) dialog.dismiss();
    }

    // The initial notification permission request and the download dialog both take window focus.
    void showPending() {
        if (pending == null || !resumed || !activity.hasWindowFocus() || activity.isFinishing()) return;
        Runnable action = pending;
        pending = null;
        action.run();
    }

    private AlertDialog.Builder builder(String title) {
        int theme = dark.getAsBoolean() ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
        return new AlertDialog.Builder(activity, theme).setTitle(title);
    }

    private void offer(PackageInfo installed, AppRelease release) {
        String details = "当前版本 " + installed.versionName + "  ·  " + Formatter.formatFileSize(activity, release.size);
        if (!release.summary.isEmpty()) details += "\n\n" + release.summary;
        dialog = builder("发现新版本 " + release.version)
                .setMessage(details)
                .setNegativeButton("稍后再说", null)
                .setPositiveButton("立即更新", (d, which) -> download(installed, release))
                .show();
    }

    private void download(PackageInfo installed, AppRelease release) {
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        int padding = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        bar.setPadding(padding, padding, padding, 0);
        AlertDialog progress = builder("正在下载 " + release.version)
                .setView(bar)
                .setNegativeButton("取消下载", null)
                .show();
        dialog = progress;
        Future<?> transfer = requests.submit(() -> {
            try {
                File temp = File.createTempFile("update-", ".apk", activity.getCacheDir());
                try {
                    release.download(temp, percent -> activity.runOnUiThread(() -> {
                        bar.setProgress(percent);
                        if (percent == 100) progress.setTitle("正在校验安装包");
                    }));
                    String problem = installationProblem(temp, installed, release);
                    if (problem != null) {
                        finishDownload(progress, () -> error(problem));
                        return;
                    }
                    Files.move(temp.toPath(), UpdateProvider.apk(activity).toPath(), StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp.toPath());
                }
                finishDownload(progress, () -> install(true));
            } catch (IOException error) {
                Log.w(TAG, "下载或校验失败：" + error.getClass().getSimpleName());
                finishDownload(progress, () -> dialog = builder("更新失败")
                        .setMessage("未能下载并校验安装包，请检查网络和可用空间后重试。")
                        .setNegativeButton("稍后再说", null)
                        .setPositiveButton("重试", (d, which) -> download(installed, release))
                        .show());
            }
        });
        progress.setOnDismissListener(d -> transfer.cancel(true));
    }

    private String installationProblem(File file, PackageInfo installed, AppRelease release) {
        // Android 9/10 collect archive certificates only when GET_SIGNATURES is set.
        PackageInfo apk = activity.getPackageManager().getPackageArchiveInfo(
                file.getPath(), SIGNATURE_FLAGS | PackageManager.GET_SIGNATURES);
        if (apk == null || !installed.packageName.equals(apk.packageName)
                || !release.version.equals(apk.versionName) || versionCode(apk) <= versionCode(installed))
            return "安装包与本次更新不匹配，已停止安装。";
        Signature[] signers = signatures(apk);
        if (signers == null || signers.length == 0 || !Arrays.equals(signatures(installed), signers))
            return "无法确认新版与当前应用的签名一致，已停止安装。";
        return null;
    }

    private static long versionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    private static Signature[] signatures(PackageInfo info) {
        if (Build.VERSION.SDK_INT < 28) return info.signatures;
        return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
    }

    private void finishDownload(AlertDialog progress, Runnable next) {
        activity.runOnUiThread(() -> {
            if (!progress.isShowing()) return;
            progress.dismiss();
            pending = next;
            showPending();
        });
    }

    private void install(boolean requestPermission) {
        if (!UpdateProvider.apk(activity).isFile()) {
            error("安装包已被清理，请重新启动应用下载更新。");
            return;
        }
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            if (!requestPermission) {
                Toast.makeText(activity, "未允许安装，已取消本次更新", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog = builder("允许安装更新")
                    .setMessage("安装包已校验。请在系统设置中允许 YesPlayMusic 安装应用，返回后继续安装。")
                    .setNegativeButton("稍后再说", null)
                    .setPositiveButton("去设置", (d, which) -> {
                        try {
                            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName())));
                            awaitingPermission = true;
                        } catch (ActivityNotFoundException | SecurityException error) {
                            error("无法打开安装权限设置，请在系统中检查安装未知应用的权限。");
                        }
                    }).show();
            return;
        }
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(UpdateProvider.URI, UpdateProvider.MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException | SecurityException error) {
            error("无法打开系统安装程序，请检查设备的安装限制。");
        }
    }

    private void error(String message) {
        dialog = builder("无法更新").setMessage(message).setPositiveButton("知道了", null).show();
    }
}
