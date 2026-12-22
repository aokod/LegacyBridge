package org.aokod.legacybridge.protocol;

public class LegacyProtocolException extends RuntimeException {

    public LegacyProtocolException(String message) {
        super(message);
    }

    public LegacyProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
