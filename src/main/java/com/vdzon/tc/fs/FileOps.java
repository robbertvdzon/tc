package com.vdzon.tc.fs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.List;
import java.util.stream.Stream;

/** Kopiëren, verplaatsen en verwijderen. Kent geen UI; alles loopt via de {@link Listener}. */
public final class FileOps {
    private static final LinkOption NOFOLLOW = LinkOption.NOFOLLOW_LINKS;
    /** Tot deze grootte laten we het besturingssysteem kopiëren (snel, met alle attributen). */
    private static final long NATIVE_COPY_LIMIT = 32L << 20;

    private FileOps() {}

    public enum Conflict { OVERWRITE, OVERWRITE_ALL, SKIP, SKIP_ALL, CANCEL }

    public interface Listener {
        default void progress(String name, long doneBytes, long totalBytes) {}
        default Conflict onConflict(Path target) { return Conflict.OVERWRITE; }
        default boolean cancelled() { return false; }
    }

    public static final class CancelledException extends RuntimeException {
        public CancelledException() { super("Geannuleerd"); }
    }

    private static final class Run {
        final Listener listener;
        final long total;
        long done;
        boolean overwriteAll;
        boolean skipAll;

        Run(Listener listener, long total) {
            this.listener = listener;
            this.total = total;
        }

        void check() {
            if (listener.cancelled()) throw new CancelledException();
        }

        void add(long bytes, String name) {
            done += bytes;
            listener.progress(name, done, total);
        }
    }

    /**
     * Kopieert of verplaatst de bronnen naar targetDir.
     * @param newName nieuwe naam in de doelmap; alleen zinvol bij één bron, anders null
     */
    public static void copy(List<Path> sources, Path targetDir, String newName, boolean move,
                            Listener listener) throws IOException {
        Run run = new Run(listener, sizeOf(sources));
        for (Path src : sources) {
            String name = newName != null ? newName : DirLister.nameOf(src);
            copyOne(src, targetDir.resolve(name), move, run);
        }
    }

    /** @return true als alles van src is overgezet, false als er iets is overgeslagen */
    private static boolean copyOne(Path src, Path dest, boolean move, Run run) throws IOException {
        run.check();
        String name = DirLister.nameOf(src);
        boolean sameFs = src.getFileSystem() == dest.getFileSystem();
        String destName = DirLister.nameOf(dest);
        if (destName.isEmpty() || destName.equals(".") || destName.equals("..")) {
            throw new IOException("Ongeldige naam: " + dest); // ook bescherming tegen kwaadaardige zips
        }

        if (Files.isDirectory(src, NOFOLLOW)) {
            if (sameFs && dest.toAbsolutePath().normalize().startsWith(src.toAbsolutePath().normalize())) {
                throw new IOException("Een map kan niet naar zichzelf of een eigen submap: " + src);
            }
            boolean destExists = Files.exists(dest, NOFOLLOW);
            if (destExists && !Files.isDirectory(dest)) {
                throw new IOException("Doel bestaat al als bestand: " + dest);
            }
            if (move && sameFs && !destExists) {
                try {
                    long size = sizeOf(List.of(src));
                    Files.move(src, dest);
                    run.add(size, name);
                    return true;
                } catch (IOException e) {
                    // andere schijf: hieronder kopiëren en daarna de bron verwijderen
                }
            }
            Files.createDirectories(dest);
            List<Path> children;
            try (Stream<Path> s = Files.list(src)) {
                children = s.toList();
            }
            boolean all = true;
            for (Path child : children) {
                all &= copyOne(child, dest.resolve(DirLister.nameOf(child)), move, run);
            }
            if (move && all) Files.delete(src);
            return all;
        }

        long size = sizeOrZero(src);
        if (Files.exists(dest, NOFOLLOW)) {
            if (Files.isDirectory(dest, NOFOLLOW)) {
                throw new IOException("Doel bestaat al als map: " + dest);
            }
            if (sameFs && Files.isSameFile(src, dest)) {
                if (move && !src.equals(dest)) { // alleen hoofdletters gewijzigd
                    Files.move(src, dest);
                    run.add(size, name);
                    return true;
                }
                throw new IOException("Bron en doel zijn hetzelfde bestand: " + src);
            }
            if (!run.overwriteAll) {
                Conflict c = run.skipAll ? Conflict.SKIP : run.listener.onConflict(dest);
                switch (c) {
                    case OVERWRITE -> { }
                    case OVERWRITE_ALL -> run.overwriteAll = true;
                    case SKIP_ALL -> {
                        run.skipAll = true;
                        run.add(size, name);
                        return false;
                    }
                    case SKIP -> {
                        run.add(size, name);
                        return false;
                    }
                    case CANCEL -> throw new CancelledException();
                }
            }
        }
        if (move && sameFs) {
            try {
                Files.move(src, dest, StandardCopyOption.REPLACE_EXISTING);
                run.add(size, name);
                return true;
            } catch (IOException e) {
                // andere schijf: kopiëren en daarna verwijderen
            }
        }
        copyFile(src, dest, size, run);
        if (move) Files.delete(src);
        return true;
    }

    /** Schrijft eerst naar een tijdelijk bestand, zodat een bestaand doel heel blijft bij een fout. */
    private static void copyFile(Path src, Path dest, long size, Run run) throws IOException {
        String name = DirLister.nameOf(src);
        boolean bothDefault = isDefault(src) && isDefault(dest);
        if (bothDefault && Files.isSymbolicLink(src)) {
            Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING, NOFOLLOW);
            run.add(size, name);
            return;
        }
        Path tmp = dest.resolveSibling(DirLister.nameOf(dest) + ".tcpart");
        try {
            if (bothDefault && size <= NATIVE_COPY_LIMIT) {
                Files.copy(src, tmp, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                run.add(size, name);
            } else {
                try (InputStream in = Files.newInputStream(src); OutputStream out = Files.newOutputStream(tmp)) {
                    byte[] buf = new byte[1 << 20];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        run.check();
                        out.write(buf, 0, n);
                        run.add(n, name);
                    }
                }
                copyAttributes(src, tmp);
            }
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // het oorspronkelijke probleem is belangrijker
            }
            throw e;
        }
    }

    private static void copyAttributes(Path src, Path dest) {
        try {
            Files.setLastModifiedTime(dest, Files.getLastModifiedTime(src));
            PosixFileAttributeView from = Files.getFileAttributeView(src, PosixFileAttributeView.class);
            PosixFileAttributeView to = Files.getFileAttributeView(dest, PosixFileAttributeView.class);
            if (from != null && to != null) to.setPermissions(from.readAttributes().permissions());
        } catch (IOException | UnsupportedOperationException ignored) {
            // attributen zijn een extraatje; de inhoud is al gekopieerd
        }
    }

    /** Verwijdert definitief, inclusief de inhoud van mappen. Symlinks worden niet gevolgd. */
    public static void delete(List<Path> paths, Listener listener) throws IOException {
        for (Path p : paths) {
            Files.walkFileTree(p, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (listener.cancelled()) throw new CancelledException();
                    listener.progress(DirLister.nameOf(file), 0, 0);
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    if (exc != null) throw exc;
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    /** Totale grootte in bytes; onleesbare onderdelen tellen als nul. */
    public static long sizeOf(List<Path> paths) {
        long[] total = {0};
        for (Path p : paths) {
            try {
                Files.walkFileTree(p, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (attrs.isRegularFile()) total[0] += attrs.size();
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException ignored) {
                // telt als nul
            }
        }
        return total[0];
    }

    private static long sizeOrZero(Path p) {
        try {
            return Files.isRegularFile(p) ? Files.size(p) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    public static boolean isDefault(Path p) {
        return p.getFileSystem() == FileSystems.getDefault();
    }
}
