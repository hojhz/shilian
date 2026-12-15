package com.hojhz.shilian.plugins;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;

/** 食练 · App 内更新（重写版）
 *
 * DownloadManager 下载 release APK，多镜像回退 + 每源超时，SHA-256 校验后
 * 经 FileProvider 拉起系统安装器。进度通过 downloadProgress 事件回传。
 */
@CapacitorPlugin(name = "Update")
public class UpdatePlugin extends Plugin {

    private volatile boolean busy = false;
    private volatile long activeDownloadId = -1;

    private static final long SOURCE_TIMEOUT_MS = 60000;   /* 单源 60s 无成功即换 */
    private static final long POLL_MS = 400;

    /* 下载 mirror：把 GitHub release 直链转成国内可达的加速地址。
     * 每个 {url} 会被替换成原始直链。顺序：官方直链 → 公共镜像。 */
    private static final String[] MIRRORS = new String[] {
        "{url}",
        "https://ghfast.top/{url}",
        "https://gh-proxy.com/{url}",
        "https://ghproxy.net/{url}"
    };

    private boolean canInstall() {
        return getContext().getPackageManager().canRequestPackageInstalls();
    }

    private void emit(String event, JSObject data) {
        if (getActivity() != null) getActivity().runOnUiThread(() -> notifyListeners(event, data));
        else notifyListeners(event, data);
    }

    private void emitProgress(int source, String phase, int pct, long done, long total) {
        JSObject p = new JSObject();
        p.put("source", source);
        p.put("phase", phase);          /* downloading / failed / switching */
        p.put("percent", pct);
        p.put("done", done);
        p.put("total", total);
        emit("downloadProgress", p);
    }

    @PluginMethod
    public void checkInstallPermission(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", canInstall());
        call.resolve(ret);
    }

    @PluginMethod
    public void openInstallSettings(PluginCall call) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent intent = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getContext().getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);
            }
            call.resolve();
        } catch (Exception ex) {
            call.reject("open_settings_failed", ex.getMessage());
        }
    }

    @PluginMethod
    public void downloadAndInstall(PluginCall call) {
        String url = call.getString("url");
        String sha = call.getString("sha256");
        String version = call.getString("version", "");
        String filename = call.getString("filename", "shilian-update.apk");
        if (url == null || !url.startsWith("https://")) { call.reject("bad_url", "BAD_URL"); return; }
        if (sha == null || sha.isEmpty()) { call.reject("missing_sha256", "MISSING_SHA256"); return; }
        if (!canInstall()) { call.reject("needs_install_permission", "NEED_INSTALL_PERMISSION"); return; }
        if (busy) { call.reject("busy", "BUSY"); return; }

        busy = true;
        call.setKeepAlive(true);

        new Thread(() -> {
            try {
                File dir = new File(getContext().getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("mkdir_failed");
                File out = new File(dir, filename);

                DownloadManager dm = (DownloadManager) getContext().getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm == null) throw new Exception("no_download_manager");

                boolean ok = false;
                String lastErr = "all_sources_failed";
                for (int i = 0; i < MIRRORS.length; i++) {
                    if (out.exists()) out.delete();
                    String u = MIRRORS[i].replace("{url}", url);
                    emitProgress(i, "downloading", 0, 0, -1);
                    try {
                        if (downloadOne(dm, u, out, i, version, filename)) { ok = true; break; }
                        lastErr = "source_" + i + "_failed";
                    } catch (Exception ex) {
                        lastErr = "source_" + i + ":" + ex.getMessage();
                    }
                    emitProgress(i, "switching", 0, 0, -1);
                }
                if (!ok) throw new Exception(lastErr);

                String expected = sha.startsWith("sha256:") ? sha.substring(7) : sha;
                String actual = sha256(out);
                if (!actual.equalsIgnoreCase(expected)) {
                    out.delete();
                    throw new Exception("CHECKSUM_MISMATCH");
                }
                if (!canInstall()) {
                    busy = false;
                    call.reject("needs_install_permission", "NEED_INSTALL_PERMISSION");
                    return;
                }
                Uri uri = FileProvider.getUriForFile(
                        getContext(), getContext().getPackageName() + ".fileprovider", out);
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, "application/vnd.android.package-archive");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);

                JSObject ret = new JSObject();
                ret.put("status", "installer");
                ret.put("size", out.length());
                busy = false;
                call.resolve(ret);
            } catch (Exception ex) {
                busy = false;
                call.reject("download_failed", ex.getMessage());
            }
        }).start();
    }

    /** 用单个源下载；成功返回 true，超时/失败返回 false。带 60s 超时。 */
    private boolean downloadOne(DownloadManager dm, String url, File out, int source,
                                String version, String filename) throws Exception {
        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
        req.setTitle("食练 " + version + " 更新");
        req.setDescription("正在下载更新包（源 " + (source + 1) + "）");
        req.setMimeType("application/vnd.android.package-archive");
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        req.setDestinationInExternalFilesDir(
                getContext(), Environment.DIRECTORY_DOWNLOADS, "updates/" + filename);
        long id = dm.enqueue(req);
        activeDownloadId = id;

        long start = System.currentTimeMillis();
        long lastProgressAt = start;
        long lastDone = -1;
        int lastPct = -1;
        while (true) {
            DownloadManager.Query q = new DownloadManager.Query().setFilterById(id);
            Cursor c = dm.query(q);
            int status = -1;
            long done = 0, total = -1;
            try {
                if (c != null && c.moveToFirst()) {
                    status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                }
            } finally { if (c != null) c.close(); }

            if (status == DownloadManager.STATUS_SUCCESSFUL) return true;
            if (status == DownloadManager.STATUS_FAILED) return false;

            long now = System.currentTimeMillis();
            if (done != lastDone) { lastDone = done; lastProgressAt = now; }
            /* 60s 总超时，或 30s 无任何字节进展 —— 换下一个源 */
            if (now - start > SOURCE_TIMEOUT_MS || now - lastProgressAt > 30000) {
                dm.remove(id);
                activeDownloadId = -1;
                return false;
            }

            int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : 0;
            if (pct != lastPct) { lastPct = pct; emitProgress(source, "downloading", pct, done, total); }
            try { Thread.sleep(POLL_MS); } catch (InterruptedException ie) { throw ie; }
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        } finally { in.close(); }
        byte[] d = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
