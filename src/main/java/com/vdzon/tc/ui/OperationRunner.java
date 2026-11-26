package com.vdzon.tc.ui;

import com.vdzon.tc.fs.FileOps;
import com.vdzon.tc.fs.Formats;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/** Voert bestandswerk uit op een achtergrondthread, met een voortgangsvenster als het even duurt. */
final class OperationRunner {

    interface Body {
        void run(FileOps.Listener listener) throws Exception;
    }

    private final Stage owner;
    private boolean busy;

    OperationRunner(Stage owner) {
        this.owner = owner;
    }

    boolean busy() {
        return busy;
    }

    /** @param after loopt op de UI-thread als het werk klaar is, ook na een fout of annuleren */
    void run(String title, Body body, Runnable after) {
        busy = true;
        AtomicBoolean cancel = new AtomicBoolean();
        Progress progress = new Progress();

        Label nameLabel = new Label(" ");
        Label amountLabel = new Label(" ");
        ProgressBar bar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        bar.setPrefWidth(460);
        Button cancelButton = new Button("Annuleren");
        cancelButton.setOnAction(e -> cancel.set(true));
        VBox box = new VBox(10, new Label(title), nameLabel, bar, amountLabel, cancelButton);
        box.setPadding(new Insets(18));
        box.setAlignment(Pos.CENTER_LEFT);
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(title);
        dialog.setResizable(false);
        Scene scene = new Scene(box);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) cancel.set(true);
        });
        dialog.setScene(scene);
        dialog.setOnCloseRequest(e -> {
            cancel.set(true);
            e.consume();
        });

        Timeline poll = new Timeline(new KeyFrame(Duration.millis(100), e -> {
            nameLabel.setText(progress.name);
            if (progress.total > 0) {
                bar.setProgress(Math.min(1.0, (double) progress.done / progress.total));
                amountLabel.setText(Formats.size(progress.done) + " van " + Formats.size(progress.total));
            }
        }));
        poll.setCycleCount(Animation.INDEFINITE);
        Runnable showDialog = () -> {
            if (!dialog.isShowing()) {
                dialog.show();
                poll.play();
            }
        };
        // korte acties krijgen geen flitsend venster
        PauseTransition delay = new PauseTransition(Duration.millis(400));
        delay.setOnFinished(e -> showDialog.run());
        delay.play();

        FileOps.Listener listener = new FileOps.Listener() {
            @Override
            public void progress(String name, long done, long total) {
                progress.name = name;
                progress.done = done;
                progress.total = total;
            }

            @Override
            public FileOps.Conflict onConflict(Path target) {
                CompletableFuture<FileOps.Conflict> answer = new CompletableFuture<>();
                Platform.runLater(() -> {
                    delay.stop();
                    showDialog.run();
                    answer.complete(Dialogs.conflict(dialog, target));
                });
                return answer.join();
            }

            @Override
            public boolean cancelled() {
                return cancel.get();
            }
        };

        Thread thread = new Thread(() -> {
            Throwable error = null;
            try {
                body.run(listener);
            } catch (Throwable t) {
                error = t;
            }
            Throwable failure = error;
            Platform.runLater(() -> {
                delay.stop();
                poll.stop();
                dialog.hide();
                busy = false;
                if (failure != null && !(failure instanceof FileOps.CancelledException)) {
                    Dialogs.error(owner, FilePanel.describe(failure));
                }
                after.run();
            });
        }, "tc-operation");
        thread.setDaemon(true);
        thread.start();
    }

    private static final class Progress {
        volatile String name = " ";
        volatile long done;
        volatile long total;
    }
}
