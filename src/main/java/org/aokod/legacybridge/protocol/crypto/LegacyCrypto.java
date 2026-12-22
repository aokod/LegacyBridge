package org.aokod.legacybridge.protocol.crypto;

import io.netty.buffer.ByteBuf;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.aokod.legacybridge.protocol.LegacyProtocolException;

public final class LegacyCrypto {

    public static final int SHARED_SECRET_LENGTH = 16;
    public static final int VERIFY_TOKEN_LENGTH = 4;

    private static final SecureRandom RANDOM = new SecureRandom();

    private LegacyCrypto() {
    }

    public static KeyPair generateServerKeyPair() {
        try {
            final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(1024);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("RSA is unavailable", e);
        }
    }

    public static byte[] newVerifyToken() {
        final byte[] token = new byte[VERIFY_TOKEN_LENGTH];
        RANDOM.nextBytes(token);
        return token;
    }

    public static byte[] rsaDecrypt(PrivateKey key, byte[] data) {
        try {
            final Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cipher.init(Cipher.DECRYPT_MODE, key);
            return cipher.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new LegacyProtocolException("Could not decrypt the client's key response", e);
        }
    }

    public static Cipher aesCfb8(int mode, byte[] sharedSecret) {
        try {
            final Cipher cipher = Cipher.getInstance("AES/CFB8/NoPadding");
            cipher.init(mode, new SecretKeySpec(sharedSecret, "AES"), new IvParameterSpec(sharedSecret));
            return cipher;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES/CFB8 is unavailable", e);
        }
    }

    public static void processInPlace(Cipher cipher, ByteBuf buf, int index, int length) {
        if (length <= 0) {
            return;
        }
        try {
            if (buf.hasArray()) {
                final byte[] array = buf.array();
                final int offset = buf.arrayOffset() + index;
                cipher.update(array, offset, length, array, offset);
            } else {
                final byte[] tmp = new byte[length];
                buf.getBytes(index, tmp);
                cipher.update(tmp, 0, length, tmp, 0);
                buf.setBytes(index, tmp);
            }
        } catch (ShortBufferException e) {
            throw new IllegalStateException("CFB8 produced a different length", e);
        }
    }

    public static void processInPlace(Cipher cipher, ByteBuf buf) {
        processInPlace(cipher, buf, buf.readerIndex(), buf.readableBytes());
    }
}
