package com.vdzon.tc.fs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingTest {
    @TempDir
    Path tmp;

    private static FileEntry f(String name, long size, long modified) {
        return new FileEntry(Path.of("/x", name), name, false, size, modified, false, false);
    }

    private static FileEntry d(String name, long modified) {
        return new FileEntry(Path.of("/x", name), name, true, 0, modified, false, false);
    }

    private static List<String> sorted(SortKey key, boolean asc, FileEntry... entries) {
        List<FileEntry> list = new ArrayList<>(List.of(entries));
        list.sort(DirLister.comparator(key, asc));
        return list.stream().map(FileEntry::name).toList();
    }

    @Test
    void parentFirstThenDirectoriesThenFiles() {
        assertEquals(List.of("..", "Map", "zmap", "a.txt", "B.txt"),
                sorted(SortKey.NAME, true, f("B.txt", 1, 1), d("zmap", 1), FileEntry.parentOf(Path.of("/")),
                        f("a.txt", 1, 1), d("Map", 1)));
    }

    @Test
    void sortBySizeDescendingKeepsDirectoriesByName() {
        assertEquals(List.of("a", "b", "groot.bin", "klein.txt"),
                sorted(SortKey.SIZE, false, f("klein.txt", 1, 1), d("b", 5), f("groot.bin", 900, 1), d("a", 9)));
    }

    @Test
    void sortByExtensionAndDate() {
        assertEquals(List.of("b.jpg", "a.txt", "c.txt"),
                sorted(SortKey.EXT, true, f("c.txt", 1, 1), f("a.txt", 1, 1), f("b.jpg", 1, 1)));
        assertEquals(List.of("nieuw.txt", "oud.txt"),
                sorted(SortKey.DATE, false, f("oud.txt", 1, 100), f("nieuw.txt", 1, 200)));
    }

    @Test
    void extensionAndBaseName() {
        assertEquals("gz", f("a.tar.gz", 1, 1).ext());
        assertEquals("a.tar", f("a.tar.gz", 1, 1).baseName());
        assertEquals("", f(".gitignore", 1, 1).ext());
        assertEquals("", f("Makefile", 1, 1).ext());
        assertEquals("", d("map.d", 1).ext());
    }

    @Test
    void listHidesDotFilesUnlessAsked() throws IOException {
        Files.writeString(tmp.resolve("zichtbaar.txt"), "x");
        Files.writeString(tmp.resolve(".verborgen"), "x");
        Files.createDirectory(tmp.resolve("map"));
        assertEquals(2, DirLister.list(tmp, false).size());
        assertEquals(3, DirLister.list(tmp, true).size());
    }

    @Test
    void signatureChangesWhenDirectoryChanges() throws IOException {
        Files.writeString(tmp.resolve("a.txt"), "x");
        long before = DirLister.signature(DirLister.list(tmp, true));
        assertEquals(before, DirLister.signature(DirLister.list(tmp, true)));
        Files.writeString(tmp.resolve("b.txt"), "x");
        assertNotEquals(before, DirLister.signature(DirLister.list(tmp, true)));
    }

    @Test
    void wildcards() {
        assertTrue(new Wildcard("*.txt").matches("Notitie.TXT"));
        assertFalse(new Wildcard("*.txt").matches("notitie.txt.bak"));
        assertTrue(new Wildcard("*.jpg;*.png").matches("foto.png"));
        assertTrue(new Wildcard("foto").matches("vakantiefoto's"));
        assertTrue(new Wildcard("a?c.txt").matches("abc.txt"));
        assertFalse(new Wildcard("a?c.txt").matches("abbc.txt"));
        assertTrue(new Wildcard("*").matches("a (1) [x].txt"));
        assertTrue(new Wildcard("a (1)*").matches("a (1) [x].txt"));
    }

    @Test
    void formatsSizes() {
        assertEquals("999 B", Formats.size(999));
        assertEquals("1,5 kB", Formats.size(1500));
        assertEquals("12 MB", Formats.size(12_300_000));
        assertEquals("2,0 GB", Formats.size(2_000_000_000L));
    }
}
