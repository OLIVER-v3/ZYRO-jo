package com.zyro.vpn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Flat round connect button. A coloured arc turns around it only while connecting. */
public class PowerButton extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final Drawable icon;
    private final float dp;
    private final int offColor, onColor;
    private ValueAnimator spin, fade;
    private float angle;
    private int state = -1;

    public PowerButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        offColor = context.getColor(R.color.power_off);
        onColor = context.getColor(R.color.power_on);
        icon = context.getDrawable(R.drawable.ic_power).mutate();
        fill.setColor(offColor);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(4 * dp);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring.setColor(context.getColor(R.color.accent));
        setClickable(true);
        setFocusable(true);
    }

    void setState(int next) {
        if (next == state) return;
        boolean first = state == -1;
        state = next;
        setEnabled(next != ZyroVpnService.CONNECTING);

        int target = next == ZyroVpnService.ON ? onColor : offColor;
        if (fade != null) fade.cancel();
        if (first) {
            fill.setColor(target);
        } else {
            fade = ValueAnimator.ofArgb(fill.getColor(), target);
            fade.setDuration(300);
            fade.addUpdateListener(a -> {
                fill.setColor((int) a.getAnimatedValue());
                invalidate();
            });
            fade.start();
        }

        stopSpin();
        if (next == ZyroVpnService.CONNECTING) startSpin();
        invalidate();
    }

    private void startSpin() {
        spin = ValueAnimator.ofFloat(0, 360);
        spin.setDuration(900);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new LinearInterpolator());
        spin.addUpdateListener(a -> {
            angle = (float) a.getAnimatedValue();
            invalidate();
        });
        spin.start();
    }

    private void stopSpin() {
        if (spin != null) spin.cancel();
        spin = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        canvas.drawCircle(cx, cy, 40 * dp, fill);
        if (state == ZyroVpnService.CONNECTING) {
            float r = 47 * dp;
            arc.set(cx - r, cy - r, cx + r, cy + r);
            canvas.drawArc(arc, angle - 90, 100, false, ring);
        }
        int half = (int) (17 * dp);
        icon.setBounds((int) cx - half, (int) cy - half, (int) cx + half, (int) cy + half);
        icon.draw(canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (isEnabled() && action == MotionEvent.ACTION_DOWN) {
            animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            animate().scaleX(1f).scaleY(1f).setDuration(150).start();
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopSpin();
        state = -1;
        super.onDetachedFromWindow();
    }
}
