package com.zyro.vpn;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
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

import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;

/** Shows the QR code and zyro:// link of one profile. */
public class ShareActivity extends Activity {
    private static final int REQ_SAVE = 1;
    private Profile profile;
    private Bitmap code;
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
        findViewById(R.id.save_qr).setOnClickListener(v -> saveQr());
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
            code = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565);
            qr.setImageBitmap(code);
            findViewById(R.id.save_qr).setVisibility(View.VISIBLE);
            qr.setVisibility(View.VISIBLE);
        } catch (Exception e) {      // too much data for one QR code
            code = null;
            qr.setVisibility(View.GONE);
            findViewById(R.id.save_qr).setVisibility(View.GONE);
            Toast.makeText(this, R.string.qr_too_large, Toast.LENGTH_LONG).show();
        }
    }

    /** Android 10 and newer save straight to Pictures/ZYRO VPN; older versions ask where to save. */
    private void saveQr() {
        if (code == null) return;
        String name = "ZYRO-QR-" + System.currentTimeMillis() + ".png";
        if (Build.VERSION.SDK_INT < 29) {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/png")
                    .putExtra(Intent.EXTRA_TITLE, name), REQ_SAVE);
            return;
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ZYRO VPN");
        Uri uri = null;
        try {
            uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        } catch (Exception ignored) {
            // write() reports the failure
        }
        if (!write(uri) && uri != null) getContentResolver().delete(uri, null, null);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == REQ_SAVE && result == RESULT_OK && data != null) write(data.getData());
    }

    private boolean write(Uri uri) {
        boolean saved = false;
        if (uri != null && code != null) {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                saved = out != null && code.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (IOException | RuntimeException e) {
                saved = false;
            }
        }
        Toast.makeText(this, saved ? R.string.qr_saved : R.string.qr_save_failed, Toast.LENGTH_SHORT).show();
        return saved;
    }
}
