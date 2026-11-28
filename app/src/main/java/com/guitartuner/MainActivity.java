package com.guitartuner;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.database.Cursor;
import android.os.Build;
import android.provider.Settings;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.WindowInsets;
import android.graphics.Insets;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int RATE = 44100, N = 4096;
    private final String[] tunings = {"Классический (E A D G B E)", "Open G (D G D G B D)", "Open D (D A D F♯ A D)", "Open E (E B E G♯ B E)", "Open A (E A E A C♯ E)"};
    private final String[] shortTunings = {"Классический", "Open G", "Open D", "Open E", "Open A"};
    private final String[][] notes = {{"E2","A2","D3","G3","B3","E4"},{"D2","G2","D3","G3","B3","D4"},{"D2","A2","D3","F♯3","A3","D4"},{"E2","B2","E3","G♯3","B3","E4"},{"E2","A2","E3","A3","C♯4","E4"}};
    private final double[][] frequencies = {{82.41,110,146.83,196,246.94,329.63},{73.42,98,146.83,196,246.94,293.66},{73.42,110,146.83,185,220,293.66},{82.41,123.47,164.81,207.65,246.94,329.63},{82.41,110,164.81,220,277.18,329.63}};
    private static final int BACKGROUND = 0xff251e1a, PANEL = 0xff382c24, CREAM = 0xfff6eddf, MUTED = 0xffc3ad98, AMBER = 0xffe3ad6c, GREEN = 0xff76d8a5;
    private TextView status, pitch, stringLabel, deviation, strings, updateStatus;
    private Button start;
    private TuningMeter meter;
    private volatile boolean listening;
    private volatile int tuning;
    // -1 = automatic, otherwise index from low (6th) to high (1st).
    private int selectedString = -1;
    private AudioRecord recorder;
    private volatile int generation;
    private ToneGenerator tone;
    private int tunedFrames;
    private boolean tunedBeepPlayed;
    private int lastTunedString = -1;
    private boolean receiverRegistered;
    private boolean installPromptOpen;
    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id == getPreferences(MODE_PRIVATE).getLong("download_id", -1)) finishDownload();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try { tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 55); } catch (RuntimeException ignored) { tone = null; }
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setBackgroundColor(BACKGROUND);
        if (Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(18), dp(24), dp(24)); root.setBackgroundColor(BACKGROUND);
        scroll.addView(root); setContentView(scroll);

        TextView eyebrow = text("НАСТРОЙКА ГИТАРЫ", 11, AMBER); eyebrow.setLetterSpacing(.18f); root.addView(eyebrow);
        TextView title = text("Гитарный тюнер", 27, CREAM); title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setPadding(0, dp(5), 0, dp(16)); root.addView(title);
        TextView modeLabel = text("СТРОЙ", 11, MUTED); modeLabel.setLetterSpacing(.12f); root.addView(modeLabel);
        Spinner spinner = new Spinner(this); spinner.setBackground(rounded(PANEL, 12, 0xff73583e));
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, tunings) {
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView v = new TextView(MainActivity.this);
                v.setText(shortTunings[position] + "   ▾"); v.setTextColor(CREAM); v.setTextSize(16);
                v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(dp(14), dp(10), dp(14), dp(10));
                v.setMinHeight(dp(56)); return v;
            }
        };
        spinner.setAdapter(adapter);
        LinearLayout.LayoutParams modeParams = new LinearLayout.LayoutParams(-1, -2); modeParams.topMargin = dp(7); root.addView(spinner, modeParams);
        strings = text("", 13, MUTED); strings.setGravity(Gravity.CENTER); strings.setPadding(0, dp(12), 0, 0); root.addView(strings);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int position, long id) { tuning = position; resetTunedSignal(); strings.setText("6 → 1     " + android.text.TextUtils.join("   ", notes[position])); }
            public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        TextView stringModeLabel = text("ВЫБОР СТРУНЫ", 11, MUTED); stringModeLabel.setLetterSpacing(.12f); stringModeLabel.setPadding(0, dp(14), 0, dp(6)); root.addView(stringModeLabel);
        String[] choices = {"Автоматически", "6-я струна", "5-я струна", "4-я струна", "3-я струна", "2-я струна", "1-я струна"};
        Spinner stringSpinner = new Spinner(this); stringSpinner.setBackground(rounded(PANEL, 12, 0xff73583e));
        ArrayAdapter<String> stringAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, choices) {
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView v = text(choices[position] + "   ▾", 16, CREAM);
                v.setGravity(Gravity.CENTER_VERTICAL); v.setPadding(dp(14), dp(10), dp(14), dp(10)); v.setMinHeight(dp(50)); return v;
            }
        };
        stringSpinner.setAdapter(stringAdapter); root.addView(stringSpinner, new LinearLayout.LayoutParams(-1, -2));
        stringSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int position, long id) { selectedString = position - 1; resetTunedSignal(); }
            public void onNothingSelected(android.widget.AdapterView<?> p) { selectedString = -1; }
        });
        TextView hint = text("СЫГРАЙТЕ ОДНУ СТРУНУ", 11, MUTED); hint.setGravity(Gravity.CENTER); hint.setLetterSpacing(.12f); hint.setPadding(0, dp(28), 0, 0); root.addView(hint);
        pitch = text("—", 64, CREAM); pitch.setTypeface(Typeface.SERIF, Typeface.BOLD); pitch.setGravity(Gravity.CENTER); root.addView(pitch);
        stringLabel = text("Нота и номер струны", 14, MUTED); stringLabel.setGravity(Gravity.CENTER); root.addView(stringLabel);
        meter = new TuningMeter(); root.addView(meter, new LinearLayout.LayoutParams(-1, dp(110)));
        deviation = text("", 16, MUTED); deviation.setGravity(Gravity.CENTER); root.addView(deviation);
        status = text("Нажмите «Начать настройку»", 15, MUTED); status.setGravity(Gravity.CENTER); status.setPadding(0, dp(12), 0, dp(18)); root.addView(status);
        start = new Button(this); start.setText("Начать настройку"); start.setAllCaps(false); start.setTextSize(16); start.setTextColor(BACKGROUND); start.setTypeface(null, Typeface.BOLD); start.setBackground(rounded(AMBER, 12, AMBER));
        start.setMinHeight(dp(52)); start.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(start, new LinearLayout.LayoutParams(-1, -2));
        start.setOnClickListener(v -> { if (listening) stopListening(); else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); else startListening(); });
        Button update = new Button(this); update.setText("Проверить обновления"); update.setAllCaps(false); update.setTextColor(CREAM); update.setBackground(rounded(PANEL, 12, 0xff73583e));
        LinearLayout.LayoutParams updateParams = new LinearLayout.LayoutParams(-1, -2); update.setMinHeight(dp(48)); update.setPadding(dp(12), dp(10), dp(12), dp(10)); updateParams.topMargin = dp(10); root.addView(update, updateParams); update.setOnClickListener(v -> checkUpdate(true));
        Button songs = new Button(this); songs.setText("Песенник с аккордами"); songs.setAllCaps(false); songs.setTextColor(CREAM); songs.setBackground(rounded(PANEL, 12, 0xff73583e));
        songs.setMinHeight(dp(48)); songs.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams songParams = new LinearLayout.LayoutParams(-1, -2); songParams.topMargin = dp(10); root.addView(songs, songParams);
        songs.setOnClickListener(v -> startActivity(new Intent(this, SongActivity.class)));
        updateStatus = text("", 13, MUTED); updateStatus.setGravity(Gravity.CENTER); root.addView(updateStatus);
        checkUpdate(false);
    }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable rounded(int color, int radius, int border) {
        GradientDrawable shape = new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(radius)); shape.setStroke(dp(1), border); return shape;
    }
    private TextView text(String value, int size, int color) { TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); return t; }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) { super.onRequestPermissionsResult(request, permissions, results); if (request == 1) { if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startListening(); else status.setText("Для настройки нужен доступ к микрофону."); } }
    private void startListening() {
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) { status.setText("Микрофон недоступен."); return; }
        try {
            AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, N * 4));
            if (r.getState() != AudioRecord.STATE_INITIALIZED) { r.release(); status.setText("Не удалось открыть микрофон."); return; }
            r.startRecording(); recorder = r; listening = true; getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); int session = ++generation; start.setText("Остановить"); status.setText("Слушаю… сыграйте одну струну");
            new Thread(() -> capture(r, session)).start();
        } catch (Exception e) { status.setText("Не удалось запустить микрофон."); }
    }
    private void capture(AudioRecord r, int session) {
        short[] buffer = new short[N];
        PitchDetector detector = new PitchDetector(RATE);
        double lastPitch = 0; long lastValidTime = 0;
        try {
            while (listening && generation == session) {
                int filled = 0;
                while (filled < N && listening && generation == session) { int n = r.read(buffer, filled, N-filled); if (n <= 0) break; filled += n; }
                if (filled != N) break;
                double measured = detector.process(buffer);
                long now = SystemClock.elapsedRealtime();
                if (measured > 0) { lastPitch = measured; lastValidTime = now; }
                // A fading pluck can momentarily fall below the confidence gate.
                final boolean fresh = measured > 0;
                final double displayed = fresh ? measured : (lastPitch > 0 && now - lastValidTime < 3000 ? lastPitch : 0);
                runOnUiThread(() -> { if (listening && generation == session) showPitch(displayed, fresh); });
            }
        } catch (Exception ignored) { } finally {
            try { r.stop(); } catch (Exception ignored) { } r.release();
            runOnUiThread(() -> { if (generation == session && listening) { listening = false; recorder = null; getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); start.setText("Начать настройку"); status.setText("Микрофон остановлен. Попробуйте ещё раз."); } });
        }
    }
    private void resetTunedSignal() { tunedFrames = 0; tunedBeepPlayed = false; lastTunedString = -1; }
    private void showPitch(double hz, boolean fresh) {
        if (hz <= 0) { resetTunedSignal(); pitch.setText("—"); pitch.setTextColor(CREAM); stringLabel.setText("Нота и номер струны"); stringLabel.setTextColor(MUTED); meter.clear(); deviation.setText(""); status.setText("Слушаю… сыграйте одну струну"); return; }
        int mode=tuning, nearest=0; double best=Double.MAX_VALUE, cents=0;
        if (selectedString >= 0) {
            nearest = selectedString;
            cents = 1200 * Math.log(hz / frequencies[mode][nearest]) / Math.log(2);
            if (Math.abs(cents) > 600) {
                resetTunedSignal(); pitch.setText("—"); pitch.setTextColor(CREAM); stringLabel.setText((6 - nearest) + "-я струна · " + notes[mode][nearest]);
                stringLabel.setTextColor(MUTED); meter.clear(); deviation.setText("");
                status.setText("Звук далеко от выбранной струны"); return;
            }
        } else {
            for (int i=0;i<6;i++) { double c=1200*Math.log(hz/frequencies[mode][i])/Math.log(2); if (Math.abs(c)<best) { best=Math.abs(c); cents=c; nearest=i; } }
        }
        if (fresh) {
            if (nearest != lastTunedString) { resetTunedSignal(); lastTunedString = nearest; }
            if (Math.abs(cents) <= 5) {
                if (++tunedFrames >= 3 && !tunedBeepPlayed) {
                    tunedBeepPlayed = true;
                    if (tone != null) try { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150); } catch (RuntimeException ignored) { }
                }
            } else {
                tunedFrames = 0;
                if (Math.abs(cents) > 12) tunedBeepPlayed = false;
            }
        } else { tunedFrames = 0; }
        pitch.setText(notes[mode][nearest]); stringLabel.setText((6 - nearest) + "-я струна · " + notes[mode][nearest]);
        pitch.setTextColor(Math.abs(cents)<=5 ? GREEN : AMBER); stringLabel.setTextColor(Math.abs(cents)<=5 ? GREEN : MUTED); meter.setCents(cents); deviation.setText(String.format(Locale.US, "%+.0f центов   ·   %.1f Гц", cents, hz));
        deviation.setTextColor(Math.abs(cents)<=5 ? GREEN : MUTED);
        status.setText(!fresh ? "Последнее измерение · струна затухает" : Math.abs(cents)<=5 ? "✓ Струна настроена" : cents < 0 ? "↑ Подтяните струну" : "↓ Ослабьте струну");
    }
    // The horizontal needle points left for flat notes and right for sharp notes.
    private class TuningMeter extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private double cents;
        private boolean hasSignal;
        TuningMeter() { super(MainActivity.this); setContentDescription("Шкала настройки: ниже слева, выше справа"); }
        void setCents(double value) { cents = value; hasSignal = true; invalidate(); }
        void clear() { hasSignal = false; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density;
            float left = 26*density, right = getWidth()-26*density, center = getWidth()/2f;
            float y = getHeight()*0.47f;
            paint.setStrokeWidth(3*density); paint.setColor(0xff73583e);
            canvas.drawLine(left, y, right, y, paint);
            for (int i=-5; i<=5; i++) {
                float x=center+(right-left)*i/10f;
                paint.setColor(i==0 ? GREEN : 0xffb4957a);
                canvas.drawLine(x, y-((i==0 ? 12 : 6)*density), x, y+((i==0 ? 12 : 6)*density), paint);
            }
            paint.setTextSize(13*density); paint.setColor(MUTED);
            paint.setTextAlign(Paint.Align.LEFT); canvas.drawText("НИЖЕ", left, y+38*density, paint);
            paint.setTextAlign(Paint.Align.RIGHT); canvas.drawText("ВЫШЕ", right, y+38*density, paint);
            paint.setTextAlign(Paint.Align.CENTER); canvas.drawText("0", center, y+38*density, paint);
            if (hasSignal) {
                float x = center + (float)Math.max(-1, Math.min(1, cents/50.0))*(right-left)/2;
                paint.setColor(Math.abs(cents)<=5 ? GREEN : AMBER);
                Path arrow = new Path(); arrow.moveTo(x, y-7*density); arrow.lineTo(x-9*density, y-25*density); arrow.lineTo(x+9*density, y-25*density); arrow.close(); canvas.drawPath(arrow, paint);
                canvas.drawLine(x, y-25*density, x, y-39*density, paint);
            }
        }
    }
    private void stopListening() { resetTunedSignal(); listening=false; getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); generation++; AudioRecord r=recorder; recorder=null; if (r != null) try { r.stop(); } catch (Exception ignored) {} start.setText("Начать настройку"); pitch.setText("—"); pitch.setTextColor(CREAM); stringLabel.setText("Нота и номер струны"); stringLabel.setTextColor(MUTED); meter.clear(); deviation.setText(""); status.setText("Остановлено"); }
    @Override protected void onDestroy() { if (tone != null) { tone.release(); tone = null; } super.onDestroy(); }
    @Override protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(downloadReceiver, filter, Context.RECEIVER_EXPORTED);
        else registerReceiver(downloadReceiver, filter);
        receiverRegistered = true;
        finishDownload();
    }
    @Override protected void onPause() {
        if (receiverRegistered) { unregisterReceiver(downloadReceiver); receiverRegistered = false; }
        super.onPause(); if (listening) stopListening();
    }
    private void startDownload(String url, long version) {
        try {
            DownloadManager dm = (DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            long previous = getPreferences(MODE_PRIVATE).getLong("download_id", -1);
            if (previous != -1) dm.remove(previous);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle("Гитарный тюнер — сборка " + version);
            request.setDescription("Загрузка обновления");
            request.setMimeType("application/vnd.android.package-archive");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            long id = dm.enqueue(request);
            getPreferences(MODE_PRIVATE).edit().putLong("download_id", id).apply();
            updateStatus.setText("Загружается сборка " + version + "…");
        } catch (Exception e) { updateStatus.setText("Не удалось запустить загрузку обновления."); }
    }
    private void finishDownload() {
        if (installPromptOpen || isFinishing() || isDestroyed()) return;
        long id = getPreferences(MODE_PRIVATE).getLong("download_id", -1);
        if (id == -1) return;
        DownloadManager dm = (DownloadManager)getSystemService(DOWNLOAD_SERVICE);
        try (Cursor cursor = dm.query(new DownloadManager.Query().setFilterById(id))) {
            if (cursor == null || !cursor.moveToFirst()) { getPreferences(MODE_PRIVATE).edit().remove("download_id").apply(); return; }
            int state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (state == DownloadManager.STATUS_FAILED) {
                getPreferences(MODE_PRIVATE).edit().remove("download_id").apply();
                updateStatus.setText("Не удалось скачать обновление. Попробуйте ещё раз."); return;
            }
            if (state != DownloadManager.STATUS_SUCCESSFUL) return;
            Uri apk = dm.getUriForDownloadedFile(id);
            if (apk == null) { updateStatus.setText("Не удалось открыть загруженный APK."); return; }
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                installPromptOpen = true;
                new AlertDialog.Builder(this).setTitle("Разрешение на установку")
                    .setMessage("Чтобы установить обновление, разрешите установку приложений из этого источника в настройках Android.")
                    .setPositiveButton("Настройки", (dialog, which) -> {
                        installPromptOpen = false;
                        try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
                        catch (Exception e) { updateStatus.setText("Разрешите установку из этого источника в настройках Android."); }
                    }).setNegativeButton("Позже", (dialog, which) -> { installPromptOpen = false; updateStatus.setText("Обновление скачано. Вернитесь в приложение для установки."); })
                    .setOnCancelListener(dialog -> installPromptOpen = false).show();
                return;
            }
            Intent install = new Intent(Intent.ACTION_VIEW).setDataAndType(apk, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
            getPreferences(MODE_PRIVATE).edit().remove("download_id").apply();
            updateStatus.setText("Подтвердите установку обновления.");
        } catch (Exception e) { updateStatus.setText("Не удалось открыть установщик обновления."); }
    }
    private void checkUpdate(boolean manual) {
        if (manual) updateStatus.setText("Проверяем GitHub…");
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection)new URL("https://api.github.com/repos/zigorminsk-debug/guitar-tuner/releases/latest").openConnection(); conn.setConnectTimeout(10000); conn.setReadTimeout(10000); conn.setRequestProperty("Accept", "application/vnd.github+json");
                if (conn.getResponseCode()!=200) throw new Exception("HTTP " + conn.getResponseCode());
                ByteArrayOutputStream out = new ByteArrayOutputStream(); try (InputStream in=conn.getInputStream()) { byte[] b=new byte[4096]; int n; while ((n=in.read(b))!=-1 && out.size()<1000000) out.write(b,0,n); }
                JSONObject release=new JSONObject(out.toString("UTF-8")); String tag=release.getString("tag_name");
                if (!tag.matches("build-[0-9]+")) throw new Exception("Invalid tag");
                long remote=Long.parseLong(tag.substring(6)); long local=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;
                String expectedName = "guitar-tuner-build-" + remote + ".apk";
                String expectedUrl = "https://github.com/zigorminsk-debug/guitar-tuner/releases/download/" + tag + "/" + expectedName;
                org.json.JSONArray assets = release.getJSONArray("assets");
                boolean found = false;
                for (int i=0; i<assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    if (expectedName.equals(asset.optString("name")) && expectedUrl.equals(asset.optString("browser_download_url"))) { found = true; break; }
                }
                if (!found) throw new Exception("Release APK not found");
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (remote>local) {
                        if (getPreferences(MODE_PRIVATE).getLong("download_id", -1) != -1) { finishDownload(); return; }
                        updateStatus.setText("Доступна сборка " + remote);
                        new AlertDialog.Builder(this).setTitle("Доступно обновление")
                            .setMessage("Скачать сборку " + remote + "? После загрузки подтвердите установку в Android.")
                            .setPositiveButton("Скачать", (d,w) -> startDownload(expectedUrl, remote))
                            .setNegativeButton("Позже", null).show();
                    } else if (manual) updateStatus.setText("Установлена последняя версия.");
                });
            } catch (Exception e) { if (manual) runOnUiThread(() -> updateStatus.setText("Не удалось проверить обновления. Проверьте интернет или попробуйте позже.")); } finally { if (conn != null) conn.disconnect(); }
        }).start();
    }
}
