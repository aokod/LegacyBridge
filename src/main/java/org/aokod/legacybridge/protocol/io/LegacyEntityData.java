package org.aokod.legacybridge.protocol.io;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolException;

public final class LegacyEntityData {

    public static final int END = 0x7F;

    private LegacyEntityData() {
    }

    public static int entryLength(ByteBuf in, int at) {
        final int type = in.getUnsignedByte(at) >> 5;
        return 1 + switch (type) {
            case 0 -> 1;
            case 1 -> 2;
            case 2, 3 -> 4;
            case 4 -> 2 + Math.max(0, in.getShort(at + 1)) * 2;
            case 5 -> 5;
            case 6 -> 12;
            default -> throw new LegacyProtocolException("Unknown entity data type " + type);
        };
    }

    public static boolean copyBelow(int end, ByteBuf in, int start, ByteBuf out) {
        boolean any = false;
        int at = start;
        for (int key = in.getUnsignedByte(at); key != END; key = in.getUnsignedByte(at)) {
            final int length = entryLength(in, at);
            if ((key & 0x1F) < end) {
                out.writeBytes(in, at, length);
                any = true;
            }
            at += length;
        }
        out.writeByte(END);
        return any;
    }
}
