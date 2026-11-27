package com.vdzon.tc.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Wat tc tussen twee sessies onthoudt. Staat in ~/Library/Application Support/tc/state.json. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class Settings {
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class TabState {
        public String dir;
        public String sort = "NAME";
        public boolean ascending = true;
    }

    /** Een bewaarde FTP-verbinding. Het wachtwoord staat niet in dit bestand maar in de sleutelhanger. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class FtpSite {
        public String host = "";
        public int port = 21;
        public String user = "";
        public String dir = "/";
        public boolean secure;
        /** Of het wachtwoord in de macOS-sleutelhanger staat. Het wachtwoord zelf staat hier nooit. */
        public boolean passwordSaved;
    }

    public List<FtpSite> ftpSites = new ArrayList<>();
    public List<TabState> left = new ArrayList<>();
    public List<TabState> right = new ArrayList<>();
    public int leftActive;
    public int rightActive;
    public boolean rightIsActive;
    public boolean showHidden;
    public List<String> hotlist = new ArrayList<>();
    public double x = -1;
    public double y = -1;
    public double width = 1280;
    public double height = 800;
    /** Commando voor F4, bijvoorbeeld "code" of "idea". Leeg = de standaard-app van macOS. */
    public String editor = "";

    /** De map met instellingen; met -Dtc.config=... te verleggen, bijvoorbeeld voor tests. */
    public static Path dir() {
        String override = System.getProperty("tc.config");
        if (override != null && !override.isBlank()) return Path.of(override);
        return Path.of(System.getProperty("user.home"), "Library", "Application Support", "tc");
    }

    public static Settings load() {
        Path file = dir().resolve("state.json");
        if (Files.exists(file)) {
            try {
                return MAPPER.readValue(file.toFile(), Settings.class);
            } catch (IOException e) {
                System.err.println("state.json onleesbaar, start met standaardwaarden: " + e.getMessage());
            }
        }
        return new Settings();
    }

    public void save() {
        try {
            Files.createDirectories(dir());
            MAPPER.writeValue(dir().resolve("state.json").toFile(), this);
        } catch (IOException e) {
            System.err.println("state.json kon niet worden opgeslagen: " + e.getMessage());
        }
    }
}
