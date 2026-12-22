package org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.io.ModernTypes;

final class Types1_6_4 {

    private static final int METADATA_STRING = 64;

    private Types1_6_4() {
    }

    static void copyItemToLegacy(Remapper1_6_4 remap, ByteBuf in, ByteBuf out) {
        final int id = in.readShort();
        if (id < 0) {
            out.writeShort(-1);
            return;
        }
        final byte count = in.readByte();
        final int damage = in.readShort();
        if (id == 0) {
            final int nbtLength = in.readShort();
            if (nbtLength > 0) {
                in.skipBytes(nbtLength);
            }
            out.writeShort(-1);
            return;
        }
        final int mapped = remap.item(id, damage);
        out.writeShort(mapped >>> 16);
        out.writeByte(count);
        out.writeShort(mapped & 0xFFFF);
        copyNbt(in, out);
    }

    static void copyItemToModern(ByteBuf in, ByteBuf out) {
        final int id = in.readShort();
        out.writeShort(id);
        if (id < 0) {
            return;
        }
        out.writeByte(in.readByte());
        out.writeShort(in.readShort());
        copyNbt(in, out);
    }

    private static void copyNbt(ByteBuf in, ByteBuf out) {
        final int length = in.readShort();
        out.writeShort(length);
        if (length > 0) {
            out.writeBytes(in, length);
        }
    }

    static void copyMetadataToLegacy(Remapper1_6_4 remap, ByteBuf in, ByteBuf out) {
        for (int guard = 0; guard < 256; guard++) {
            final int key = in.readUnsignedByte();
            out.writeByte(key);
            if (key == 0x7F) {
                return;
            }
            switch (key >> 5) {
                case 0 -> out.writeByte(in.readByte());
                case 1 -> out.writeShort(in.readShort());
                case 2 -> out.writeInt(in.readInt());
                case 3 -> out.writeFloat(in.readFloat());
                case 4 -> LegacyTypes.writeString(out, ModernTypes.readString(in, Short.MAX_VALUE), METADATA_STRING);
                case 5 -> copyItemToLegacy(remap, in, out);
                case 6 -> {
                    out.writeInt(in.readInt());
                    out.writeInt(in.readInt());
                    out.writeInt(in.readInt());
                }
                default -> throw new LegacyProtocolException("Unknown metadata type " + (key >> 5));
            }
        }
        throw new LegacyProtocolException("Metadata list too long");
    }
}
