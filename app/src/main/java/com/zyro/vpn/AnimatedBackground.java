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
    static final String[] NAMES = {"Network", "Stars", "Snow", "Rain", "Bubbles", "Matrix", "Waves", "Aurora",
            "Fireflies", "Meteors", "Ripples", "Neon Grid", "Sakura", "Warp", "Orbits", "Equalizer",
            "Confetti", "Hearts", "Spiral", "DNA", "Hexagons", "Lasers", "Pulse", "Galaxy",
            "Lightning", "Glow Orbs", "Vortex", "Triangles"};
    boolean still;
    private int style;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path path = new android.graphics.Path();

    static int saved(Context c) {
        return c.getSharedPreferences("zyro", Context.MODE_PRIVATE).getInt("bg", 0);
    }

    void setStyle(int next) {
        style = next;
        invalidate();
    }

    private static final int DOTS = 34;
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] seeds = new float[DOTS][4];
    private final float[] x = new float[DOTS], y = new float[DOTS];
    private final float density;
    private RadialGradient cyan, violet;

    public AnimatedBackground(Context context, AttributeSet attrs) {
        super(context, attrs);
        style = saved(context);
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
        android.os.PowerManager power = (android.os.PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        boolean moving = !still && !power.isPowerSaveMode()
                && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
        double t = moving ? SystemClock.uptimeMillis() % 3_600_000L / 1000.0 : 0;

        if (style != 0) {
            drawStyle(canvas, w, h, (float) t);
            if (moving) postInvalidateDelayed(33);
            return;
        }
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

    private void fill(int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    private void line(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width * density);
        p.setColor(color);
    }

    private static int alpha(int rgb, float a) {
        return (int) (255 * Math.max(0, Math.min(1, a))) << 24 | rgb;
    }

    private void drawStyle(Canvas c, int w, int h, float t) {
        float d = density;
        if (style >= 16) {
            drawMore(c, w, h, t);
        } else if (style == 6) {                       // waves
            for (int k = 0; k < 3; k++) {
                path.reset();
                path.moveTo(0, h);
                for (int i = 0; i <= 40; i++)
                    path.lineTo(w * i / 40f, h * (0.6f + 0.1f * k)
                            + h * 0.04f * (float) Math.sin(i * 0.25f + t * (1 + k * 0.4f) + k * 2));
                path.lineTo(w, h);
                path.close();
                fill(alpha(k == 1 ? 0x7C3AED : 0x22D3EE, 0.16f));
                c.drawPath(path, p);
            }
        } else if (style == 7) {                // aurora
            int[] colors = {0x34D399, 0x22D3EE, 0xA855F7};
            for (int k = 0; k < 3; k++) {
                for (int i = 0; i <= 40; i++) {
                    float x = w * i / 40f;
                    float y = h * (0.18f + 0.14f * k) + h * 0.07f * (float) Math.sin(i * 0.2f + t * 0.5f + k * 2);
                    line(alpha(colors[k], 0.1f + 0.06f * (float) Math.sin(i * 0.7f + t + k)), w / 40f / d);
                    c.drawLine(x, y, x, y + h * 0.16f, p);
                }
            }
        } else if (style == 10) {               // ripples
            for (int i = 0; i < 9; i++) {
                float[] s = seeds[i];
                float age = wrap(t * 0.22f + s[0]);
                line(alpha(0x22D3EE, 0.6f * (1 - age)), 1.5f);
                c.drawCircle(s[1] * w, seeds[i + 9][0] * h, age * w * 0.35f, p);
            }
        } else if (style == 11) {               // neon grid
            float top = h * 0.55f;
            line(alpha(0xD946EF, 0.45f), 1);
            for (int i = -8; i <= 8; i++) c.drawLine(w / 2f + i * w * 0.04f, top, w / 2f + i * w * 0.3f, h, p);
            for (int i = 0; i < 12; i++) {
                float z = wrap(i / 12f + t * 0.12f);
                float y = top + (h - top) * z * z;
                c.drawLine(0, y, w, y, p);
            }
            fill(alpha(0xF472B6, 0.35f));
            c.drawCircle(w / 2f, top - w * 0.22f, w * 0.17f * (1 + 0.03f * (float) Math.sin(t * 2)), p);
        } else if (style == 14) {               // orbits
            for (int i = 1; i <= 6; i++) {
                float r = w * 0.12f * i, a = t * (0.9f / i) + i;
                line(alpha(0x8B5CF6, 0.25f), 1);
                c.drawCircle(w / 2f, h * 0.45f, r, p);
                fill(alpha(0x22D3EE, 0.8f));
                c.drawCircle(w / 2f + r * (float) Math.cos(a), h * 0.45f + r * (float) Math.sin(a), 4 * d, p);
            }
        } else if (style == 15) {               // equalizer
            for (int i = 0; i < 24; i++) {
                float v = Math.abs((float) Math.sin(t * (1.2f + seeds[i][0] * 2) + i));
                fill(alpha(i % 2 == 0 ? 0x22D3EE : 0xA855F7, 0.28f));
                c.drawRect(w * i / 24f + d, h - h * (0.05f + 0.25f * v), w * (i + 1) / 24f - d, h, p);
            }
        } else {                                // particles
            for (int i = 0; i < DOTS; i++) {
                float[] s = seeds[i];
                float a = s[0], b = s[1], r = 1 + Math.abs(s[2]) * 300;
                float sway = (float) Math.sin(t + i) * 12 * d;
                if (style == 1) {               // stars
                    fill(alpha(0xFFFFFF, 0.5f + 0.45f * (float) Math.sin(t * 2 + i)));
                    c.drawCircle(a * w, b * h, r * d * 0.6f, p);
                } else if (style == 2) {        // snow
                    fill(alpha(0xFFFFFF, 0.6f));
                    c.drawCircle(a * w + sway, wrap(b + t * (0.03f + r * 0.012f)) * h, r * d, p);
                } else if (style == 3) {        // rain
                    float x = a * w, y = wrap(b + t * (0.5f + r * 0.08f)) * h;
                    line(alpha(0x7DD3FC, 0.45f), 1);
                    c.drawLine(x, y, x - 3 * d, y + 18 * d, p);
                } else if (style == 4) {        // bubbles
                    line(alpha(0x67E8F9, 0.45f), 1.2f);
                    c.drawCircle(a * w + sway, wrap(b - t * (0.02f + r * 0.008f)) * h, r * 3 * d, p);
                } else if (style == 5) {        // matrix
                    float y = wrap(b + t * (0.08f + r * 0.03f)) * h;
                    for (int k = 0; k < 10; k++) {
                        fill(alpha(0x22C55E, 0.7f * (1 - k / 10f)));
                        p.setTextSize(13 * d);
                        c.drawText(String.valueOf((char) ('0' + (i + k + (int) (t * 6)) % 43)),
                                w * i / (float) DOTS, y - k * 14 * d, p);
                    }
                } else if (style == 8) {        // fireflies
                    float x = a * w + (float) Math.sin(t * 0.6f + i) * 30 * d;
                    float y = b * h + (float) Math.cos(t * 0.5f + i * 2) * 30 * d;
                    float on = 0.5f + 0.5f * (float) Math.sin(t * 1.7f + i * 3);
                    fill(alpha(0xFDE047, on * 0.18f));
                    c.drawCircle(x, y, 9 * d, p);
                    fill(alpha(0xFEF08A, on));
                    c.drawCircle(x, y, 2 * d, p);
                } else if (style == 9) {        // meteors
                    if (i >= 12) break;
                    float k = wrap(t * (0.12f + r * 0.02f) + b);
                    float x = (a + 0.7f - k * 1.4f) * w, y = k * h * 1.2f - h * 0.1f;
                    line(alpha(0xC4B5FD, 0.7f), 2);
                    c.drawLine(x, y, x + 45 * d, y - 40 * d, p);
                } else if (style == 12) {       // sakura
                    float x = wrap(a + t * 0.02f) * w + sway, y = wrap(b + t * (0.025f + r * 0.008f)) * h;
                    fill(alpha(0xF9A8D4, 0.65f));
                    c.save();
                    c.rotate(t * 40 + i * 37, x, y);
                    c.drawOval(x - 6 * d, y - 3 * d, x + 6 * d, y + 3 * d, p);
                    c.restore();
                } else {                        // warp
                    float k = wrap(t * 0.35f + b), ang = a * 6.2832f;
                    float far = k * k * Math.max(w, h) * 0.8f;
                    float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
                    line(alpha(0xBAE6FD, k), 1.5f);
                    c.drawLine(w / 2f + cos * far, h / 2f + sin * far,
                            w / 2f + cos * far * 1.15f, h / 2f + sin * far * 1.15f, p);
                }
            }
        }
    }

    private void drawMore(Canvas c, int w, int h, float t) {
        float d = density, cx = w / 2f, cy = h * 0.45f;
        int[] colors = {0x22D3EE, 0xA855F7, 0xF472B6, 0xFACC15, 0x34D399};
        for (int i = 0; i < DOTS; i++) {
            float[] s = seeds[i];
            float a = s[0], b = s[1], r = 1 + Math.abs(s[2]) * 300;
            int rgb = colors[i % colors.length];
            float rise = wrap(b - t * (0.03f + r * 0.006f)) * h;
            if (style == 16) {              // confetti
                float y = wrap(b + t * (0.04f + r * 0.01f)) * h;
                fill(alpha(rgb, 0.7f));
                c.drawRect(a * w, y, a * w + 5 * d, y + 9 * d * Math.abs((float) Math.sin(t * 3 + i)), p);
            } else if (style == 17) {       // hearts
                fill(alpha(0xFB7185, 0.55f));
                p.setTextSize((10 + r * 4) * d);
                c.drawText("\u2665", a * w, rise, p);
            } else if (style == 18 || style == 26) {   // spiral, vortex
                float k = style == 26 ? 1 - wrap(t * 0.12f + b) : i / (float) DOTS;
                float angle = k * 14 + t * 0.6f + (style == 26 ? a * 6.28f : 0);
                fill(alpha(rgb, 0.75f));
                c.drawCircle(cx + k * w * 0.55f * (float) Math.cos(angle),
                        cy + k * w * 0.55f * (float) Math.sin(angle), (1.5f + k * 2.5f) * d, p);
            } else if (style == 19) {       // DNA
                float y = h * i / (float) DOTS, x = w * 0.25f * (float) Math.sin(i * 0.4f + t);
                line(alpha(0x64748B, 0.35f), 1);
                c.drawLine(cx - x, y, cx + x, y, p);
                fill(alpha(0x22D3EE, 0.8f));
                c.drawCircle(cx + x, y, 4 * d, p);
                fill(alpha(0xA855F7, 0.8f));
                c.drawCircle(cx - x, y, 4 * d, p);
            } else if (style == 20 || style == 27) {   // hexagons, triangles
                int sides = style == 20 ? 6 : 3;
                float x = a * w, size = (8 + r * 4) * d, turn = t * 0.4f + i;
                path.reset();
                for (int k = 0; k <= sides; k++) {
                    float angle = turn + k * 6.2832f / sides;
                    float px = x + size * (float) Math.cos(angle), py = rise + size * (float) Math.sin(angle);
                    if (k == 0) path.moveTo(px, py); else path.lineTo(px, py);
                }
                line(alpha(rgb, 0.4f), 1.2f);
                c.drawPath(path, p);
            } else if (style == 21) {       // lasers
                if (i >= 10) break;
                line(alpha(rgb, 0.35f), 2);
                c.drawLine(a * w, h, cx + w * (float) Math.sin(t * (0.3f + b) + i), 0, p);
            } else if (style == 22) {       // pulse
                if (i >= 8) break;
                float k = wrap(t * 0.2f + i / 8f);
                line(alpha(0x22D3EE, 0.5f * (1 - k)), 2);
                c.drawCircle(cx, cy, k * w * 0.8f, p);
            } else if (style == 23) {       // galaxy
                float dist = (0.05f + b * 0.55f) * w, angle = a * 6.28f + t * 0.15f / (0.2f + b);
                fill(alpha(i % 3 == 0 ? 0xC4B5FD : 0xFFFFFF, 0.75f));
                c.drawCircle(cx + dist * (float) Math.cos(angle), cy + dist * 0.5f * (float) Math.sin(angle), r * 0.5f * d, p);
            } else if (style == 24) {       // lightning
                if (i >= 3) break;
                float k = wrap(t * 0.4f + a);
                if (k > 0.25f) continue;
                path.reset();
                float x = (0.2f + i * 0.3f) * w;
                path.moveTo(x, 0);
                for (int n = 1; n <= 10; n++) path.lineTo(x + seeds[i * 10 + n - 1][2] * 2500 * d, h * n / 14f);
                line(alpha(0xBAE6FD, 1 - k * 4), 2);
                c.drawPath(path, p);
            } else {                        // glow orbs
                if (i >= 12) break;
                float x = a * w + (float) Math.sin(t * 0.3f + i) * 40 * d;
                for (int k = 3; k > 0; k--) {
                    fill(alpha(rgb, 0.07f));
                    c.drawCircle(x, rise, r * 4 * k * d, p);
                }
            }
        }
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
