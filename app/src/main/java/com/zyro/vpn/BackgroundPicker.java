package com.zyro.vpn;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Full screen grid of live background previews. */
final class BackgroundPicker {
    static void show(Activity a) {
        float d = a.getResources().getDisplayMetrics().density;
        Dialog dialog = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * d);
        list.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(a);
        title.setText(R.string.change_bg);
        title.setTextSize(20);
        title.setTextColor(a.getColor(R.color.text));
        title.setPadding(pad / 2, pad, 0, pad);
        list.addView(title);

        LinearLayout row = null;
        for (int i = 0; i < AnimatedBackground.NAMES.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(a);
                list.addView(row);
            }
            final int style = i;
            FrameLayout card = new FrameLayout(a);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(a.getColor(R.color.bg));
            shape.setCornerRadius(16 * d);
            if (i == AnimatedBackground.saved(a)) shape.setStroke((int) (3 * d), a.getColor(R.color.accent));
            card.setBackground(shape);
            card.setClipToOutline(true);
            AnimatedBackground preview = new AnimatedBackground(a, null);
            preview.setStyle(i);
            preview.still = i != AnimatedBackground.saved(a);
            card.addView(preview);
            TextView name = new TextView(a);
            name.setText(AnimatedBackground.NAMES[i]);
            name.setTextColor(a.getColor(R.color.text));
            name.setPadding(pad, pad, pad, pad);
            card.addView(name, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM));
            card.setOnClickListener(v -> {
                a.getSharedPreferences("zyro", Context.MODE_PRIVATE).edit().putInt("bg", style).apply();
                ((AnimatedBackground) a.findViewById(R.id.bg)).setStyle(style);
                dialog.dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (170 * d), 1);
            lp.setMargins(pad / 2, pad / 2, pad / 2, pad / 2);
            row.addView(card, lp);
        }
        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(a.getColor(R.color.bg));
        scroll.setFitsSystemWindows(true);
        scroll.addView(list);
        dialog.setContentView(scroll);
        dialog.show();
    }
}
