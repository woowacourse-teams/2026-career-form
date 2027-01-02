package com.careerform.formanalysis.generic.field.domain.signature;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 재료 글자를 SHA-256으로 줄인다. 재료는 버리고 해시만 남긴다. */
final class SignatureHash {

    private static final String ALGORITHM = "SHA-256";
    private static final String SEPARATOR = "\u0002";

    private SignatureHash() {
    }

    static String hex(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance(ALGORITHM);
            byte[] material = String.join(SEPARATOR, parts).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(digest.digest(material));
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", exception);
        }
    }
}
