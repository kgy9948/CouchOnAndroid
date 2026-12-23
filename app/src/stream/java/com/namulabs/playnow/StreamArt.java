package com.namulabs.playnow;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;

import com.namulabs.playnow.ui.BeamScene;
import com.namulabs.playnow.ui.Motion;

/** The monitor-to-phone picture on the empty screen and in the first setup; the light keeps moving while it is visible. */
final class StreamArt extends View {
    private final BeamScene scene;

    StreamArt(Context c, Palette pal) {
        super(c);
        scene = new BeamScene(pal);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas c) {
        boolean move = Motion.on();
        float u = Math.min(getHeight() / 2.9f, getWidth() / 7.4f);
        scene.draw(c, getWidth() / 2f, getHeight() / 2f - u * 0.06f, u, 1f, move ? (SystemClock.uptimeMillis() % 4000) / 4000f * 1.25f : 0.2f);
        if (move && isShown()) postInvalidateDelayed(33);
    }

    @Override protected void onVisibilityChanged(View v, int vis) { super.onVisibilityChanged(v, vis); invalidate(); }
}
