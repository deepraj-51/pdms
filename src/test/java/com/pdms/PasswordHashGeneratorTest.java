package com.pdms;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class PasswordHashGeneratorTest {

    @Test
    void generateHash() {
        BCryptPasswordEncoder encoder =
                new BCryptPasswordEncoder(12);

        String hash = encoder.encode("Student@12345");

        System.out.println("BCrypt Hash: " + hash);
    }
}