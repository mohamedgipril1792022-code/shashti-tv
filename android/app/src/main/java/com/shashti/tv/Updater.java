package com.shashti.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks the published version on GitHub Pages and installs a newer APK. */
public class Updater {
    static final String VERSION_URL = "https://mohamedgipril1792022-code.github.io/shashti-tv/version.json";
    /* اسم الإصدار صريح: "latest/download" بيتحوّل لأحدث إصدار أي منصة، وإصدار الويندوز مالوش APK */
    static final String APK_URL = "https://github.com/mohamedgipril1792022-code/shashti-tv/releases/download/latest/shashti-tv.apk";

    static int myCode(Activity a) {
        try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode; }
        catch (Exception e) { return 0; }
    }

    static void check(Activity a, boolean manual) {
        if (!manual) {
            long last = a.getSharedPreferences("upd", Activity.MODE_PRIVATE).getLong("last", 0);
            if (System.currentTimeMillis() - last < 15L * 60 * 1000) return; // at most every 15 minutes
        }
        a.getSharedPreferences("upd", Activity.MODE_PRIVATE).edit().putLong("last", System.currentTimeMillis()).apply();
        if (manual) Toast.makeText(a, "بدوّر على تحديث…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                JSONObject j = new JSONObject(new String(get(VERSION_URL + "?t=" + System.currentTimeMillis()), "UTF-8"));
                int code = j.getInt("code");
                String name = j.optString("name", String.valueOf(code));
                a.runOnUiThread(() -> {
                    if (code <= myCode(a)) {
                        if (manual) Toast.makeText(a, "✅ عندك آخر نسخة", Toast.LENGTH_SHORT).show();
                        if (manual) done(a, "latest");
                        return;
                    }
                    if (manual) done(a, "found");
                    final AlertDialog dlg = new AlertDialog.Builder(a)
                        .setTitle("🔄 فيه نسخة جديدة (" + name + ")")
                        .setMessage("تحب تحدّث دلوقتي؟ مواقعك وتكملاتك مش هتتمسح.")
                        .setPositiveButton("حدّث", (d, w) -> download(a))
                        .setNegativeButton("بعدين", null)
                        .create();
                    // the box's OK dies until a button owns the focus: hand it to «حدّث» as the dialog opens
                    dlg.setOnShowListener(d -> {
                        android.widget.Button b = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
                        if (b != null) { b.setFocusable(true); b.requestFocus(); b.post(b::requestFocus); }
                    });
                    dlg.show();
                });
            } catch (Exception e) {
                if (manual) a.runOnUiThread(() -> Toast.makeText(a, "تعذّر التحقق من التحديث", Toast.LENGTH_SHORT).show());
                if (manual) done(a, "error");
            }
        }).start();
    }

    /** sajo-upd: the arrows on the launcher stop turning */
    private static void done(Activity a, String state) {
        if (a instanceof MainActivity) ((MainActivity) a).pageCall("window.__sajoUpdDone&&__sajoUpdDone('" + state + "')");
    }

    private static volatile boolean aborted = false;

    private interface Progress { void on(long got, long total); }

    private static void download(Activity a) {
        aborted = false;
        final android.widget.ProgressBar pb = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100); pb.setIndeterminate(true);
        final AlertDialog dlg = new AlertDialog.Builder(a)
            .setTitle("⬇ بنزّل التحديث…")
            .setView(pb)
            .setNegativeButton("إلغاء", (d, w) -> aborted = true)
            .setOnCancelListener(d -> aborted = true)
            .create();
        // the box's OK dies until a button owns the focus: hand it to «إلغاء» as the dialog opens
        dlg.setOnShowListener(d -> {
            android.widget.Button b = dlg.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (b != null) { b.setFocusable(true); b.requestFocus(); b.post(b::requestFocus); }
        });
        dlg.show();
        new Thread(() -> {
            try {
                byte[] apk = getWithProgress(APK_URL, (got, total) -> a.runOnUiThread(() -> {
                    if (total > 0) {
                        pb.setIndeterminate(false);
                        int pc = (int) (got * 100 / total);
                        pb.setProgress(pc);
                        dlg.setTitle("⬇ بنزّل التحديث… " + pc + "%");
                    }
                }));
                dlg.dismiss();
                if (aborted) return;
                if (apk == null || apk.length < 100000)
                    throw new Exception("bad apk: " + (apk == null ? 0 : apk.length) + " bytes");
                File f = new File(a.getExternalFilesDir(null), "sajo-tv-update.apk");
                try (FileOutputStream o = new FileOutputStream(f)) { o.write(apk); }
                a.runOnUiThread(() -> install(a, f));
            } catch (Exception e) {
                a.runOnUiThread(() -> { dlg.dismiss(); if (!aborted) Toast.makeText(a, "تعذّر تنزيل التحديث", Toast.LENGTH_LONG).show(); });
            }
        }).start();
    }

    private static byte[] getWithProgress(String url, Progress pr) throws Exception {
        for (int hop = 0; hop < 6; hop++) {
            if (aborted) throw new Exception("aborted");
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(60000);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) { url = new URL(new URL(url), c.getHeaderField("Location")).toString(); c.disconnect(); continue; }
            if (code != 200) throw new Exception("HTTP " + code);
            long total = c.getContentLengthLong();
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[16384]; int n; long got = 0, last = 0;
                while ((n = in.read(b)) > 0) {
                    if (aborted) throw new Exception("aborted");
                    bo.write(b, 0, n); got += n;
                    if (got - last > 65536) { last = got; pr.on(got, total); }
                }
                pr.on(got, total);
                return bo.toByteArray();
            } finally { c.disconnect(); }
        }
        throw new Exception("too many redirects");
    }

    private static File pending = null;

    /** Back from the "allow installs" screen: carry on with the install by itself. */
    static void resume(Activity a) {
        if (pending == null) return;
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) return;
        File f = pending; pending = null;
        install(a, f);
    }

    private static void install(Activity a, File f) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            pending = f;
            Toast.makeText(a, "اسمح للتطبيق إنه يثبّت التحديثات وارجع — التثبيت هيكمّل لوحده", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        Uri uri = Build.VERSION.SDK_INT >= 24
                ? FileProvider.getUriForFile(a, a.getPackageName() + ".files", f)
                : Uri.fromFile(f);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        // some TV boxes have no APK installer at all: say it plainly, with the file path, instead of looking successful
        int handlers = 0;
        try { handlers = a.getPackageManager().queryIntentActivities(i, 0).size(); } catch (Exception e) { handlers = 0; }
        android.util.Log.i("sajo-upd", "install handlers=" + handlers + " file=" + f);
        if (handlers == 0) {
            Toast.makeText(a, "التحديث اتنزّل بس الجهاز مفيهوش مُثبِّت APK.\nالملف: " + f.getAbsolutePath() + "\nافتحه من مدير ملفات أو من تطبيق Downloader.", Toast.LENGTH_LONG).show();
            return;
        }
        a.startActivity(i);
    }

    private static byte[] get(String url) throws Exception {
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(60000);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) { url = new URL(new URL(url), c.getHeaderField("Location")).toString(); c.disconnect(); continue; }
            if (code != 200) throw new Exception("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[16384]; int n;
                while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                return bo.toByteArray();
            } finally { c.disconnect(); }
        }
        throw new Exception("too many redirects");
    }
}
