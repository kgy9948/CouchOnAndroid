package com.namulabs.playnow;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

import java.util.Locale;

/** Applies the launcher language (system / 한국어 / English) to an activity context. */
public final class Lang {
    private Lang() {}

    public static Context wrap(Context base) {
        String lang = new Prefs(base).lang();
        if ("system".equals(lang)) return base;
        Locale locale = new Locale(lang);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) cfg.setLocales(new android.os.LocaleList(locale));
        else cfg.locale = locale;
        return base.createConfigurationContext(cfg);
    }

    public static boolean korean(Context c) {
        Locale l = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                ? c.getResources().getConfiguration().getLocales().get(0)
                : c.getResources().getConfiguration().locale;
        return l != null && "ko".equals(l.getLanguage());
    }
}
