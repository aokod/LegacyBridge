package org.aokod.legacybridge.protocol.crypto;

import java.security.KeyPair;
import java.security.PrivateKey;

public final class ServerKeys {

    private final PrivateKey privateKey;
    private final byte[] encodedPublicKey;

    public ServerKeys(KeyPair keyPair) {
        this.privateKey = keyPair.getPrivate();
        this.encodedPublicKey = keyPair.getPublic().getEncoded();
    }

    public static ServerKeys generate() {
        return new ServerKeys(LegacyCrypto.generateServerKeyPair());
    }

    public PrivateKey privateKey() {
        return privateKey;
    }

    public byte[] encodedPublicKey() {
        return encodedPublicKey.clone();
    }
}
