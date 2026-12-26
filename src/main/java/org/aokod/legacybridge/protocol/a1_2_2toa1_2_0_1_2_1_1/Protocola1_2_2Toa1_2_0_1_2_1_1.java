package org.aokod.legacybridge.protocol.a1_2_2toa1_2_0_1_2_1_1;

import io.netty.buffer.ByteBuf;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.Stack;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.WatchedBlocks;

public final class Protocola1_2_2Toa1_2_0_1_2_1_1 implements LegacyStep {

    private static final int SWING = 1;

    private static final int PIG = 90;
    private static final int SHEEP = 91;
    private static final int COW = 92;
    private static final int CHICKEN = 93;
    private static final int CHICKEN_A1_2_1 = 91;

    private static final int NO_BLOCK = 255;
    private static final Set<Integer> USED_IN_AIR = Set.of(261, 282, 325, 326, 327, 335, 346);

    private final boolean allMobs;
    private final WatchedBlocks[] reacting;
    private boolean tells;
    private int used;

    public Protocola1_2_2Toa1_2_0_1_2_1_1(boolean allMobs, WatchedBlocks... reacting) {
        this.allMobs = allMobs;
        this.reacting = reacting;
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x12 -> { // animation: int entity, byte animation
                if (packet.getByte(base + 5) == SWING) {
                    out.add(packet);
                }
            }
            case 0x18 -> { // spawn mob: int entity, byte type, ...
                final int start = out.buf().writerIndex();
                out.add(packet);
                switch (allMobs ? 0 : packet.getUnsignedByte(base + 5)) {
                    case SHEEP, COW -> out.buf().setByte(start + 5, PIG);
                    case CHICKEN -> out.buf().setByte(start + 5, CHICKEN_A1_2_1);
                    default -> {
                    }
                }
            }
            case 0x1C, 0x27 -> { // entity velocity, attach entity
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final boolean placement = packet.getUnsignedByte(base) == 0x0F; // short item, int x, byte y, int z, byte direction
        tells |= placement && packet.getUnsignedByte(base + 12) == NO_BLOCK;
        if (used != 0 && !tells) {
            out.begin(0x0F).writeShort(used).writeInt(-1).writeByte(-1).writeInt(-1).writeByte(NO_BLOCK);
        }
        final int item = placement && !reacts(packet.getInt(base + 3), packet.getUnsignedByte(base + 7), packet.getInt(base + 8))
                ? packet.getShort(base + 1) : 0;
        used = Stack.isEatenOrThrown(item) || USED_IN_AIR.contains(item) ? item : 0;
        out.add(packet);
    }

    private boolean reacts(int x, int y, int z) {
        for (WatchedBlocks blocks : reacting) {
            if (blocks.at(x, y, z) != 0) {
                return true;
            }
        }
        return false;
    }
}
