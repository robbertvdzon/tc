package com.vdzon.tc.keys;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.util.Locale;
import java.util.Map;

/** Een toets met modifiers, bijvoorbeeld "cmd+F5" of "ctrl+shift+A". */
public record KeyCombo(KeyCode code, boolean shift, boolean ctrl, boolean alt, boolean cmd) {

    private static final Map<KeyCode, String> SYMBOLS = Map.ofEntries(
            Map.entry(KeyCode.ENTER, "↩"), Map.entry(KeyCode.BACK_SPACE, "⌫"), Map.entry(KeyCode.TAB, "Tab"),
            Map.entry(KeyCode.SPACE, "Spatie"), Map.entry(KeyCode.UP, "↑"), Map.entry(KeyCode.DOWN, "↓"),
            Map.entry(KeyCode.LEFT, "←"), Map.entry(KeyCode.RIGHT, "→"), Map.entry(KeyCode.EQUALS, "="),
            Map.entry(KeyCode.MINUS, "-"), Map.entry(KeyCode.PERIOD, "."), Map.entry(KeyCode.BACK_SLASH, "\\"),
            Map.entry(KeyCode.OPEN_BRACKET, "["), Map.entry(KeyCode.CLOSE_BRACKET, "]"),
            Map.entry(KeyCode.DIGIT8, "8"), Map.entry(KeyCode.PAGE_UP, "PgUp"), Map.entry(KeyCode.PAGE_DOWN, "PgDn"),
            Map.entry(KeyCode.ADD, "Num+"), Map.entry(KeyCode.SUBTRACT, "Num-"), Map.entry(KeyCode.MULTIPLY, "Num*"),
            Map.entry(KeyCode.SLASH, "/"));

    /** Leest "cmd+shift+F5". Modifiers: shift, ctrl, alt (of opt), cmd (of meta). De toets is een JavaFX-KeyCode. */
    public static KeyCombo parse(String text) {
        String[] parts = text.trim().split("\\+");
        boolean shift = false, ctrl = false, alt = false, cmd = false;
        for (int i = 0; i < parts.length - 1; i++) {
            switch (parts[i].trim().toLowerCase(Locale.ROOT)) {
                case "shift" -> shift = true;
                case "ctrl", "control" -> ctrl = true;
                case "alt", "opt", "option" -> alt = true;
                case "cmd", "meta", "command" -> cmd = true;
                default -> throw new IllegalArgumentException("Onbekende modifier in: " + text);
            }
        }
        String key = parts[parts.length - 1].trim().toUpperCase(Locale.ROOT);
        try {
            return new KeyCombo(KeyCode.valueOf(key), shift, ctrl, alt, cmd);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Onbekende toets in: " + text);
        }
    }

    public static KeyCombo of(KeyEvent e) {
        return new KeyCombo(e.getCode(), e.isShiftDown(), e.isControlDown(), e.isAltDown(), e.isMetaDown());
    }

    /** Zoals het in een Mac-menu staat: ⌃⌥⇧⌘ gevolgd door de toets. */
    public String display() {
        StringBuilder sb = new StringBuilder();
        if (ctrl) sb.append('⌃');
        if (alt) sb.append('⌥');
        if (shift) sb.append('⇧');
        if (cmd) sb.append('⌘');
        sb.append(SYMBOLS.getOrDefault(code, code.getName()));
        return sb.toString();
    }

    @Override
    public String toString() {
        return (ctrl ? "ctrl+" : "") + (alt ? "alt+" : "") + (shift ? "shift+" : "") + (cmd ? "cmd+" : "") + code.name();
    }
}
