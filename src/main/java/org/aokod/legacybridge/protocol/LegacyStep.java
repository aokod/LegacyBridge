package org.aokod.legacybridge.protocol;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public interface LegacyStep {

    void clientbound(ByteBuf packet, LegacyPacketBuffer out);

    void serverbound(ByteBuf packet, LegacyPacketBuffer out);

    default void answer(LegacyPacketBuffer out) {
    }

    default void idle(LegacyPacketBuffer out) {
    }

    default void release() {
    }
}
