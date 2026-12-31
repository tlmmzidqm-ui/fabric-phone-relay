package com.ios27phone.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

public final class PhoneIdentity {
    public boolean setupComplete;
    public String phoneNumber10;
    public String displayName;
    public String micDevice;
    public String speakerDevice;
    public String relayUrl;
    public String publicKeyFingerprint;
    public String publicKey;
    public String privateKey;

    public static String generatePermanentNumber(String seed) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest((seed + ":" + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
            long num = 0;
            for (int i = 0; i < 6; i++) {
                num = (num << 8) | (hash[i] & 0xFFL);
            }
            long tenDigit = 2000000000L + (Math.abs(num) % 7999999999L);
            return String.format("%010d", tenDigit);
        } catch (Exception e) {
            return "5550192834";
        }
    }
}
