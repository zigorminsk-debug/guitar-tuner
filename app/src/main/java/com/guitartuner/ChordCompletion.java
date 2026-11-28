package com.guitartuner;

import java.util.ArrayList;
import java.util.List;

/** Repeat an existing verse pattern only for equally sized lyric-only verses. */
final class ChordCompletion {
    static final class Result {
        final String text;
        final boolean inferred;
        Result(String text, boolean inferred) { this.text=text; this.inferred=inferred; }
    }
    static Result complete(String text) {
        String[] blocks=text.replace("\r", "").split("\\n\\s*\\n",-1);
        List<String> pattern=null;
        for (String block:blocks) {
            List<String> chords=new ArrayList<>(); int hits=0; String pending=null;
            for (String line:block.split("\n")) {
                if (SongFormatter.isChordLine(line)) { pending=line; continue; }
                if (!isLyric(line)) { chords.clear(); break; }
                chords.add(pending); if(pending!=null) hits++; pending=null;
            }
            if (chords.size()>=4 && chords.size()<=16 && hits>=3 && hits*4>=chords.size()*3 && pending==null) {
                // If the first lyric line lacks a chord, carry the last chord from the end of the pattern.
                String last=null; for (String chord:chords) if(chord!=null) last=chord;
                String carry=lastChord(last);
                for(int i=0;i<chords.size();i++) { if(chords.get(i)==null) chords.set(i,carry); else carry=lastChord(chords.get(i)); }
                pattern=chords; break;
            }
        }
        if(pattern==null) return new Result(text,false);
        boolean inferred=false; StringBuilder out=new StringBuilder();
        for(int b=0;b<blocks.length;b++) {
            if(b>0) out.append("\n\n");
            String[] lines=blocks[b].split("\n",-1); int lyricCount=0; boolean suitable=true, pending=false;
            for(String line:lines) {
                if(SongFormatter.isChordLine(line)) { if(pending) { suitable=false; break; } pending=true; }
                else { if(!isLyric(line)) { suitable=false; break; } lyricCount++; pending=false; }
            }
            suitable = suitable && !pending && lyricCount==pattern.size();
            if(suitable) {
                int lyricIndex=0; pending=false; boolean first=true;
                for(String line:lines) {
                    if(!first) out.append('\n'); first=false;
                    if(SongFormatter.isChordLine(line)) { out.append(line); pending=true; }
                    else {
                        if(!pending) { out.append(pattern.get(lyricIndex)).append('\n'); inferred=true; }
                        out.append(line); lyricIndex++; pending=false;
                    }
                }
            } else out.append(blocks[b]);
        }
        return new Result(out.toString(),inferred);
    }
    private static String lastChord(String line) {
        if(line==null) return "";
        String[] tokens=line.trim().split("\\s+"); return tokens[tokens.length-1];
    }
    private static boolean isLyric(String line) {
        String value=line.trim();
        return !value.isEmpty() && value.matches(".*[а-яА-ЯёЁa-zа-я].*") && !value.endsWith(":") && !value.startsWith("//") && !value.startsWith("[") && !value.startsWith("{");
    }
}
