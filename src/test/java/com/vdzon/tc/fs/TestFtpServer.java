package com.vdzon.tc.fs;

import org.mockftpserver.core.command.Command;
import org.mockftpserver.core.session.Session;
import org.mockftpserver.fake.FakeFtpServer;
import org.mockftpserver.fake.UserAccount;
import org.mockftpserver.fake.command.ListCommandHandler;
import org.mockftpserver.fake.filesystem.DirectoryEntry;
import org.mockftpserver.fake.filesystem.FileEntry;
import org.mockftpserver.fake.filesystem.FileSystem;
import org.mockftpserver.fake.filesystem.UnixFakeFileSystem;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Nep-FTP-server in het geheugen om tc met de hand tegen te testen.
 * Start: draai deze klasse vanuit je IDE (testclasspath).
 * Daarna in tc: server localhost, poort 2199, gebruiker tester, wachtwoord test.
 */
public final class TestFtpServer {
    private TestFtpServer() {}

    /** LIST dat de vlag -a accepteert, zoals echte servers doen; de nepserver kent die van zichzelf niet. */
    static final class ListWithFlags extends ListCommandHandler {
        private final AtomicInteger counter;

        ListWithFlags(AtomicInteger counter) {
            this.counter = counter;
        }

        @Override
        protected void handle(Command command, Session session) {
            counter.incrementAndGet();
            String[] params = command.getParameters();
            if (params.length > 0 && params[0].startsWith("-")) {
                int space = params[0].indexOf(' ');
                String rest = space < 0 ? "" : params[0].substring(space + 1).trim();
                command = new Command(command.getName(), rest.isEmpty() ? new String[0] : new String[] {rest});
            }
            super.handle(command, session);
        }
    }

    public static void main(String[] args) throws InterruptedException {
        FakeFtpServer server = new FakeFtpServer();
        server.setServerControlPort(2199);
        server.setSystemName("UNIX");
        server.addUserAccount(new UserAccount("tester", "test", "/home/tester"));
        FileSystem files = new UnixFakeFileSystem();
        files.add(new DirectoryEntry("/home/tester/website/css"));
        files.add(new DirectoryEntry("/home/tester/leeg"));
        files.add(new FileEntry("/home/tester/welkom.txt", "Welkom op de testserver.\n"));
        files.add(new FileEntry("/home/tester/website/index.html", "<html><body>hallo</body></html>\n"));
        files.add(new FileEntry("/home/tester/website/css/stijl.css", "body { color: black; }\n"));
        for (int i = 1; i <= 60; i++) files.add(new FileEntry("/home/tester/website/pagina-" + i + ".html", "pagina " + i));
        server.setFileSystem(files);
        server.setCommandHandler("LIST", new ListWithFlags(new AtomicInteger()));
        server.start();
        System.out.println("Test-FTP-server draait op localhost:2199");
        Thread.currentThread().join();
    }
}
