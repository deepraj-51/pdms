package com.pdms.auth.dto;

import com.pdms.auth.service.InvitationTokenGenerator;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class SetupPasswordRequestTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final Validator validator = FACTORY.getValidator();
    private final String token = new InvitationTokenGenerator().generate();

    @AfterAll
    static void closeValidatorFactory() {
        FACTORY.close();
    }

    private void assertInvalid(String field, String value) {
        assertFalse(validator.validateValue(SetupPasswordRequest.class, field, value).isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "            "})
    void requiresBothFields(String value) {
        assertInvalid("token", value);
        assertInvalid("password", value);
    }

    @Test
    void checksCharacterMinimumAndBcryptByteLimit() {
        for (String value : new String[]{"a".repeat(12), "a".repeat(72), "é".repeat(36)}) {
            assertTrue(validator.validate(new SetupPasswordRequest(token, value)).isEmpty());
        }
        assertInvalid("password", "a".repeat(11));
        assertInvalid("password", "😀".repeat(11));
        assertInvalid("password", "a".repeat(73));
        assertInvalid("password", "é".repeat(37));
    }

    @Test
    void rejectsMalformedTokens() {
        assertInvalid("token", token.substring(1));
        assertInvalid("token", token + "=");
        assertInvalid("token", "+" + token.substring(1));
        assertInvalid("token", token.substring(0, 42) + "B");
    }

    @Test
    void acceptsEveryCanonicalFinalSymbol() {
        byte[] bytes = new byte[32];
        for (int i = 0; i < 16; i++) {
            bytes[31] = (byte) i;
            String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            assertTrue(validator.validateValue(SetupPasswordRequest.class, "token", encoded).isEmpty());
        }
    }

    @Test
    void redactsBothFields() {
        var request = new SetupPasswordRequest(token, "a".repeat(12));
        assertFalse(request.toString().contains(token));
        assertFalse(request.toString().contains(request.password()));
    }
}
