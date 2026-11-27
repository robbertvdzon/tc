package com.vdzon.tc.ui;

import com.vdzon.tc.fs.FileOps;
import com.vdzon.tc.fs.Keychain;
import com.vdzon.tc.fs.Remote;
import com.vdzon.tc.fs.ZipOps;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.Region;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyCode;
import javafx.stage.Window;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/** Kleine dialogen. Allemaal met Enter te bevestigen en met Esc te sluiten. */
final class Dialogs {
    private Dialogs() {}

    /**
     * Vraagt om een tekst.
     * @param selectTo tot waar de beginwaarde geselecteerd is; -1 selecteert alles
     */
    static Optional<String> prompt(Window owner, String title, String header, String value, int selectTo) {
        TextInputDialog d = new TextInputDialog(value);
        d.initOwner(owner);
        d.setTitle(title);
        d.setHeaderText(header);
        d.setGraphic(null);
        d.setContentText(null);
        d.getEditor().setPrefColumnCount(46);
        dutchButtons(d);
        Platform.runLater(() -> {
            d.getEditor().requestFocus();
            if (selectTo >= 0) d.getEditor().selectRange(0, Math.min(selectTo, value.length()));
            else d.getEditor().selectAll();
        });
        return d.showAndWait().map(String::trim).filter(s -> !s.isEmpty());
    }

    static boolean confirm(Window owner, String title, String message) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        a.initOwner(owner);
        a.setTitle(title);
        a.setHeaderText(title);
        dutchButtons(a);
        return a.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    static void error(Window owner, String message) {
        Alert a = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        a.initOwner(owner);
        a.setTitle("tc");
        a.setHeaderText(null);
        a.showAndWait();
    }

    static FileOps.Conflict conflict(Window owner, Path target) {
        ButtonType overwrite = new ButtonType("Overschrijven", ButtonBar.ButtonData.OK_DONE);
        ButtonType all = new ButtonType("Alles overschrijven", ButtonBar.ButtonData.OTHER);
        ButtonType skip = new ButtonType("Overslaan", ButtonBar.ButtonData.OTHER);
        ButtonType skipAll = new ButtonType("Alles overslaan", ButtonBar.ButtonData.OTHER);
        ButtonType cancel = new ButtonType("Annuleren", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert a = new Alert(Alert.AlertType.WARNING, ZipOps.display(target), overwrite, all, skip, skipAll, cancel);
        a.initOwner(owner);
        a.setTitle("Bestand bestaat al");
        a.setHeaderText("Dit bestand bestaat al. Overschrijven?");
        ButtonType result = a.showAndWait().orElse(cancel);
        if (result == overwrite) return FileOps.Conflict.OVERWRITE;
        if (result == all) return FileOps.Conflict.OVERWRITE_ALL;
        if (result == skip) return FileOps.Conflict.SKIP;
        if (result == skipAll) return FileOps.Conflict.SKIP_ALL;
        return FileOps.Conflict.CANCEL;
    }

    /** Keuzelijst: pijltjes of een beginletter om te kiezen, Enter om te bevestigen. */
    static OptionalInt choose(Window owner, String title, List<String> items) {
        Dialog<Integer> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle(title);
        d.setHeaderText(null);
        ListView<String> list = new ListView<>(FXCollections.observableArrayList(items));
        list.setFixedCellSize(26);
        list.setPrefSize(640, Math.max(160, Math.min(items.size() * 26 + 30, 440)));
        list.getStyleClass().add("choose-list");
        d.getDialogPane().getStylesheets().add(Dialogs.class.getResource("/tc.css").toExternalForm());
        // lange paden vooraan afkappen in plaats van horizontaal scrollen
        list.setCellFactory(lv -> {
            ListCell<String> cell = new ListCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty ? null : item);
                }
            };
            cell.setTextOverrun(OverrunStyle.LEADING_ELLIPSIS);
            cell.prefWidthProperty().bind(lv.widthProperty().subtract(40));
            cell.setMaxWidth(Region.USE_PREF_SIZE);
            return cell;
        });
        list.getSelectionModel().select(0);
        d.getDialogPane().setContent(list);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dutchButtons(d);
        Button ok = (Button) d.getDialogPane().lookupButton(ButtonType.OK);
        d.setResultConverter(b -> b == ButtonType.OK ? list.getSelectionModel().getSelectedIndex() : null);
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                ok.fire();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                d.setResult(-1);
                d.close();
            }
        });
        list.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) ok.fire();
        });
        list.setOnKeyTyped(e -> {
            String ch = e.getCharacter().toLowerCase(Locale.ROOT);
            if (ch.isBlank() || ch.charAt(0) < 32) return;
            int start = list.getSelectionModel().getSelectedIndex();
            for (int n = 1; n <= items.size(); n++) {
                int i = (start + n) % items.size();
                if (items.get(i).toLowerCase(Locale.ROOT).startsWith(ch)) {
                    list.getSelectionModel().select(i);
                    list.scrollTo(i);
                    break;
                }
            }
        });
        Platform.runLater(list::requestFocus);
        Optional<Integer> result = d.showAndWait();
        return result.isPresent() && result.get() >= 0 ? OptionalInt.of(result.get()) : OptionalInt.empty();
    }

    record FtpInput(Remote.Site site, char[] password, boolean save, boolean savePassword) {}

    /**
     * Venster voor een FTP-verbinding.
     * @param passwordSaved of het vinkje "wachtwoord bewaren" al aan moet staan
     */
    static Optional<FtpInput> ftp(Window owner, Remote.Site initial, boolean passwordSaved) {
        Dialog<FtpInput> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle("Verbinden met FTP-server");
        d.setHeaderText(null);
        TextField host = new TextField(initial == null ? "" : initial.host());
        TextField port = new TextField(initial == null ? "21" : String.valueOf(initial.port()));
        TextField user = new TextField(initial == null ? "" : initial.user());
        PasswordField password = new PasswordField();
        TextField dir = new TextField(initial == null ? "/" : initial.dir());
        CheckBox secure = new CheckBox("Versleuteld (FTPS, expliciete TLS)");
        secure.setSelected(initial != null && initial.secure());
        CheckBox save = new CheckBox("Server bewaren");
        save.setSelected(true);
        CheckBox savePassword = new CheckBox(Keychain.available()
                ? "Wachtwoord bewaren in de macOS-sleutelhanger"
                : "Wachtwoord bewaren (alleen op macOS)");
        savePassword.setSelected(passwordSaved && Keychain.available());
        savePassword.disableProperty().bind(save.selectedProperty().not().or(
                new javafx.beans.property.SimpleBooleanProperty(!Keychain.available())));
        host.setPromptText("ftp.voorbeeld.nl");
        user.setPromptText("leeg = anoniem");
        host.setPrefColumnCount(28);
        port.setPrefColumnCount(5);
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.addRow(0, new Label("Server:"), host, new Label("Poort:"), port);
        grid.add(new Label("Gebruiker:"), 0, 1);
        grid.add(user, 1, 1, 3, 1);
        grid.add(new Label("Wachtwoord:"), 0, 2);
        grid.add(password, 1, 2, 3, 1);
        grid.add(new Label("Map:"), 0, 3);
        grid.add(dir, 1, 3, 3, 1);
        grid.add(secure, 1, 4, 3, 1);
        grid.add(save, 1, 5, 3, 1);
        grid.add(savePassword, 1, 6, 3, 1);
        d.getDialogPane().setContent(grid);
        ButtonType connect = new ButtonType("Verbinden", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(connect, ButtonType.CANCEL);
        dutchButtons(d);
        Button connectButton = (Button) d.getDialogPane().lookupButton(connect);
        connectButton.disableProperty().bind(host.textProperty().isEmpty());
        d.setResultConverter(b -> {
            if (b != connect) return null;
            int portNumber;
            try {
                portNumber = Integer.parseInt(port.getText().trim());
            } catch (NumberFormatException e) {
                portNumber = 21;
            }
            Remote.Site site = new Remote.Site(host.getText(), portNumber, user.getText(), secure.isSelected(), dir.getText());
            return new FtpInput(site, password.getText().toCharArray(), save.isSelected(),
                    save.isSelected() && savePassword.isSelected() && Keychain.available());
        });
        Platform.runLater(() -> (initial == null ? host : password).requestFocus());
        return d.showAndWait();
    }

    private static void dutchButtons(Dialog<?> d) {
        if (d.getDialogPane().lookupButton(ButtonType.CANCEL) instanceof Button cancel) cancel.setText("Annuleren");
        if (d.getDialogPane().lookupButton(ButtonType.OK) instanceof Button ok) ok.setText("OK");
    }
}
