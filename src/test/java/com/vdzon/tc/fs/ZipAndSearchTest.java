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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZipAndSearchTest {
    @TempDir
    Path tmp;

    private static final FileOps.Listener QUIET = new FileOps.Listener() {};

    private Path file(String relative, String content) throws IOException {
        Path p = tmp.resolve(relative);
        Files.createDirectories(p.getParent());
        Files.writeString(p, content);
        return p;
    }

    @Test
    void packAndUnpackRoundTrip() throws IOException {
        file("src/een.txt", "een");
        file("src/map/twee.txt", "twee");
        Files.createDirectories(tmp.resolve("src/map/leeg"));
        Path zip = tmp.resolve("uit.zip");
        ZipOps.pack(List.of(tmp.resolve("src/een.txt"), tmp.resolve("src/map")), zip, QUIET);

        Path out = tmp.resolve("out");
        ZipOps.unpack(zip, out, QUIET);
        assertEquals("een", Files.readString(out.resolve("een.txt")));
        assertEquals("twee", Files.readString(out.resolve("map/twee.txt")));
        assertTrue(Files.isDirectory(out.resolve("map/leeg")));
        assertFalse(Files.exists(tmp.resolve("uit.zip.tcpart")));
    }

    @Test
    void zipCanBeBrowsedAndCopiedFrom() throws IOException {
        file("src/map/twee.txt", "twee");
        Path zip = tmp.resolve("uit.zip");
        ZipOps.pack(List.of(tmp.resolve("src/map")), zip, QUIET);

        Path root = ZipOps.root(zip);
        try {
            List<FileEntry> top = DirLister.list(root, true);
            assertEquals(1, top.size());
            assertEquals("map", top.get(0).name());
            assertTrue(top.get(0).dir());
            assertTrue(ZipOps.inZip(root));
            assertNotNull(ZipOps.zipFileOf(root));
            assertEquals(zip.toAbsolutePath().normalize() + "/map", ZipOps.display(root.resolve("map")));

            Path out = Files.createDirectories(tmp.resolve("out"));
            FileOps.copy(List.of(root.resolve("map/twee.txt")), out, null, false, QUIET);
            assertEquals("twee", Files.readString(out.resolve("twee.txt")));
        } finally {
            ZipOps.releaseUnused(List.of());
        }
    }

    @Test
    void searchByNameAndContent() throws IOException {
        file("a/notitie.txt", "Boodschappen: melk en brood");
        file("a/diep/Notitie2.TXT", "niets bijzonders");
        file("a/foto.jpg", "melk");
        List<Path> found = new ArrayList<>();
        Searcher.search(tmp, "*.txt", "", found::add, () -> false);
        assertEquals(2, found.size());

        found.clear();
        Searcher.search(tmp, "*.txt", "MELK", found::add, () -> false);
        assertEquals(List.of(tmp.resolve("a/notitie.txt")), found);

        found.clear();
        Searcher.search(tmp, "diep", "", found::add, () -> false);
        assertEquals(List.of(tmp.resolve("a/diep")), found);
    }
}
