package com.guitartuner;
import org.junit.Test;
import static org.junit.Assert.*;
public class SongFormatterTest {
    @Test public void wrapsLongAlignedPairWithinWidth() {
        String result=SongFormatter.format("     E7                 Am\nИ холодно в груди,", 16);
        for(String line:result.split("\n")) assertTrue("too wide: "+line,line.length()<=16);
        assertTrue(result.contains("E7")); assertTrue(result.contains("Am"));
        assertTrue(result.contains("И холодно")); assertTrue(result.contains("груди"));
    }
    @Test public void supportsCyrillicChordLetters() {
        assertTrue(SongFormatter.isChordLine("   G7   С  Dm"));
        assertFalse(SongFormatter.isChordLine("Атланты держат небо"));
    }
    @Test public void wrapsLongWordsWithoutLoss() {
        String result=SongFormatter.format("abcdefghijklmno",8);
        assertEquals("abcdefgh\nijklmno",result);
    }
}
