package com.relayproof.identity.security;

import java.nio.charset.StandardCharsets;

public final class BcryptPasswordPolicy {

    public static final int MAX_UTF8_BYTES = 72;

    private BcryptPasswordPolicy() {
    }

    public static boolean supports(String password) {
        return password != null
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_UTF8_BYTES;
    }
}
