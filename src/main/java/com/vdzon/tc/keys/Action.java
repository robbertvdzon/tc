package com.vdzon.tc.keys;

import java.util.List;

/** Alles wat je met een toets kunt doen, met de standaardtoetsen. Zie SHORTCUTS.md. */
public enum Action {
    // Bestand
    VIEW("Bestand", "Bekijken", "F3"),
    EDIT("Bestand", "Bewerken", "F4"),
    COPY("Bestand", "Kopiëren", "F5"),
    MOVE("Bestand", "Verplaatsen", "F6"),
    MKDIR("Bestand", "Nieuwe map", "F7"),
    DELETE("Bestand", "Naar prullenbak", "F8", "cmd+BACK_SPACE"),
    DELETE_PERMANENT("Bestand", "Definitief verwijderen", "shift+F8", "alt+cmd+BACK_SPACE"),
    NEW_FILE("Bestand", "Nieuw tekstbestand", "shift+F4"),
    COPY_SAME_DIR("Bestand", "Kopie in dezelfde map", "shift+F5"),
    RENAME("Bestand", "Hernoemen", "shift+F6", "shift+F2"),
    // cmd+F5 werkt pas als de VoiceOver-toets in macOS uit staat; cmd+P werkt altijd
    PACK("Bestand", "Inpakken (zip)", "cmd+F5", "cmd+P"),
    UNPACK("Bestand", "Uitpakken", "cmd+F9", "cmd+F6"),
    SEARCH("Bestand", "Zoeken", "cmd+F7", "cmd+F"),
    QUICK_LOOK("Bestand", "Quick Look", "cmd+Y"),
    REVEAL("Bestand", "Tonen in Finder", "cmd+shift+R"),
    TERMINAL("Bestand", "Terminal hier openen", "ctrl+alt+T"),

    // Markeren
    SELECT_TOGGLE("Markeren", "Selecteren", "SPACE"),
    SELECT_DOWN("Markeren", "Selecteren en omlaag", "shift+DOWN", "INSERT"),
    SELECT_UP("Markeren", "Selecteren en omhoog", "shift+UP"),
    SELECT_PATTERN("Markeren", "Selecteren op patroon", "ctrl+EQUALS", "ctrl+shift+EQUALS", "ADD", "ctrl+ADD"),
    DESELECT_PATTERN("Markeren", "Deselecteren op patroon", "ctrl+MINUS", "SUBTRACT", "ctrl+SUBTRACT"),
    INVERT_SELECTION("Markeren", "Selectie omkeren", "ctrl+DIGIT8", "ctrl+shift+DIGIT8", "MULTIPLY"),
    SELECT_ALL("Markeren", "Alles selecteren", "cmd+A", "ctrl+A"),
    DESELECT_ALL("Markeren", "Niets selecteren", "cmd+shift+A", "ctrl+shift+A"),
    CLIP_COPY("Markeren", "Kopiëren naar klembord", "cmd+C"),
    CLIP_CUT("Markeren", "Knippen", "cmd+X"),
    CLIP_PASTE("Markeren", "Plakken", "cmd+V"),

    // Navigatie
    OPEN("Navigatie", "Openen", "ENTER"),
    PARENT("Navigatie", "Map omhoog", "BACK_SPACE", "alt+PAGE_UP"),
    ENTER_DIR("Navigatie", "Map of archief in", "alt+PAGE_DOWN"),
    ROOT("Navigatie", "Naar de root", "ctrl+BACK_SLASH"),
    HOME("Navigatie", "Naar de thuismap", "cmd+shift+H"),
    BACK("Navigatie", "Vorige map", "cmd+LEFT", "cmd+OPEN_BRACKET"),
    FORWARD("Navigatie", "Volgende map", "cmd+RIGHT", "cmd+CLOSE_BRACKET"),
    HISTORY("Navigatie", "Bezochte mappen", "cmd+DOWN"),
    HOTLIST("Navigatie", "Favoriete mappen", "ctrl+D"),
    DRIVE_LEFT("Navigatie", "Schijf kiezen links", "cmd+F1"),
    DRIVE_RIGHT("Navigatie", "Schijf kiezen rechts", "cmd+F2"),
    SWITCH_PANEL("Navigatie", "Ander paneel", "TAB"),
    TO_LEFT("Navigatie", "Map naar het linkerpaneel", "alt+LEFT"),
    TO_RIGHT("Navigatie", "Map naar het rechterpaneel", "alt+RIGHT"),
    SWAP_PANELS("Navigatie", "Panelen omwisselen", "ctrl+U"),

    // FTP
    FTP_CONNECT("FTP", "Verbinden met server", "ctrl+F"),
    FTP_NEW("FTP", "Nieuwe verbinding", "ctrl+N"),
    FTP_DISCONNECT("FTP", "Verbinding verbreken", "ctrl+shift+F"),

    // Tabs
    NEW_TAB("Tabs", "Nieuwe tab", "cmd+T", "ctrl+T"),
    CLOSE_TAB("Tabs", "Tab sluiten", "cmd+W", "ctrl+W"),
    NEXT_TAB("Tabs", "Volgende tab", "ctrl+TAB"),
    PREV_TAB("Tabs", "Vorige tab", "ctrl+shift+TAB"),
    OPEN_IN_NEW_TAB("Tabs", "Map in nieuwe tab", "alt+UP"),
    OPEN_IN_OTHER_TAB("Tabs", "Map in nieuwe tab, ander paneel", "alt+shift+UP"),

    // Weergave
    REFRESH("Weergave", "Verversen", "F2", "cmd+R", "ctrl+R"),
    SORT_NAME("Weergave", "Sorteren op naam", "alt+F3"),
    SORT_EXT("Weergave", "Sorteren op extensie", "alt+F4"),
    SORT_DATE("Weergave", "Sorteren op datum", "alt+F5"),
    SORT_SIZE("Weergave", "Sorteren op grootte", "alt+F6"),
    TOGGLE_HIDDEN("Weergave", "Verborgen bestanden", "cmd+shift+PERIOD"),
    MINIMIZE("Weergave", "Minimaliseren", "cmd+M");

    private final String menu;
    private final String label;
    private final List<String> defaultKeys;

    Action(String menu, String label, String... defaultKeys) {
        this.menu = menu;
        this.label = label;
        this.defaultKeys = List.of(defaultKeys);
    }

    public String menu() { return menu; }

    public String label() { return label; }

    public List<String> defaultKeys() { return defaultKeys; }
}
