package com.guitartuner;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Imports selected text files into app-private storage, with strict archive limits. */
final class ArchiveImporter {
    static int importZip(InputStream input, File folder) throws Exception { return importZip(input,folder,"",""); }
    static int importZip(InputStream input, File folder, String subdir, String source) throws Exception {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new Exception("Cannot create song folder");
        int count=0, total=0;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry=zip.getNextEntry())!=null) {
                String path=entry.getName(); int slash=path.indexOf('/');
                if (entry.isDirectory() || slash<0) continue;
                String name=path.substring(slash+1);
                if(!subdir.isEmpty()) { if(!name.startsWith(subdir+"/")) continue; name=name.substring(subdir.length()+1); }
                boolean chordpro=name.endsWith(".chordpro");
                if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.startsWith(".") || !(name.endsWith(".txt") || chordpro) || name.equals("test.txt")) continue;
                if (++count>1000) throw new Exception("Too many songs");
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[8192]; int n;
                while ((n=zip.read(buffer))!=-1) {
                    total+=n; if (out.size()+n>1000000 || total>20000000) throw new Exception("Archive is too large");
                    out.write(buffer,0,n);
                }
                byte[] content=out.toByteArray();
                if(chordpro) {
                    String text=new String(content,StandardCharsets.UTF_8), title=directive(text,"title"), artist=directive(text,"artist");
                    String stem=title.isEmpty() ? name.substring(0,name.length()-9) : title;
                    name=(artist.isEmpty()?"":artist+" - ")+stem+".txt";
                }
                if(!source.isEmpty()) {
                    String safe=name.substring(0,name.length()-4).replaceAll("[\\\\/:*?\\\"<>|\\p{Cntrl}]", "_");
                    if(safe.length()>55) safe=safe.substring(0,55);
                    // Stable suffix avoids overwriting a different arrangement with the same name.
                    name=safe+" ["+source+"-"+Integer.toHexString(path.hashCode())+"].txt";
                }
                File target=new File(folder,name);
                if (!target.getCanonicalFile().getParentFile().equals(folder.getCanonicalFile())) throw new Exception("Invalid path");
                File temp=File.createTempFile("song-", ".tmp", folder);
                try {
                    try (FileOutputStream file=new FileOutputStream(temp)) { file.write(content); }
                    if (!temp.renameTo(target)) throw new Exception("Cannot save song");
                } finally { if (temp.exists()) temp.delete(); }
            }
        }
        if (count==0) throw new Exception("No songs in archive");
        return count;
    }
    private static String directive(String text, String key) {
        Matcher m=Pattern.compile("(?im)^\\s*\\{"+key+"\\s*:\\s*([^}]+)\\}").matcher(text);
        return m.find() ? m.group(1).trim() : "";
    }
}
