package org.aokod.legacybridge.protocol.a1_2_3_5_1_2_6toa1_2_3_1_2_3_4;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocola1_2_3_5_1_2_6Toa1_2_3_1_2_3_4 implements LegacyStep {

    private static final int VELOCITY_SCALE = 4;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x1C -> { // entity velocity: int entity, 3 shorts
                final ByteBuf o = out.begin(0x1C).writeInt(packet.getInt(base + 1));
                for (int i = 0; i < 3; i++) {
                    final int velocity = packet.getShort(base + 5 + i * 2) * VELOCITY_SCALE;
                    o.writeShort(Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, velocity)));
                }
            }
            case 0x3C -> { // explosion: Alpha 1.2.3_05
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet);
    }
}
