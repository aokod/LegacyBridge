package org.aokod.legacybridge.protocol.a1_2_3_5_1_2_6toa1_2_3_1_2_3_4;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class StartPosition implements LegacyStep {

    static final double X = 8.5 + 0.0117;
    static final double Z = 8.5 + 0.0071;
    static final double FEET = 65;
    private static final double EYES = FEET + 1.62F;

    private static final double ROUNDING = 1.0E-6;

    private int unanswered;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet);
        final int id = packet.getUnsignedByte(packet.readerIndex());
        if (id == 0x01 || id == 0x09) { // login, respawn
            unanswered++;
            out.begin(0x0D).writeDouble(X).writeDouble(EYES).writeDouble(FEET).writeDouble(Z).writeFloat(0).writeFloat(0).writeBoolean(false);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        if (unanswered > 0 && packet.getUnsignedByte(base) == 0x0D && Math.abs(packet.getDouble(base + 1) - X) < ROUNDING
                && Math.abs(packet.getDouble(base + 25) - Z) < ROUNDING) {
            unanswered--;
            return;
        }
        out.add(packet);
    }
}
