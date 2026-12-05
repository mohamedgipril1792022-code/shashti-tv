package com.shashti.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.EnumMap;
import java.util.Map;

/** سكانر كود التلفزيون: كاميرا خلفية + قراءة QR بمكتبة zxing الموجودة أصلاً. */
public class ScannerActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    private Camera cam;
    private SurfaceView sv;
    private volatile boolean busy = false;
    private volatile boolean done = false;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        sv = new SurfaceView(this);
        sv.getHolder().addCallback(this);
        root.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView hint = new TextView(this);
        hint.setText("وجّه الكاميرا ناحية الكود اللي على التلفزيون");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(17);
        hint.setBackgroundColor(Color.parseColor("#99000000"));
        hint.setPadding(30, 20, 30, 20);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.topMargin = 70; hp.leftMargin = 40;
        root.addView(hint, hp);
        setContentView(root);
    }

    public void surfaceCreated(SurfaceHolder h) { open(); }

    public void surfaceChanged(SurfaceHolder h, int fmt, int w, int hh) {
        try { if (cam != null) cam.startPreview(); } catch (Exception ignored) { }
    }

    public void surfaceDestroyed(SurfaceHolder h) { close(); }

    private int camId = 0;
    private boolean frontCam = false;

    private void open() {
        try {
            // the back camera, unless the phone has none
            int id = -1;
            Camera.CameraInfo ci = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, ci);
                if (ci.facing == Camera.CameraInfo.CAMERA_FACING_BACK) { id = i; break; }
            }
            camId = id >= 0 ? id : 0;
            Camera.getCameraInfo(camId, ci);
            frontCam = ci.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
            cam = Camera.open(camId);
            cam.setPreviewDisplay(sv.getHolder());
            // the preview must stand upright: sensor orientation vs the way the phone is held now,
            // and a front camera is mirrored, so its angle is compensated the other way round
            int degrees = 0;
            try {
                int r = getWindowManager().getDefaultDisplay().getRotation();
                if (r == android.view.Surface.ROTATION_90) degrees = 90;
                else if (r == android.view.Surface.ROTATION_180) degrees = 180;
                else if (r == android.view.Surface.ROTATION_270) degrees = 270;
            } catch (Throwable ignored) { }
            int angle;
            if (frontCam) {
                angle = (ci.orientation + degrees) % 360;
                angle = (360 - angle) % 360;
            } else {
                angle = (ci.orientation - degrees + 360) % 360;
            }
            cam.setDisplayOrientation(angle);
            Camera.Parameters p = cam.getParameters();
            Camera.Size best = null;
            for (Camera.Size s : p.getSupportedPreviewSizes()) {
                if (s.width <= 1280 && (best == null || s.width > best.width)) best = s;
            }
            if (best != null) p.setPreviewSize(best.width, best.height);
            try { p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE); } catch (Exception ignored) { }
            cam.setParameters(p);
            cam.setPreviewCallback(this);
            cam.startPreview();
        } catch (Exception e) {
            finish();
        }
    }

    private void close() {
        try { if (cam != null) { cam.setPreviewCallback(null); cam.stopPreview(); cam.release(); } } catch (Exception ignored) { }
        cam = null;
    }

    public void onPreviewFrame(byte[] data, Camera c) {
        if (busy || done || c == null || data == null) return;
        busy = true;
        try {
            Camera.Size s = c.getParameters().getPreviewSize();
            PlanarYUVLuminanceSource src = new PlanarYUVLuminanceSource(data, s.width, s.height, 0, 0, s.width, s.height, frontCam);
            BinaryBitmap bmp = new BinaryBitmap(new HybridBinarizer(src));
            Map<DecodeHintType, Object> hints = new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
            hints.put(DecodeHintType.CHARACTER_SET, "UTF-8");
            Result r = new QRCodeReader().decode(bmp, hints);
            String t = r == null ? null : r.getText();
            if (t != null && t.length() > 0) {
                done = true;
                final String out = t;
                ui.post(new Runnable() { public void run() {
                    Intent i = new Intent();
                    i.putExtra("qr", out);
                    setResult(RESULT_OK, i);
                    finish();
                } });
            }
        } catch (Exception ignored) {
        } finally {
            busy = false;
        }
    }

    @Override protected void onPause() { super.onPause(); close(); }
}
