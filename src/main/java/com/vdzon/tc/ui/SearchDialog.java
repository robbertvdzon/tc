package com.vdzon.tc.ui;

import com.vdzon.tc.fs.Searcher;
import com.vdzon.tc.fs.ZipOps;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Zoeken op naam en inhoud. Enter in een veld start, Enter op een resultaat springt ernaartoe. */
final class SearchDialog {
    private final Stage stage = new Stage();
    private final Path root;
    private final TextField nameField = new TextField("*");
    private final TextField textField = new TextField();
    private final ListView<Path> results = new ListView<>();
    private final Label status = new Label("Enter start het zoeken. Enter op een resultaat gaat ernaartoe.");
    private AtomicBoolean cancel = new AtomicBoolean();

    private SearchDialog(Window owner, Path root, Consumer<Path> onChosen) {
        this.root = root;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Zoeken in " + ZipOps.display(root));

        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(6);
        form.addRow(0, new Label("Zoek naar:"), nameField);
        form.addRow(1, new Label("Met tekst:"), textField);
        GridPane.setHgrow(nameField, Priority.ALWAYS);
        GridPane.setHgrow(textField, Priority.ALWAYS);
        textField.setPromptText("optioneel: tekst die in het bestand moet staan");

        results.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Path item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : root.relativize(item).toString());
            }
        });
        VBox.setVgrow(results, Priority.ALWAYS);
        VBox box = new VBox(10, form, results, status);
        box.setPadding(new Insets(12));

        nameField.setOnAction(e -> start());
        textField.setOnAction(e -> start());
        Runnable choose = () -> {
            Path chosen = results.getSelectionModel().getSelectedItem();
            if (chosen == null) return;
            close();
            onChosen.accept(chosen);
        };
        results.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                choose.run();
            }
        });
        results.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) choose.run();
        });

        Scene scene = new Scene(box, 760, 520);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                close();
            }
        });
        stage.setScene(scene);
        stage.setOnHidden(e -> cancel.set(true));
    }

    static void show(Window owner, Path root, Consumer<Path> onChosen) {
        SearchDialog d = new SearchDialog(owner, root, onChosen);
        d.stage.show();
        d.nameField.requestFocus();
        d.nameField.selectAll();
    }

    private void close() {
        cancel.set(true);
        stage.close();
    }

    private void start() {
        cancel.set(true); // een eventuele vorige zoektocht stoppen
        AtomicBoolean myCancel = new AtomicBoolean();
        cancel = myCancel;
        results.getItems().clear();
        status.setText("Bezig met zoeken…");
        String name = nameField.getText();
        String text = textField.getText();
        Thread thread = new Thread(() -> {
            String message;
            try {
                int count = Searcher.search(root, name, text,
                        p -> Platform.runLater(() -> {
                            if (!myCancel.get()) results.getItems().add(p);
                        }), myCancel::get);
                message = count + " gevonden" + (count >= Searcher.MAX_RESULTS ? " (maximum bereikt)" : "");
            } catch (IOException | RuntimeException e) {
                message = "Zoeken mislukt: " + FilePanel.describe(e);
            }
            String finalMessage = message;
            Platform.runLater(() -> {
                if (myCancel.get()) return;
                status.setText(finalMessage);
                if (!results.getItems().isEmpty()) {
                    results.requestFocus();
                    results.getSelectionModel().select(0);
                }
            });
        }, "tc-search");
        thread.setDaemon(true);
        thread.start();
    }
}
