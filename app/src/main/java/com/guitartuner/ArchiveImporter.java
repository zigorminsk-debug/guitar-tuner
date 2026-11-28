package com.guitartuner;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Imports only flat text files into app-private storage, with strict archive limits. */
final class ArchiveImporter {
    static int importZip(InputStream input, File folder) throws Exception {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new Exception("Cannot create song folder");
        int count=0, total=0;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry=zip.getNextEntry())!=null) {
                String path=entry.getName(); int slash=path.indexOf('/');
                if (entry.isDirectory() || slash<0) continue;
                String name=path.substring(slash+1);
                if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.startsWith(".") || !name.endsWith(".txt")) continue;
                if (++count>1000) throw new Exception("Too many songs");
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[8192]; int n;
                while ((n=zip.read(buffer))!=-1) {
                    total+=n; if (out.size()+n>1000000 || total>20000000) throw new Exception("Archive is too large");
                    out.write(buffer,0,n);
                }
                File target=new File(folder,name);
                if (!target.getCanonicalFile().getParentFile().equals(folder.getCanonicalFile())) throw new Exception("Invalid path");
                File temp=File.createTempFile("song-", ".tmp", folder);
                try {
                    try (FileOutputStream file=new FileOutputStream(temp)) { out.writeTo(file); }
                    if (!temp.renameTo(target)) throw new Exception("Cannot save song");
                } finally { if (temp.exists()) temp.delete(); }
            }
        }
        if (count==0) throw new Exception("No songs in archive");
        return count;
    }
}
