package org.aokod.legacybridge.protocol.r1_2_4_5tor1_2_1_3;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.text.LegacyText;

public final class Protocolr1_2_4_5Tor1_2_1_3 implements LegacyStep {

    private final boolean keepAbilities;

    public Protocolr1_2_4_5Tor1_2_1_3(boolean keepAbilities) {
        this.keepAbilities = keepAbilities;
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x03, 0xFF -> { // chat, disconnect: a string on white
                packet.skipBytes(1);
                copyText(packet, out.begin(id), 'f');
            }
            case 0x14 -> { // spawn player: int entity, string name, ...
                final ByteBuf o = out.begin(0x14);
                o.writeBytes(packet, base + 1, 4);
                packet.readerIndex(base + 5);
                copyText(packet, o, 'f');
                o.writeBytes(packet);
            }
            case 0x64 -> { // open window: byte window, byte type, string title, byte slots
                final ByteBuf o = out.begin(0x64);
                o.writeBytes(packet, base + 1, 2);
                packet.readerIndex(base + 3);
                copyText(packet, o, '8');
                o.writeBytes(packet, 1);
            }
            case 0x82 -> { // update sign: int x, short y, int z, 4 lines
                final ByteBuf o = out.begin(0x82);
                o.writeBytes(packet, base + 1, 10);
                packet.readerIndex(base + 11);
                for (int i = 0; i < 4; i++) {
                    copyText(packet, o, '0');
                }
            }
            case 0xC9 -> { // player list: string name, ...
                packet.skipBytes(1);
                final ByteBuf o = out.begin(0xC9);
                copyText(packet, o, 'f');
                o.writeBytes(packet);
            }
            case 0xCA -> { // player abilities: 1.2.4
                if (keepAbilities) {
                    out.add(packet);
                }
            }
            default -> out.add(packet);
        }
    }

    private static void copyText(ByteBuf in, ByteBuf out, char resetColor) {
        final String text = LegacyTypes.readString(in, LegacyTypes.MAX_STRING);
        LegacyTypes.writeString(out, LegacyText.colorsOnly(text, resetColor), LegacyTypes.MAX_STRING);
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet); // 1.2.3's packets are 1.2.5's
    }
}
