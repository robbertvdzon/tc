package com.vdzon.tc.fs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Zoekt bestanden op naam en eventueel op inhoud. */
public final class Searcher {
    public static final int MAX_RESULTS = 2000;
    private static final long MAX_TEXT_FILE = 20L << 20;

    private Searcher() {}

    /** @return aantal gevonden bestanden en mappen */
    public static int search(Path root, String namePattern, String text,
                             Consumer<Path> onFound, BooleanSupplier cancelled) throws IOException {
        Wildcard wildcard = new Wildcard(namePattern == null || namePattern.isBlank() ? "*" : namePattern);
        String needle = text == null ? "" : text.toLowerCase(Locale.ROOT);
        int[] count = {0};
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (cancelled.getAsBoolean()) return FileVisitResult.TERMINATE;
                if (!dir.equals(root) && needle.isEmpty() && wildcard.matches(DirLister.nameOf(dir))) {
                    return found(dir);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (cancelled.getAsBoolean()) return FileVisitResult.TERMINATE;
                if (!wildcard.matches(DirLister.nameOf(file))) return FileVisitResult.CONTINUE;
                if (!needle.isEmpty() && !contains(file, attrs, needle)) return FileVisitResult.CONTINUE;
                return found(file);
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                return FileVisitResult.CONTINUE; // geen toegang: overslaan
            }

            private FileVisitResult found(Path p) {
                onFound.accept(p);
                return ++count[0] >= MAX_RESULTS ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }
        });
        return count[0];
    }

    private static boolean contains(Path file, BasicFileAttributes attrs, String needle) {
        if (!attrs.isRegularFile() || attrs.size() > MAX_TEXT_FILE) return false;
        try {
            String content = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            return content.toLowerCase(Locale.ROOT).contains(needle);
        } catch (IOException e) {
            return false;
        }
    }
}
