package com.guitartuner;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Locale;

/** Online public-domain ChordPro catalogue; scrolling speed is an adjustable approximation. */
public class SongActivity extends Activity {
    private static final int BG=0xff251e1a, FG=0xfff6eddf, MUTED=0xffc3ad98;
    private static final String API="https://api.github.com/repos/pathawks/Christmas-Songs/contents/";
    private final ArrayList<String> names = new ArrayList<>(), urls = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root, list;
    private ScrollView songScroll;
    private TextView songText, info, speedLabel;
    private Button play;
    private int bpm=100, beatsPerLine=8, requestId;
    private boolean scrolling, localMode, importing, viewingLocalList;
    private long lastTick;
    private double scrollPosition;
    private int dp(float x) { return (int)(x*getResources().getDisplayMetrics().density+.5f); }
    private TextView text(String value, int size) { TextView t=new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(FG); return t; }
    private Button button(String label) { Button b=new Button(this); b.setText(label); b.setAllCaps(false); return b; }
    private void setup() {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(20),dp(12),dp(20),dp(16)); root.setBackgroundColor(BG);
        if (Build.VERSION.SDK_INT >= 35) root.setOnApplyWindowInsetsListener((v, insets) -> { android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); v.setPadding(dp(20)+bars.left,dp(12)+bars.top,dp(20)+bars.right,dp(16)+bars.bottom); return insets; });
        setContentView(root);
    }
    @Override public void onCreate(Bundle state) { super.onCreate(state); getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG); showCatalogue(); }
    private void showCatalogue() {
        stopScrolling(); localMode=false; viewingLocalList=false; int request = ++requestId; setup();
        Button back=button("← Тюнер"); back.setOnClickListener(v->finish()); root.addView(back);
        TextView title=text("Песенник",28); title.setTypeface(Typeface.SERIF,Typeface.BOLD); root.addView(title);
        Button local=button("Русский рок · на телефоне"); local.setOnClickListener(v->showLocal()); root.addView(local);
        info=text("Загружаем открытый каталог песен…",14); info.setTextColor(MUTED); root.addView(info);
        EditText search=new EditText(this); search.setSingleLine(); search.setTextColor(FG); search.setHintTextColor(MUTED); search.setHint("Поиск по названию"); root.addView(search);
        ScrollView scroll=new ScrollView(this); list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); scroll.addView(list); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s,int start,int count,int after) {} public void onTextChanged(CharSequence s,int start,int before,int count) { renderList(s.toString()); } public void afterTextChanged(Editable s) {} });
        new Thread(() -> {
            try {
                JSONArray items = new JSONArray(read(API)); ArrayList<String> loadedNames=new ArrayList<>(), loadedUrls=new ArrayList<>();
                for (int i=0;i<items.length();i++) { JSONObject item=items.getJSONObject(i); String name=item.optString("name"), url=item.optString("url");
                    if (name.endsWith(".cho") && url.startsWith(API)) { loadedNames.add(name.substring(0,name.length()-4)); loadedUrls.add(url); }
                }
                runOnUiThread(() -> { if (request!=requestId || isFinishing() || isDestroyed()) return; names.clear(); names.addAll(loadedNames); urls.clear(); urls.addAll(loadedUrls); info.setText("Открытый каталог: рождественские песни на английском"); renderList(search.getText().toString()); });
            } catch (Exception e) { runOnUiThread(() -> { if (request==requestId && !isFinishing() && !isDestroyed()) info.setText("Не удалось загрузить каталог. Проверьте интернет и откройте песенник снова."); }); }
        }).start();
    }
    private File songFolder() { return new File(getFilesDir(), "personal-songs"); }
    private void showLocal() {
        stopScrolling(); localMode=true; viewingLocalList=true; ++requestId; setup();
        Button back=button("← Другие песни"); back.setOnClickListener(v->showCatalogue()); root.addView(back);
        TextView title=text("Песни на телефоне",24); title.setTypeface(Typeface.SERIF,Typeface.BOLD); root.addView(title);
        info=text("Источник: GitHub joshuan/chords. Файлы хранятся только на телефоне.",13); info.setTextColor(MUTED); root.addView(info);
        Button download=button(importing ? "Импорт выполняется…" : "Скачать подборку песен"); download.setEnabled(!importing); root.addView(download);
        EditText search=new EditText(this); search.setSingleLine(); search.setTextColor(FG); search.setHintTextColor(MUTED); search.setHint("Поиск исполнителя или песни"); root.addView(search);
        ScrollView scroll=new ScrollView(this); list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); scroll.addView(list); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        refreshLocal(); renderList("");
        search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s,int a,int c,int b) {} public void onTextChanged(CharSequence s,int a,int b,int c) { renderList(s.toString()); } public void afterTextChanged(Editable e) {} });
        download.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Скачать подборку?")
            .setMessage("Все доступные текстовые файлы из joshuan/chords будут сохранены в памяти приложения на этом телефоне. У источника не указана лицензия; используйте материалы с учётом прав правообладателей.")
            .setPositiveButton("Скачать", (d,w) -> importSongs()).setNegativeButton("Отмена", null).show());
    }
    private void refreshLocal() {
        names.clear(); urls.clear(); File[] files=songFolder().listFiles((dir,name)->name.endsWith(".txt"));
        if (files==null) return;
        Arrays.sort(files, (a,b)->a.getName().compareToIgnoreCase(b.getName()));
        for (File f:files) { names.add(f.getName().substring(0,f.getName().length()-4)); urls.add("local:" + f.getName()); }
    }
    private void importSongs() {
        if (importing) return; importing=true; showLocal();
        info.setText("Скачиваем и сохраняем песни…");
        new Thread(() -> {
            HttpURLConnection conn=null;
            try {
                conn=(HttpURLConnection)new URL("https://codeload.github.com/joshuan/chords/zip/refs/heads/master").openConnection();
                conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
                if(conn.getResponseCode()!=200) throw new Exception("HTTP " + conn.getResponseCode());
                int count; try(InputStream in=conn.getInputStream()) { count=ArchiveImporter.importZip(in,songFolder()); }
                runOnUiThread(()->{ importing=false; if(localMode && viewingLocalList && !isFinishing() && !isDestroyed()) { showLocal(); info.setText("Сохранено файлов: " + count + ". Доступны без интернета."); } });
            } catch(Exception e) { runOnUiThread(()->{ importing=false; if(localMode && viewingLocalList && !isFinishing() && !isDestroyed()) { showLocal(); info.setText("Импорт не завершён. Проверьте интернет и повторите. Уже сохранённые песни остались на телефоне."); } }); }
            finally { if(conn!=null) conn.disconnect(); }
        }).start();
    }
    private static String readLocal(File file) throws Exception {
        try (InputStream in=new FileInputStream(file); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[4096]; int n; while ((n=in.read(b))!=-1) { if(out.size()+n>1000000) throw new Exception("File too large"); out.write(b,0,n); }
            byte[] bytes=out.toByteArray();
            try { return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString(); }
            catch(CharacterCodingException badUtf8) { return new String(bytes,"windows-1251"); }
        }
    }
    private void renderList(String query) {
        list.removeAllViews(); String q=query.trim().toLowerCase(Locale.ROOT); int count=0;
        for (int i=0;i<names.size();i++) if (names.get(i).toLowerCase(Locale.ROOT).contains(q)) {
            final int index=i; Button b=button(names.get(i)); b.setOnClickListener(v->openSong(index)); list.addView(b); count++;
        }
        if (count==0) list.addView(text(names.isEmpty() && localMode ? "Пока нет сохранённых песен. Нажмите «Скачать подборку песен»." : "Песни не найдены",16));
    }
    private static String read(String url) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection(); c.setConnectTimeout(10000); c.setReadTimeout(10000); c.setRequestProperty("Accept","application/vnd.github+json");
        try { if (c.getResponseCode()!=200) throw new Exception("HTTP " + c.getResponseCode());
            try (InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) { byte[] buf=new byte[4096]; int n; while ((n=in.read(buf))!=-1) { if (out.size()+n>1000000) throw new Exception("Too large"); out.write(buf,0,n); } return out.toString("UTF-8"); }
        } finally { c.disconnect(); }
    }
    private void openSong(int index) {
        viewingLocalList=false; int request=++requestId; String name=names.get(index), url=urls.get(index); boolean localSong=localMode; setup();
        Button back=button("← К песням"); back.setOnClickListener(v->{ if(localSong) showLocal(); else showCatalogue(); }); root.addView(back);
        TextView title=text(name,20); title.setTypeface(null,Typeface.BOLD); root.addView(title);
        info=text("Загрузка…",13); info.setTextColor(MUTED); root.addView(info);
        speedLabel=text("",14); root.addView(speedLabel);
        SeekBar tempo=new SeekBar(this); tempo.setMax(200); tempo.setProgress(bpm-40); root.addView(tempo);
        tempo.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { public void onProgressChanged(SeekBar b,int value,boolean user) { bpm=value+40; updateSpeed(); } public void onStartTrackingTouch(SeekBar b) {} public void onStopTrackingTouch(SeekBar b) {} });
        LinearLayout controls=new LinearLayout(this); play=button("▶ Прокрутка"); play.setEnabled(false); controls.addView(play,new LinearLayout.LayoutParams(0,-2,1));
        Button beats=button("Доли/строка"); controls.addView(beats,new LinearLayout.LayoutParams(0,-2,1)); root.addView(controls);
        beats.setOnClickListener(v->{ beatsPerLine=beatsPerLine==4?8:beatsPerLine==8?16:4; updateSpeed(); });
        play.setOnClickListener(v->{ if(scrolling) stopScrolling(); else startScrolling(); });
        songScroll=new ScrollView(this); songText=text("",16); songText.setTypeface(Typeface.MONOSPACE); songText.setTextIsSelectable(true); songText.setPadding(0,dp(12),0,dp(24)); songScroll.setHorizontalScrollBarEnabled(true);
        // Horizontal scrolling preserves the relationship between lyrics and chords on narrow screens.
        HorizontalScrollView horizontal=new HorizontalScrollView(this); horizontal.addView(songText); songScroll.addView(horizontal); root.addView(songScroll,new LinearLayout.LayoutParams(-1,0,1)); updateSpeed();
        new Thread(() -> { try {
            String source;
            if (localSong) source=readLocal(new File(songFolder(),url.substring("local:".length())));
            else { JSONObject file=new JSONObject(read(url)); if (!"base64".equals(file.optString("encoding"))) throw new Exception("Unsupported encoding"); source=new String(Base64.decode(file.getString("content"),Base64.DEFAULT),"UTF-8"); }
            // Some songs use (Am) inline, others already use separate chord lines.
            String normalized=localSong ? source.replaceAll("\\(([A-H](?:#|b)?(?:m|maj|min|sus|dim|aug|add)?[0-9]*(?:/[A-H](?:#|b)?)?)\\)", "[$1]") : source;
            String rendered=ChordPro.render(normalized);
            runOnUiThread(()->{ if(request!=requestId || isFinishing() || isDestroyed()) return; songText.setText(rendered); play.setEnabled(true); info.setText((localSong ? "Личная копия · источник joshuan/chords" : "Источник: pathawks/Christmas-Songs · CC0") + ". Прокрутка приблизительная."); });
        } catch(Exception e) { runOnUiThread(()->{ if(request==requestId && !isFinishing() && !isDestroyed()) info.setText("Не удалось загрузить песню."); }); } }).start();
    }
    private void updateSpeed() { if(speedLabel!=null) speedLabel.setText("Темп: " + bpm + " BPM · " + beatsPerLine + " долей на строку"); }
    private final Runnable tick = new Runnable() { public void run() {
        if (!scrolling || songScroll==null) return;
        long now=SystemClock.uptimeMillis(); long elapsed=Math.min(100,now-lastTick); lastTick=now;
        // Each displayed row advances at the chosen beats-per-line rate, not synchronized lyrics.
        scrollPosition += songText.getLineHeight() * (bpm/60.0) / beatsPerLine * elapsed/1000.0;
        songScroll.scrollTo(0,(int)scrollPosition);
        int max=Math.max(0,songScroll.getChildAt(0).getHeight()-songScroll.getHeight());
        if (scrollPosition >= max) { stopScrolling(); return; }
        handler.postDelayed(this,33);
    }};
    private void startScrolling() { scrolling=true; scrollPosition=songScroll.getScrollY(); lastTick=SystemClock.uptimeMillis(); play.setText("❚❚ Пауза"); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); handler.post(tick); }
    private void stopScrolling() { scrolling=false; handler.removeCallbacks(tick); if(play!=null) play.setText("▶ Прокрутка"); getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
    @Override protected void onPause() { stopScrolling(); super.onPause(); }
    @Override public void onBackPressed() { if(songScroll!=null && root.indexOfChild(songScroll)>=0) { songScroll=null; if(localMode) showLocal(); else showCatalogue(); } else if(localMode) showCatalogue(); else super.onBackPressed(); }
}
