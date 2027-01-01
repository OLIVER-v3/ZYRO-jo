package com.zyro.vpn;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** In-app QR scanner. The older camera API keeps the app free of extra libraries. */
@SuppressWarnings("deprecation")
public class ScanActivity extends Activity implements SurfaceHolder.Callback {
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
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            open();
        } else {
            Toast.makeText(this, R.string.camera_needed, Toast.LENGTH_LONG).show();
            finish();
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
            finish();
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
                    } else if (!done) {
                        done = true;
                        setResult(RESULT_OK, new Intent().putExtra("text", text));
                        finish();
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
