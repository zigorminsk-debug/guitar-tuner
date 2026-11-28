package com.guitartuner;

import java.util.regex.Pattern;

/** Wraps preformatted chord/lyric rows together in fixed-width columns. */
final class SongFormatter {
    private static final Pattern CHORD = Pattern.compile("[A-H](?:#|b)?(?:m|maj|min|sus|dim|aug|add)?[0-9]*(?:[+#°ø-][0-9]*)*(?:/[A-H](?:#|b)?)?");

    static boolean isChordLine(String line) {
        String trimmed=line.trim();
        if (trimmed.isEmpty()) return false;
        String[] tokens=trimmed.replace('С','C').replace('Н','H').replace('А','A').replace('Е','E').replace('В','B').split("\\s+");
        boolean found=false;
        for (String token : tokens) {
            token=token.replaceAll("^[|:()]+|[|:()]+$", "");
            if (token.isEmpty() || token.equals("-") || token.equals("/")) continue;
            if (!CHORD.matcher(token).matches()) return false;
            found=true;
        }
        return found;
    }

    static String format(String text, int columns) {
        columns=Math.max(8,columns);
        String[] lines=text.replace("\r", "").replace("\t", "    ").split("\n",-1);
        StringBuilder out=new StringBuilder();
        for (int i=0; i<lines.length; i++) {
            String current=lines[i];
            if (isChordLine(current) && i+1<lines.length && !lines[i+1].trim().isEmpty() && !isChordLine(lines[i+1])) {
                appendPair(out, current, lines[++i], columns);
            } else appendSingle(out,current,columns);
        }
        if (out.length()>0) out.setLength(out.length()-1);
        return out.toString();
    }
    private static void appendPair(StringBuilder out, String chords, String words, int width) {
        int length=Math.max(chords.length(),words.length()), pos=0;
        while (pos<length) {
            int end=Math.min(pos+width,length);
            // Never cut an individual chord in two if a boundary can be moved left.
            if(end<chords.length() && end>pos && chords.charAt(end-1)!=' ' && chords.charAt(end)!=' ') {
                int boundary=end; while(boundary>pos && chords.charAt(boundary-1)!=' ') boundary--;
                if(boundary>pos) end=boundary;
            }
            // Prefer word boundaries without splitting a chord.
            if(end<words.length() && end>pos && !Character.isWhitespace(words.charAt(end-1)) && !Character.isWhitespace(words.charAt(end))) {
                int boundary=end; while(boundary>pos && !Character.isWhitespace(words.charAt(boundary-1))) boundary--;
                if(boundary>pos && (boundary>=chords.length() || boundary==0 || chords.charAt(boundary-1)==' ' || chords.charAt(boundary)==' ')) end=boundary;
            }
            String chordPart=slice(chords,pos,end), wordPart=slice(words,pos,end);
            if(!chordPart.trim().isEmpty()) out.append(rtrim(chordPart)).append('\n');
            if(!wordPart.trim().isEmpty()) out.append(rtrim(wordPart)).append('\n');
            pos=end;
        }
        if(length==0) out.append('\n');
    }
    private static void appendSingle(StringBuilder out, String line, int width) {
        if(line.isEmpty()) { out.append('\n'); return; }
        int start=0;
        while(start<line.length()) {
            int end=Math.min(line.length(),start+width);
            if(end<line.length() && !Character.isWhitespace(line.charAt(end-1)) && !Character.isWhitespace(line.charAt(end))) {
                int boundary=end; while(boundary>start && !Character.isWhitespace(line.charAt(boundary-1))) boundary--;
                if(boundary>start) end=boundary;
            }
            out.append(rtrim(line.substring(start,end))).append('\n'); start=end;
        }
    }
    private static String slice(String s,int a,int b) { return a>=s.length()?"":s.substring(a,Math.min(b,s.length())); }
    private static String rtrim(String s) { int n=s.length(); while(n>0 && Character.isWhitespace(s.charAt(n-1))) n--; return s.substring(0,n); }
}
