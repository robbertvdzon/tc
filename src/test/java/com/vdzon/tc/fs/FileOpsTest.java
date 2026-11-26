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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileOpsTest {
    @TempDir
    Path tmp;

    private static final FileOps.Listener QUIET = new FileOps.Listener() {};

    private Path file(String relative, String content) throws IOException {
        Path p = tmp.resolve(relative);
        Files.createDirectories(p.getParent());
        Files.writeString(p, content);
        return p;
    }

    private static FileOps.Listener answering(FileOps.Conflict answer, List<Path> asked) {
        return new FileOps.Listener() {
            @Override
            public FileOps.Conflict onConflict(Path target) {
                asked.add(target);
                return answer;
            }
        };
    }

    @Test
    void copiesFileAndKeepsSource() throws IOException {
        Path src = file("a/een.txt", "hallo");
        Path target = Files.createDirectories(tmp.resolve("b"));
        FileOps.copy(List.of(src), target, null, false, QUIET);
        assertEquals("hallo", Files.readString(target.resolve("een.txt")));
        assertTrue(Files.exists(src));
    }

    @Test
    void copiesWithNewName() throws IOException {
        Path src = file("a/een.txt", "hallo");
        FileOps.copy(List.of(src), tmp.resolve("a"), "twee.txt", false, QUIET);
        assertEquals("hallo", Files.readString(tmp.resolve("a/twee.txt")));
    }

    @Test
    void copiesDirectoryTree() throws IOException {
        file("a/sub/diep/x.txt", "x");
        file("a/sub/y.txt", "y");
        Files.createDirectories(tmp.resolve("a/sub/leeg"));
        Path target = Files.createDirectories(tmp.resolve("b"));
        FileOps.copy(List.of(tmp.resolve("a/sub")), target, null, false, QUIET);
        assertEquals("x", Files.readString(target.resolve("sub/diep/x.txt")));
        assertEquals("y", Files.readString(target.resolve("sub/y.txt")));
        assertTrue(Files.isDirectory(target.resolve("sub/leeg")));
    }

    @Test
    void reportsProgressUpToTotal() throws IOException {
        file("a/een.txt", "12345");
        file("a/twee.txt", "123");
        Path target = Files.createDirectories(tmp.resolve("b"));
        long[] last = new long[2];
        FileOps.copy(List.of(tmp.resolve("a")), target, null, false, new FileOps.Listener() {
            @Override
            public void progress(String name, long done, long total) {
                last[0] = done;
                last[1] = total;
            }
        });
        assertEquals(8, last[0]);
        assertEquals(8, last[1]);
    }

    @Test
    void skipKeepsExistingTarget() throws IOException {
        Path src = file("a/een.txt", "nieuw");
        file("b/een.txt", "oud");
        List<Path> asked = new ArrayList<>();
        FileOps.copy(List.of(src), tmp.resolve("b"), null, false, answering(FileOps.Conflict.SKIP, asked));
        assertEquals("oud", Files.readString(tmp.resolve("b/een.txt")));
        assertEquals(1, asked.size());
    }

    @Test
    void overwriteReplacesTarget() throws IOException {
        Path src = file("a/een.txt", "nieuw");
        file("b/een.txt", "oud");
        FileOps.copy(List.of(src), tmp.resolve("b"), null, false,
                answering(FileOps.Conflict.OVERWRITE, new ArrayList<>()));
        assertEquals("nieuw", Files.readString(tmp.resolve("b/een.txt")));
    }

    @Test
    void overwriteAllAsksOnlyOnce() throws IOException {
        file("a/een.txt", "n1");
        file("a/twee.txt", "n2");
        file("b/een.txt", "o1");
        file("b/twee.txt", "o2");
        List<Path> asked = new ArrayList<>();
        FileOps.copy(List.of(tmp.resolve("a/een.txt"), tmp.resolve("a/twee.txt")), tmp.resolve("b"), null, false,
                answering(FileOps.Conflict.OVERWRITE_ALL, asked));
        assertEquals(1, asked.size());
        assertEquals("n1", Files.readString(tmp.resolve("b/een.txt")));
        assertEquals("n2", Files.readString(tmp.resolve("b/twee.txt")));
    }

    @Test
    void cancelOnConflictLeavesTargetAlone() throws IOException {
        Path src = file("a/een.txt", "nieuw");
        file("b/een.txt", "oud");
        assertThrows(FileOps.CancelledException.class, () -> FileOps.copy(List.of(src), tmp.resolve("b"), null,
                false, answering(FileOps.Conflict.CANCEL, new ArrayList<>())));
        assertEquals("oud", Files.readString(tmp.resolve("b/een.txt")));
    }

    @Test
    void movesFileAndDirectory() throws IOException {
        Path src = file("a/een.txt", "hallo");
        file("a/sub/x.txt", "x");
        Path target = Files.createDirectories(tmp.resolve("b"));
        FileOps.copy(List.of(src, tmp.resolve("a/sub")), target, null, true, QUIET);
        assertFalse(Files.exists(src));
        assertFalse(Files.exists(tmp.resolve("a/sub")));
        assertEquals("hallo", Files.readString(target.resolve("een.txt")));
        assertEquals("x", Files.readString(target.resolve("sub/x.txt")));
    }

    @Test
    void moveIntoExistingDirectoryMergesAndKeepsSkippedFiles() throws IOException {
        file("a/sub/x.txt", "nieuw");
        file("a/sub/z.txt", "z");
        file("b/sub/x.txt", "oud");
        FileOps.copy(List.of(tmp.resolve("a/sub")), tmp.resolve("b"), null, true,
                answering(FileOps.Conflict.SKIP, new ArrayList<>()));
        assertEquals("oud", Files.readString(tmp.resolve("b/sub/x.txt")));
        assertEquals("z", Files.readString(tmp.resolve("b/sub/z.txt")));
        assertEquals("nieuw", Files.readString(tmp.resolve("a/sub/x.txt")), "overgeslagen bron blijft staan");
        assertFalse(Files.exists(tmp.resolve("a/sub/z.txt")));
    }

    @Test
    void renameIsMoveWithNewName() throws IOException {
        Path src = file("a/een.txt", "hallo");
        FileOps.copy(List.of(src), tmp.resolve("a"), "anders.txt", true, QUIET);
        assertFalse(Files.exists(src));
        assertEquals("hallo", Files.readString(tmp.resolve("a/anders.txt")));
    }

    @Test
    void refusesToCopyDirectoryIntoItself() throws IOException {
        file("a/sub/x.txt", "x");
        assertThrows(IOException.class,
                () -> FileOps.copy(List.of(tmp.resolve("a")), tmp.resolve("a/sub"), null, false, QUIET));
    }

    @Test
    void refusesToCopyFileOntoItself() throws IOException {
        Path src = file("a/een.txt", "hallo");
        assertThrows(IOException.class, () -> FileOps.copy(List.of(src), tmp.resolve("a"), null, false, QUIET));
        assertEquals("hallo", Files.readString(src));
    }

    @Test
    void cancelStopsBeforeCopying() throws IOException {
        Path src = file("a/een.txt", "hallo");
        Path target = Files.createDirectories(tmp.resolve("b"));
        assertThrows(FileOps.CancelledException.class, () -> FileOps.copy(List.of(src), target, null, false,
                new FileOps.Listener() {
                    @Override
                    public boolean cancelled() { return true; }
                }));
        assertFalse(Files.exists(target.resolve("een.txt")));
    }

    @Test
    void copiesSymlinkAsLink() throws IOException {
        Path real = file("a/echt.txt", "inhoud");
        Path link = Files.createSymbolicLink(tmp.resolve("a/link.txt"), real);
        Path target = Files.createDirectories(tmp.resolve("b"));
        FileOps.copy(List.of(link), target, null, false, QUIET);
        assertTrue(Files.isSymbolicLink(target.resolve("link.txt")));
    }

    @Test
    void deletesTreeButNotSymlinkTarget() throws IOException {
        Path keep = file("keep/belangrijk.txt", "blijf");
        file("a/sub/x.txt", "x");
        Files.createSymbolicLink(tmp.resolve("a/link"), tmp.resolve("keep"));
        FileOps.delete(List.of(tmp.resolve("a")), QUIET);
        assertFalse(Files.exists(tmp.resolve("a")));
        assertEquals("blijf", Files.readString(keep));
    }

    @Test
    void sizeOfCountsRecursively() throws IOException {
        file("a/een.txt", "12345");
        file("a/sub/twee.txt", "123");
        assertEquals(8, FileOps.sizeOf(List.of(tmp.resolve("a"))));
    }
}
