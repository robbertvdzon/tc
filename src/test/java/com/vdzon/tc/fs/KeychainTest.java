package com.vdzon.tc.fs;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Gebruikt een eigen dienstnaam en een willekeurig account, en ruimt na afloop op. */
class KeychainTest {
    private static final String SERVICE = "tc-ftp-unittest";
    private final String account = "ftp://test-" + UUID.randomUUID() + "@localhost:2199";

    @AfterEach
    void cleanUp() {
        Keychain.delete(SERVICE, account);
    }

    @Test
    void savesLoadsOverwritesAndDeletes() throws IOException {
        assumeTrue(Keychain.available());
        assertNull(Keychain.load(SERVICE, account));

        Keychain.save(SERVICE, account, "eerste".toCharArray());
        assertArrayEquals("eerste".toCharArray(), Keychain.load(SERVICE, account));

        Keychain.save(SERVICE, account, "tweede".toCharArray());
        assertArrayEquals("tweede".toCharArray(), Keychain.load(SERVICE, account));

        Keychain.delete(SERVICE, account);
        assertNull(Keychain.load(SERVICE, account));
    }

    @Test
    void keepsDifficultCharactersIntact() throws IOException {
        assumeTrue(Keychain.available());
        for (String password : new String[] {"met spatie \"quote\" \\ $x 'enkel' -w", "geheim-é-ß-日本", " begint met spatie"}) {
            Keychain.save(SERVICE, account, password.toCharArray());
            assertArrayEquals(password.toCharArray(), Keychain.load(SERVICE, account), password);
        }
    }
}
