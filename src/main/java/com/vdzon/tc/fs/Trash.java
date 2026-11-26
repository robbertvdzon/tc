package com.vdzon.tc.fs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Verplaatst bestanden naar de macOS-prullenbak. */
public final class Trash {
    private static final Path TRASH_TOOL = Path.of("/usr/bin/trash");

    private Trash() {}

    public static void move(List<Path> paths) throws IOException {
        if (paths.isEmpty()) return;
        if (Files.isExecutable(TRASH_TOOL)) {
            for (int i = 0; i < paths.size(); i += 200) {
                runTool(paths.subList(i, Math.min(paths.size(), i + 200)));
            }
        } else {
            for (Path p : paths) moveToUserTrash(p);
        }
    }

    private static void runTool(List<Path> paths) throws IOException {
        List<String> cmd = new ArrayList<>();
        cmd.add(TRASH_TOOL.toString());
        cmd.add("-s");
        for (Path p : paths) cmd.add(p.toAbsolutePath().toString());
        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        try {
            if (process.waitFor() != 0) {
                throw new IOException("Naar prullenbak verplaatsen mislukt"
                        + (output.isEmpty() ? "" : ": " + output));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Onderbroken", e);
        }
    }

    /** Terugval voor oudere macOS-versies zonder /usr/bin/trash. */
    private static void moveToUserTrash(Path p) throws IOException {
        Path trash = Path.of(System.getProperty("user.home"), ".Trash");
        String name = DirLister.nameOf(p);
        Path target = trash.resolve(name);
        for (int i = 2; Files.exists(target); i++) {
            target = trash.resolve(name + " " + i);
        }
        Files.move(p, target);
    }
}
