package com.vdzon.tc.fs;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Bewaart FTP-wachtwoorden in de macOS-sleutelhanger, via het systeemprogramma security.
 * Het wachtwoord gaat via de invoer naar dat programma en staat dus nooit in een
 * instellingenbestand en nooit zichtbaar op een commandoregel.
 */
public final class Keychain {
    private static final Path TOOL = Path.of("/usr/bin/security");
    private static final String SERVICE = "tc-ftp";
    private static final String ENCODED = "tc-b64:";

    private Keychain() {}

    public static boolean available() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac") && Files.isExecutable(TOOL);
    }

    public static void save(String account, char[] password) throws IOException {
        save(SERVICE, account, password);
    }

    /** Het bewaarde wachtwoord, of null als er geen is. */
    public static char[] load(String account) {
        return load(SERVICE, account);
    }

    public static void delete(String account) {
        delete(SERVICE, account);
    }

    static void save(String service, String account, char[] password) throws IOException {
        if (!available()) throw new IOException("De sleutelhanger is op dit systeem niet beschikbaar.");
        String value = new String(password);
        // security geeft niet-ASCII wachtwoorden als hex terug; die slaan we daarom gecodeerd op
        if (!value.chars().allMatch(c -> c >= 0x20 && c < 0x7f)) {
            value = ENCODED + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
        }
        String command = "add-generic-password -a " + quote(account) + " -s " + quote(service)
                + " -l " + quote("tc: " + account) + " -w " + quote(value) + " -U\n";
        Process process = new ProcessBuilder(TOOL.toString(), "-i").redirectErrorStream(true).start();
        try (OutputStream in = process.getOutputStream()) {
            in.write(command.getBytes(StandardCharsets.UTF_8));
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (!finished(process) || process.exitValue() != 0 || !output.isEmpty()) {
            throw new IOException("Wachtwoord bewaren in de sleutelhanger is mislukt"
                    + (output.isEmpty() ? "." : ": " + output));
        }
    }

    static char[] load(String service, String account) {
        if (!available()) return null;
        try {
            Process process = new ProcessBuilder(TOOL.toString(), "find-generic-password",
                    "-a", account, "-s", service, "-w").start();
            process.getOutputStream().close();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.getErrorStream().readAllBytes();
            if (!finished(process) || process.exitValue() != 0) return null;
            String value = output.endsWith("\n") ? output.substring(0, output.length() - 1) : output;
            if (value.startsWith(ENCODED)) {
                value = new String(Base64.getDecoder().decode(value.substring(ENCODED.length())), StandardCharsets.UTF_8);
            }
            return value.toCharArray();
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    static void delete(String service, String account) {
        if (!available()) return;
        try {
            Process process = new ProcessBuilder(TOOL.toString(), "delete-generic-password",
                    "-a", account, "-s", service).redirectErrorStream(true).start();
            process.getOutputStream().close();
            process.getInputStream().readAllBytes();
            finished(process);
        } catch (IOException ignored) {
            // er was niets te verwijderen
        }
    }

    private static boolean finished(Process process) {
        try {
            if (process.waitFor(10, TimeUnit.SECONDS)) return true;
            process.destroyForcibly();
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
