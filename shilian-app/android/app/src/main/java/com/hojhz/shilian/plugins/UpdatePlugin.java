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

/**
 * In-app APK updater (V2).
 *
 * DownloadManager downloads the release asset to external-files/Download/updates,
 * then FileProvider + ACTION_VIEW hands it to the system installer.
 * SHA-256 is verified before the installer is opened.
 */
@CapacitorPlugin(name = "Update")
public class UpdatePlugin extends Plugin {

    private volatile boolean busy = false;

    private boolean canInstall() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true;
        return getContext().getPackageManager().canRequestPackageInstalls();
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
                        Uri.parse("package:" + getContext().getPackageName())
                );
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

        if (url == null || !url.startsWith("https://")) {
            call.reject("bad_url", "BAD_URL");
            return;
        }
        if (sha == null || sha.isEmpty()) {
            call.reject("missing_sha256", "MISSING_SHA256");
            return;
        }
        if (!canInstall()) {
            call.reject("needs_install_permission", "NEED_INSTALL_PERMISSION");
            return;
        }
        if (busy) {
            call.reject("busy", "BUSY");
            return;
        }

        busy = true;
        call.setKeepAlive(true);

        new Thread(() -> {
            try {
                File dir = new File(getContext().getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("mkdir_failed");
                File out = new File(dir, filename);
                if (out.exists()) out.delete();

                DownloadManager dm = (DownloadManager) getContext().getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm == null) throw new Exception("no_download_manager");

                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setTitle("食练 " + version + " 更新");
                req.setDescription("正在下载更新包");
                req.setMimeType("application/vnd.android.package-archive");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalFilesDir(
                        getContext(), Environment.DIRECTORY_DOWNLOADS, "updates/" + filename);
                long id = dm.enqueue(req);

                int lastPct = -1;
                while (true) {
                    DownloadManager.Query q = new DownloadManager.Query().setFilterById(id);
                    Cursor c = dm.query(q);
                    if (c == null) throw new Exception("query_failed");
                    int status = -1;
                    long done = 0;
                    long total = -1;
                    try {
                        if (c.moveToFirst()) {
                            status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                            total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        }
                    } finally {
                        c.close();
                    }

                    if (status == DownloadManager.STATUS_SUCCESSFUL) break;
                    if (status == DownloadManager.STATUS_FAILED) throw new Exception("download_failed");

                    int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : 0;
                    if (pct != lastPct) {
                        lastPct = pct;
                        JSObject p = new JSObject();
                        p.put("percent", pct);
                        p.put("done", done);
                        p.put("total", total);
                        emit("downloadProgress", p);
                    }
                    try { Thread.sleep(300); } catch (InterruptedException ie) { throw ie; }
                }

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

    private void emit(String event, JSObject data) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> notifyListeners(event, data));
        } else {
            notifyListeners(event, data);
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        } finally {
            in.close();
        }
        byte[] d = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
