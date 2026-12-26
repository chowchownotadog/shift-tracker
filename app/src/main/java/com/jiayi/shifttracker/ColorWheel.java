package com.jiayi.shifttracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;

/** Hue and saturation wheel. Brightness is set from outside. */
final class ColorWheel extends View {
    interface Listener { void changed(int colour); }

    private final float[] hsv = new float[3];
    private final Paint wheel = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint(Paint.ANTI_ALIAS_FLAG),
            ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cx, cy, radius;
    private Listener listener;

    ColorWheel(Context c, int colour, Listener l) {
        super(c);
        Color.colorToHSV(colour, hsv);
        listener = l;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(5 * getResources().getDisplayMetrics().density);
    }

    int colour() { return Color.HSVToColor(hsv); }

    float brightness() { return hsv[2]; }

    void brightness(float v) {
        hsv[2] = v;
        invalidate();
        listener.changed(colour());
    }

    @Override protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        setMeasuredDimension(size, Math.min(size, (int) (260 * getResources().getDisplayMetrics().density)));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h / 2f;
        radius = Math.min(w, h) / 2f - 12 * getResources().getDisplayMetrics().density;
        int[] hues = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
        Shader sweep = new SweepGradient(cx, cy, hues, null);
        Shader white = new RadialGradient(cx, cy, radius, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        wheel.setShader(new ComposeShader(sweep, white, PorterDuff.Mode.SRC_OVER));
    }

    @Override protected void onDraw(Canvas c) {
        c.drawCircle(cx, cy, radius, wheel);
        shade.setColor(Color.argb((int) ((1 - hsv[2]) * 255), 0, 0, 0));
        c.drawCircle(cx, cy, radius, shade);
        double a = Math.toRadians(hsv[0]);
        float x = cx + (float) (Math.cos(a) * hsv[1] * radius), y = cy + (float) (Math.sin(a) * hsv[1] * radius);
        ring.setColor(hsv[2] > 0.5f ? 0xFF111827 : 0xFFFFFFFF);
        c.drawCircle(x, y, 11 * getResources().getDisplayMetrics().density, ring);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float dx = e.getX() - cx, dy = e.getY() - cy;
        float deg = (float) Math.toDegrees(Math.atan2(dy, dx));
        hsv[0] = deg < 0 ? deg + 360 : deg;
        hsv[1] = Math.min(1f, (float) Math.hypot(dx, dy) / radius);
        getParent().requestDisallowInterceptTouchEvent(true);
        invalidate();
        listener.changed(colour());
        return true;
    }
}
