package com.vdzon.tc.fs;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Formats {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").withZone(ZoneId.systemDefault());
    private static final Locale NL = Locale.forLanguageTag("nl-NL");

    private Formats() {}

    public static String size(long bytes) {
        if (bytes < 1000) return bytes + " B";
        String[] units = {"kB", "MB", "GB", "TB"};
        double v = bytes;
        int u = -1;
        do {
            v /= 1000;
            u++;
        } while (v >= 999.95 && u < units.length - 1);
        return String.format(NL, v < 10 ? "%.1f %s" : "%.0f %s", v, units[u]);
    }

    public static String date(long millis) {
        return millis == 0 ? "" : DATE.format(Instant.ofEpochMilli(millis));
    }
}
