package com.guitartuner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ArchiveImporterTest {
    @Test public void importsTextFilesAndIgnoresTraversalAndOtherFiles() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)) {
            for(String name:new String[]{"repo/song.txt","repo/../../escape.txt","repo/info.md"}) { z.putNextEntry(new ZipEntry(name)); z.write("hello".getBytes(StandardCharsets.UTF_8)); z.closeEntry(); }
        }
        File dir=Files.createTempDirectory("songs").toFile();
        assertEquals(1,ArchiveImporter.importZip(new ByteArrayInputStream(bytes.toByteArray()),dir));
        assertEquals("hello",new String(Files.readAllBytes(new File(dir,"song.txt").toPath()),StandardCharsets.UTF_8));
        assertFalse(new File(dir.getParentFile(),"escape.txt").exists());
    }
    @Test public void importsNestedChordproWithMetadataAndRejectsTraversal() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)) {
            z.putNextEntry(new ZipEntry("repo/songs/example.chordpro"));
            z.write("{title: Песня}\n{artist: Группа}\n[Am]Слова".getBytes(StandardCharsets.UTF_8)); z.closeEntry();
            z.putNextEntry(new ZipEntry("repo/songs/../../escape.txt")); z.write(1); z.closeEntry();
        }
        File dir=Files.createTempDirectory("songs2").toFile();
        assertEquals(1,ArchiveImporter.importZip(new ByteArrayInputStream(bytes.toByteArray()),dir,"songs","Demo"));
        assertTrue(dir.listFiles()[0].getName().startsWith("Группа - Песня [Demo-"));
        assertEquals(1,dir.listFiles().length);
    }
}
