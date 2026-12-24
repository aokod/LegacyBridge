package org.aokod.legacybridge.protocol;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class Beta1_2Probe {

    enum Answer {
        NONE,
        PARTIAL,
        B1_2,
        B1_1_02
    }

    private static final int EQUIPMENT = 0x05;
    private static final int TRANSACTION = 0x6A;
    private static final int NO_ENTITY = -1;
    private static final int NO_ITEM = -1;

    private static final int MAX_OTHER_PACKETS = 5;

    private boolean sent;
    private boolean confirmed0;
    private int otherPackets;

    boolean isSent() {
        return sent;
    }

    void send(LegacyPacketBuffer out) {
        sent = true;
        out.begin(EQUIPMENT).writeInt(NO_ENTITY).writeShort(0).writeShort(NO_ITEM)
                .writeByte(TRANSACTION).writeByte(0).writeShort(0).writeByte(0);
        out.begin(TRANSACTION).writeByte(0).writeShort(1).writeByte(0); // window, number, accepted
    }

    Answer read(ByteBuf packet) {
        final int base = packet.readerIndex();
        if (packet.getUnsignedByte(base) != TRANSACTION) {
            return ++otherPackets < MAX_OTHER_PACKETS ? Answer.NONE : Answer.B1_2;
        }
        if (packet.getShort(base + 2) == 0) {
            confirmed0 = true;
            return Answer.PARTIAL;
        }
        return confirmed0 ? Answer.B1_1_02 : Answer.B1_2;
    }
}
