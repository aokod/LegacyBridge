package org.aokod.legacybridge.protocol.b1_5_0_2tob1_4_0_1;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyEntityData;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolb1_5_0_2Tob1_4_0_1 implements LegacyStep {

    private static final int NO_BED = 0;
    private static final int SPAWN_MOB_DATA = 1 + 19;
    private static final int ENTITY_METADATA_DATA = 1 + 4;
    private static final int SIGN_LINES = 4;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x01 -> { // login: int entity, string username, [string password], long seed, byte dimension
                final ByteBuf o = begin(id, packet, 4, out);
                toUtf(packet, o);
                LegacyTypes.writeUtf(o, "");
                o.writeBytes(packet);
            }
            case 0x03, 0xFF -> toUtf(packet, begin(id, packet, 0, out)); // chat, kick
            case 0x14, 0x19 -> { // spawn player, spawn painting: int entity, string name or title, ...
                final ByteBuf o = begin(id, packet, 4, out);
                toUtf(packet, o);
                o.writeBytes(packet);
            }
            case 0x18 -> withEntityData(packet, SPAWN_MOB_DATA, out);
            case 0x28 -> withEntityData(packet, ENTITY_METADATA_DATA, out);
            case 0x46 -> { // game state: byte reason
                if (packet.getByte(base + 1) == NO_BED) {
                    out.add(packet);
                }
            }
            case 0x47, 0xC8 -> { // lightning, statistic: Beta 1.5
            }
            case 0x82 -> { // sign: int x, short y, int z, 4 strings
                final ByteBuf o = begin(id, packet, 10, out);
                for (int i = 0; i < SIGN_LINES; i++) {
                    toUtf(packet, o);
                }
            }
            default -> out.add(packet);
        }
    }

    private static void withEntityData(ByteBuf in, int dataStart, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final ByteBuf o = begin(in.getUnsignedByte(base), in, dataStart - 1, out);
        LegacyEntityData.copyToUtf(in, base + dataStart, o);
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x03, 0xFF -> fromUtf(packet, begin(id, packet, 0, out)); // chat, quit
            case 0x66 -> { // click window: byte window, short slot, byte button, short action, [bool shift], item
                final ByteBuf o = begin(id, packet, 6, out);
                o.writeByte(0);
                o.writeBytes(packet);
            }
            case 0x82 -> { // sign: int x, short y, int z, 4 strings
                final ByteBuf o = begin(id, packet, 10, out);
                for (int i = 0; i < SIGN_LINES; i++) {
                    fromUtf(packet, o);
                }
            }
            default -> out.add(packet);
        }
    }

    private static ByteBuf begin(int id, ByteBuf in, int length, LegacyPacketBuffer out) {
        in.skipBytes(1);
        return out.begin(id).writeBytes(in, length);
    }

    private static void toUtf(ByteBuf in, ByteBuf out) {
        LegacyTypes.writeUtf(out, LegacyTypes.readString(in, LegacyTypes.MAX_STRING));
    }

    private static void fromUtf(ByteBuf in, ByteBuf out) {
        LegacyTypes.writeString(out, LegacyTypes.readUtf(in), LegacyTypes.MAX_STRING);
    }
}
