package com.zyro.vpn;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.io.InputStream;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** In-app QR scanner. The older camera API keeps the app free of extra libraries. */
@SuppressWarnings("deprecation")
public class ScanActivity extends Activity implements SurfaceHolder.Callback {
    private static final int REQ_IMAGE = 2;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private SurfaceView preview;
    private Camera camera;
    private boolean surfaceReady, done;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Store.localized(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_scan);
        preview = findViewById(R.id.preview);
        preview.getHolder().addCallback(this);
        findViewById(R.id.close).setOnClickListener(v -> finish());
        findViewById(R.id.gallery).setOnClickListener(v -> pickImage());
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            open();
        } else {
            // Stay open: a photo can still be picked without the camera.
            Toast.makeText(this, R.string.camera_needed, Toast.LENGTH_LONG).show();
        }
    }

    @Override public void surfaceCreated(SurfaceHolder holder) { surfaceReady = true; open(); }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { surfaceReady = false; close(); }

    @Override
    protected void onResume() {
        super.onResume();
        open();
    }

    @Override
    protected void onPause() {
        close();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        decoder.shutdownNow();
        super.onDestroy();
    }

    private void open() {
        if (camera != null || !surfaceReady
                || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            camera = Camera.open(0);
            Camera.CameraInfo info = new Camera.CameraInfo();
            Camera.getCameraInfo(0, info);
            camera.setDisplayOrientation(info.orientation);

            Camera.Parameters params = camera.getParameters();
            Camera.Size best = params.getPreviewSize();
            for (Camera.Size s : params.getSupportedPreviewSizes()) {
                if (s.width <= 1920 && s.height <= 1080 && s.width * s.height > best.width * best.height) best = s;
            }
            params.setPreviewSize(best.width, best.height);
            if (params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(params);

            // Portrait: the picture is rotated, so its width and height swap.
            int width = ((View) preview.getParent()).getWidth();
            preview.setLayoutParams(new FrameLayout.LayoutParams(width, width * best.width / best.height, Gravity.CENTER));
            camera.setPreviewDisplay(preview.getHolder());
            camera.startPreview();
            nextFrame();
        } catch (Exception e) {
            close();
            Toast.makeText(this, R.string.camera_needed, Toast.LENGTH_LONG).show();
        }
    }

    private void pickImage() {
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(pick, REQ_IMAGE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_qr_in_image, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != REQ_IMAGE || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        decoder.execute(() -> {
            String text = decodeImage(uri);
            runOnUiThread(() -> {
                if (text == null) Toast.makeText(this, R.string.no_qr_in_image, Toast.LENGTH_LONG).show();
                else deliver(text);
            });
        });
    }

    private void deliver(String text) {
        if (done || isFinishing()) return;
        done = true;
        setResult(RESULT_OK, new Intent().putExtra("text", text));
        finish();
    }

    /** Tries a large copy of the photo first, then smaller ones, which helps with noisy pictures. */
    private String decodeImage(Uri uri) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, options);
            }
            int largest = Math.max(options.outWidth, options.outHeight);
            options.inJustDecodeBounds = false;
            for (int target : new int[]{2048, 1024, 600}) {
                options.inSampleSize = 1;
                while (largest / options.inSampleSize > target) options.inSampleSize *= 2;
                Bitmap bitmap;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    bitmap = BitmapFactory.decodeStream(in, null, options);
                }
                if (bitmap == null) return null;
                int w = bitmap.getWidth(), h = bitmap.getHeight();
                int[] pixels = new int[w * h];
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
                bitmap.recycle();
                LuminanceSource source = new RGBLuminanceSource(w, h, pixels);
                String text = read(source);
                if (text == null) text = read(source.invert());
                if (text != null) return text;
            }
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
        return null;
    }

    private static String read(LuminanceSource source) {
        Map<DecodeHintType, Object> hints = Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        try {
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)), hints).getText();
        } catch (Exception e) {
            return null;
        }
    }

    private void nextFrame() {
        if (camera == null || done) return;
        camera.setOneShotPreviewCallback((data, source) -> {
            if (camera == null) return;
            Camera.Size size = source.getParameters().getPreviewSize();
            decoder.execute(() -> {
                String text = decode(data, size.width, size.height);
                runOnUiThread(() -> {
                    if (text == null) {
                        preview.postDelayed(this::nextFrame, 100);
                    } else {
                        deliver(text);
                    }
                });
            });
        });
    }

    private static String decode(byte[] data, int width, int height) {
        try {
            PlanarYUVLuminanceSource source =
                    new PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false);
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
        } catch (Exception e) {
            return null;
        }
    }

    private void close() {
        if (camera == null) return;
        camera.setOneShotPreviewCallback(null);
        camera.stopPreview();
        camera.release();
        camera = null;
    }
}
