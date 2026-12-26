package com.pdms;

import com.pdms.auth.security.PasswordConfig;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PasswordHashGeneratorTest {
    @Test
    void encodedPasswordIsSaltedAndOnlyMatchesTheOriginal() {
        var encoder = new PasswordConfig().passwordEncoder();
        String password = UUID.randomUUID().toString();
        String hash = encoder.encode(password);
        assertTrue(encoder.matches(password, hash));
        assertFalse(encoder.matches(UUID.randomUUID().toString(), hash));
        assertNotEquals(hash, encoder.encode(password));
    }
}
