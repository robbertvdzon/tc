package com.vdzon.tc.fs;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockftpserver.fake.FakeFtpServer;
import org.mockftpserver.fake.UserAccount;
import org.mockftpserver.fake.filesystem.DirectoryEntry;
import org.mockftpserver.fake.filesystem.FileEntry;
import org.mockftpserver.fake.filesystem.FileSystem;
import org.mockftpserver.fake.filesystem.UnixFakeFileSystem;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Draait tegen een nep-FTP-server in het geheugen, op een vrije poort van deze machine. */
class RemoteTest {
    private static final FileOps.Listener QUIET = new FileOps.Listener() {};

    @TempDir
    Path tmp;
    private FakeFtpServer server;
    private FileSystem remoteFiles;
    private final AtomicInteger listCommands = new AtomicInteger();
    private Remote.Site site;

    @BeforeEach
    void startServer() {
        server = new FakeFtpServer();
        server.setServerControlPort(0);
        server.setSystemName("UNIX");
        server.addUserAccount(new UserAccount("tester", "test-wachtwoord", "/home/tester"));
        remoteFiles = new UnixFakeFileSystem();
        remoteFiles.add(new DirectoryEntry("/home/tester"));
        remoteFiles.add(new DirectoryEntry("/home/tester/map"));
        remoteFiles.add(new FileEntry("/home/tester/hallo.txt", "hallo vanaf de server"));
        remoteFiles.add(new FileEntry("/home/tester/map/diep.txt", "diep"));
        for (int i = 0; i < 12; i++) remoteFiles.add(new FileEntry("/home/tester/map/f" + i + ".txt", "x"));
        server.setFileSystem(remoteFiles);
        server.setCommandHandler("LIST", new TestFtpServer.ListWithFlags(listCommands));
        server.start();
        site = new Remote.Site("localhost", server.getServerControlPort(), "tester", false, "/home/tester");
    }

    @AfterEach
    void stopServer() {
        Remote.disconnectAll();
        server.stop();
    }

    private Path connect() throws IOException {
        return Remote.connect(site, "test-wachtwoord".toCharArray());
    }

    @Test
    void connectsAndListsStartDirectory() throws IOException {
        Path start = connect();
        assertEquals("/home/tester", start.toString());
        assertTrue(Remote.isRemote(start));
        assertFalse(ZipOps.inZip(start));
        List<com.vdzon.tc.fs.FileEntry> entries = DirLister.list(start, true);
        entries.sort(DirLister.comparator(SortKey.NAME, true));
        assertEquals(List.of("map", "hallo.txt"), entries.stream().map(com.vdzon.tc.fs.FileEntry::name).toList());
        assertTrue(entries.get(0).dir());
        assertEquals(21, entries.get(1).size());
    }

    @Test
    void listingADirectoryDoesNotAskTheServerPerFile() throws IOException {
        Path start = connect();
        listCommands.set(0);
        assertEquals(13, DirLister.list(start.resolve("map"), true).size());
        assertTrue(listCommands.get() <= 1, "aantal LIST-commando's: " + listCommands.get());
    }

    @Test
    void downloadingADirectoryListsItOnceInsteadOfAskingPerFile() throws IOException {
        Path start = connect();
        listCommands.set(0);
        FileOps.copy(List.of(start.resolve("map")), tmp, null, false, QUIET);
        assertEquals(13, DirLister.list(tmp.resolve("map"), true).size());
        assertTrue(listCommands.get() <= 4, "aantal LIST-commando's: " + listCommands.get());
    }

    @Test
    void uploadingADirectoryDoesNotAskPerFile() throws IOException {
        Path start = connect();
        Path local = Files.createDirectories(tmp.resolve("veel"));
        for (int i = 0; i < 12; i++) Files.writeString(local.resolve("b" + i + ".txt"), "x");
        listCommands.set(0);
        FileOps.copy(List.of(local), start, null, false, QUIET);
        assertTrue(remoteFiles.exists("/home/tester/veel/b11.txt"));
        assertTrue(listCommands.get() <= 6, "aantal LIST-commando's: " + listCommands.get());
    }

    @Test
    void wrongPasswordFails() {
        assertThrows(IOException.class, () -> Remote.connect(site, "fout".toCharArray()));
    }

    @Test
    void displayAndParseRoundTrip() throws IOException {
        Path start = connect();
        String prefix = "ftp://tester@localhost:" + server.getServerControlPort();
        assertEquals(prefix + "/home/tester/map", Remote.display(start.resolve("map")));
        assertEquals(start.resolve("map"), Remote.parse(prefix + "/home/tester/map"));
        assertEquals("/", Remote.parse(prefix).toString());
        assertNull(Remote.parse("/home/tester/map"));
        assertNull(Remote.parse("ftp://iemand@elders/x"));
    }

    @Test
    void downloadsAndUploads() throws IOException {
        Path start = connect();
        FileOps.copy(List.of(start.resolve("hallo.txt"), start.resolve("map")), tmp, null, false, QUIET);
        assertEquals("hallo vanaf de server", Files.readString(tmp.resolve("hallo.txt")));
        assertEquals("diep", Files.readString(tmp.resolve("map/diep.txt")));

        Path local = Files.createDirectories(tmp.resolve("omhoog/sub"));
        Files.writeString(local.resolve("nieuw.txt"), "van de laptop");
        FileOps.copy(List.of(tmp.resolve("omhoog")), start, null, false, QUIET);
        assertTrue(remoteFiles.exists("/home/tester/omhoog/sub/nieuw.txt"));
        assertEquals("van de laptop", Files.readString(start.resolve("omhoog/sub/nieuw.txt")));
        assertFalse(remoteFiles.exists("/home/tester/omhoog/sub/nieuw.txt.tcpart"));
    }

    @Test
    void renamesMakesDirectoriesAndDeletesOnServer() throws IOException {
        Path start = connect();
        FileOps.copy(List.of(start.resolve("hallo.txt")), start, "dag.txt", true, QUIET);
        assertTrue(remoteFiles.exists("/home/tester/dag.txt"));
        assertFalse(remoteFiles.exists("/home/tester/hallo.txt"));

        Files.createDirectories(start.resolve("nieuw/dieper"));
        assertTrue(remoteFiles.isDirectory("/home/tester/nieuw/dieper"));

        FileOps.delete(List.of(start.resolve("map"), start.resolve("nieuw")), QUIET);
        assertFalse(remoteFiles.exists("/home/tester/map"));
        assertFalse(remoteFiles.exists("/home/tester/nieuw"));
    }

    @Test
    void overwriteOnServerAsksFirst() throws IOException {
        Path start = connect();
        Path local = tmp.resolve("hallo.txt");
        Files.writeString(local, "nieuwe inhoud");
        FileOps.copy(List.of(local), start, null, false, new FileOps.Listener() {
            @Override
            public FileOps.Conflict onConflict(Path target) { return FileOps.Conflict.SKIP; }
        });
        assertEquals("hallo vanaf de server", Files.readString(start.resolve("hallo.txt")));
        FileOps.copy(List.of(local), start, null, false, QUIET);
        assertEquals("nieuwe inhoud", Files.readString(start.resolve("hallo.txt")));
    }

    @Test
    void disconnectForgetsTheServer() throws IOException {
        Path start = connect();
        assertNotNull(Remote.siteOf(start));
        Remote.disconnect(start);
        assertFalse(Remote.isRemote(start));
        assertTrue(Remote.openSites().isEmpty());
    }
}
