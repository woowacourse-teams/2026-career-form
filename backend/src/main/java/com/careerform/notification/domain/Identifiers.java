package com.careerform.notification.domain;

import java.security.SecureRandom;
import java.util.HexFormat;

public final class Identifiers {
    private static final SecureRandom RANDOM = new SecureRandom();

    private Identifiers() { }

    public static String random() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
