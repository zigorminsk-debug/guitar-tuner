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
import android.view.WindowManager;
import android.view.WindowInsets;
import android.widget.*;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** Local songbook; scrolling speed is an adjustable approximation. */
public class SongActivity extends Activity {
    private static final int BG=0xff251e1a, FG=0xfff6eddf, MUTED=0xffc3ad98;
    private final ArrayList<String> names = new ArrayList<>(), urls = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root, list;
    private ScrollView songScroll;
    private TextView songText, info, speedLabel;
    private Button play;
    private int bpm=100, beatsPerLine=8, requestId;
    private boolean scrolling, importing, viewingLocalList;
    private String currentSongText, selectedArtist;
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
    @Override public void onCreate(Bundle state) { super.onCreate(state); getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG); showLocal(); }
    private File songFolder() { return new File(getFilesDir(), "personal-songs"); }
    private void showLocal() {
        stopScrolling(); viewingLocalList=true; ++requestId; setup();
        Button back=button(selectedArtist == null ? "← Тюнер" : "← Исполнители"); back.setOnClickListener(v->{ if(selectedArtist!=null) { selectedArtist=null; showLocal(); } else finish(); }); root.addView(back);
        TextView title=text(selectedArtist == null ? "Исполнители" : selectedArtist,24); title.setTypeface(Typeface.SERIF,Typeface.BOLD); root.addView(title);
        info=text("Подборки с GitHub. Файлы хранятся только на телефоне.",13); info.setTextColor(MUTED); root.addView(info);
        Button download=button(importing ? "Импорт выполняется…" : "Скачать подборку песен"); download.setEnabled(!importing); root.addView(download);
        EditText search=new EditText(this); search.setSingleLine(); search.setTextColor(FG); search.setHintTextColor(MUTED); search.setHint("Поиск исполнителя или песни"); root.addView(search);
        ScrollView scroll=new ScrollView(this); list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); scroll.addView(list); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        refreshLocal(); renderList("");
        search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s,int a,int c,int b) {} public void onTextChanged(CharSequence s,int a,int b,int c) { renderList(s.toString()); } public void afterTextChanged(Editable e) {} });
        download.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Скачать подборку?")
            .setMessage("Будут скачаны текстовые подборки joshuan/chords, SergeyE13/MySongs и AlexBagrov/Chords. Файлы сохраняются только на телефоне. У источников не указана лицензия; учитывайте права правообладателей.")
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
            String[][] sources={
                {"joshuan/chords", "https://codeload.github.com/joshuan/chords/zip/refs/heads/master", "", ""},
                {"SergeyE13/MySongs", "https://codeload.github.com/SergeyE13/MySongs/zip/refs/heads/main", "songs", "MySongs"},
                {"AlexBagrov/Chords", "https://codeload.github.com/AlexBagrov/Chords/zip/refs/heads/main", "songs", "Chords"}
            };
            int total=0; StringBuilder failed=new StringBuilder();
            for(String[] source:sources) {
                HttpURLConnection conn=null;
                try {
                    conn=(HttpURLConnection)new URL(source[1]).openConnection(); conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
                    if(conn.getResponseCode()!=200) throw new Exception("HTTP " + conn.getResponseCode());
                    try(InputStream in=conn.getInputStream()) { total+=ArchiveImporter.importZip(in,songFolder(),source[2],source[3]); }
                } catch(Exception e) { if(failed.length()>0) failed.append(", "); failed.append(source[0]); }
                finally { if(conn!=null) conn.disconnect(); }
            }
            final int count=total; final String failures=failed.toString();
            runOnUiThread(()->{
                importing=false;
                if(viewingLocalList && !isFinishing() && !isDestroyed()) {
                    showLocal(); info.setText("Обработано файлов: " + count + ". " + (failures.isEmpty() ? "Доступны без интернета." : "Не удалось загрузить: " + failures + ". Повторите импорт."));
                }
            });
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
    private static String artistOf(String name) {
        int split=name.indexOf(" - "); if(split<0) split=name.indexOf(" — ");
        return split>0 ? name.substring(0,split).trim() : "Другие песни";
    }
    private static String titleOf(String name) {
        int split=name.indexOf(" - "); if(split<0) split=name.indexOf(" — ");
        return split>0 ? name.substring(split+3).trim() : name;
    }
    private void renderList(String query) {
        list.removeAllViews(); String q=query.trim().toLowerCase(Locale.ROOT); int count=0;
        Map<String,List<Integer>> groups=new LinkedHashMap<>();
        for(int i=0;i<names.size();i++) {
            String name=names.get(i), artist=artistOf(name);
            if(!name.toLowerCase(Locale.ROOT).contains(q) || (selectedArtist!=null && !selectedArtist.equals(artist))) continue;
            if(!groups.containsKey(artist)) groups.put(artist,new ArrayList<>());
            groups.get(artist).add(i);
        }
        if(selectedArtist==null) {
            for(Map.Entry<String,List<Integer>> entry:groups.entrySet()) {
                String artist=entry.getKey(); Button b=button(artist + "  ·  " + entry.getValue().size());
                b.setOnClickListener(v->{ selectedArtist=artist; showLocal(); }); list.addView(b); count++;
            }
        } else {
            for(List<Integer> indexes:groups.values()) for(int index:indexes) {
                Button b=button(titleOf(names.get(index))); b.setOnClickListener(v->openSong(index)); list.addView(b); count++;
            }
        }
        if(count==0) list.addView(text(names.isEmpty() ? "Пока нет сохранённых песен. Нажмите «Скачать подборку песен»." : "Песни не найдены",16));
    }
    private void openSong(int index) {
        viewingLocalList=false; int request=++requestId; String name=names.get(index), url=urls.get(index); currentSongText=null; setup();
        Button back=button("← К песням"); back.setOnClickListener(v->showLocal()); root.addView(back);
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
        songScroll.addView(songText); root.addView(songScroll,new LinearLayout.LayoutParams(-1,0,1));
        songText.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,ob) -> { if (r-l != oright-ol) formatSong(); }); updateSpeed();
        new Thread(() -> { try {
            String source=readLocal(new File(songFolder(),url.substring("local:".length())));
            // Convert inline chord markers without modifying the imported file.
            String normalized=source.replaceAll("\\(([A-H](?:#|b)?(?:m|maj|min|sus|dim|aug|add)?[0-9]*(?:/[A-H](?:#|b)?)?)\\)", "[$1]");
            String rendered=ChordPro.render(normalized);
            ChordCompletion.Result completed=ChordCompletion.complete(rendered);
            runOnUiThread(()->{ if(request!=requestId || isFinishing() || isDestroyed()) return; currentSongText=completed.text; formatSong(); play.setEnabled(true); info.setText(completed.inferred ? "Некоторые аккорды повторены автоматически и могут отличаться. Прокрутка приблизительная." : "Личная копия из подборки. Прокрутка приблизительная."); });
        } catch(Exception e) { runOnUiThread(()->{ if(request==requestId && !isFinishing() && !isDestroyed()) info.setText("Не удалось загрузить песню."); }); } }).start();
    }
    private void formatSong() {
        if(currentSongText==null || songText==null) return;
        int width=songScroll.getWidth()-songScroll.getPaddingLeft()-songScroll.getPaddingRight()-songText.getPaddingLeft()-songText.getPaddingRight();
        if(width<=0) return;
        int columns=Math.max(8,(int)Math.floor((width-2)/songText.getPaint().measureText("M")));
        String formatted=SongFormatter.format(currentSongText,columns);
        if (!formatted.contentEquals(songText.getText())) songText.setText(formatted);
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
    @Override public void onBackPressed() { if(songScroll!=null && root.indexOfChild(songScroll)>=0) { songScroll=null; showLocal(); } else if(selectedArtist!=null) { selectedArtist=null; showLocal(); } else super.onBackPressed(); }
}
