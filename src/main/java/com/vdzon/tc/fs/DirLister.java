package com.vdzon.tc.fs;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Leest een map in en sorteert de inhoud. */
public final class DirLister {
    private DirLister() {}

    public static List<FileEntry> list(Path dir, boolean showHidden) throws IOException {
        if (Remote.isRemote(dir)) {
            List<FileEntry> remote = new ArrayList<>(Remote.list(dir));
            if (!showHidden) remote.removeIf(e -> e.name().startsWith("."));
            return remote;
        }
        List<FileEntry> result = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path p : stream) {
                String name = nameOf(p);
                if (name.isEmpty()) continue;
                if (!showHidden && name.startsWith(".")) continue;
                result.add(entry(p, name));
            }
        }
        return result;
    }

    public static FileEntry entry(Path p) {
        return entry(p, nameOf(p));
    }

    private static FileEntry entry(Path p, String name) {
        boolean link = Files.isSymbolicLink(p);
        BasicFileAttributes a;
        try {
            a = Files.readAttributes(p, BasicFileAttributes.class);
        } catch (IOException e) {
            try { // bijvoorbeeld een symlink die nergens heen wijst
                a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            } catch (IOException e2) {
                return new FileEntry(p, name, false, 0, 0, link, false);
            }
        }
        long modified = a.lastModifiedTime() == null ? 0 : a.lastModifiedTime().toMillis();
        return new FileEntry(p, name, a.isDirectory(), a.isDirectory() ? 0 : a.size(), modified, link, false);
    }

    /** Bestandsnaam zonder de afsluitende slash die zip-mappen kunnen hebben. */
    public static String nameOf(Path p) {
        Path f = p.getFileName();
        if (f == null) return "";
        String s = f.toString();
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    /** ".." eerst, dan mappen, dan bestanden. Mappen sorteren op naam, behalve bij datum. */
    public static Comparator<FileEntry> comparator(SortKey key, boolean ascending) {
        Comparator<FileEntry> byName = Comparator.comparing(FileEntry::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(FileEntry::name);
        Comparator<FileEntry> files = switch (key) {
            case NAME -> byName;
            case EXT -> Comparator.comparing(FileEntry::ext, String.CASE_INSENSITIVE_ORDER).thenComparing(byName);
            case SIZE -> Comparator.comparingLong(FileEntry::size).thenComparing(byName);
            case DATE -> Comparator.comparingLong(FileEntry::modified).thenComparing(byName);
        };
        Comparator<FileEntry> dirs = key == SortKey.DATE ? files : byName;
        boolean dirsAscending = ascending || (key != SortKey.DATE && key != SortKey.NAME);
        Comparator<FileEntry> filesOrdered = ascending ? files : files.reversed();
        Comparator<FileEntry> dirsOrdered = dirsAscending ? dirs : dirs.reversed();
        return (a, b) -> {
            if (a.parent() != b.parent()) return a.parent() ? -1 : 1;
            if (a.dir() != b.dir()) return a.dir() ? -1 : 1;
            return a.dir() ? dirsOrdered.compare(a, b) : filesOrdered.compare(a, b);
        };
    }

    /** Vingerafdruk van een lijst, om te zien of een map op schijf veranderd is. */
    public static long signature(List<FileEntry> entries) {
        long h = entries.size();
        for (FileEntry e : entries) {
            if (e.parent()) continue;
            long x = e.name().hashCode() * 31L + e.size();
            x = x * 31 + e.modified();
            x = x * 31 + (e.dir() ? 1 : 0);
            h += x * 0x9E3779B97F4A7C15L; // optellen: volgorde maakt niet uit
        }
        return h;
    }
}
