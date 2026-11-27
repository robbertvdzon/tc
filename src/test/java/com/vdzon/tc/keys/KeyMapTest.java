package com.vdzon.tc.keys;

import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyMapTest {
    @TempDir
    Path tmp;

    @Test
    void parsesModifiersInAnyOrder() {
        KeyCombo k = KeyCombo.parse("shift+cmd+F5");
        assertEquals(new KeyCombo(KeyCode.F5, true, false, false, true), k);
        assertEquals("⇧⌘F5", k.display());
        assertEquals(k, KeyCombo.parse(k.toString()));
        assertEquals("⌥←", KeyCombo.parse("alt+LEFT").display());
    }

    @Test
    void rejectsUnknownKeys() {
        assertThrows(IllegalArgumentException.class, () -> KeyCombo.parse("cmd+NIETBESTAAND"));
        assertThrows(IllegalArgumentException.class, () -> KeyCombo.parse("hyper+A"));
    }

    @Test
    void renameIsOnShiftF6AndShiftF2() {
        KeyMap map = KeyMap.defaults();
        assertEquals(Action.RENAME, map.get(KeyCombo.parse("shift+F6")));
        assertEquals(Action.RENAME, map.get(KeyCombo.parse("shift+F2")));
        assertEquals(Action.REFRESH, map.get(KeyCombo.parse("F2")));
    }

    @Test
    void defaultsHaveNoKeyBoundTwice() {
        KeyMap map = KeyMap.defaults();
        assertTrue(map.warnings().isEmpty(), map.warnings().toString());
        assertEquals(Action.COPY, map.get(KeyCombo.parse("F5")));
        assertEquals(Action.PACK, map.get(KeyCombo.parse("cmd+F5")));
        assertEquals(Action.SORT_DATE, map.get(KeyCombo.parse("alt+F5")));
        assertEquals("⌘F1", map.display(Action.DRIVE_LEFT));
    }

    @Test
    void firstLoadWritesFileAndOverridesAreRead() throws IOException {
        Path file = tmp.resolve("conf/keys.json");
        KeyMap.load(file);
        assertTrue(Files.exists(file));

        Files.writeString(file, "{\"COPY\": [\"cmd+K\"], \"BESTAAT_NIET\": [\"F1\"]}");
        KeyMap map = KeyMap.load(file);
        assertEquals(Action.COPY, map.get(KeyCombo.parse("cmd+K")));
        assertEquals(null, map.get(KeyCombo.parse("F5")));
        assertEquals(Action.MOVE, map.get(KeyCombo.parse("F6")), "niet genoemde acties houden hun standaard");
        assertFalse(map.warnings().isEmpty());
    }
}
