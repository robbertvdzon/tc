package com.vdzon.tc;

import javafx.application.Application;

/** Startpunt dat zelf geen JavaFX-klasse is, zodat tc ook vanaf het gewone classpath start. */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) {
        Application.launch(TcApp.class, args);
    }
}
