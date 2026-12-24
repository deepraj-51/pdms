package com.pdms.auth.service;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class InvitationTokenGeneratorTest {

    private final InvitationTokenGenerator generator = new InvitationTokenGenerator();

    @Test
    void generatesFreshUrlSafeTokensWithoutPadding() {
        String token = generator.generate();
        assertTrue(token.matches("[A-Za-z0-9_-]{43}"));
        assertEquals(32, Base64.getUrlDecoder().decode(token).length);
        assertFalse(token.equals(generator.generate()));
    }

    @Test
    void matchesKnownSha256DigestOfText() {
        byte[] expected = HexFormat.of().parseHex(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertArrayEquals(expected, generator.hash("abc"));
    }

    @Test
    void reproducesDigestOnlyForUnchangedToken() {
        String token = generator.generate();
        byte[] digest = generator.hash(token);
        assertEquals(32, digest.length);
        assertArrayEquals(digest, generator.hash(token));
        assertFalse(Arrays.equals(digest, generator.hash(token + " ")));
    }
}
