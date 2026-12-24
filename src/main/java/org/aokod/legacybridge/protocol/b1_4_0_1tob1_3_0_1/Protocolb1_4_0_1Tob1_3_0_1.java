package org.aokod.legacybridge.protocol.b1_4_0_1tob1_3_0_1;

import io.netty.buffer.ByteBuf;
import java.util.HashSet;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyEntityData;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolb1_4_0_1Tob1_3_0_1 implements LegacyStep {

    private static final int PIG = 90;
    private static final int WOLF = 95;
    private static final int OWN_DATA = 16;
    private static final int SPAWN_MOB_DATA = 1 + 19;

    private final Set<Integer> wolves = new HashSet<>();

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x01 -> { // login: a new world
                wolves.clear();
                out.add(packet);
            }
            case 0x18 -> { // spawn mob: int entity, byte type, ...
                final int entity = packet.getInt(base + 1);
                if (packet.getUnsignedByte(base + 5) != WOLF) {
                    wolves.remove(entity);
                    out.add(packet);
                    return;
                }
                wolves.add(entity);
                final ByteBuf o = out.begin(0x18);
                o.writeInt(entity).writeByte(PIG).writeBytes(packet, base + 6, SPAWN_MOB_DATA - 6);
                LegacyEntityData.copyBelowUtf(OWN_DATA, packet, base + SPAWN_MOB_DATA, o);
            }
            case 0x1D -> { // destroy entity: int entity
                wolves.remove(packet.getInt(base + 1));
                out.add(packet);
            }
            case 0x28 -> { // entity metadata: int entity, entity data
                if (!wolves.contains(packet.getInt(base + 1))) {
                    out.add(packet);
                    return;
                }
                final int mark = out.buf().writerIndex();
                final ByteBuf o = out.begin(0x28).writeBytes(packet, base + 1, 4);
                if (!LegacyEntityData.copyBelowUtf(OWN_DATA, packet, base + 5, o)) {
                    out.truncate(mark);
                }
            }
            case 0x46 -> { // game state: Beta 1.4
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet); // Beta 1.3's packets are Beta 1.4's
    }
}
