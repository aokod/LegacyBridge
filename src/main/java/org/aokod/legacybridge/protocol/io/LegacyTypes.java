package org.aokod.legacybridge.protocol.io;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolException;

public final class LegacyTypes {

    /** Largest string or byte array any legacy field can carry. */
    public static final int MAX_STRING = Short.MAX_VALUE;

    private LegacyTypes() {
    }

    public static String readString(ByteBuf buf, int maxLength) {
        final int length = buf.readShort();
        if (length < 0) {
            throw new LegacyProtocolException("Negative string length " + length);
        }
        if (length > maxLength) {
            throw new LegacyProtocolException("String length " + length + " exceeds " + maxLength);
        }
        if (buf.readableBytes() < length * 2) {
            throw new LegacyProtocolException("String length " + length + " exceeds the packet");
        }
        final char[] chars = new char[length];
        for (int i = 0; i < length; i++) {
            chars[i] = buf.readChar();
        }
        return new String(chars);
    }

    public static void writeString(ByteBuf buf, String value, int maxLength) {
        final String s = truncate(value, maxLength);
        buf.writeShort(s.length());
        for (int i = 0; i < s.length(); i++) {
            buf.writeChar(s.charAt(i));
        }
    }

    public static String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        int end = maxLength;
        if (end > 0 && Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    public static byte[] readByteArray(ByteBuf buf, int maxLength) {
        final int length = buf.readShort();
        if (length < 0 || length > maxLength) {
            throw new LegacyProtocolException("Byte array length " + length + " out of range");
        }
        final byte[] data = new byte[length];
        buf.readBytes(data);
        return data;
    }

    public static void writeByteArray(ByteBuf buf, byte[] data) {
        buf.writeShort(data.length);
        buf.writeBytes(data);
    }
}
