package com.vdzon.tc;

import com.vdzon.tc.config.Settings;
import com.vdzon.tc.keys.KeyMap;
import com.vdzon.tc.ui.MainWindow;
import javafx.application.Application;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.util.List;

public class TcApp extends Application {
    private MainWindow window;

    @Override
    public void start(Stage stage) {
        Settings settings = Settings.load();
        KeyMap keys = KeyMap.load(Settings.dir().resolve("keys.json"));
        keys.warnings().forEach(System.err::println);
        List<String> args = getParameters().getUnnamed();
        Path startDir = args.isEmpty() ? null : Path.of(args.get(0)).toAbsolutePath().normalize();
        window = new MainWindow(stage, settings, keys, startDir);
        stage.show();
    }

    @Override
    public void stop() {
        if (window != null) window.saveState();
    }
}
