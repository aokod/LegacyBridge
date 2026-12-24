package org.aokod.legacybridge.protocol.b1_7_0_3tob1_6_0_6;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolb1_7_0_3Tob1_6_0_6 implements LegacyStep {

    static final double OFFSET_X = 0.0117;
    static final double OFFSET_Z = 0.0071;

    private static final double ROUNDING = 1.0E-6;

    private double x = Double.NaN;
    private double z = Double.NaN;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        if (packet.getUnsignedByte(base) != 0x0D) {
            out.add(packet);
            return;
        }
        // position and look: double x, y, stance, z, float yaw, pitch, bool on ground
        x = packet.getDouble(base + 1);
        z = packet.getDouble(base + 25);
        position(packet, isRound(x) ? x + OFFSET_X : x, isRound(z) ? z + OFFSET_Z : z, out);
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (id != 0x0B && id != 0x0D) {
            out.add(packet);
            return;
        }
        // position (and look): double x, y, stance, z, ...
        final double clientX = packet.getDouble(base + 1);
        final double clientZ = packet.getDouble(base + 25);
        position(packet, isRound(x) && isAt(clientX, x + OFFSET_X) ? x : clientX,
                isRound(z) && isAt(clientZ, z + OFFSET_Z) ? z : clientZ, out);
    }

    private static void position(ByteBuf in, double x, double z, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final ByteBuf o = out.begin(in.getUnsignedByte(base));
        o.writeDouble(x);
        o.writeBytes(in, base + 9, 16);
        o.writeDouble(z);
        o.writeBytes(in, base + 33, in.writerIndex() - base - 33);
    }

    private static boolean isRound(double coordinate) {
        return coordinate * 16 == Math.rint(coordinate * 16);
    }

    private static boolean isAt(double coordinate, double expected) {
        return Math.abs(coordinate - expected) < ROUNDING;
    }
}
