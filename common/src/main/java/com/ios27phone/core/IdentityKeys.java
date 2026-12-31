package com.ios27phone.core;

import java.math.BigInteger;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

public final class IdentityKeys {
    private IdentityKeys() {}

    public static boolean initialize(PhoneIdentity identity) throws GeneralSecurityException {
        if (identity.publicKey != null && identity.privateKey != null) {
            KeyPair keys = load(identity);
            String number = number(keys.getPublic().getEncoded());
            boolean changed = !number.equals(identity.phoneNumber10);
            identity.phoneNumber10 = number;
            return changed;
        }
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        identity.publicKey = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        identity.privateKey = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        identity.phoneNumber10 = number(pair.getPublic().getEncoded());
        identity.publicKeyFingerprint = identity.phoneNumber10;
        identity.setupComplete = false;
        return true;
    }

    public static String number(byte[] publicKey) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(publicKey);
        return String.format(java.util.Locale.ROOT, "%010d", new BigInteger(1, digest).mod(BigInteger.TEN.pow(10)).longValue());
    }

    public static KeyPair load(PhoneIdentity identity) throws GeneralSecurityException {
        KeyFactory factory = KeyFactory.getInstance("Ed25519");
        return new KeyPair(factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(identity.publicKey))),
                factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(identity.privateKey))));
    }
}
