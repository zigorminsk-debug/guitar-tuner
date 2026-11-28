package com.guitartuner;

/** Basic ChordPro: inline [chord] markers rendered above their lyric positions. */
final class ChordPro {
    static String render(String source) {
        StringBuilder result = new StringBuilder();
        for (String line : source.replace("\r", "").split("\n", -1)) {
            String trimmed = line.trim();
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) continue;
            StringBuilder words = new StringBuilder(), chords = new StringBuilder();
            for (int i = 0; i < line.length();) {
                if (line.charAt(i) == '[') {
                    int end = line.indexOf(']', i + 1);
                    if (end > i + 1) {
                        while (chords.length() < words.length()) chords.append(' ');
                        if (chords.length() > words.length()) chords.append(' ');
                        chords.append(line, i + 1, end); i = end + 1; continue;
                    }
                }
                words.append(line.charAt(i++));
            }
            if (chords.length() > 0) result.append(chords).append('\n');
            result.append(words).append('\n');
        }
        return result.toString();
    }
}
