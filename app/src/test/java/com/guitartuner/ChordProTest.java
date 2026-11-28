package com.guitartuner;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChordProTest {
    @Test public void rendersChordsAboveLyricsAndOmitsDirectives() {
        assertEquals("C    G\nHello world\n", ChordPro.render("{title: Test}\n[C]Hello[G] world").trim()+"\n");
    }
}
