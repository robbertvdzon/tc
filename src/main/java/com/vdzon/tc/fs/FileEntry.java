package com.vdzon.tc.fs;

import java.nio.file.Path;

/** Eén regel in een bestandspaneel. */
public record FileEntry(Path path, String name, boolean dir, long size, long modified,
                        boolean link, boolean parent) {

    /** De ".."-regel die naar de bovenliggende map leidt. */
    public static FileEntry parentOf(Path dir) {
        return new FileEntry(dir, "..", true, 0, 0, false, true);
    }

    /** Extensie zonder punt; leeg voor mappen en namen zonder extensie. */
    public String ext() {
        if (dir) return "";
        int i = name.lastIndexOf('.');
        return i <= 0 ? "" : name.substring(i + 1);
    }

    /** Naam zonder extensie; voor mappen de hele naam. */
    public String baseName() {
        if (dir) return name;
        int i = name.lastIndexOf('.');
        return i <= 0 ? name : name.substring(0, i);
    }
}
