package com.careerform.quality.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 품질 식별에 쓰는 SHA-256 해시. */
public final class QualityDigest {

    private QualityDigest() {
    }

    public static String of(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("품질 식별 해시를 생성할 수 없습니다", exception);
        }
    }
}
