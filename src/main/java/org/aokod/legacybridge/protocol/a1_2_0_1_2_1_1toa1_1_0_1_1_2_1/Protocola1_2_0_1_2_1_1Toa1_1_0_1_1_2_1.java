package org.aokod.legacybridge.protocol.a1_2_0_1_2_1_1toa1_1_0_1_1_2_1;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocola1_2_0_1_2_1_1Toa1_1_0_1_1_2_1 implements LegacyStep {

    private static final int SEED_AND_DIMENSION = Long.BYTES + 1;

    private static final int MAIN_PART = -1;
    private static final int MAIN_PART_SIZE = 36;
    private static final int EMPTY = -1;

    private static final int ZOMBIE = 54;
    private static final int SLIME = 55;
    private static final int GHAST = 56;
    private static final int ZOMBIE_PIGMAN = 57;

    private final boolean allMobs;

    /** @param allMobs whether a later step shows any mob, so that none has to be replaced */
    public Protocola1_2_0_1_2_1_1Toa1_1_0_1_1_2_1(boolean allMobs) {
        this.allMobs = allMobs;
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int start = out.buf().writerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x01 -> {
                out.add(packet.slice(base, packet.readableBytes() - SEED_AND_DIMENSION));
                final ByteBuf o = out.begin(0x05).writeInt(MAIN_PART).writeShort(MAIN_PART_SIZE);
                for (int i = 0; i < MAIN_PART_SIZE; i++) {
                    o.writeShort(EMPTY);
                }
            }
            case 0x05 -> {
                final int slots = packet.getInt(base + 1) == MAIN_PART ? MAIN_PART_SIZE : Integer.MAX_VALUE;
                int end = base + 7;
                for (int i = 0; i < Math.min(slots, packet.getShort(base + 5)); i++) {
                    end += packet.getShort(end) < 0 ? 2 : 5;
                }
                out.add(packet.slice(base, end - base));
                if (packet.getShort(base + 5) > slots) {
                    out.buf().setShort(start + 5, slots);
                }
            }
            case 0x18 -> { // spawn mob: int entity, byte type, ...
                out.add(packet);
                switch (allMobs ? 0 : packet.getUnsignedByte(base + 5)) {
                    case GHAST -> out.buf().setByte(start + 5, SLIME);
                    case ZOMBIE_PIGMAN -> out.buf().setByte(start + 5, ZOMBIE);
                    default -> {
                    }
                }
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet);
    }
}
