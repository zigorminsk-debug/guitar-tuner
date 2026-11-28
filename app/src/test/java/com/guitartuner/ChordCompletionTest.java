package com.guitartuner;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChordCompletionTest {
    @Test public void repeatsMatchingVerseOnly() {
        String input="Название\n\nAm\nПервая строка\nDm\nВторая строка\nE\nТретья строка\nAm\nЧетвертая строка\n\nПятая строка\nШестая строка\nСедьмая строка\nВосьмая строка";
        ChordCompletion.Result r=ChordCompletion.complete(input);
        assertTrue(r.inferred); assertTrue(r.text.contains("Am\nПятая строка\nDm\nШестая строка"));
        assertTrue(r.text.contains("E\nСедьмая строка\nAm\nВосьмая строка"));
    }
    @Test public void doesNotGuessForDifferentLengthOrExistingChords() {
        String input="Am\nОдин\nDm\nДва\nE\nТри\nAm\nЧетыре\n\nОдин\nДва\nТри\n\nG\nОдин\nC\nДва\nG\nТри\nC\nЧетыре";
        ChordCompletion.Result r=ChordCompletion.complete(input);
        assertFalse(r.inferred); assertEquals(input,r.text);
    }
    @Test public void fillsMissingLineWithoutOverwritingOriginal() {
        String input="Первая\nDm\nВторая\nE\nТретья\nAm\nЧетвертая";
        ChordCompletion.Result r=ChordCompletion.complete(input);
        assertTrue(r.inferred); assertTrue(r.text.startsWith("Am\nПервая\nDm\nВторая"));
    }
    @Test public void noTemplateMeansNoInventedChords() {
        String input="Куплет:\nПервая строка\nВторая строка";
        ChordCompletion.Result r=ChordCompletion.complete(input); assertFalse(r.inferred); assertEquals(input,r.text);
    }
}
