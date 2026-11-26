package com.smartlibrary.app.demo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Băm PIN/PUK trong kho demo để không giữ bản rõ trong bộ nhớ trạng thái. */
public final class Hashing {
    private static final String SALT = "smartlib-demo";

    private Hashing() {}

    public static String hash(String cardId, String secret) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((SALT + ":" + cardId + ":" + secret).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean matches(String cardId, String secret, String hash) {
        return hash != null && secret != null && hash.equals(hash(cardId, secret));
    }
}
