package com.vdzon.tc.fs;

import com.github.robtimus.filesystems.ftp.ConnectionMode;
import com.github.robtimus.filesystems.ftp.DataChannelProtectionLevel;
import com.github.robtimus.filesystems.ftp.FTPEnvironment;
import com.github.robtimus.filesystems.ftp.FTPPoolConfig;
import com.github.robtimus.filesystems.ftp.FTPSEnvironment;
import com.github.robtimus.filesystems.ftp.SecurityMode;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;
import org.apache.commons.net.ftp.FTPSClient;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FTP- en FTPS-verbindingen. Een verbonden server is een gewoon java.nio-bestandssysteem,
 * dus kopiëren, verplaatsen en bekijken werken met dezelfde code als voor lokale mappen.
 * Alleen het inlezen van een map gaat via een eigen verbinding: één LIST per map, in plaats
 * van een verzoek per bestand.
 */
public final class Remote {

    /** Een server om mee te verbinden. Het wachtwoord hoort hier bewust niet bij. */
    public record Site(String host, int port, String user, boolean secure, String dir) {
        public Site {
            host = host == null ? "" : host.trim();
            user = user == null ? "" : user.trim();
            dir = dir == null || dir.isBlank() ? "/" : dir.trim();
            if (port <= 0) port = 21;
        }

        /** Zoals het in de padbalk staat: ftp://gebruiker@server */
        public String prefix() {
            return (secure ? "ftps" : "ftp") + "://" + (user.isEmpty() ? "" : user + "@") + host
                    + (port == 21 ? "" : ":" + port);
        }
    }

    /** Een open verbinding. Het wachtwoord blijft alleen in het geheugen, om opnieuw te kunnen verbinden. */
    private static final class Session {
        final Site site;
        final char[] password;
        FTPClient lister;

        Session(Site site, char[] password) {
            this.site = site;
            this.password = password;
        }

        String user() {
            return site.user().isEmpty() ? "anonymous" : site.user();
        }

        char[] pass() {
            return site.user().isEmpty() ? "tc@localhost".toCharArray() : password;
        }
    }

    private static final Map<FileSystem, Session> OPEN = new LinkedHashMap<>();

    private Remote() {}

    /** Maakt verbinding en geeft de startmap terug. Zonder gebruikersnaam wordt anoniem ingelogd. */
    public static Path connect(Site site, char[] password) throws IOException {
        Session session = new Session(site, password == null ? new char[0] : password.clone());
        FTPEnvironment env;
        if (site.secure()) {
            env = new FTPSEnvironment()
                    .withSecurityMode(SecurityMode.EXPLICIT)
                    .withDataChannelProtectionLevel(DataChannelProtectionLevel.PRIVATE);
        } else {
            env = new FTPEnvironment();
        }
        env.withConnectTimeout(10_000)
                .withSoTimeout(30_000)
                .withDataTimeout(Duration.ofSeconds(30))
                .withConnectionMode(ConnectionMode.PASSIVE)
                .withListHiddenFiles(true)
                .withAutodetectEncoding(true)
                .withPoolConfig(FTPPoolConfig.custom().withInitialSize(1).withMaxSize(4).build())
                .withCredentials(session.user(), session.pass());

        URI uri;
        try {
            uri = new URI(site.secure() ? "ftps" : "ftp", null, site.host(), site.port(), null, null, null);
        } catch (URISyntaxException e) {
            throw new IOException("Ongeldige servernaam: " + site.host());
        }
        FileSystem fs;
        try {
            fs = FileSystems.newFileSystem(uri, env);
        } catch (FileSystemAlreadyExistsException e) {
            // al verbonden met deze server (misschien als andere gebruiker): opnieuw beginnen
            disconnect(FileSystems.getFileSystem(uri).getPath("/"));
            try {
                FileSystems.getFileSystem(uri).close();
            } catch (RuntimeException ignored) {
                // was al gesloten
            }
            fs = FileSystems.newFileSystem(uri, env);
        }
        synchronized (OPEN) {
            OPEN.put(fs, session);
        }
        Path start = fs.getPath(site.dir());
        try {
            list(start);
            return start;
        } catch (IOException e) {
            return fs.getPath("/"); // de opgegeven startmap bestaat niet
        }
    }

    private static Session session(Path p) {
        synchronized (OPEN) {
            return OPEN.get(p.getFileSystem());
        }
    }

    public static boolean isRemote(Path p) {
        return session(p) != null;
    }

    public static Site siteOf(Path p) {
        Session s = session(p);
        return s == null ? null : s.site;
    }

    /** Leest een map op de server in met één LIST-commando. */
    public static List<FileEntry> list(Path dir) throws IOException {
        Session s = session(dir);
        if (s == null) throw new IOException("Geen verbinding meer met de server");
        FTPFile[] files;
        synchronized (s) {
            try {
                files = listOnce(s, dir);
            } catch (NoSuchFileException e) {
                throw e;
            } catch (IOException e) {
                closeLister(s); // verbinding verlopen: één keer opnieuw proberen
                files = listOnce(s, dir);
            }
        }
        List<FileEntry> result = new ArrayList<>();
        for (FTPFile f : files) {
            if (f == null || f.getName() == null) continue;
            String name = f.getName();
            if (name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/")) continue;
            Path path = dir.resolve(name);
            boolean isDir = f.isDirectory() || (f.isSymbolicLink() && Files.isDirectory(path));
            long modified = f.getTimestamp() == null ? 0 : f.getTimestamp().getTimeInMillis();
            result.add(new FileEntry(path, name, isDir, isDir ? 0 : Math.max(0, f.getSize()), modified,
                    f.isSymbolicLink(), false));
        }
        return result;
    }

    private static FTPFile[] listOnce(Session s, Path dir) throws IOException {
        if (s.lister == null || !s.lister.isConnected()) s.lister = open(s);
        String path = dir.toAbsolutePath().toString();
        if (!s.lister.changeWorkingDirectory(path)) throw new NoSuchFileException(path);
        FTPFile[] files = s.lister.listFiles();
        if (!FTPReply.isPositiveCompletion(s.lister.getReplyCode())) {
            throw new IOException(s.lister.getReplyString().trim());
        }
        return files;
    }

    private static FTPClient open(Session s) throws IOException {
        FTPClient client = s.site.secure() ? new FTPSClient(false) : new FTPClient();
        client.setConnectTimeout(10_000);
        client.setDefaultTimeout(30_000);
        client.setAutodetectUTF8(true);
        client.setListHiddenFiles(true);
        client.connect(s.site.host(), s.site.port());
        if (!FTPReply.isPositiveCompletion(client.getReplyCode())) {
            throw new IOException("Server weigert de verbinding: " + client.getReplyString().trim());
        }
        if (!client.login(s.user(), new String(s.pass()))) {
            throw new IOException("Inloggen mislukt: " + client.getReplyString().trim());
        }
        if (client instanceof FTPSClient secure) {
            secure.execPBSZ(0);
            secure.execPROT("P");
        }
        client.enterLocalPassiveMode();
        client.setFileType(FTP.BINARY_FILE_TYPE);
        return client;
    }

    private static void closeLister(Session s) {
        if (s.lister == null) return;
        try {
            s.lister.disconnect();
        } catch (IOException ignored) {
            // was al weg
        }
        s.lister = null;
    }

    /** ftp://gebruiker@server/pad */
    public static String display(Path p) {
        Site site = siteOf(p);
        return (site == null ? "ftp://?" : site.prefix()) + p.toAbsolutePath();
    }

    /** Het omgekeerde van {@link #display}: geeft null als de tekst niet bij een open verbinding hoort. */
    public static Path parse(String text) {
        synchronized (OPEN) {
            for (Map.Entry<FileSystem, Session> e : OPEN.entrySet()) {
                String prefix = e.getValue().site.prefix();
                if (text.equals(prefix)) return e.getKey().getPath("/");
                if (text.startsWith(prefix + "/")) return e.getKey().getPath(text.substring(prefix.length()));
            }
        }
        return null;
    }

    public static List<Site> openSites() {
        synchronized (OPEN) {
            return OPEN.values().stream().map(s -> s.site).toList();
        }
    }

    /** Verbreekt de verbinding waar dit pad bij hoort. */
    public static void disconnect(Path p) {
        FileSystem fs = p.getFileSystem();
        Session s;
        synchronized (OPEN) {
            s = OPEN.remove(fs);
        }
        if (s == null) return;
        close(fs, s);
    }

    public static void disconnectAll() {
        Map<FileSystem, Session> all;
        synchronized (OPEN) {
            all = new LinkedHashMap<>(OPEN);
            OPEN.clear();
        }
        all.forEach(Remote::close);
    }

    private static void close(FileSystem fs, Session s) {
        synchronized (s) {
            closeLister(s);
        }
        java.util.Arrays.fill(s.password, '\0');
        try {
            fs.close();
        } catch (IOException | RuntimeException ignored) {
            // de server was misschien al weg
        }
    }
}
