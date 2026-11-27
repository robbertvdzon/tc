package com.vdzon.tc.ui;

import com.vdzon.tc.fs.DirLister;
import com.vdzon.tc.fs.FileEntry;
import com.vdzon.tc.fs.FileOps;
import com.vdzon.tc.fs.Remote;
import com.vdzon.tc.fs.Formats;
import com.vdzon.tc.fs.SortKey;
import com.vdzon.tc.fs.Wildcard;
import com.vdzon.tc.fs.ZipOps;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.Node;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.File;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Eén kant van het venster: tabs, padbalk, bestandslijst en statusregel. */
public final class FilePanel extends VBox {

    /** Wat het paneel van het hoofdvenster nodig heeft. */
    public interface Host {
        boolean showHidden();
        void error(String message);
        void activated(FilePanel panel);
        void open(FilePanel panel, FileEntry entry);
    }

    public static final class Tab {
        Path dir;
        final List<Path> history = new ArrayList<>();
        int historyIndex = -1;
        SortKey sort = SortKey.NAME;
        boolean ascending = true;
        String cursorName;

        public Tab(Path dir) {
            this.dir = dir;
            history.add(dir);
            historyIndex = 0;
        }

        public Tab(Path dir, SortKey sort, boolean ascending) {
            this(dir);
            this.sort = sort;
            this.ascending = ascending;
        }

        public Path dir() { return dir; }
        public SortKey sort() { return sort; }
        public boolean ascending() { return ascending; }
    }

    private static final Path HOME = Path.of(System.getProperty("user.home"));

    private final Host host;
    private final List<Tab> tabs = new ArrayList<>();
    private int activeTab;
    private final HBox tabBar = new HBox();
    private final Label pathLabel = new Label();
    private final Label searchLabel = new Label();
    private final HBox pathBar = new HBox();
    private final TableView<FileEntry> table = new TableView<>();
    private final TableColumn<FileEntry, String> nameCol;
    private final TableColumn<FileEntry, String> extCol;
    private final TableColumn<FileEntry, String> sizeCol;
    private final TableColumn<FileEntry, String> dateCol;
    private final Label status = new Label();
    private final Set<Path> marked = new LinkedHashSet<>();
    private final Map<Path, Long> dirSizes = new HashMap<>();
    private String search = "";
    private String freeSpace = "";
    private long signature;

    public FilePanel(Host host) {
        this.host = host;
        getStyleClass().add("file-panel");
        tabBar.getStyleClass().add("tab-bar");

        pathBar.getStyleClass().add("path-bar");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        searchLabel.getStyleClass().add("search-label");
        searchLabel.setMinWidth(Region.USE_PREF_SIZE);
        searchLabel.setVisible(false);
        searchLabel.setManaged(false);
        // een lang pad wordt vooraan afgekapt: het einde is het interessante deel
        pathLabel.setMinWidth(0);
        pathLabel.setTextOverrun(OverrunStyle.LEADING_ELLIPSIS);
        pathBar.getChildren().addAll(pathLabel, spacer, searchLabel);

        nameCol = column("Naam", e -> e.parent() ? ".." : e.baseName());
        extCol = column("Ext", FileEntry::ext);
        sizeCol = column("Grootte", this::sizeText);
        dateCol = column("Datum", e -> e.parent() ? "" : Formats.date(e.modified()));
        extCol.setPrefWidth(64);
        sizeCol.setPrefWidth(84);
        dateCol.setPrefWidth(132);
        sizeCol.setStyle("-fx-alignment: CENTER-RIGHT;");
        nameCol.prefWidthProperty().bind(table.widthProperty().subtract(64 + 84 + 132 + 18));
        table.getColumns().add(nameCol);
        table.getColumns().add(extCol);
        table.getColumns().add(sizeCol);
        table.getColumns().add(dateCol);
        table.setFixedCellSize(22);
        table.setPlaceholder(new Label("Lege map"));
        table.setRowFactory(tv -> {
            TableRow<FileEntry> row = new TableRow<>() {
                @Override
                protected void updateItem(FileEntry item, boolean empty) {
                    super.updateItem(item, empty);
                    getStyleClass().removeAll("marked", "dir");
                    if (!empty && item != null) {
                        if (marked.contains(item.path()) && !item.parent()) getStyleClass().add("marked");
                        if (item.dir()) getStyleClass().add("dir");
                    }
                }
            };
            row.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !row.isEmpty()) {
                    host.open(this, row.getItem());
                }
            });
            // slepen naar Finder of een andere app: de gemarkeerde bestanden als de regel daarbij hoort,
            // anders alleen de regel waar je begint te slepen
            row.setOnDragDetected(e -> {
                if (e.getButton() != MouseButton.PRIMARY || row.isEmpty()) return;
                List<File> files = dragFiles(row.getItem());
                if (files.isEmpty()) return;
                Dragboard board = row.startDragAndDrop(TransferMode.ANY);
                ClipboardContent content = new ClipboardContent();
                content.putFiles(files);
                board.setContent(content);
                if (System.getProperty("tc.debug") != null) System.err.println("slepen: " + files);
                e.consume();
            });
            return row;
        });
        // klik op een kolomtitel sorteert, net als ⌥F3 t/m ⌥F6; nog een klik keert de volgorde om
        table.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() != MouseButton.PRIMARY) return;
            Node node = e.getPickResult().getIntersectedNode();
            while (node != null && !(node instanceof TableColumnHeader)) node = node.getParent();
            if (!(node instanceof TableColumnHeader header)) return;
            Object column = header.getTableColumn();
            SortKey key = column == nameCol ? SortKey.NAME : column == extCol ? SortKey.EXT
                    : column == sizeCol ? SortKey.SIZE : column == dateCol ? SortKey.DATE : null;
            if (key == null) return;
            e.consume();
            setSort(key);
            focus();
        });
        table.focusedProperty().addListener((obs, was, is) -> {
            if (is) host.activated(this);
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        status.getStyleClass().add("status-bar");
        status.setMaxWidth(Double.MAX_VALUE);
        getChildren().addAll(tabBar, pathBar, table, status);
        setMinWidth(0);
    }

    private TableColumn<FileEntry, String> column(String title, Function<FileEntry, String> value) {
        TableColumn<FileEntry, String> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new SimpleStringProperty(value.apply(c.getValue())));
        col.setSortable(false);
        col.setReorderable(false);
        return col;
    }

    private String sizeText(FileEntry e) {
        if (e.parent()) return "";
        if (!e.dir()) return Formats.size(e.size());
        Long size = dirSizes.get(e.path());
        return size == null ? "<MAP>" : Formats.size(size);
    }

    // ---------- tabs ----------

    /** Zet de tabs bij het opstarten. Mappen die niet meer bestaan vallen terug op de thuismap. */
    public void init(List<Tab> initial, int active) {
        tabs.clear();
        tabs.addAll(initial);
        if (tabs.isEmpty()) tabs.add(new Tab(HOME));
        activeTab = Math.max(0, Math.min(active, tabs.size() - 1));
        showTab();
    }

    private Tab tab() {
        return tabs.get(activeTab);
    }

    public List<Tab> tabs() {
        return tabs;
    }

    public int activeTabIndex() {
        return activeTab;
    }

    public void newTab(Path dir, boolean activate) {
        Tab t = new Tab(dir, tab().sort, tab().ascending);
        tabs.add(activeTab + 1, t);
        if (activate) selectTab(activeTab + 1);
        else refreshChrome();
    }

    public void closeTab() {
        if (tabs.size() <= 1) return;
        tabs.remove(activeTab);
        activeTab = Math.min(activeTab, tabs.size() - 1);
        showTab();
    }

    public void cycleTab(int step) {
        if (tabs.size() > 1) selectTab(Math.floorMod(activeTab + step, tabs.size()));
    }

    public void selectTab(int index) {
        FileEntry cur = cursor();
        tab().cursorName = cur == null ? null : cur.name();
        activeTab = index;
        showTab();
    }

    private void showTab() {
        Tab t = tab();
        if (!navigate(t.dir, t.cursorName, false)) {
            t.dir = HOME;
            navigate(HOME, null, false);
        }
    }

    // ---------- navigeren ----------

    public Path dir() {
        return tab().dir;
    }

    public long signature() {
        return signature;
    }

    private List<FileEntry> load(Path dir) throws IOException {
        List<FileEntry> list = DirLister.list(dir, host.showHidden());
        signature = DirLister.signature(list);
        if (dir.getParent() != null || ZipOps.inZip(dir)) list.add(FileEntry.parentOf(dir));
        list.sort(DirLister.comparator(tab().sort, tab().ascending));
        return list;
    }

    /**
     * Gaat naar een map.
     * @param focusName naam waar de cursor op moet komen, of null voor de eerste regel
     * @param record of de map in de geschiedenis van de tab komt
     */
    public boolean navigate(Path dir, String focusName, boolean record) {
        List<FileEntry> list;
        try {
            list = load(dir);
        } catch (IOException | RuntimeException e) {
            host.error("Kan map niet openen: " + ZipOps.display(dir) + "\n" + describe(e));
            return false;
        }
        Tab t = tab();
        t.dir = dir;
        if (record) {
            while (t.history.size() > t.historyIndex + 1) t.history.remove(t.history.size() - 1);
            if (t.history.isEmpty() || !t.history.get(t.history.size() - 1).equals(dir)) t.history.add(dir);
            if (t.history.size() > 50) t.history.remove(0);
            t.historyIndex = t.history.size() - 1;
        }
        marked.clear();
        dirSizes.clear();
        search = "";
        freeSpace = freeSpace(dir);
        show(list, focusName, 0);
        refreshChrome();
        return true;
    }

    /** Leest de map opnieuw in en houdt cursor en selectie vast. */
    public void reload() {
        FileEntry cur = cursor();
        int index = cursorIndex();
        List<FileEntry> list;
        try {
            list = load(dir());
        } catch (IOException | RuntimeException e) {
            // de map is verdwenen: naar de eerste ouder die nog bestaat
            Path p = ZipOps.inZip(dir()) ? ZipOps.zipFileOf(dir()) : dir();
            while (p != null && !Files.isDirectory(p)) p = p.getParent();
            if (!navigate(p == null ? HOME : p, null, true)) navigate(HOME, null, true);
            return;
        }
        Set<Path> present = new HashSet<>();
        for (FileEntry e : list) present.add(e.path());
        marked.retainAll(present);
        dirSizes.keySet().retainAll(present);
        show(list, cur == null ? null : cur.name(), index);
        refreshChrome();
    }

    private void show(List<FileEntry> list, String focusName, int fallbackIndex) {
        table.getItems().setAll(list);
        if (list.isEmpty()) return;
        int index = indexOfName(focusName);
        if (index < 0) index = Math.max(0, Math.min(fallbackIndex, list.size() - 1));
        int target = index;
        select(target);
        Platform.runLater(() -> ensureVisible(target));
    }

    public void goParent() {
        Path d = dir();
        Path parent = d.getParent();
        String focus = DirLister.nameOf(d);
        if (parent == null) {
            Path zip = ZipOps.inZip(d) ? ZipOps.zipFileOf(d) : null;
            if (zip == null) return;
            parent = zip.getParent();
            focus = DirLister.nameOf(zip);
        }
        navigate(parent, focus, true);
    }

    public void goHistory(int step) {
        Tab t = tab();
        int index = t.historyIndex + step;
        if (index < 0 || index >= t.history.size()) return;
        Path from = t.dir;
        Path to = t.history.get(index);
        String focus = to.equals(from.getParent()) ? DirLister.nameOf(from) : null;
        if (navigate(to, focus, false)) t.historyIndex = index;
    }

    /** Bezochte mappen van deze tab, de laatste eerst, zonder dubbelen. */
    public List<Path> history() {
        List<Path> result = new ArrayList<>();
        List<Path> h = tab().history;
        for (int i = h.size() - 1; i >= 0; i--) {
            if (!result.contains(h.get(i))) result.add(h.get(i));
        }
        return result;
    }

    public void setSort(SortKey key) {
        Tab t = tab();
        if (t.sort == key) {
            t.ascending = !t.ascending;
        } else {
            t.sort = key;
            t.ascending = key == SortKey.NAME || key == SortKey.EXT; // datum en grootte: grootste eerst
        }
        reload();
    }

    // ---------- cursor ----------

    public FileEntry cursor() {
        return table.getSelectionModel().getSelectedItem();
    }

    public int cursorIndex() {
        return table.getSelectionModel().getSelectedIndex();
    }

    public void moveCursor(int step) {
        setCursor(cursorIndex() + step);
    }

    public void setCursor(int index) {
        int size = table.getItems().size();
        if (size == 0) return;
        int i = Math.max(0, Math.min(index, size - 1));
        select(i);
        ensureVisible(i);
    }

    public void setCursorByName(String name) {
        int i = indexOfName(name);
        if (i >= 0) setCursor(i);
    }

    private void select(int index) {
        table.getSelectionModel().clearAndSelect(index);
        table.getFocusModel().focus(index);
    }

    private int indexOfName(String name) {
        if (name == null) return -1;
        List<FileEntry> items = table.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).name().equals(name)) return i;
        }
        return -1;
    }

    /** Scrolt alleen als de regel buiten beeld staat, zodat de lijst niet onnodig verspringt. */
    private void ensureVisible(int index) {
        VirtualFlow<?> flow = (VirtualFlow<?>) table.lookup(".virtual-flow");
        if (flow == null || flow.getFirstVisibleCell() == null || flow.getLastVisibleCell() == null) {
            table.scrollTo(Math.max(0, index - 5));
            return;
        }
        int first = flow.getFirstVisibleCell().getIndex();
        int last = flow.getLastVisibleCell().getIndex();
        if (index < first || index >= last) {
            table.scrollTo(Math.max(0, index - (last - first) / 2));
        }
    }

    public void focus() {
        table.requestFocus();
    }

    public void setActive(boolean active) {
        pathBar.getStyleClass().remove("active");
        if (active) pathBar.getStyleClass().add("active");
    }

    // ---------- selectie ----------

    /** De gemarkeerde regels, of anders de regel onder de cursor. Nooit "..". */
    public List<FileEntry> targets() {
        List<FileEntry> result = new ArrayList<>();
        if (!marked.isEmpty()) {
            for (FileEntry e : table.getItems()) {
                if (marked.contains(e.path()) && !e.parent()) result.add(e);
            }
            return result;
        }
        FileEntry cur = cursor();
        if (cur != null && !cur.parent()) result.add(cur);
        return result;
    }

    /** Wat er meegaat als je vanaf deze regel sleept. Leeg voor ".." en voor bestanden in een zip of op een server. */
    List<File> dragFiles(FileEntry from) {
        List<File> files = new ArrayList<>();
        if (from == null || from.parent() || !FileOps.isDefault(from.path())) return files;
        if (marked.contains(from.path())) {
            for (FileEntry e : targets()) files.add(e.path().toFile());
        } else {
            files.add(from.path().toFile());
        }
        return files;
    }

    public boolean isMarked(FileEntry e) {
        return marked.contains(e.path());
    }

    public void toggleMark(FileEntry e) {
        if (e == null || e.parent()) return;
        if (!marked.remove(e.path())) marked.add(e.path());
        marksChanged();
    }

    public void markAll(boolean on) {
        marked.clear();
        if (on) {
            for (FileEntry e : table.getItems()) {
                if (!e.parent()) marked.add(e.path());
            }
        }
        marksChanged();
    }

    public void invertMarks() {
        for (FileEntry e : table.getItems()) {
            if (e.parent()) continue;
            if (!marked.remove(e.path())) marked.add(e.path());
        }
        marksChanged();
    }

    /** Markeert (of demarkeert) bestanden die op het patroon passen; mappen doen niet mee. */
    public void markMatching(Wildcard pattern, boolean on) {
        for (FileEntry e : table.getItems()) {
            if (e.parent() || e.dir() || !pattern.matches(e.name())) continue;
            if (on) marked.add(e.path());
            else marked.remove(e.path());
        }
        marksChanged();
    }

    public void setDirSize(Path dir, long size) {
        dirSizes.put(dir, size);
        marksChanged();
    }

    private void marksChanged() {
        table.refresh();
        updateStatus();
    }

    // ---------- snelzoeken ----------

    public boolean searching() {
        return !search.isEmpty();
    }

    public void searchType(String ch) {
        String next = search + ch;
        int i = findMatch(next, 0, 1);
        if (i < 0) return; // geen bestand dat zo begint: letter negeren
        search = next;
        setCursor(i);
        updateSearchLabel();
    }

    public void searchBackspace() {
        search = search.substring(0, Math.max(0, search.length() - 1));
        if (!search.isEmpty()) {
            int i = findMatch(search, 0, 1);
            if (i >= 0) setCursor(i);
        }
        updateSearchLabel();
    }

    /** Naar de volgende (step 1) of vorige (step -1) regel die op de zoektekst past. */
    public void searchNext(int step) {
        int i = findMatch(search, cursorIndex() + step, step);
        if (i >= 0) setCursor(i);
    }

    public void endSearch() {
        if (search.isEmpty()) return;
        search = "";
        updateSearchLabel();
    }

    /** Eerst namen die met de tekst beginnen, pas daarna namen die de tekst bevatten. */
    private int findMatch(String text, int from, int step) {
        List<FileEntry> items = table.getItems();
        int size = items.size();
        if (size == 0) return -1;
        String needle = text.toLowerCase(Locale.ROOT);
        for (int pass = 0; pass < 2; pass++) {
            for (int n = 0; n < size; n++) {
                int i = Math.floorMod(from + n * step, size);
                FileEntry e = items.get(i);
                if (e.parent()) continue;
                String name = e.name().toLowerCase(Locale.ROOT);
                if (pass == 0 ? name.startsWith(needle) : name.contains(needle)) return i;
            }
        }
        return -1;
    }

    private void updateSearchLabel() {
        searchLabel.setText(search.isEmpty() ? "" : "Zoek: " + search);
        searchLabel.setVisible(!search.isEmpty());
        searchLabel.setManaged(!search.isEmpty());
    }

    // ---------- weergave ----------

    private void refreshChrome() {
        Tab t = tab();
        pathLabel.setText(ZipOps.display(t.dir));
        updateSearchLabel();
        tabBar.getChildren().clear();
        for (int i = 0; i < tabs.size(); i++) {
            Label chip = new Label(tabTitle(tabs.get(i).dir));
            chip.getStyleClass().add("tab-chip");
            if (i == activeTab) chip.getStyleClass().add("active");
            int index = i;
            chip.setOnMouseClicked(e -> {
                if (index != activeTab) selectTab(index);
                focus();
            });
            tabBar.getChildren().add(chip);
        }
        tabBar.setAlignment(Pos.BOTTOM_LEFT);
        String arrow = t.ascending ? " ▲" : " ▼";
        nameCol.setText("Naam" + (t.sort == SortKey.NAME ? arrow : ""));
        extCol.setText("Ext" + (t.sort == SortKey.EXT ? arrow : ""));
        sizeCol.setText("Grootte" + (t.sort == SortKey.SIZE ? arrow : ""));
        dateCol.setText("Datum" + (t.sort == SortKey.DATE ? arrow : ""));
        updateStatus();
    }

    /**
     * Haalt tabs en geschiedenis weg van paden die niet meer bestaan, bijvoorbeeld na het
     * verbreken van een FTP-verbinding. Zulke tabs gaan naar de thuismap.
     */
    public void evict(java.util.function.Predicate<Path> gone) {
        boolean activeAffected = gone.test(tab().dir);
        for (Tab t : tabs) {
            t.history.removeIf(gone);
            if (gone.test(t.dir)) {
                t.dir = t.history.isEmpty() ? HOME : t.history.get(t.history.size() - 1);
                t.cursorName = null;
            }
            if (t.history.isEmpty()) t.history.add(t.dir);
            t.historyIndex = t.history.size() - 1;
        }
        if (activeAffected) showTab();
        else refreshChrome();
    }

    private static String tabTitle(Path dir) {
        if (Remote.isRemote(dir) && dir.getParent() == null) return Remote.siteOf(dir).host();
        if (ZipOps.inZip(dir) && dir.getParent() == null) {
            Path zip = ZipOps.zipFileOf(dir);
            return zip == null ? "zip" : DirLister.nameOf(zip);
        }
        String name = DirLister.nameOf(dir);
        return name.isEmpty() ? "/" : name;
    }

    private void updateStatus() {
        int files = 0, dirs = 0, markedCount = 0;
        long markedSize = 0;
        for (FileEntry e : table.getItems()) {
            if (e.parent()) continue;
            if (e.dir()) dirs++;
            else files++;
            if (marked.contains(e.path())) {
                markedCount++;
                markedSize += e.dir() ? dirSizes.getOrDefault(e.path(), 0L) : e.size();
            }
        }
        if (markedCount > 0) {
            status.setText(markedCount + " geselecteerd · " + Formats.size(markedSize));
        } else {
            status.setText(files + (files == 1 ? " bestand, " : " bestanden, ") + dirs + (dirs == 1 ? " map" : " mappen")
                    + (freeSpace.isEmpty() ? "" : " · " + freeSpace + " vrij"));
        }
    }

    private static String freeSpace(Path dir) {
        if (!FileOps.isDefault(dir)) return "";
        try {
            return Formats.size(Files.getFileStore(dir).getUsableSpace());
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    static String describe(Throwable e) {
        if (e instanceof AccessDeniedException) return "Geen toegang.";
        if (e instanceof java.nio.file.NoSuchFileException) return "Bestaat niet (meer).";
        if (e instanceof java.net.UnknownHostException) return "Onbekende server: " + e.getMessage();
        if (e instanceof java.net.ConnectException) return "Kan geen verbinding maken met de server.";
        if (e instanceof java.net.SocketTimeoutException) return "De server reageert niet.";
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
