package dev.flair.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.View;

/** M3 switch (52 x 32 dp): the thumb grows when on, grows more while pressed, and moves on a spring. */
class M3Switch extends View {
    private final int on, onThumb, off, offThumb, outline;
    private final float d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean checked;
    private float t; // 0 = off, 1 = on
    private ValueAnimator anim;

    M3Switch(Context c, int on, int onThumb, int off, int offThumb, int outline) {
        super(c);
        this.on = on; this.onThumb = onThumb; this.off = off; this.offThumb = offThumb; this.outline = outline;
        d = c.getResources().getDisplayMetrics().density;
        setDuplicateParentStateEnabled(true); // pressed when its row is pressed
    }

    boolean isChecked() { return checked; }

    void setChecked(boolean c, boolean animate) {
        checked = c;
        if (anim != null) anim.cancel();
        if (!animate) { t = c ? 1 : 0; invalidate(); return; }
        Spring s = new Spring(0.7f, 0.35f);
        anim = ValueAnimator.ofFloat(t, c ? 1 : 0);
        anim.setDuration(s.durationMs);
        anim.setInterpolator(s::getInterpolation);
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(Math.round(52 * d), Math.round(32 * d)); }

    @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        ArgbEvaluator mix = new ArgbEvaluator();
        float k = Math.max(0, Math.min(1, t)), w = getWidth(), h = getHeight(), stroke = 2 * d;
        p.setStyle(Paint.Style.FILL);
        p.setColor((int) mix.evaluate(k, off, on));
        c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
        if (k < 1) { // outline fades out as it turns on
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(stroke);
            p.setColor(outline);
            p.setAlpha(Math.round(255 * (1 - k)));
            c.drawRoundRect(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2, h / 2, h / 2, p);
        }
        float r = (isPressed() ? 14 : 8 + 4 * k) * d; // 16 dp off, 24 dp on, 28 dp pressed
        p.setStyle(Paint.Style.FILL);
        p.setColor((int) mix.evaluate(k, offThumb, onThumb));
        c.drawCircle(h / 2 + t * (w - h), h / 2, r, p);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
