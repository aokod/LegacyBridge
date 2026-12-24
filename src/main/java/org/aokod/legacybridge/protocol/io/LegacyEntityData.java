package org.aokod.legacybridge.protocol.io;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolException;

public final class LegacyEntityData {

    public static final int END = 0x7F;

    private LegacyEntityData() {
    }

    public static int byteUtf(int index, ByteBuf in, int start, int absent) {
        int at = start;
        for (int key = in.getUnsignedByte(at); key != END; key = in.getUnsignedByte(at)) {
            if (key == index) { // type 0: a byte
                return in.getByte(at + 1);
            }
            at += entryLength(in, at, 1);
        }
        return absent;
    }

    public static int entryLength(ByteBuf in, int at) {
        return entryLength(in, at, 2);
    }

    private static int entryLength(ByteBuf in, int at, int charSize) {
        final int type = in.getUnsignedByte(at) >> 5;
        return 1 + switch (type) {
            case 0 -> 1;
            case 1 -> 2;
            case 2, 3 -> 4;
            case 4 -> 2 + Math.max(0, in.getShort(at + 1)) * charSize;
            case 5 -> 5;
            case 6 -> 12;
            default -> throw new LegacyProtocolException("Unknown entity data type " + type);
        };
    }

    public static boolean copyBelow(int end, ByteBuf in, int start, ByteBuf out) {
        return copyBelow(end, in, start, out, 2);
    }

    public static boolean copyBelowUtf(int end, ByteBuf in, int start, ByteBuf out) {
        return copyBelow(end, in, start, out, 1);
    }

    private static boolean copyBelow(int end, ByteBuf in, int start, ByteBuf out, int charSize) {
        boolean any = false;
        int at = start;
        for (int key = in.getUnsignedByte(at); key != END; key = in.getUnsignedByte(at)) {
            final int length = entryLength(in, at, charSize);
            if ((key & 0x1F) < end) {
                out.writeBytes(in, at, length);
                any = true;
            }
            at += length;
        }
        out.writeByte(END);
        return any;
    }

    public static void copyToUtf(ByteBuf in, int start, ByteBuf out) {
        int at = start;
        for (int key = in.getUnsignedByte(at); key != END; key = in.getUnsignedByte(at)) {
            final int length = entryLength(in, at);
            switch (key >> 5) {
                case 4 -> {
                    out.writeByte(key);
                    LegacyTypes.writeUtf(out, LegacyTypes.readString(in.slice(at + 1, length - 1), LegacyTypes.MAX_STRING));
                }
                case 5, 6 -> {
                }
                default -> out.writeBytes(in, at, length);
            }
            at += length;
        }
        out.writeByte(END);
    }
}
