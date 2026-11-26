package com.vdzon.tc.fs;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Patronen zoals "*.txt" of "foto*;*.jpg", niet hoofdlettergevoelig. */
public final class Wildcard {
    private final List<Pattern> patterns = new ArrayList<>();

    public Wildcard(String spec) {
        for (String part : spec.trim().split("[;\\s]+")) {
            if (part.isEmpty()) continue;
            // zonder jokertekens zoeken we op een deel van de naam
            String p = part.contains("*") || part.contains("?") ? part : "*" + part + "*";
            StringBuilder re = new StringBuilder();
            for (char c : p.toCharArray()) {
                if (c == '*') re.append(".*");
                else if (c == '?') re.append('.');
                else re.append(Pattern.quote(String.valueOf(c)));
            }
            patterns.add(Pattern.compile(re.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }
    }

    public boolean matches(String name) {
        for (Pattern p : patterns) {
            if (p.matcher(name).matches()) return true;
        }
        return false;
    }

    public boolean isEmpty() {
        return patterns.isEmpty();
    }
}
