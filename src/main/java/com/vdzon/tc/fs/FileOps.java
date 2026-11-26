package com.vdzon.tc.fs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Kopiëren, verplaatsen en verwijderen. Kent geen UI; alles loopt via de {@link Listener}.
 * Werkt voor lokale mappen, zip-bestanden en FTP-servers. Voor servers is elk verzoek duur,
 * daarom wordt een map één keer ingelezen en wordt die kennis doorgegeven in plaats van
 * per bestand opnieuw te vragen of het bestaat en hoe groot het is.
 */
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

    /** Wat we van een bestand of map weten zonder er opnieuw naar te hoeven vragen. */
    private record Node(Path path, String name, boolean dir, long size, long modified, boolean link) {}

    private static Node node(Path p) throws IOException {
        // lokaal volgen we symlinks niet: een link wordt als link gekopieerd en nooit leeggehaald
        BasicFileAttributes a = isDefault(p)
                ? Files.readAttributes(p, BasicFileAttributes.class, NOFOLLOW)
                : Files.readAttributes(p, BasicFileAttributes.class);
        long modified = a.lastModifiedTime() == null ? 0 : a.lastModifiedTime().toMillis();
        return new Node(p, DirLister.nameOf(p), a.isDirectory(), a.isRegularFile() ? a.size() : 0, modified,
                a.isSymbolicLink());
    }

    private static List<Node> listChildren(Node dir) throws IOException {
        List<Node> result = new ArrayList<>();
        if (Remote.isRemote(dir.path())) {
            for (FileEntry e : Remote.list(dir.path())) {
                result.add(new Node(e.path(), e.name(), e.dir(), e.size(), e.modified(), e.link()));
            }
            return result;
        }
        List<Path> paths;
        try (Stream<Path> s = Files.list(dir.path())) {
            paths = s.toList();
        }
        for (Path p : paths) result.add(node(p));
        return result;
    }

    private static final class Run {
        final Listener listener;
        final Map<Path, List<Node>> children = new HashMap<>();
        long total;
        long done;
        boolean overwriteAll;
        boolean skipAll;

        Run(Listener listener) {
            this.listener = listener;
        }

        void check() {
            if (listener.cancelled()) throw new CancelledException();
        }

        void add(long bytes, String name) {
            done += bytes;
            listener.progress(name, done, total);
        }

        /** De inhoud van een map; onthouden, zodat tellen en kopiëren samen één keer inlezen. */
        List<Node> children(Node dir) throws IOException {
            List<Node> list = children.get(dir.path());
            if (list == null) {
                list = listChildren(dir);
                children.put(dir.path(), list);
            }
            return list;
        }

        long size(Node n) {
            if (!n.dir()) return n.size();
            long sum = 0;
            try {
                for (Node child : children(n)) sum += size(child);
            } catch (IOException | RuntimeException e) {
                // onleesbare map telt als nul; bij het kopiëren zelf komt de fout wel boven
            }
            return sum;
        }
    }

    /**
     * Kopieert of verplaatst de bronnen naar targetDir, dat al moet bestaan.
     * @param newName nieuwe naam in de doelmap; alleen zinvol bij één bron, anders null
     */
    public static void copy(List<Path> sources, Path targetDir, String newName, boolean move,
                            Listener listener) throws IOException {
        Run run = new Run(listener);
        List<Node> nodes = new ArrayList<>();
        for (Path src : sources) nodes.add(node(src));
        for (Node n : nodes) run.total += run.size(n);
        for (Node n : nodes) {
            copyOne(n, targetDir.resolve(newName != null ? newName : n.name()), move, run, null);
        }
    }

    /** Null als het doel niet bestaat, anders of het een map is. */
    private static Boolean destState(Path dest, Map<String, Boolean> siblings) {
        if (siblings != null) return siblings.get(DirLister.nameOf(dest));
        if (!Files.exists(dest, NOFOLLOW)) return null;
        return Files.isDirectory(dest, NOFOLLOW);
    }

    private static Map<String, Boolean> namesIn(Path dir) throws IOException {
        Map<String, Boolean> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (FileEntry e : DirLister.list(dir, true)) names.put(e.name(), e.dir());
        return names;
    }

    /**
     * @param siblings wat er al in de doelmap staat (naam → is map), of null om het per bestand te vragen
     * @return true als alles van src is overgezet, false als er iets is overgeslagen
     */
    private static boolean copyOne(Node src, Path dest, boolean move, Run run,
                                   Map<String, Boolean> siblings) throws IOException {
        run.check();
        boolean sameFs = src.path().getFileSystem() == dest.getFileSystem();
        String destName = DirLister.nameOf(dest);
        if (destName.isEmpty() || destName.equals(".") || destName.equals("..")) {
            throw new IOException("Ongeldige naam: " + dest); // ook bescherming tegen kwaadaardige zips
        }
        Boolean destIsDir = destState(dest, siblings);

        if (src.dir()) {
            if (sameFs && dest.toAbsolutePath().normalize().startsWith(src.path().toAbsolutePath().normalize())) {
                throw new IOException("Een map kan niet naar zichzelf of een eigen submap: " + src.path());
            }
            if (Boolean.FALSE.equals(destIsDir)) {
                throw new IOException("Doel bestaat al als bestand: " + dest);
            }
            if (move && sameFs && destIsDir == null) {
                try {
                    long size = run.size(src);
                    Files.move(src.path(), dest);
                    run.add(size, src.name());
                    return true;
                } catch (IOException e) {
                    // andere schijf: hieronder kopiëren en daarna de bron verwijderen
                }
            }
            Map<String, Boolean> inside;
            if (destIsDir == null) {
                Files.createDirectory(dest);
                // lokaal blijven we per bestand vragen: daar is dat goedkoop en hoofdletterveilig
                inside = isDefault(dest) ? null : new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            } else {
                inside = isDefault(dest) ? null : namesIn(dest);
            }
            boolean all = true;
            for (Node child : run.children(src)) {
                all &= copyOne(child, dest.resolve(child.name()), move, run, inside);
            }
            if (move && all) Files.delete(src.path());
            return all;
        }

        if (destIsDir != null) {
            if (destIsDir) throw new IOException("Doel bestaat al als map: " + dest);
            if (sameFs && Files.isSameFile(src.path(), dest)) {
                if (move && !src.path().equals(dest)) { // alleen hoofdletters gewijzigd
                    Files.move(src.path(), dest);
                    run.add(src.size(), src.name());
                    return true;
                }
                throw new IOException("Bron en doel zijn hetzelfde bestand: " + src.path());
            }
            if (!run.overwriteAll) {
                Conflict c = run.skipAll ? Conflict.SKIP : run.listener.onConflict(dest);
                switch (c) {
                    case OVERWRITE -> { }
                    case OVERWRITE_ALL -> run.overwriteAll = true;
                    case SKIP_ALL -> {
                        run.skipAll = true;
                        run.add(src.size(), src.name());
                        return false;
                    }
                    case SKIP -> {
                        run.add(src.size(), src.name());
                        return false;
                    }
                    case CANCEL -> throw new CancelledException();
                }
            }
        }
        if (move && sameFs) {
            try {
                Files.move(src.path(), dest, StandardCopyOption.REPLACE_EXISTING);
                run.add(src.size(), src.name());
                return true;
            } catch (IOException e) {
                // andere schijf: kopiëren en daarna verwijderen
            }
        }
        copyFile(src, dest, run);
        if (move) Files.delete(src.path());
        return true;
    }

    private static void copyFile(Node src, Path dest, Run run) throws IOException {
        boolean bothDefault = isDefault(src.path()) && isDefault(dest);
        if (bothDefault && src.link()) {
            Files.copy(src.path(), dest, StandardCopyOption.REPLACE_EXISTING, NOFOLLOW);
            run.add(src.size(), src.name());
            return;
        }
        if (!isDefault(dest)) {
            // naar een server (of zip) schrijven we rechtstreeks: hernoemen achteraf kost daar extra verzoeken
            try {
                pump(src, dest, run);
            } catch (IOException | RuntimeException e) {
                deleteQuietly(dest);
                throw e;
            }
            return;
        }
        // lokaal eerst naar een tijdelijk bestand, zodat een bestaand doel heel blijft bij een fout
        Path tmp = dest.resolveSibling(DirLister.nameOf(dest) + ".tcpart");
        try {
            if (bothDefault && src.size() <= NATIVE_COPY_LIMIT) {
                Files.copy(src.path(), tmp, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                run.add(src.size(), src.name());
            } else {
                pump(src, tmp, run);
                copyAttributes(src, tmp, bothDefault);
            }
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            deleteQuietly(tmp);
            throw e;
        }
    }

    private static void pump(Node src, Path target, Run run) throws IOException {
        try (InputStream in = Files.newInputStream(src.path()); OutputStream out = Files.newOutputStream(target)) {
            byte[] buf = new byte[1 << 20];
            int n;
            while ((n = in.read(buf)) > 0) {
                run.check();
                out.write(buf, 0, n);
                run.add(n, src.name());
            }
        }
    }

    private static void copyAttributes(Node src, Path dest, boolean bothDefault) {
        try {
            if (src.modified() > 0) Files.setLastModifiedTime(dest, FileTime.fromMillis(src.modified()));
            if (bothDefault) Files.setPosixFilePermissions(dest, Files.getPosixFilePermissions(src.path()));
        } catch (IOException | UnsupportedOperationException ignored) {
            // attributen zijn een extraatje; de inhoud is al gekopieerd
        }
    }

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException | RuntimeException ignored) {
            // het oorspronkelijke probleem is belangrijker
        }
    }

    /** Verwijdert definitief, inclusief de inhoud van mappen. Lokale symlinks worden niet gevolgd. */
    public static void delete(List<Path> paths, Listener listener) throws IOException {
        for (Path p : paths) deleteNode(node(p), listener);
    }

    private static void deleteNode(Node n, Listener listener) throws IOException {
        if (listener.cancelled()) throw new CancelledException();
        if (n.dir()) {
            for (Node child : listChildren(n)) deleteNode(child, listener);
        }
        listener.progress(n.name(), 0, 0);
        Files.delete(n.path());
    }

    /** Totale grootte in bytes; onleesbare onderdelen tellen als nul. */
    public static long sizeOf(List<Path> paths) {
        Run run = new Run(new Listener() {});
        long total = 0;
        for (Path p : paths) {
            try {
                total += run.size(node(p));
            } catch (IOException | RuntimeException ignored) {
                // telt als nul
            }
        }
        return total;
    }

    public static boolean isDefault(Path p) {
        return p.getFileSystem() == FileSystems.getDefault();
    }
}
