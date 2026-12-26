package org.aokod.legacybridge.protocol.a1_0_17_1_0_17_4toa1_0_16_2;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocola1_0_17_1_0_17_4Toa1_0_16_2 implements LegacyStep {

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x04 -> { // time
            }
            case 0x18 -> { // spawn mob: int entity, byte type, int x, int y, int z, byte yaw, byte pitch
                final ByteBuf o = out.begin(0x14).writeInt(packet.getInt(base + 1));
                LegacyTypes.writeUtf(o, name(packet.getUnsignedByte(base + 5)));
                o.writeBytes(packet, base + 6, 3 * Integer.BYTES + 2).writeShort(0); // and what it holds
            }
            default -> out.add(packet);
        }
    }

    private static String name(int mob) {
        return switch (mob) {
            case 50 -> "Creeper";
            case 51 -> "Skeleton";
            case 52 -> "Spider";
            case 53 -> "Giant";
            case 54 -> "Zombie";
            case 55 -> "Slime";
            case 56 -> "Ghast";
            case 57 -> "Pigman";
            case 90 -> "Pig";
            case 91 -> "Sheep";
            case 92 -> "Cow";
            case 93 -> "Chicken";
            default -> "Mob";
        };
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet);
    }
}
