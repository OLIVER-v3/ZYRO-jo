package com.zyro.vpn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/** Slowly drifting glows and dots joined by thin lines, drawn behind the main screen. */
public class AnimatedBackground extends View {
    private static final int DOTS = 34;
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] seeds = new float[DOTS][4];
    private final float[] x = new float[DOTS], y = new float[DOTS];
    private final float density;
    private RadialGradient cyan, violet;

    public AnimatedBackground(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        Random random = new Random(7);
        for (float[] s : seeds) {
            s[0] = random.nextFloat();
            s[1] = random.nextFloat();
            s[2] = (random.nextFloat() - 0.5f) * 0.02f;   // screens per second
            s[3] = (random.nextFloat() - 0.5f) * 0.02f;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float radius = Math.max(1, w * 0.8f);
        cyan = new RadialGradient(0, 0, radius, 0x3322D3EE, 0x0022D3EE, Shader.TileMode.CLAMP);
        violet = new RadialGradient(0, 0, radius, 0x337C3AED, 0x007C3AED, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        // Holds still when the phone has animations turned off.
        boolean moving = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
        double t = moving ? SystemClock.uptimeMillis() % 3_600_000L / 1000.0 : 0;

        drawGlow(canvas, cyan, w * (0.25f + 0.2f * (float) Math.sin(t * 0.25)),
                h * (0.2f + 0.1f * (float) Math.cos(t * 0.31)), w);
        drawGlow(canvas, violet, w * (0.75f + 0.2f * (float) Math.cos(t * 0.21)),
                h * (0.7f + 0.12f * (float) Math.sin(t * 0.17)), w);

        for (int i = 0; i < DOTS; i++) {
            float[] s = seeds[i];
            x[i] = wrap(s[0] + s[2] * (float) t) * w;
            y[i] = wrap(s[1] + s[3] * (float) t) * h;
        }
        float near = 90 * density;
        dot.setStrokeWidth(density);
        for (int i = 0; i < DOTS; i++) {
            for (int j = i + 1; j < DOTS; j++) {
                float d = (float) Math.hypot(x[i] - x[j], y[i] - y[j]);
                if (d < near) {
                    dot.setColor(0x22D3EE | (int) (50 * (1 - d / near)) << 24);
                    canvas.drawLine(x[i], y[i], x[j], y[j], dot);
                }
            }
            dot.setColor(0x6622D3EE);
            canvas.drawCircle(x[i], y[i], 1.8f * density, dot);
        }
        if (moving) postInvalidateDelayed(33);   // about 30 fps; stops while the screen is hidden
    }

    private void drawGlow(Canvas canvas, RadialGradient shader, float cx, float cy, int width) {
        glow.setShader(shader);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.drawCircle(0, 0, width * 0.8f, glow);
        canvas.restore();
    }

    private static float wrap(float v) {
        return v - (float) Math.floor(v);
    }
}
