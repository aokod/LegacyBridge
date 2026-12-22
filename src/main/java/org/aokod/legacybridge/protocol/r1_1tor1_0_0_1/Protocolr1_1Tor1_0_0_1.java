package org.aokod.legacybridge.protocol.r1_1tor1_0_0_1;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolr1_1Tor1_0_0_1 implements LegacyStep {

    private static final int RESPAWN = 13;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x01 -> { // login: int entity, string username, long seed, string level type, 8 bytes
                packet.skipBytes(1);
                final ByteBuf o = out.begin(0x01);
                o.writeInt(packet.readInt());
                LegacyTypes.writeString(o, LegacyTypes.readString(packet, 16), 16);
                o.writeLong(packet.readLong());
                LegacyTypes.readString(packet, 16);
                o.writeBytes(packet);
            }
            case 0x09 -> out.begin(0x09).writeBytes(packet, base + 1, RESPAWN);
            case 0xFA -> { // plugin message: 1.1
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        switch (packet.getUnsignedByte(packet.readerIndex())) {
            case 0x09 -> {
                out.add(packet);
                LegacyTypes.writeString(out.buf(), "default", 16);
            }
            case 0x1B -> { // position: nothing ever read it, and later versions steer vehicles with this id
            }
            default -> out.add(packet);
        }
    }
}
