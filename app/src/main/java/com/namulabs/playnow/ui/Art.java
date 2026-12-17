package com.namulabs.playnow.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.limelight.binding.PlatformBinding;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.utils.ServerHelper;
import com.namulabs.playnow.model.Tile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lazy, cached loading of app icons and PC box art. */
public final class Art {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Drawable> ICONS = new LruCache<>(400);
    private static final LruCache<String, Bitmap> BOX = new LruCache<String, Bitmap>(48 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    private static final Set<String> PENDING = new HashSet<>();
    private static String uniqueId;

    private Art() {}

    public static void setUniqueId(String id) { uniqueId = id; }

    /** Load the icon or art for a tile; calls back on the main thread only if something new was loaded. */
    public static void load(Context c, Tile t, Runnable done) {
        if (t.component != null && t.icon == null) {
            Drawable d = ICONS.get(t.id);
            if (d != null) { t.icon = d; return; }
            if (!PENDING.add(t.id)) return;
            final Context app = c.getApplicationContext();
            POOL.execute(() -> {
                Drawable icon = null;
                try { icon = app.getPackageManager().getActivityIcon(t.component); }
                catch (PackageManager.NameNotFoundException | RuntimeException ignored) {}
                final Drawable fin = icon;
                MAIN.post(() -> {
                    PENDING.remove(t.id);
                    if (fin != null) { ICONS.put(t.id, fin); t.icon = fin; if (done != null) done.run(); }
                });
            });
        } else if (t.kind == Tile.Kind.STREAM_APP && t.art == null && t.pc != null && t.nvApp != null) {
            Bitmap b = BOX.get(t.id);
            if (b != null) { t.art = b; return; }
            if (!PENDING.add(t.id)) return;
            final Context app = c.getApplicationContext();
            POOL.execute(() -> {
                Bitmap bmp = null;
                File f = new File(new File(app.getCacheDir(), "pn_boxart"), t.pc.uuid + "_" + t.nvApp.getAppId() + ".png");
                try {
                    if (f.exists()) bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (bmp == null && t.pc.activeAddress != null && uniqueId != null) {
                        NvHTTP http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(t.pc), t.pc.httpsPort, uniqueId, t.pc.serverCert,
                                PlatformBinding.getCryptoProvider(app));
                        try (InputStream in = http.getBoxArt(t.nvApp)) {
                            bmp = BitmapFactory.decodeStream(in);
                        }
                        if (bmp != null) {
                            //noinspection ResultOfMethodCallIgnored
                            f.getParentFile().mkdirs();
                            try (FileOutputStream out = new FileOutputStream(f)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, out); }
                        }
                    }
                } catch (Exception ignored) {}
                final Bitmap fin = bmp;
                MAIN.post(() -> {
                    PENDING.remove(t.id);
                    if (fin != null) { BOX.put(t.id, fin); t.art = fin; if (done != null) done.run(); }
                });
            });
        }
    }
}
