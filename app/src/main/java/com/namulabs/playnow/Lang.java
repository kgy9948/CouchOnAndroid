package com.namulabs.playnow;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

import java.util.Locale;

/** Applies the launcher language (system / 한국어 / English) to an activity context. */
public final class Lang {
    private Lang() {}

    public static Context wrap(Context base) {
        Prefs p = new Prefs(base);
        String lang = p.lang();
        int scale = p.uiScale();
        if ("system".equals(lang) && scale == 100) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        if (!"system".equals(lang)) {
            Locale locale = new Locale(lang);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) cfg.setLocales(new android.os.LocaleList(locale));
            else cfg.locale = locale;
        }
        if (scale != 100) {   // PlayNow UI scale: every dp-based size (cards, text, spacing, grids) follows
            int dpi = cfg.densityDpi;
            cfg.densityDpi = Math.round(dpi * scale / 100f);
            float k = dpi / (float) cfg.densityDpi;
            cfg.screenWidthDp = Math.round(cfg.screenWidthDp * k);
            cfg.screenHeightDp = Math.round(cfg.screenHeightDp * k);
            cfg.smallestScreenWidthDp = Math.round(cfg.smallestScreenWidthDp * k);
        }
        return base.createConfigurationContext(cfg);
    }

    public static boolean korean(Context c) {
        Locale l = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                ? c.getResources().getConfiguration().getLocales().get(0)
                : c.getResources().getConfiguration().locale;
        return l != null && "ko".equals(l.getLanguage());
    }
}
