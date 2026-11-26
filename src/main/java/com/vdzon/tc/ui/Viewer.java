package com.vdzon.tc.ui;

import javafx.beans.binding.Bindings;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/** De interne viewer van F3: tekst en plaatjes. Esc of F3 sluit hem weer. */
final class Viewer {
    private static final Set<String> IMAGES = Set.of("png", "jpg", "jpeg", "gif", "bmp");
    private static final int MAX_TEXT = 2 << 20;

    private Viewer() {}

    static boolean isImage(String ext) {
        return IMAGES.contains(ext.toLowerCase(Locale.ROOT));
    }

    /** Tekst als er in het begin van het bestand geen nul-bytes staan. */
    static boolean isText(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] head = in.readNBytes(8192);
            for (byte b : head) {
                if (b == 0) return false;
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static void showText(Window owner, Path file, String name) throws IOException {
        byte[] bytes;
        try (InputStream in = Files.newInputStream(file)) {
            bytes = in.readNBytes(MAX_TEXT + 1);
        }
        boolean truncated = bytes.length > MAX_TEXT;
        String text = new String(bytes, 0, Math.min(bytes.length, MAX_TEXT), StandardCharsets.UTF_8);
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.getStyleClass().add("viewer-text");
        show(owner, new StackPane(area), name + (truncated ? " (eerste 2 MB)" : ""));
        area.requestFocus();
    }

    static void showImage(Window owner, Path file, String name) throws IOException {
        Image image;
        try (InputStream in = Files.newInputStream(file)) {
            image = new Image(in);
        }
        if (image.isError()) throw new IOException("Kan afbeelding niet lezen: " + name);
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true);
        StackPane pane = new StackPane(view);
        pane.getStyleClass().add("viewer-image");
        view.fitWidthProperty().bind(Bindings.min(image.getWidth(), pane.widthProperty()));
        view.fitHeightProperty().bind(Bindings.min(image.getHeight(), pane.heightProperty()));
        show(owner, pane, name + " — " + (int) image.getWidth() + "×" + (int) image.getHeight());
    }

    private static void show(Window owner, StackPane content, String title) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle(title);
        Scene scene = new Scene(content, Math.max(600, owner.getWidth() * 0.8), Math.max(400, owner.getHeight() * 0.85));
        scene.getStylesheets().add(Viewer.class.getResource("/tc.css").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE || e.getCode() == KeyCode.F3 || e.getCode() == KeyCode.Q) {
                e.consume();
                stage.close();
            }
        });
        stage.setScene(scene);
        stage.show();
    }
}
