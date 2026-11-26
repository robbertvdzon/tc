package com.vdzon.tc.fs;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Inpakken, en zip-bestanden openen alsof het mappen zijn. */
public final class ZipOps {
    private static final Map<Path, FileSystem> MOUNTS = new HashMap<>();

    private ZipOps() {}

    public static boolean isArchive(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".zip") || n.endsWith(".jar") || n.endsWith(".war");
    }

    public static boolean inZip(Path p) {
        return "jar".equals(p.getFileSystem().provider().getScheme());
    }

    /** De hoofdmap binnen het zip-bestand; opent het bestand als dat nog niet gebeurd is. */
    public static synchronized Path root(Path zipFile) throws IOException {
        Path key = zipFile.toAbsolutePath().normalize();
        FileSystem fs = MOUNTS.get(key);
        if (fs == null || !fs.isOpen()) {
            fs = FileSystems.newFileSystem(key, (ClassLoader) null);
            MOUNTS.put(key, fs);
        }
        return fs.getPath("/");
    }

    /** Het zip-bestand waar dit pad in zit, of null. */
    public static synchronized Path zipFileOf(Path inner) {
        for (Map.Entry<Path, FileSystem> e : MOUNTS.entrySet()) {
            if (e.getValue() == inner.getFileSystem()) return e.getKey();
        }
        return null;
    }

    /** Sluit zip-bestanden waar geen paneel meer in staat. */
    public static synchronized void releaseUnused(Collection<Path> pathsInUse) {
        Iterator<Map.Entry<Path, FileSystem>> it = MOUNTS.entrySet().iterator();
        while (it.hasNext()) {
            FileSystem fs = it.next().getValue();
            boolean used = pathsInUse.stream().anyMatch(p -> p.getFileSystem() == fs);
            if (!used) {
                try {
                    fs.close();
                } catch (IOException ignored) {
                    // we lezen alleen; er gaat niets verloren
                }
                it.remove();
            }
        }
    }

    /** Leesbaar pad, ook voor paden binnen een zip of op een FTP-server. */
    public static String display(Path p) {
        if (Remote.isRemote(p)) return Remote.display(p);
        if (!inZip(p)) return p.toString();
        Path zip = zipFileOf(p);
        String inner = p.toString();
        return (zip == null ? "zip:" : zip.toString()) + ("/".equals(inner) ? "" : inner);
    }

    public static void pack(List<Path> sources, Path zipFile, FileOps.Listener listener) throws IOException {
        long total = FileOps.sizeOf(sources);
        long[] done = {0};
        Path tmp = zipFile.resolveSibling(DirLister.nameOf(zipFile) + ".tcpart");
        try {
            try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                for (Path src : sources) {
                    add(src, DirLister.nameOf(src), zos, tmp, listener, done, total);
                }
            }
            Files.move(tmp, zipFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // het oorspronkelijke probleem is belangrijker
            }
            throw e;
        }
    }

    private static void add(Path p, String entryName, ZipOutputStream zos, Path skip,
                            FileOps.Listener listener, long[] done, long total) throws IOException {
        if (listener.cancelled()) throw new FileOps.CancelledException();
        if (p.equals(skip)) return;
        if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
            ZipEntry entry = new ZipEntry(entryName + "/");
            entry.setTime(Files.getLastModifiedTime(p).toMillis());
            zos.putNextEntry(entry);
            zos.closeEntry();
            List<Path> children;
            try (Stream<Path> s = Files.list(p)) {
                children = s.sorted().toList();
            }
            for (Path child : children) {
                add(child, entryName + "/" + DirLister.nameOf(child), zos, skip, listener, done, total);
            }
        } else if (Files.isRegularFile(p)) { // symlinks naar bestanden worden als bestand ingepakt
            ZipEntry entry = new ZipEntry(entryName);
            entry.setTime(Files.getLastModifiedTime(p).toMillis());
            zos.putNextEntry(entry);
            try (InputStream in = Files.newInputStream(p)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (listener.cancelled()) throw new FileOps.CancelledException();
                    zos.write(buf, 0, n);
                    done[0] += n;
                    listener.progress(DirLister.nameOf(p), done[0], total);
                }
            }
            zos.closeEntry();
        }
    }

    /** Pakt het hele zip-bestand uit in targetDir. */
    public static void unpack(Path zipFile, Path targetDir, FileOps.Listener listener) throws IOException {
        Path key = zipFile.toAbsolutePath().normalize();
        try (FileSystem fs = FileSystems.newFileSystem(key, (ClassLoader) null)) {
            List<Path> children;
            try (Stream<Path> s = Files.list(fs.getPath("/"))) {
                children = s.toList();
            }
            Files.createDirectories(targetDir);
            FileOps.copy(children, targetDir, null, false, listener);
        }
    }
}
