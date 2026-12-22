package org.aokod.legacybridge.protocol.io;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import java.nio.charset.StandardCharsets;
import org.aokod.legacybridge.protocol.LegacyProtocolException;

public final class ModernTypes {

    private ModernTypes() {
    }

    public static int readVarInt(ByteBuf buf) {
        int value = 0;
        int shift = 0;
        byte b;
        do {
            if (shift >= 35) {
                throw new LegacyProtocolException("VarInt too big");
            }
            b = buf.readByte();
            value |= (b & 0x7F) << shift;
            shift += 7;
        } while ((b & 0x80) != 0);
        return value;
    }

    public static void writeVarInt(ByteBuf buf, int value) {
        while ((value & ~0x7F) != 0) {
            buf.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        buf.writeByte(value);
    }

    public static int varIntSize(int value) {
        int size = 1;
        while ((value & ~0x7F) != 0) {
            size++;
            value >>>= 7;
        }
        return size;
    }

    public static String readString(ByteBuf buf, int maxChars) {
        final int bytes = readVarInt(buf);
        if (bytes < 0 || bytes > maxChars * 4) {
            throw new LegacyProtocolException("String of " + bytes + " bytes exceeds " + maxChars + " chars");
        }
        if (bytes > buf.readableBytes()) {
            throw new LegacyProtocolException("String of " + bytes + " bytes exceeds the packet");
        }
        final String value = buf.toString(buf.readerIndex(), bytes, StandardCharsets.UTF_8);
        buf.skipBytes(bytes);
        if (value.length() > maxChars) {
            throw new LegacyProtocolException("String of " + value.length() + " chars exceeds " + maxChars);
        }
        return value;
    }

    public static void writeString(ByteBuf buf, String value) {
        writeVarInt(buf, ByteBufUtil.utf8Bytes(value));
        ByteBufUtil.writeUtf8(buf, value);
    }
}
