package com.zyro.vpn;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

import java.util.Collections;

/** Shows the QR code and zyro:// link of one profile. */
public class ShareActivity extends Activity {
    private Profile profile;
    private String link = "";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Store.localized(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        String id = getIntent().getStringExtra("id");
        for (Profile p : Store.profiles(this)) if (p.id.equals(id)) profile = p;
        if (profile == null || profile.locked) {
            finish();
            return;
        }
        setContentView(R.layout.activity_share);
        getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        getWindow().setGravity(Gravity.BOTTOM);
        findViewById(R.id.close).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.share_name)).setText(profile.name);

        Switch lock = findViewById(R.id.lock);
        lock.setOnCheckedChangeListener((button, checked) -> render(checked));
        render(lock.isChecked());

        findViewById(R.id.copy).setOnClickListener(v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("ZYRO", link));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.send).setOnClickListener(v -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link), null)));
    }

    private void render(boolean lock) {
        ImageView qr = findViewById(R.id.qr);
        try {
            link = ZyroLink.encode(profile, lock);
        } catch (Exception e) {
            finish();
            return;
        }
        ((TextView) findViewById(R.id.link)).setText(link);
        try {
            int size = 720;
            BitMatrix m = new MultiFormatWriter().encode(link, BarcodeFormat.QR_CODE, size, size,
                    Collections.singletonMap(EncodeHintType.MARGIN, 2));
            int[] pixels = new int[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) pixels[y * size + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
            }
            qr.setImageBitmap(Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565));
            qr.setVisibility(View.VISIBLE);
        } catch (Exception e) {      // too much data for one QR code
            qr.setVisibility(View.GONE);
            Toast.makeText(this, R.string.qr_too_large, Toast.LENGTH_LONG).show();
        }
    }
}
