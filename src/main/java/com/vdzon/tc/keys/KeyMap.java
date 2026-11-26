package com.vdzon.tc.keys;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** De tabel toets → actie. Standaard uit {@link Action}; aan te passen in keys.json. */
public final class KeyMap {
    private final Map<Action, List<KeyCombo>> byAction = new EnumMap<>(Action.class);
    private final Map<KeyCombo, Action> byKey = new HashMap<>();
    private final List<String> warnings = new ArrayList<>();

    private KeyMap() {}

    public static KeyMap defaults() {
        KeyMap map = new KeyMap();
        for (Action a : Action.values()) {
            map.byAction.put(a, a.defaultKeys().stream().map(KeyCombo::parse).toList());
        }
        map.index();
        return map;
    }

    /**
     * Laadt keys.json. Acties die er niet in staan houden hun standaardtoetsen.
     * Bestaat het bestand niet, dan wordt het met de standaardwaarden aangemaakt.
     */
    public static KeyMap load(Path file) {
        KeyMap map = defaults();
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        try {
            if (Files.exists(file)) {
                Map<String, List<String>> raw = mapper.readValue(file.toFile(), new TypeReference<>() {});
                raw.forEach((name, keys) -> {
                    try {
                        Action action = Action.valueOf(name);
                        map.byAction.put(action, keys.stream().map(KeyCombo::parse).toList());
                    } catch (IllegalArgumentException e) {
                        map.warnings.add("keys.json: " + name + ": " + e.getMessage());
                    }
                });
                map.index();
            } else {
                Files.createDirectories(file.getParent());
                Map<String, List<String>> raw = new LinkedHashMap<>();
                for (Action a : Action.values()) raw.put(a.name(), a.defaultKeys());
                mapper.writeValue(file.toFile(), raw);
            }
        } catch (IOException e) {
            map.warnings.add("keys.json kon niet gelezen worden: " + e.getMessage());
        }
        return map;
    }

    private void index() {
        byKey.clear();
        byAction.forEach((action, keys) -> {
            for (KeyCombo k : keys) {
                Action previous = byKey.put(k, action);
                if (previous != null && previous != action) {
                    warnings.add("Toets " + k + " staat bij " + previous + " en " + action);
                }
            }
        });
    }

    public Action get(KeyCombo key) {
        return byKey.get(key);
    }

    /** De eerste toets van een actie, in Mac-notatie; leeg als er geen is. */
    public String display(Action action) {
        List<KeyCombo> keys = byAction.get(action);
        return keys == null || keys.isEmpty() ? "" : keys.get(0).display();
    }

    public List<String> warnings() {
        return warnings;
    }
}
