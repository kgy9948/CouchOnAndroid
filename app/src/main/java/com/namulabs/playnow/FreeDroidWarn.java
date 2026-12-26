package com.namulabs.playnow;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.text.LineBreakConfig;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Set;
import java.util.WeakHashMap;

/**
 * Notice about Android developer verification at every start of the app (Java version of NowKit/Android/FreeDroidWarn.kt).
 * The two sentences and the two links come from FreeDroidWarn (github.com/woheller69/FreeDroidWarn, Apache License 2.0);
 * the window and its three choices are our own.
 * <p>Only after a start with the app icon. Not for the Home button (home launcher editions), the floating button, links or shortcuts,
 * and not when somebody comes back from a game or a stream. Other windows of the app are waited for.
 */
public final class FreeDroidWarn {
    private FreeDroidWarn() {}
    public static final String MORE = "https://keepandroidopen.org";
    public static final String SOLUTION = "https://github.com/woheller69/FreeDroidWarn?tab=readme-ov-file#solutions";

    // Original text (V1.14): don't change its meaning. What is different today goes into NOTE, with date and source.
    private static final String TEXT_KO = "Google은 2026/2027년부터 인증된 Android 기기에서 모든 앱이 개발자가 본인의 개인 신원 정보를 Google에 직접 제출해야 한다고 발표했습니다. 이 앱의 개발자들은 해당 요구 사항에 동의하지 않으므로, 이 앱은 그 시점 이후 인증된 Android 기기에서 더 이상 작동하지 않습니다.";
    private static final String TEXT_EN = "Google has announced that, starting in 2026/2027, all apps on certified Android devices will require the developer to submit personal identity details directly to Google. Since the developers of this app do not agree to this requirement, this app will no longer work on certified Android devices after that time.";
    private static final String NOTE_KO = "참고 (2026년 12월 26일 확인, developer.android.com): 2026년 9월 30일 브라질 · 인도네시아 · 싱가포르 · 태국의 일부 앱 스토어에서 시작했고 2027년에 전 세계로 넓어질 예정입니다. 확인받지 않은 개발자의 앱도 기기 설정에서 '고급 절차(advanced flow)'를 한 번 거치거나 ADB를 쓰면 설치 · 업데이트할 수 있습니다.";
    private static final String NOTE_EN = "Note (checked 26 December 2026, developer.android.com): this began on 30 September 2026 in some app stores in Brazil, Indonesia, Singapore and Thailand and is planned worldwide for 2027. Apps from unverified developers can still be installed and updated after a one-time “advanced flow” in the device settings, or with ADB.";

    public interface Colors { Palette get(); }
    public interface Ready { boolean ok(); }
    public enum Choice { ONCE, UPDATE, NEVER }

    // ---- rules (unit test: FreeDroidWarnTest) ----
    public static boolean due(boolean never, int until, int code) { return !never && code > until; }
    public static boolean normal(String action, Set<String> categories, boolean data) {
        return !data && Intent.ACTION_MAIN.equals(action) && categories != null
                && (categories.contains(Intent.CATEGORY_LAUNCHER) || categories.contains(Intent.CATEGORY_LEANBACK_LAUNCHER));
    }
    public static boolean normal(Intent i) { return i != null && normal(i.getAction(), i.getCategories(), i.getData() != null); }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("free_droid_warn", Context.MODE_PRIVATE); }
    @SuppressWarnings("deprecation") private static int code(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }
    /** Written to disk at once: the choice stays when the app is ended right after it. */
    @SuppressLint("ApplySharedPref") public static void choose(Context c, Choice v) {
        SharedPreferences.Editor e = sp(c).edit().clear();
        if (v == Choice.UPDATE) e.putInt("until", code(c)); else if (v == Choice.NEVER) e.putBoolean("never", true);
        e.commit();
    }

    // ---- attaching ----
    private static final WeakHashMap<Activity, Host> hosts = new WeakHashMap<>();
    private static int doneTask = -1;   // already closed in this task: a first screen that is built again doesn't ask again
    private static final String KEY = "free_droid_warn", CODE = "free_droid_warn_code";
    private static final int WAIT = 0, OPEN = 1, DONE = 2, ASKED = 3;   // ASKED: from the settings, ready is not looked at
    private static final long TICK = 300;

    /** Once in onCreate of the first screen, after setContentView. {@code ready} is asked often: only look at values. */
    public static void attach(Activity a, Bundle saved, Colors look, Ready ready) {
        int stage;
        if (saved != null && saved.getInt(CODE, -1) == code(a)) stage = saved.getInt(KEY, DONE);
        else stage = normal(a.getIntent()) && a.getTaskId() != doneTask && due(sp(a).getBoolean("never", false), sp(a).getInt("until", 0), code(a)) ? WAIT : DONE;
        hosts.put(a, new Host(a, look, ready, stage));
    }
    /** In onNewIntent of the first screen: opened by something else meanwhile, so it waits for the next start. */
    public static void newIntent(Activity a, Intent i) { Host h = hosts.get(a); if (h != null && !normal(i)) h.end(); }
    /** Settings "show again": forgets the choice and opens the notice now. */
    public static void again(Activity a, Colors look) {
        choose(a, Choice.ONCE);
        Host h = hosts.get(a);
        if (h == null) hosts.put(a, h = new Host(a, look, () -> true, DONE));
        h.ask();
    }

    private static final class Host implements Application.ActivityLifecycleCallbacks {
        final Activity a; final Colors look; final Ready ready; int stage;
        Dialog dialog;
        private final Handler main = new Handler(Looper.getMainLooper());
        private int calm, covered;
        private boolean had;
        private long shownAt;
        private final Runnable tick = new Runnable() { @Override public void run() { step(); if (stage != DONE) main.postDelayed(this, TICK); } };

        Host(Activity a, Colors look, Ready ready, int stage) {
            this.a = a; this.look = look; this.ready = ready; this.stage = stage;
            a.getApplication().registerActivityLifecycleCallbacks(this);
        }
        void ask() { stage = ASKED; main.removeCallbacks(tick); main.post(tick); }
        void end() { stage = DONE; doneTask = a.getTaskId(); main.removeCallbacks(tick); close(); }
        private void close() { Dialog d = dialog; dialog = null; if (d != null) try { d.dismiss(); } catch (Exception ignored) {} }

        private void step() {
            if (a.isFinishing() || a.isDestroyed()) return;
            boolean may = stage == ASKED || ready.ok();
            if (dialog != null) {
                // another window of the app came on top: step back until it is closed
                Window w = dialog.getWindow();
                if (w != null && w.getDecorView().hasWindowFocus()) { had = true; covered = 0; } else if (had) covered++;
                if (!may || covered >= 2) { close(); calm = 0; }
                return;
            }
            calm = may && a.hasWindowFocus() ? calm + 1 : 0;   // no focus = another window (permission question, update notes) is open
            if (calm >= (stage == WAIT ? 3 : 1)) show();
        }

        private boolean early() { return SystemClock.uptimeMillis() - shownAt < 500; }   // a finger or button that was already on its way doesn't choose
        private void pick(Choice v) { if (early()) return; choose(a, v); end(); }
        private void open(String url, TextView say) {
            if (early()) return;
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { say.setText(t("이 주소를 열 앱이 없습니다.\n", "No app can open this address.\n") + url); say.setVisibility(View.VISIBLE); }
        }
        private String t(String ko, String en) { return Lang.korean(a) ? ko : en; }

        @SuppressWarnings("deprecation") private void show() {
            if (stage == WAIT) stage = OPEN;
            Dialog d = new Dialog(a, android.R.style.Theme_Material_Dialog_NoActionBar);
            Root root = new Root(a);
            root.onOutside = d::cancel; root.onTurn = () -> fill(root);
            fill(root);
            d.setContentView(root); d.setTitle(title()); d.setCanceledOnTouchOutside(false);
            d.setOnCancelListener(x -> { dialog = null; choose(a, Choice.ONCE); end(); });
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setDimAmount(0.55f);
                w.setStatusBarColor(Color.TRANSPARENT); w.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) { w.setNavigationBarContrastEnforced(false); w.setStatusBarContrastEnforced(false); }
                if (Build.VERSION.SDK_INT >= 28) {
                    WindowManager.LayoutParams p = w.getAttributes();
                    p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    w.setAttributes(p);
                }
                if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
            }
            shownAt = SystemClock.uptimeMillis(); had = false; covered = 0;
            try { d.show(); dialog = d; } catch (Exception ignored) {}
        }
        private String title() { return t("Android 개발자 확인", "Android developer verification"); }

        // ---- layout: low and wide screens (landscape phones) get text and buttons side by side; otherwise only the text scrolls ----
        private int dp(float v) { return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f); }
        private TextView words(String s, float size, int color) {
            TextView v = new TextView(a); v.setText(s); v.setTextSize(size); v.setTextColor(color); v.setLineSpacing(0, 1.2f); whole(v); return v;
        }
        /** Korean lines break between words (Android 13+) */
        private void whole(TextView v) { if (Build.VERSION.SDK_INT >= 33) v.setLineBreakWordStyle(LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE); }
        private Button button(String s, int color, boolean edge, Palette k, Runnable run) {
            Button b = new Button(a);
            b.setText(s); b.setTextSize(15); b.setAllCaps(false); b.setLetterSpacing(0); b.setTextColor(color); b.setTypeface(Typeface.DEFAULT); b.setStateListAnimator(null); b.setGravity(Gravity.CENTER);
            b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(12)); shape.setColor(Color.TRANSPARENT); if (edge) shape.setStroke(dp(1), solid(k.line, k.card));
            GradientDrawable mask = new GradientDrawable(); mask.setCornerRadius(dp(12)); mask.setColor(Color.WHITE);
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(k.accent & 0xFFFFFF | 0x55000000), shape, mask));
            // game controller and TV remote: a clear ring around the chosen button
            b.setOnFocusChangeListener((v, on) -> shape.setStroke(dp(on ? 2 : 1), on ? k.focus : edge ? solid(k.line, k.card) : Color.TRANSPARENT));
            b.setOnClickListener(v -> run.run());
            whole(b);
            return b;
        }
        private LinearLayout column() { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(20), dp(18), dp(20), dp(18)); return l; }
        private LinearLayout.LayoutParams row(float top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(top); return p; }
        private ScrollView scroll(View v) { ScrollView s = new ScrollView(a); s.setScrollbarFadingEnabled(false); s.setFocusable(false); s.addView(v); return s; }

        private void fill(Root root) {
            Palette k = look.get(); Configuration cf = a.getResources().getConfiguration();
            boolean wide = cf.screenHeightDp < 480 && cf.screenWidthDp >= 560, pinned = !wide && cf.screenHeightDp >= 560;
            int link = contrast(k.accent, k.card) >= 4.5 ? k.accent : k.text;
            TextView say = words("", 13, k.text); say.setVisibility(View.GONE); say.setTextIsSelectable(true); say.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            LinearLayout info = column();
            TextView head = words(title(), 18, k.text); head.setTypeface(Typeface.DEFAULT_BOLD); if (Build.VERSION.SDK_INT >= 28) head.setAccessibilityHeading(true);
            info.addView(head);
            info.addView(words(t(TEXT_KO, TEXT_EN), 15, k.text), row(10));
            info.addView(words(t(NOTE_KO, NOTE_EN), 13, k.sub), row(10));
            info.addView(words(t("본문 출처: ", "Text from: ") + "FreeDroidWarn, woheller69, Apache-2.0", 12, k.sub), row(8));
            boolean side = cf.fontScale <= 1.4f;
            LinearLayout links = new LinearLayout(a); links.setOrientation(side ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            Button more = button(t("자세히", "Details"), link, false, k, () -> open(MORE, say)), solution = button(t("해결책", "Solution"), link, false, k, () -> open(SOLUTION, say));
            for (Button b : new Button[]{more, solution}) links.addView(b, side ? new LinearLayout.LayoutParams(0, -1, 1) : row(0));
            info.addView(links, row(6));
            info.addView(say, row(4));
            // all three look the same: nothing leads to one of them
            LinearLayout picks = wide || pinned ? column() : info;
            if (pinned) { picks.setPadding(dp(20), dp(4), dp(20), dp(18)); info.setPadding(dp(20), dp(18), dp(20), dp(4)); }
            picks.addView(button(t("이번만 닫기", "Close this time only"), k.text, true, k, () -> pick(Choice.ONCE)), row(wide || pinned ? 0 : 8));
            picks.addView(button(t("다음 업데이트까지 닫기", "Close until the next update"), k.text, true, k, () -> pick(Choice.UPDATE)), row(8));
            picks.addView(button(t("평생 보지 않기", "Never show again"), k.text, true, k, () -> pick(Choice.NEVER)), row(8));

            LinearLayout card = new LinearLayout(a); card.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable(); bg.setColor(solid(k.card, k.bg)); bg.setCornerRadius(dp(20)); bg.setStroke(dp(1), solid(k.line, k.card));
            card.setBackground(bg); card.setClipToOutline(true);
            if (wide) {
                card.addView(scroll(info), new LinearLayout.LayoutParams(0, -2, 1.5f));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.gravity = Gravity.CENTER_VERTICAL; card.addView(scroll(picks), p);
            } else {
                card.addView(scroll(info), new LinearLayout.LayoutParams(-1, -2, 1));   // when space is short only the text gives way
                if (pinned) card.addView(picks);
            }
            root.removeAllViews(); root.card = card;
            root.addView(card, new FrameLayout.LayoutParams(Math.min(dp(wide ? 760 : 460), dp(cf.screenWidthDp - 32)), -2, Gravity.CENTER));
        }
        private static int solid(int c, int under) {
            int al = Color.alpha(c); if (al == 255) return c;
            return Color.rgb((Color.red(c) * al + Color.red(under) * (255 - al)) / 255, (Color.green(c) * al + Color.green(under) * (255 - al)) / 255, (Color.blue(c) * al + Color.blue(under) * (255 - al)) / 255);
        }

        @Override public void onActivityResumed(Activity x) { if (x == a && stage != DONE) { calm = 0; main.removeCallbacks(tick); main.post(tick); } }
        @Override public void onActivityPaused(Activity x) { if (x == a) main.removeCallbacks(tick); }
        @Override public void onActivityStopped(Activity x) { if (x == a) close(); }
        @Override public void onActivitySaveInstanceState(Activity x, Bundle s) { if (x == a) { s.putInt(KEY, stage); s.putInt(CODE, code(a)); } }
        @Override public void onActivityDestroyed(Activity x) {
            if (x == a) { main.removeCallbacks(tick); close(); a.getApplication().unregisterActivityLifecycleCallbacks(this); hosts.remove(a); }
        }
        @Override public void onActivityCreated(Activity x, Bundle s) {}
        @Override public void onActivityStarted(Activity x) {}
    }

    static double contrast(int a, int b) { double x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); }
    private static double lum(int c) { return 0.2126 * lin(c >> 16 & 255) + 0.7152 * lin(c >> 8 & 255) + 0.0722 * lin(c & 255); }
    private static double lin(int v) { double x = v / 255.0; return x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); }

    /** Holds the card in the middle, clear of the system bars; a tap beside the card closes. */
    @SuppressLint("ViewConstructor") private static final class Root extends FrameLayout {
        View card; Runnable onOutside, onTurn;
        private boolean out; private final long since = SystemClock.uptimeMillis();
        Root(Context c) {
            super(c);
            int g = (int) (12 * getResources().getDisplayMetrics().density);
            setPadding(0, g, 0, g);
            setOnApplyWindowInsetsListener((v, w) -> {
                if (Build.VERSION.SDK_INT >= 30) { Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); setPadding(i.left, i.top + g, i.right, i.bottom + g); }
                return w;
            });
        }
        private boolean outside(MotionEvent e) { Rect r = new Rect(); if (card != null) card.getHitRect(r); return !r.contains((int) e.getX(), (int) e.getY()); }
        @SuppressLint("ClickableViewAccessibility") @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) out = outside(e) && SystemClock.uptimeMillis() - since > 500;
            else if (e.getActionMasked() == MotionEvent.ACTION_UP && out && outside(e)) onOutside.run();
            return true;
        }
        @Override protected void onConfigurationChanged(Configuration n) { super.onConfigurationChanged(n); post(onTurn); }
    }
}
