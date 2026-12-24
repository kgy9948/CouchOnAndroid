package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.limelight.BuildConfig;
import com.limelight.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Updates PlayNow from its GitHub releases. Since 0.9.0 each release carries one APK per edition and CPU type
 * (PlayNow-&lt;Compact|AllTimes|Duo|Stream&gt;-&lt;version&gt;-&lt;abi&gt;.apk) — the editions are different packages, so the
 * updater only ever takes its own edition's APK. Duo (com.namulabs.playnow, the app before 0.9.0) also accepts the
 * old name PlayNow-&lt;version&gt;-&lt;abi&gt;.apk, which releases keep attaching (= the Duo APK) so 0.8.0 and older
 * updaters, which take the first asset ending in -&lt;abi&gt;.apk, keep updating to Duo.
 * The updater picks the newest release with an APK for this device, downloads it into the cache and hands it to
 * the Android package installer.
 */
public final class Updater {
    public static final String REPO = "kgy9948/CouchOnAndroid";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases?per_page=15";
    private static final long DAY = 24L * 60 * 60 * 1000;

    public static final class Release {
        public String version, tag, notes, url, asset, abi;
        public long size;
        public boolean preview;
    }

    public interface Result { void done(Release newer, String error); }

    private Updater() {}

    // ---- Preferences

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("playnow_update", Context.MODE_PRIVATE); }
    public static boolean auto(Context c) { return sp(c).getBoolean("auto", true); }
    public static void auto(Context c, boolean v) { sp(c).edit().putBoolean("auto", v).apply(); }
    public static boolean previews(Context c) { return sp(c).getBoolean("previews", true); }
    public static void previews(Context c, boolean v) { sp(c).edit().putBoolean("previews", v).apply(); }
    public static String current() { return BuildConfig.VERSION_NAME; }

    // ---- Checking

    /** Checks at most once a day, quietly; shows the update dialog only when something newer exists. */
    public static void autoCheck(Activity a) {
        if (!auto(a)) return;
        long last = sp(a).getLong("last_check", 0);
        if (System.currentTimeMillis() - last < DAY) return;
        sp(a).edit().putLong("last_check", System.currentTimeMillis()).apply();
        check(a, (r, err) -> {
            if (r == null || a.isFinishing()) return;
            if (r.version.equals(sp(a).getString("skipped", ""))) return;
            offer(a, r, true);
        });
    }

    /** Checks now; the result arrives on the UI thread. */
    public static void check(Activity a, Result result) {
        boolean pre = previews(a);
        new Thread(() -> {
            Release r = null;
            String err = null;
            try { r = newest(pre); }
            catch (Exception e) { err = e.getMessage() == null ? e.toString() : e.getMessage(); }
            Release fr = r; String fe = err;
            a.runOnUiThread(() -> result.done(fr != null && newer(fr.version, current()) ? fr : null, fe));
        }, "playnow-update").start();
    }

    static Release newest(boolean includePreviews) throws Exception {
        JSONArray arr = releases();
        Release best = null;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            if (o.optBoolean("draft")) continue;
            boolean pre = o.optBoolean("prerelease");
            if (pre && !includePreviews) continue;
            String tag = o.optString("tag_name");
            String ver = versionOf(tag);
            if (ver.isEmpty()) continue;
            JSONArray assets = o.optJSONArray("assets");
            if (assets == null) continue;
            JSONObject pick = null;
            String pickAbi = null;
            for (String abi : Build.SUPPORTED_ABIS) {               // most preferred ABI first
                JSONObject legacy = null;
                for (int k = 0; k < assets.length() && pick == null; k++) {
                    JSONObject as = assets.getJSONObject(k);
                    String name = as.optString("name");
                    if (ownAsset(name, abi)) { pick = as; pickAbi = abi; }
                    else if (legacy == null && legacyAsset(name, abi)) legacy = as;
                }
                if (pick == null && legacy != null) { pick = legacy; pickAbi = abi; }   // Duo: releases before 0.9.0
                if (pick != null) break;
            }
            if (pick == null) continue;
            if (best != null && !newer(ver, best.version)) continue;
            Release r = new Release();
            r.version = ver;
            r.tag = tag;
            r.preview = pre;
            r.notes = o.optString("body");
            r.url = o.optString("html_url");
            r.asset = pick.optString("browser_download_url");
            r.size = pick.optLong("size");
            r.abi = pickAbi;
            best = r;
        }
        return best;
    }

    /**
     * Release list, without spending the GitHub API's 60-calls-an-hour-per-address limit when possible:
     * 1. the site's releases.json (same shape, trusted when under 3 hours old),
     * 2. the GitHub API,
     * 3. github.com/…/releases/latest redirect (newest tag; asset names follow PlayNow-<Edition>-<ver>-<abi>.apk).
     */
    static JSONArray releases() throws Exception {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://kgy9948.github.io/releases.json").openConnection();
            c.setRequestProperty("User-Agent", "CouchOn-Android-Updater");
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            if (c.getResponseCode() == 200) {
                JSONObject all = new JSONObject(read(c.getInputStream()));
                long age = System.currentTimeMillis() / 1000 - all.optLong("generated");
                JSONArray arr = all.optJSONObject("repos") != null ? all.getJSONObject("repos").optJSONArray(REPO.substring(REPO.indexOf('/') + 1)) : null;
                if (age >= 0 && age < 3 * 3600 && arr != null && arr.length() > 0) return arr;
            }
        } catch (Exception ignored) {}
        int code = 0;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "CouchOn-Android-Updater");
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            code = c.getResponseCode();
            if (code == 200) return new JSONArray(read(c.getInputStream()));
        } catch (Exception ignored) {}
        // the release page redirect is not rate limited
        HttpURLConnection c = (HttpURLConnection) new URL("https://github.com/" + REPO + "/releases/latest").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", "CouchOn-Android-Updater");
        c.setConnectTimeout(10000);
        String loc = c.getHeaderField("Location");
        if (loc == null || !loc.contains("/releases/tag/")) throw new Exception("GitHub " + code);
        String tag = loc.substring(loc.lastIndexOf('/') + 1);
        String ver = versionOf(tag);
        JSONArray assets = new JSONArray();
        for (String abi : Build.SUPPORTED_ABIS) {
            String n = "CouchOn-" + Edition.assetTag() + "-" + ver + "-" + abi + ".apk";   // asset names since 0.9.0
            assets.put(new JSONObject().put("name", n).put("size", 0)
                    .put("browser_download_url", "https://github.com/" + REPO + "/releases/download/" + tag + "/" + n));
        }
        return new JSONArray().put(new JSONObject().put("tag_name", tag).put("html_url", loc).put("assets", assets));
    }

    /** This edition's APK: PlayNow-&lt;Tag&gt;-&lt;version&gt;[-preview]-&lt;abi&gt;.apk */
    static boolean ownAsset(String name, String abi) {
        return name.matches("(?:CouchOn|PlayNow)-" + Edition.assetTag() + "-[\\d.]+(-preview)?-" + java.util.regex.Pattern.quote(abi) + "\\.apk");
    }

    /** Old name PlayNow-&lt;version&gt;[-preview]-&lt;abi&gt;.apk = the full app = Duo only (never Compact / AllTimes / Stream). */
    static boolean legacyAsset(String name, String abi) {
        return Edition.DUAL && Edition.HOME && name.matches("(?:CouchOn|PlayNow)-[\\d.]+(-preview)?-" + java.util.regex.Pattern.quote(abi) + "\\.apk");
    }

    /** "v0.1.2-preview" -> "0.1.2"; non-numeric tags give "". */
    static String versionOf(String tag) {
        String t = tag.startsWith("v") ? tag.substring(1) : tag;
        int dash = t.indexOf('-');
        if (dash >= 0) t = t.substring(0, dash);
        return t.matches("\\d+(\\.\\d+)*") ? t : "";
    }

    /** True when a is a higher version than b (numeric, dot separated). */
    static boolean newer(String a, String b) {
        String[] x = versionOf(a).split("\\."), y = versionOf(b).split("\\.");
        if (x[0].isEmpty()) return false;
        if (y[0].isEmpty()) return true;
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    // ---- Offering and installing

    public static void offer(Activity a, Release r, boolean allowSkip) {
        String notes = r.notes == null ? "" : r.notes.replaceAll("\\*\\*|`", "");
        if (notes.length() > 900) notes = notes.substring(0, 900) + "…";
        AlertDialog.Builder b = new AlertDialog.Builder(a, Edition.STREAM ? 0 : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.getString(R.string.pn_upd_available, r.version) + (r.preview ? " · preview" : ""))
                .setMessage(a.getString(R.string.pn_upd_from, current(), r.abi, mb(r.size)) + "\n\n" + notes)
                .setPositiveButton(R.string.pn_upd_install, (d, w) -> download(a, r))
                .setNegativeButton(R.string.pn_upd_later, null);
        if (allowSkip) b.setNeutralButton(R.string.pn_upd_skip, (d, w) -> sp(a).edit().putString("skipped", r.version).apply());
        b.show();
    }

    private static String mb(long bytes) { return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576f); }

    public static void download(Activity a, Release r) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, R.string.pn_upd_need_install, Toast.LENGTH_LONG).show();
            try { a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()))); }
            catch (Exception ignored) {}
            return;
        }
        AfterUpdate.ask(a);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        int pad = Math.round(20 * a.getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad, pad, pad);
        final boolean[] cancelled = {false};
        AlertDialog dlg = new AlertDialog.Builder(a, Edition.STREAM ? 0 : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.getString(R.string.pn_upd_downloading, r.version))
                .setView(bar).setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (d, w) -> cancelled[0] = true).show();
        new Thread(() -> {
            File dir = new File(a.getCacheDir(), "update");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
                f.delete();
            File out = new File(dir, "CouchOn-" + Edition.assetTag() + "-" + r.version + "-" + r.abi + ".apk");
            String err = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(r.asset).openConnection();
                c.setRequestProperty("User-Agent", "CouchOn-Android-Updater");
                c.setInstanceFollowRedirects(true);
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                long total = c.getContentLengthLong() > 0 ? c.getContentLengthLong() : r.size;
                try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[64 * 1024];
                    long got = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (cancelled[0]) throw new Exception("cancelled");
                        os.write(buf, 0, n);
                        got += n;
                        if (total > 0) { int p = (int) (got * 1000 / total); a.runOnUiThread(() -> bar.setProgress(p)); }
                    }
                }
                if (r.size > 0 && out.length() != r.size) throw new Exception("size mismatch");
            } catch (Exception e) {
                err = e.getMessage();
            }
            String fe = err;
            a.runOnUiThread(() -> {
                try { dlg.dismiss(); } catch (Exception ignored) {}
                if (cancelled[0]) return;
                if (fe != null) { Toast.makeText(a, a.getString(R.string.pn_upd_failed, fe), Toast.LENGTH_LONG).show(); return; }
                install(a, out);
            });
        }, "playnow-update-dl").start();
    }

    private static void install(Activity a, File apk) {
        Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".fileprovider", apk);
        Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        AfterUpdate.mark(a);
        try { a.startActivity(i); }
        catch (Exception e) { Toast.makeText(a, a.getString(R.string.pn_upd_failed, e.getMessage()), Toast.LENGTH_LONG).show(); }
    }

    private static String read(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
