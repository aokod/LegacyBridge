package org.aokod.legacybridge.protocol.r1_6_2tor1_6_1;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolr1_6_2Tor1_6_1 implements LegacyStep {

    private static final int MODIFIER_BYTES = 16 + 8 + 1;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x2C -> entityProperties(packet, out);
            case 0x85 -> { // open sign editor
            }
            default -> out.add(packet);
        }
    }

    private static void entityProperties(ByteBuf in, LegacyPacketBuffer packets) {
        in.skipBytes(1);
        final ByteBuf out = packets.begin(0x2C);
        out.writeInt(in.readInt()); // entity id
        final int count = in.readInt();
        out.writeInt(count);
        for (int i = 0; i < count; i++) {
            final int keyLength = in.readShort(); // UTF-16 string: key
            out.writeShort(keyLength);
            out.writeBytes(in, Math.max(0, keyLength) * 2);
            out.writeDouble(in.readDouble()); // base value
            // The 1.6.1 client applies potion and sprint modifiers itself.
            in.skipBytes(Math.max(0, in.readShort()) * MODIFIER_BYTES);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet);
    }
}
