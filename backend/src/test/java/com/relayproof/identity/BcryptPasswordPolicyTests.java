package com.relayproof.identity;

import com.relayproof.identity.security.BcryptPasswordPolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BcryptPasswordPolicyTests {

    @Test
    void acceptsPasswordsAtTheBcryptByteLimit() {
        assertTrue(BcryptPasswordPolicy.supports("a".repeat(72)));
        assertTrue(BcryptPasswordPolicy.supports("€".repeat(24)));
    }

    @Test
    void rejectsPasswordsBeyondTheBcryptByteLimit() {
        assertFalse(BcryptPasswordPolicy.supports("a".repeat(73)));
        assertFalse(BcryptPasswordPolicy.supports("€".repeat(25)));
        assertFalse(BcryptPasswordPolicy.supports(null));
    }
}
