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

    public static void writeUtf(ByteBuf buf, String value) {
        final int start = buf.writerIndex();
        buf.writeShort(0);
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (c != 0 && c < 0x80) {
                buf.writeByte(c);
            } else if (c < 0x800) {
                buf.writeByte(0xC0 | c >> 6);
                buf.writeByte(0x80 | c & 0x3F);
            } else {
                buf.writeByte(0xE0 | c >> 12);
                buf.writeByte(0x80 | c >> 6 & 0x3F);
                buf.writeByte(0x80 | c & 0x3F);
            }
        }
        buf.setShort(start, buf.writerIndex() - start - 2);
    }

    public static String readUtf(ByteBuf buf) {
        final int length = buf.readUnsignedShort();
        if (buf.readableBytes() < length) {
            throw new LegacyProtocolException("String length " + length + " exceeds the packet");
        }
        final int end = buf.readerIndex() + length;
        final StringBuilder s = new StringBuilder(length);
        while (buf.readerIndex() < end) {
            final int b = buf.readUnsignedByte();
            if (b < 0x80) {
                s.append((char) b);
            } else if (b >> 5 == 0b110) {
                s.append((char) ((b & 0x1F) << 6 | continuation(buf, end)));
            } else if (b >> 4 == 0b1110) {
                s.append((char) ((b & 0x0F) << 12 | continuation(buf, end) << 6 | continuation(buf, end)));
            } else {
                throw new LegacyProtocolException("Malformed UTF-8 string");
            }
        }
        return s.toString();
    }

    private static int continuation(ByteBuf buf, int end) {
        final int b = buf.readerIndex() < end ? buf.readUnsignedByte() : 0;
        if (b >> 6 != 0b10) {
            throw new LegacyProtocolException("Malformed UTF-8 string");
        }
        return b & 0x3F;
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
