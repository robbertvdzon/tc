package com.vdzon.tc.ui;

import com.vdzon.tc.config.Settings;
import com.vdzon.tc.fs.DirLister;
import com.vdzon.tc.fs.FileEntry;
import com.vdzon.tc.fs.FileOps;
import com.vdzon.tc.fs.Keychain;
import com.vdzon.tc.fs.Remote;
import com.vdzon.tc.fs.SortKey;
import com.vdzon.tc.fs.Trash;
import com.vdzon.tc.fs.Wildcard;
import com.vdzon.tc.fs.ZipOps;
import com.vdzon.tc.keys.Action;
import com.vdzon.tc.keys.KeyCombo;
import com.vdzon.tc.keys.KeyMap;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Het hoofdvenster: twee panelen, de toetsafhandeling en alle acties. */
public final class MainWindow implements FilePanel.Host {
    private static final Path HOME = Path.of(System.getProperty("user.home"));

    private final Stage stage;
    private final Settings settings;
    private final KeyMap keys;
    private final FilePanel left;
    private final FilePanel right;
    private FilePanel active;
    private final OperationRunner ops;
    private List<Path> cutPaths = List.of();
    private final ExecutorService background = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "tc-background");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean pollingLeft = new AtomicBoolean();
    private final AtomicBoolean pollingRight = new AtomicBoolean();

    public MainWindow(Stage stage, Settings settings, KeyMap keys, Path startDir) {
        this.stage = stage;
        this.settings = settings;
        this.keys = keys;
        this.ops = new OperationRunner(stage);
        left = new FilePanel(this);
        right = new FilePanel(this);
        active = settings.rightIsActive ? right : left;

        HBox panels = new HBox(left, right);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        left.prefWidthProperty().bind(panels.widthProperty().divide(2));
        right.prefWidthProperty().bind(panels.widthProperty().divide(2));

        BorderPane root = new BorderPane(panels);
        root.setTop(menuBar());
        root.setBottom(functionBar());
        Scene scene = new Scene(root, settings.width, settings.height);
        scene.getStylesheets().add(getClass().getResource("/tc.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
        scene.addEventFilter(KeyEvent.KEY_TYPED, this::keyTyped);
        stage.setScene(scene);
        stage.setTitle("tc");
        if (settings.x >= 0 && settings.y >= 0) {
            stage.setX(settings.x);
            stage.setY(settings.y);
        }
        stage.setOnHidden(e -> saveState());
        scene.addEventFilter(KeyEvent.KEY_RELEASED,
                e -> showFunctionKeys(e.isShiftDown(), e.isControlDown(), e.isAltDown(), e.isMetaDown()));
        // na ⌘Tab naar een andere app komt de loslaat-gebeurtenis niet meer binnen
        stage.focusedProperty().addListener((obs, was, is) -> showFunctionKeys(false, false, false, false));

        left.init(restoreTabs(settings.left), settings.leftActive);
        right.init(restoreTabs(settings.right), settings.rightActive);
        if (startDir != null && Files.isDirectory(startDir)) active.navigate(startDir, null, true);
        setActive(active);
        Platform.runLater(active::focus);

        Timeline poll = new Timeline(new KeyFrame(Duration.seconds(2), e -> pollForChanges()));
        poll.setCycleCount(Animation.INDEFINITE);
        poll.play();
    }

    // ---------- opbouw ----------

    private MenuBar menuBar() {
        Map<String, Menu> menus = new LinkedHashMap<>();
        for (Action a : Action.values()) {
            Menu menu = menus.computeIfAbsent(a.menu(), Menu::new);
            String key = keys.display(a);
            MenuItem item = new MenuItem(a.label() + (key.isEmpty() ? "" : "      " + key));
            item.setOnAction(e -> run(a));
            menu.getItems().add(item);
        }
        MenuBar bar = new MenuBar();
        bar.getMenus().addAll(menus.values());
        bar.setUseSystemMenuBar(true);
        return bar;
    }

    private static final KeyCode[] FUNCTION_KEYS = {KeyCode.F1, KeyCode.F2, KeyCode.F3, KeyCode.F4, KeyCode.F5,
            KeyCode.F6, KeyCode.F7, KeyCode.F8, KeyCode.F9};
    private final Button[] functionButtons = new Button[FUNCTION_KEYS.length];
    private String shownModifiers = null;

    private HBox functionBar() {
        HBox bar = new HBox(4);
        bar.getStyleClass().add("function-bar");
        for (int i = 0; i < FUNCTION_KEYS.length; i++) {
            Button b = new Button();
            b.setFocusTraversable(false);
            b.setMaxWidth(Double.MAX_VALUE);
            b.setMinWidth(0);
            b.setPrefWidth(100);
            b.setOnAction(e -> {
                if (b.getUserData() instanceof Action a) run(a);
            });
            HBox.setHgrow(b, Priority.ALWAYS);
            functionButtons[i] = b;
            bar.getChildren().add(b);
        }
        showFunctionKeys(false, false, false, false);
        return bar;
    }

    /** De knoppenbalk toont wat F1 t/m F9 doen met de modifiers die nu ingedrukt zijn. */
    private void showFunctionKeys(boolean shift, boolean ctrl, boolean alt, boolean cmd) {
        String state = "" + shift + ctrl + alt + cmd;
        if (state.equals(shownModifiers)) return;
        shownModifiers = state;
        for (int i = 0; i < FUNCTION_KEYS.length; i++) {
            KeyCombo combo = new KeyCombo(FUNCTION_KEYS[i], shift, ctrl, alt, cmd);
            Action action = keys.get(combo);
            Button b = functionButtons[i];
            b.setUserData(action);
            b.setText(action == null ? combo.display() : combo.display() + " " + action.label());
            b.setDisable(action == null);
        }
        if (System.getProperty("tc.debug") != null) { // start met -Dtc.debug om de balk te volgen
            StringBuilder line = new StringBuilder("knoppenbalk:");
            for (Button b : functionButtons) line.append(" [").append(b.getText()).append(']');
            System.err.println(line);
        }
    }

    private static List<FilePanel.Tab> restoreTabs(List<Settings.TabState> saved) {
        List<FilePanel.Tab> tabs = new ArrayList<>();
        for (Settings.TabState s : saved) {
            if (s.dir == null) continue;
            Path dir = Path.of(s.dir);
            if (!Files.isDirectory(dir)) continue;
            SortKey sort;
            try {
                sort = SortKey.valueOf(s.sort);
            } catch (IllegalArgumentException | NullPointerException e) {
                sort = SortKey.NAME;
            }
            tabs.add(new FilePanel.Tab(dir, sort, s.ascending));
        }
        return tabs;
    }

    public void saveState() {
        settings.left = saveTabs(left);
        settings.right = saveTabs(right);
        settings.leftActive = left.activeTabIndex();
        settings.rightActive = right.activeTabIndex();
        settings.rightIsActive = active == right;
        if (!stage.isIconified() && !Double.isNaN(stage.getX())) {
            settings.x = stage.getX();
            settings.y = stage.getY();
            settings.width = stage.getScene().getWidth();
            settings.height = stage.getScene().getHeight();
        }
        settings.save();
        Remote.disconnectAll();
    }

    private static List<Settings.TabState> saveTabs(FilePanel panel) {
        List<Settings.TabState> result = new ArrayList<>();
        for (FilePanel.Tab t : panel.tabs()) {
            Settings.TabState s = new Settings.TabState();
            Path dir = t.dir();
            if (!FileOps.isDefault(dir)) { // een tab in een zip of op een server komt terug op een lokale map
                Path zip = ZipOps.zipFileOf(dir);
                dir = zip == null ? HOME : zip.getParent();
            }
            s.dir = dir.toString();
            s.sort = t.sort().name();
            s.ascending = t.ascending();
            result.add(s);
        }
        return result;
    }

    // ---------- FilePanel.Host ----------

    @Override
    public boolean showHidden() {
        return settings.showHidden;
    }

    @Override
    public void error(String message) {
        Dialogs.error(stage, message);
    }

    @Override
    public void activated(FilePanel panel) {
        setActive(panel);
    }

    @Override
    public void open(FilePanel panel, FileEntry entry) {
        setActive(panel);
        openEntry(panel, entry, true);
    }

    private void setActive(FilePanel panel) {
        if (active != panel) active.endSearch();
        active = panel;
        left.setActive(panel == left);
        right.setActive(panel == right);
    }

    private FilePanel other() {
        return active == left ? right : left;
    }

    // ---------- toetsen ----------

    private void keyPressed(KeyEvent e) {
        showFunctionKeys(e.isShiftDown(), e.isControlDown(), e.isAltDown(), e.isMetaDown());
        if (stage.getScene().getFocusOwner() instanceof TextInputControl) return;
        if (ops.busy()) {
            e.consume();
            return;
        }
        FilePanel p = active;
        boolean plain = !e.isShiftDown() && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown();
        if (p.searching() && plain) {
            switch (e.getCode()) {
                case ESCAPE -> {
                    p.endSearch();
                    e.consume();
                    return;
                }
                case BACK_SPACE -> {
                    p.searchBackspace();
                    e.consume();
                    return;
                }
                case DOWN -> {
                    p.searchNext(1);
                    e.consume();
                    return;
                }
                case UP -> {
                    p.searchNext(-1);
                    e.consume();
                    return;
                }
                case SPACE -> { // een spatie hoort bij de zoektekst; keyTyped handelt hem af
                    e.consume();
                    return;
                }
                default -> { }
            }
        }
        Action action = keys.get(KeyCombo.of(e));
        if (action != null) {
            e.consume();
            p.endSearch();
            run(action);
        }
    }

    /** Gewoon typen is snelzoeken in het actieve paneel. */
    private void keyTyped(KeyEvent e) {
        if (stage.getScene().getFocusOwner() instanceof TextInputControl) return;
        if (ops.busy() || e.isMetaDown() || e.isControlDown() || e.isAltDown()) return;
        String ch = e.getCharacter();
        if (ch == null || ch.isEmpty()) return;
        char c = ch.charAt(0);
        // stuurtekens, en de codes die macOS voor functie- en pijltjestoetsen gebruikt
        if (c < 32 || c == 127 || (c >= 0xF700 && c <= 0xF8FF)) return;
        if (c == ' ' && !active.searching()) return;
        active.searchType(ch);
        e.consume();
    }

    // ---------- acties ----------

    public void run(Action action) {
        if (ops.busy()) return;
        FilePanel p = active;
        FilePanel o = other();
        FileEntry cur = p.cursor();
        switch (action) {
            case VIEW -> { if (cur != null && !cur.parent() && !cur.dir()) view(cur); }
            case EDIT -> {
                if (cur == null || cur.parent() || cur.dir()) return;
                if (Remote.isRemote(cur.path())) {
                    error("Bewerken op de server kan nog niet.\nKopieer het bestand naar je Mac, bewerk het en kopieer het terug.");
                    return;
                }
                openExternally(cur.path(), true);
            }
            case COPY -> transfer(false);
            case MOVE -> transfer(true);
            case MKDIR -> makeDir();
            case DELETE -> delete(false);
            case DELETE_PERMANENT -> delete(true);
            case NEW_FILE -> newFile();
            case COPY_SAME_DIR -> copyInSameDir();
            case RENAME -> rename();
            case PACK -> pack();
            case UNPACK -> unpack();
            case SEARCH -> SearchDialog.show(stage, p.dir(),
                    found -> p.navigate(found.getParent(), DirLister.nameOf(found), true));
            case QUICK_LOOK -> { if (cur != null && !cur.parent()) launch(List.of("qlmanage", "-p"), cur.path()); }
            case REVEAL -> reveal();
            case TERMINAL -> launch(List.of("open", "-a", "Terminal"), realDir(p.dir()));

            case SELECT_TOGGLE -> { p.toggleMark(cur); sizeIfMarkedDir(p, cur); }
            case SELECT_DOWN -> { p.toggleMark(cur); sizeIfMarkedDir(p, cur); p.moveCursor(1); }
            case SELECT_UP -> { p.toggleMark(cur); sizeIfMarkedDir(p, cur); p.moveCursor(-1); }
            case SELECT_PATTERN -> markPattern(true);
            case DESELECT_PATTERN -> markPattern(false);
            case INVERT_SELECTION -> p.invertMarks();
            case SELECT_ALL -> p.markAll(true);
            case DESELECT_ALL -> p.markAll(false);
            case CLIP_COPY -> toClipboard(false);
            case CLIP_CUT -> toClipboard(true);
            case CLIP_PASTE -> paste();

            case OPEN -> { if (cur != null) openEntry(p, cur, true); }
            case PARENT -> p.goParent();
            case ENTER_DIR -> { if (cur != null) openEntry(p, cur, false); }
            case ROOT -> p.navigate(p.dir().getRoot(), null, true);
            case HOME -> p.navigate(HOME, null, true);
            case BACK -> p.goHistory(-1);
            case FORWARD -> p.goHistory(1);
            case HISTORY -> chooseHistory();
            case HOTLIST -> chooseHotlist();
            case DRIVE_LEFT -> chooseDrive(left);
            case DRIVE_RIGHT -> chooseDrive(right);
            case SWITCH_PANEL -> o.focus();
            case TO_LEFT -> sendTo(left);
            case TO_RIGHT -> sendTo(right);
            case FTP_CONNECT -> ftpConnect();
            case FTP_NEW -> ftpNew(null);
            case FTP_DISCONNECT -> ftpDisconnect();
            case SWAP_PANELS -> {
                Path a = left.dir();
                Path b = right.dir();
                left.navigate(b, null, true);
                right.navigate(a, null, true);
            }

            case NEW_TAB -> p.newTab(p.dir(), true);
            case CLOSE_TAB -> { p.closeTab(); releaseZips(); }
            case NEXT_TAB -> p.cycleTab(1);
            case PREV_TAB -> p.cycleTab(-1);
            case OPEN_IN_NEW_TAB -> { if (cur != null && cur.dir() && !cur.parent()) p.newTab(cur.path(), true); }
            case OPEN_IN_OTHER_TAB -> { if (cur != null && cur.dir() && !cur.parent()) o.newTab(cur.path(), true); }

            case REFRESH -> refreshBoth();
            case SORT_NAME -> p.setSort(SortKey.NAME);
            case SORT_EXT -> p.setSort(SortKey.EXT);
            case SORT_DATE -> p.setSort(SortKey.DATE);
            case SORT_SIZE -> p.setSort(SortKey.SIZE);
            case TOGGLE_HIDDEN -> {
                settings.showHidden = !settings.showHidden;
                refreshBoth();
            }
            case MINIMIZE -> stage.setIconified(true);
        }
    }

    private void refreshBoth() {
        left.reload();
        right.reload();
        releaseZips();
    }

    private void releaseZips() {
        List<Path> inUse = new ArrayList<>();
        for (FilePanel.Tab t : left.tabs()) inUse.add(t.dir());
        for (FilePanel.Tab t : right.tabs()) inUse.add(t.dir());
        ZipOps.releaseUnused(inUse);
    }

    /** Wat er gebeurt als een bewerking klaar is: selectie weg, beide panelen bijwerken. */
    private Runnable done(FilePanel source) {
        return () -> {
            source.markAll(false);
            refreshBoth();
        };
    }

    // ---------- openen, bekijken, bewerken ----------

    /** @param launchFiles false voor "map in": dan worden bestanden niet gestart */
    private void openEntry(FilePanel p, FileEntry e, boolean launchFiles) {
        if (e.parent()) {
            p.goParent();
        } else if (e.dir()) {
            if (launchFiles && e.name().endsWith(".app") && FileOps.isDefault(e.path())) launch(List.of("open"), e.path());
            else p.navigate(e.path(), null, true);
        } else if (ZipOps.isArchive(e.name()) && FileOps.isDefault(e.path())) {
            try {
                p.navigate(ZipOps.root(e.path()), null, true);
            } catch (IOException | RuntimeException ex) {
                error("Kan archief niet openen: " + e.name() + "\n" + FilePanel.describe(ex));
            }
        } else if (launchFiles) {
            openExternally(e.path(), false);
        }
    }

    private void view(FileEntry e) {
        try {
            if (Viewer.isImage(e.ext())) Viewer.showImage(stage, e.path(), e.name());
            else if (Viewer.isText(e.path())) Viewer.showText(stage, e.path(), e.name());
            else openExternally(e.path(), false);
        } catch (IOException | RuntimeException ex) {
            error("Kan bestand niet tonen: " + e.name() + "\n" + FilePanel.describe(ex));
        }
    }

    private void openExternally(Path path, boolean edit) {
        List<String> command;
        if (edit && settings.editor != null && !settings.editor.isBlank()) {
            command = List.of(settings.editor.trim().split("\\s+"));
        } else if (edit && Viewer.isText(path)) {
            command = List.of("open", "-t");
        } else {
            command = List.of("open");
        }
        launch(command, path);
    }

    /** Start een programma met het pad als laatste argument. Bestanden uit een zip gaan eerst naar een tijdelijke map. */
    private void launch(List<String> command, Path path) {
        background.submit(() -> {
            try {
                Path real = path;
                if (!FileOps.isDefault(path)) {
                    Path dir = Files.createTempDirectory("tc-");
                    real = dir.resolve(DirLister.nameOf(path));
                    FileOps.copy(List.of(path), dir, null, false, new FileOps.Listener() {});
                }
                List<String> full = new ArrayList<>(command);
                full.add(real.toString());
                Process process = new ProcessBuilder(full).redirectErrorStream(true).start();
                if (command.get(0).equals("qlmanage")) return; // blijft open tot het venster dicht gaat
                String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                if (process.waitFor() != 0) {
                    Platform.runLater(() -> error("Openen mislukt: " + DirLister.nameOf(path)
                            + (output.isEmpty() ? "" : "\n" + output)));
                }
            } catch (IOException e) {
                Platform.runLater(() -> error("Openen mislukt: " + FilePanel.describe(e)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void reveal() {
        FileEntry cur = active.cursor();
        Path path = cur == null || cur.parent() ? active.dir() : cur.path();
        if (!FileOps.isDefault(path)) path = ZipOps.zipFileOf(path);
        if (path == null) return;
        Path target = path;
        background.submit(() -> {
            try {
                new ProcessBuilder("open", "-R", target.toString()).start();
            } catch (IOException e) {
                Platform.runLater(() -> error("Tonen in Finder mislukt: " + FilePanel.describe(e)));
            }
        });
    }

    /** De map op schijf; voor een pad in een zip de map waar het zip-bestand staat. */
    private static Path realDir(Path dir) {
        if (FileOps.isDefault(dir)) return dir;
        Path zip = ZipOps.zipFileOf(dir);
        return zip == null ? HOME : zip.getParent();
    }

    // ---------- kopiëren, verplaatsen, verwijderen ----------

    private boolean refuseZip(Path dir) {
        if (!ZipOps.inZip(dir)) return false;
        error("Wijzigen binnen een zip-bestand kan nog niet.\nKopieer de bestanden er eerst uit.");
        return true;
    }

    private boolean refuseRemoteZip() {
        if (!Remote.isRemote(active.dir()) && !Remote.isRemote(other().dir())) return false;
        error("In- en uitpakken werkt alleen met lokale mappen.\nKopieer de bestanden eerst naar je Mac.");
        return true;
    }

    private static List<Path> paths(List<FileEntry> entries) {
        return entries.stream().map(FileEntry::path).toList();
    }

    private static String describe(List<FileEntry> targets) {
        return targets.size() == 1 ? "\"" + targets.get(0).name() + "\"" : targets.size() + " items";
    }

    /** Maakt van wat de gebruiker intypt een pad: ~ is de thuismap, relatief is ten opzichte van base. */
    private static Path resolveInput(String text, Path base) {
        String t = text.trim();
        Path remote = Remote.parse(t.endsWith("/") && t.length() > 1 ? t.substring(0, t.length() - 1) : t);
        if (remote != null) return remote.normalize();
        Path p;
        if (t.equals("~")) p = HOME;
        else if (t.startsWith("~/")) p = HOME.resolve(t.substring(2));
        else if (t.startsWith("/")) p = Path.of(t); // zonder ftp://-voorvoegsel is een absoluut pad altijd lokaal
        else p = (Remote.isRemote(base) ? base : realDir(base)).resolve(t);
        return p.normalize();
    }

    private static String withSlash(Path dir) {
        String s = ZipOps.display(dir);
        return s.endsWith("/") ? s : s + "/";
    }

    private void transfer(boolean move) {
        FilePanel p = active;
        List<FileEntry> targets = p.targets();
        if (targets.isEmpty()) return;
        if (move && refuseZip(p.dir())) return;
        if (refuseZip(other().dir())) return;
        String title = move ? "Verplaatsen" : "Kopiëren";
        Optional<String> input = Dialogs.prompt(stage, title,
                (move ? "Verplaats " : "Kopieer ") + describe(targets) + " naar:", withSlash(other().dir()), -1);
        if (input.isEmpty()) return;
        Path path = resolveInput(input.get(), p.dir());
        Path dir;
        String newName;
        if (input.get().endsWith("/") || Files.isDirectory(path) || targets.size() > 1 || path.getParent() == null) {
            dir = path;
            newName = null;
        } else { // één bron en een pad dat geen map is: dat is de nieuwe naam
            dir = path.getParent();
            newName = DirLister.nameOf(path);
        }
        List<Path> sources = paths(targets);
        ops.run(title, listener -> {
            Files.createDirectories(dir);
            FileOps.copy(sources, dir, newName, move, listener);
        }, done(p));
    }

    private void delete(boolean permanentRequested) {
        boolean permanent = permanentRequested;
        FilePanel p = active;
        List<FileEntry> targets = p.targets();
        if (targets.isEmpty() || refuseZip(p.dir())) return;
        boolean remote = Remote.isRemote(p.dir());
        if (remote) permanent = true; // een server heeft geen prullenbak
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < Math.min(targets.size(), 6); i++) names.append("\n  ").append(targets.get(i).name());
        if (targets.size() > 6) names.append("\n  … en nog ").append(targets.size() - 6);
        String title = permanent ? "Definitief verwijderen" : "Naar de prullenbak";
        String question = permanent
                ? describe(targets) + (remote ? " van de server verwijderen?" : " definitief verwijderen?")
                        + " Dit kan niet ongedaan worden gemaakt."
                : describe(targets) + " naar de prullenbak verplaatsen?";
        if (!Dialogs.confirm(stage, title, question + (targets.size() > 1 ? names : ""))) return;
        List<Path> sources = paths(targets);
        boolean forever = permanent;
        ops.run(title, listener -> {
            if (forever) FileOps.delete(sources, listener);
            else Trash.move(sources);
        }, done(p));
    }

    private void makeDir() {
        FilePanel p = active;
        if (refuseZip(p.dir())) return;
        Optional<String> name = Dialogs.prompt(stage, "Nieuwe map", "Naam van de nieuwe map:", "", -1);
        if (name.isEmpty()) return;
        try {
            Path dir = resolveInput(name.get(), p.dir());
            Files.createDirectories(dir);
            refreshBoth();
            if (dir.startsWith(p.dir()) && !dir.equals(p.dir())) {
                p.setCursorByName(p.dir().relativize(dir).getName(0).toString());
            }
        } catch (IOException | RuntimeException e) {
            error("Kan map niet maken: " + FilePanel.describe(e));
        }
    }

    private void newFile() {
        FilePanel p = active;
        if (refuseZip(p.dir())) return;
        Optional<String> name = Dialogs.prompt(stage, "Nieuw tekstbestand", "Naam van het nieuwe bestand:", "nieuw.txt", 5);
        if (name.isEmpty()) return;
        try {
            Path file = resolveInput(name.get(), p.dir());
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.createFile(file);
            }
            refreshBoth();
            if (p.dir().equals(file.getParent())) p.setCursorByName(DirLister.nameOf(file));
            openExternally(file, true);
        } catch (IOException | RuntimeException e) {
            error("Kan bestand niet maken: " + FilePanel.describe(e));
        }
    }

    private void rename() {
        FilePanel p = active;
        FileEntry cur = p.cursor();
        if (cur == null || cur.parent() || refuseZip(p.dir())) return;
        Optional<String> name = Dialogs.prompt(stage, "Hernoemen", "Nieuwe naam voor \"" + cur.name() + "\":",
                cur.name(), cur.baseName().length());
        if (name.isEmpty() || name.get().equals(cur.name())) return;
        if (name.get().contains("/")) {
            error("Een naam mag geen / bevatten. Gebruik F6 om te verplaatsen.");
            return;
        }
        String newName = name.get();
        ops.run("Hernoemen", listener -> FileOps.copy(List.of(cur.path()), p.dir(), newName, true, listener), () -> {
            refreshBoth();
            p.setCursorByName(newName);
        });
    }

    private void copyInSameDir() {
        FilePanel p = active;
        FileEntry cur = p.cursor();
        if (cur == null || cur.parent() || refuseZip(p.dir())) return;
        String suggestion = copyName(p.dir(), cur.name());
        Optional<String> name = Dialogs.prompt(stage, "Kopie in dezelfde map",
                "Kopieer \"" + cur.name() + "\" naar:", suggestion, suggestion.length() - extLength(suggestion));
        if (name.isEmpty()) return;
        String newName = name.get();
        ops.run("Kopiëren", listener -> FileOps.copy(List.of(cur.path()), p.dir(), newName, false, listener), () -> {
            refreshBoth();
            p.setCursorByName(newName);
        });
    }

    private static int extLength(String name) {
        int i = name.lastIndexOf('.');
        return i <= 0 ? 0 : name.length() - i;
    }

    /** "naam kopie.txt", en als die al bestaat "naam kopie 2.txt" enzovoort. */
    private static String copyName(Path dir, String name) {
        int dot = name.lastIndexOf('.');
        String base = dot <= 0 ? name : name.substring(0, dot);
        String ext = dot <= 0 ? "" : name.substring(dot);
        String candidate = base + " kopie" + ext;
        for (int i = 2; Files.exists(dir.resolve(candidate)); i++) {
            candidate = base + " kopie " + i + ext;
        }
        return candidate;
    }

    // ---------- zip ----------

    private void pack() {
        FilePanel p = active;
        List<FileEntry> targets = p.targets();
        if (targets.isEmpty() || refuseZip(p.dir()) || refuseRemoteZip()) return;
        String base = targets.size() == 1 ? targets.get(0).baseName() : DirLister.nameOf(p.dir());
        if (base.isEmpty()) base = "archief";
        Path targetDir = ZipOps.inZip(other().dir()) ? p.dir() : other().dir();
        Optional<String> input = Dialogs.prompt(stage, "Inpakken", "Pak " + describe(targets) + " in als:",
                withSlash(targetDir) + base + ".zip", -1);
        if (input.isEmpty()) return;
        Path zip = resolveInput(input.get(), p.dir());
        if (Files.isDirectory(zip)) {
            error("Dat is een map. Geef de naam van het zip-bestand op.");
            return;
        }
        if (Files.exists(zip) && !Dialogs.confirm(stage, "Inpakken", "\"" + DirLister.nameOf(zip)
                + "\" bestaat al. Overschrijven?")) return;
        List<Path> sources = paths(targets);
        ops.run("Inpakken", listener -> {
            Files.createDirectories(zip.getParent());
            ZipOps.pack(sources, zip, listener);
        }, done(p));
    }

    private void unpack() {
        FilePanel p = active;
        if (refuseZip(other().dir()) || refuseRemoteZip()) return;
        List<Path> zips = new ArrayList<>();
        for (FileEntry e : p.targets()) {
            if (!e.dir() && ZipOps.isArchive(e.name()) && !ZipOps.inZip(e.path())) zips.add(e.path());
        }
        if (zips.isEmpty()) {
            error("Zet de cursor op een zip-bestand om het uit te pakken.");
            return;
        }
        String what = zips.size() == 1 ? "\"" + DirLister.nameOf(zips.get(0)) + "\"" : zips.size() + " archieven";
        Optional<String> input = Dialogs.prompt(stage, "Uitpakken", "Pak " + what + " uit naar:",
                withSlash(other().dir()), -1);
        if (input.isEmpty()) return;
        Path dir = resolveInput(input.get(), p.dir());
        ops.run("Uitpakken", listener -> {
            for (Path zip : zips) ZipOps.unpack(zip, dir, listener);
        }, done(p));
    }

    // ---------- selectie en klembord ----------

    private void sizeIfMarkedDir(FilePanel p, FileEntry e) {
        if (e == null || e.parent() || !e.dir() || !p.isMarked(e) || !FileOps.isDefault(e.path())) return;
        background.submit(() -> {
            long size = FileOps.sizeOf(List.of(e.path()));
            Platform.runLater(() -> {
                if (p.dir().equals(e.path().getParent())) p.setDirSize(e.path(), size);
            });
        });
    }

    private void markPattern(boolean on) {
        Optional<String> pattern = Dialogs.prompt(stage, on ? "Selecteren" : "Deselecteren",
                "Patroon, bijvoorbeeld *.txt of foto*;*.jpg", "*", -1);
        pattern.ifPresent(s -> active.markMatching(new Wildcard(s), on));
    }

    private void toClipboard(boolean cut) {
        List<FileEntry> targets = active.targets();
        if (targets.isEmpty() || refuseZip(active.dir())) return;
        if (Remote.isRemote(active.dir())) {
            error("Het klembord werkt alleen met lokale bestanden. Gebruik F5 of F6.");
            return;
        }
        List<File> files = targets.stream().map(e -> e.path().toFile()).toList();
        ClipboardContent content = new ClipboardContent();
        content.putFiles(files);
        Clipboard.getSystemClipboard().setContent(content);
        cutPaths = cut ? paths(targets) : List.of();
    }

    private void paste() {
        FilePanel p = active;
        List<File> files = Clipboard.getSystemClipboard().getFiles();
        if (files == null || files.isEmpty() || refuseZip(p.dir())) return;
        List<Path> sources = files.stream().map(File::toPath).toList();
        boolean move = !cutPaths.isEmpty() && new HashSet<>(cutPaths).equals(new HashSet<>(sources));
        Path dir = p.dir();
        ops.run(move ? "Verplaatsen" : "Plakken", listener -> {
            for (Path src : sources) {
                boolean sameDir = dir.equals(src.getParent());
                if (move && sameDir) continue;
                String newName = sameDir ? copyName(dir, DirLister.nameOf(src)) : null;
                FileOps.copy(List.of(src), dir, newName, move, listener);
            }
        }, () -> {
            if (move) cutPaths = List.of();
            refreshBoth();
        });
    }

    // ---------- keuzelijsten ----------

    private void chooseHistory() {
        List<Path> history = active.history();
        OptionalInt choice = Dialogs.choose(stage, "Bezochte mappen", history.stream().map(ZipOps::display).toList());
        if (choice.isPresent()) active.navigate(history.get(choice.getAsInt()), null, true);
    }

    private void chooseHotlist() {
        FilePanel p = active;
        String current = realDir(p.dir()).toString();
        List<String> items = new ArrayList<>(settings.hotlist);
        boolean known = settings.hotlist.contains(current);
        items.add(known ? "－ Deze map uit de favorieten halen" : "＋ Deze map toevoegen aan de favorieten");
        OptionalInt choice = Dialogs.choose(stage, "Favoriete mappen", items);
        if (choice.isEmpty()) return;
        int i = choice.getAsInt();
        if (i < settings.hotlist.size()) {
            p.navigate(Path.of(settings.hotlist.get(i)), null, true);
        } else {
            if (known) settings.hotlist.remove(current);
            else settings.hotlist.add(current);
            settings.save();
        }
    }

    private void chooseDrive(FilePanel target) {
        Map<String, Path> places = new LinkedHashMap<>();
        // bovenaan en dus standaard gekozen: de map van het andere paneel
        FilePanel source = target == left ? right : left;
        places.put(ZipOps.display(source.dir()) + (target == left ? "   (zelfde als rechts)" : "   (zelfde als links)"),
                source.dir());
        places.put("Thuismap", HOME);
        for (String name : List.of("Desktop", "Documents", "Downloads")) {
            if (Files.isDirectory(HOME.resolve(name))) places.put(name, HOME.resolve(name));
        }
        places.put("/  (Macintosh HD)", Path.of("/"));
        try (var stream = Files.newDirectoryStream(Path.of("/Volumes"))) {
            for (Path v : stream) {
                String volume = DirLister.nameOf(v);
                // Time Machine-snapshots en andere systeemvolumes horen niet in de lijst
                if (volume.startsWith(".") || volume.startsWith("com.apple.")
                        || volume.startsWith("Backups of ")) continue;
                if (!Files.isDirectory(v) || v.toRealPath().equals(Path.of("/"))) continue;
                places.put(DirLister.nameOf(v) + "  (volume)", v);
            }
        } catch (IOException ignored) {
            // geen extra volumes te tonen
        }
        List<String> names = new ArrayList<>(places.keySet());
        OptionalInt choice = Dialogs.choose(stage, target == left ? "Schijf links" : "Schijf rechts", names);
        if (choice.isPresent()) {
            target.navigate(places.get(names.get(choice.getAsInt())), null, true);
            target.focus();
        }
    }

    /**
     * ⌥← en ⌥→. Wijst de pijl naar het andere paneel, dan opent dat de map onder de cursor.
     * Wijst hij naar het eigen paneel, dan neemt dit paneel de map van de overkant over.
     */
    private void sendTo(FilePanel target) {
        FilePanel p = active;
        if (p == target) {
            p.navigate(other().dir(), null, true);
            return;
        }
        FileEntry cur = p.cursor();
        try {
            if (cur != null && !cur.parent() && cur.dir()) target.navigate(cur.path(), null, true);
            else if (cur != null && !cur.dir() && ZipOps.isArchive(cur.name()) && !ZipOps.inZip(cur.path()))
                target.navigate(ZipOps.root(cur.path()), null, true);
            else target.navigate(p.dir(), null, true);
        } catch (IOException | RuntimeException e) {
            error("Kan niet openen: " + FilePanel.describe(e));
        }
    }

    // ---------- FTP ----------

    /** ⌃F: kies een bewaarde server, of maak een nieuwe verbinding. */
    private void ftpConnect() {
        if (settings.ftpSites.isEmpty()) {
            ftpNew(null);
            return;
        }
        List<String> items = new ArrayList<>();
        for (Settings.FtpSite s : settings.ftpSites) items.add(site(s).prefix() + s.dir);
        items.add("＋ Nieuwe verbinding");
        OptionalInt choice = Dialogs.choose(stage, "Verbinden met server", items);
        if (choice.isEmpty()) return;
        int i = choice.getAsInt();
        if (i >= settings.ftpSites.size()) {
            ftpNew(null);
            return;
        }
        Settings.FtpSite saved = settings.ftpSites.get(i);
        Remote.Site chosen = site(saved);
        Path alreadyOpen = Remote.parse(chosen.prefix() + (chosen.dir().startsWith("/") ? chosen.dir() : "/" + chosen.dir()));
        if (alreadyOpen != null) {
            active.navigate(alreadyOpen, null, true);
            return;
        }
        char[] stored = saved.passwordSaved ? Keychain.load(chosen.prefix()) : null;
        if (stored != null) {
            // wachtwoord uit de sleutelhanger: meteen verbinden; lukt dat niet, dan alsnog het venster
            ftpOpen(chosen, stored, true, true, () -> ftpNew(chosen));
        } else {
            ftpNew(chosen);
        }
    }

    private static Remote.Site site(Settings.FtpSite s) {
        return new Remote.Site(s.host, s.port, s.user, s.secure, s.dir);
    }

    private Settings.FtpSite savedSite(Remote.Site site) {
        for (Settings.FtpSite s : settings.ftpSites) {
            if (site(s).prefix().equals(site.prefix())) return s;
        }
        return null;
    }

    private void ftpNew(Remote.Site initial) {
        Settings.FtpSite known = initial == null ? null : savedSite(initial);
        Optional<Dialogs.FtpInput> input = Dialogs.ftp(stage, initial, known != null && known.passwordSaved);
        if (input.isEmpty()) return;
        ftpOpen(input.get().site(), input.get().password(), input.get().save(), input.get().savePassword(), null);
    }

    /**
     * @param save of de server in de lijst komt
     * @param savePassword of het wachtwoord in de sleutelhanger komt; anders wordt een eerder bewaard wachtwoord gewist
     * @param onFailure wat er gebeurt als verbinden mislukt, of null
     */
    private void ftpOpen(Remote.Site site, char[] password, boolean save, boolean savePassword, Runnable onFailure) {
        FilePanel p = active;
        Path[] start = new Path[1];
        String[] keychainError = new String[1];
        boolean keep = save && savePassword && password.length > 0; // een leeg wachtwoord valt niet te bewaren
        ops.run("Verbinden met " + site.host(), listener -> {
            start[0] = Remote.connect(site, password);
            try { // pas bewaren als het wachtwoord bewezen klopt
                if (keep) Keychain.save(site.prefix(), password);
                else Keychain.delete(site.prefix());
            } catch (IOException e) {
                keychainError[0] = e.getMessage();
            }
        }, () -> {
            java.util.Arrays.fill(password, '\0');
            if (start[0] == null) {
                if (onFailure != null) onFailure.run();
                return;
            }
            settings.ftpSites.removeIf(s -> site(s).prefix().equals(site.prefix()));
            if (save) {
                Settings.FtpSite s = new Settings.FtpSite();
                s.host = site.host();
                s.port = site.port();
                s.user = site.user();
                s.dir = site.dir();
                s.secure = site.secure();
                s.passwordSaved = keep && keychainError[0] == null;
                settings.ftpSites.add(s);
            }
            settings.save();
            p.navigate(start[0], null, true);
            if (keychainError[0] != null) error(keychainError[0]);
        });
    }

    private void ftpDisconnect() {
        Path dir = Remote.isRemote(active.dir()) ? active.dir() : other().dir();
        if (!Remote.isRemote(dir)) {
            error("Er is geen paneel met een server verbonden.");
            return;
        }
        java.nio.file.FileSystem fs = dir.getFileSystem();
        left.evict(x -> x.getFileSystem() == fs);
        right.evict(x -> x.getFileSystem() == fs);
        Remote.disconnect(dir);
    }

    // ---------- automatisch verversen ----------

    /** Kijkt of een getoonde map op schijf veranderd is, bijvoorbeeld door een ander programma. */
    private void pollForChanges() {
        if (ops.busy()) return;
        poll(left, pollingLeft);
        poll(right, pollingRight);
    }

    private void poll(FilePanel panel, AtomicBoolean running) {
        Path dir = panel.dir();
        if (!FileOps.isDefault(dir) || !running.compareAndSet(false, true)) return;
        long known = panel.signature();
        boolean hidden = settings.showHidden;
        background.submit(() -> {
            boolean changed;
            try {
                changed = DirLister.signature(DirLister.list(dir, hidden)) != known;
            } catch (IOException | RuntimeException e) {
                changed = true; // map verdwenen of onleesbaar: reload zoekt een bestaande ouder
            }
            boolean reload = changed;
            Platform.runLater(() -> {
                running.set(false);
                if (reload && !ops.busy() && panel.dir().equals(dir) && panel.signature() == known) panel.reload();
            });
        });
    }
}
