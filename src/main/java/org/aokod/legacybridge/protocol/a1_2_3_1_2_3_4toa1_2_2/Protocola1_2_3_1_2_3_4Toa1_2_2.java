package org.aokod.legacybridge.protocol.a1_2_3_1_2_3_4toa1_2_2;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocola1_2_3_1_2_3_4Toa1_2_2 implements LegacyStep {

    private static final int[] INVENTORY = {37, 4, 4};
    private static final int EMPTY = -1;

    private static final int SWING = 1;
    private static final int BURNING = 102;
    private static final int NOT_BURNING = 103;
    private static final int BURNING_A1_2_2 = 2;
    private static final int NOT_BURNING_A1_2_2 = 3;

    private int player;
    private boolean dead;
    private boolean swung;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x01 -> { // login: int player, ...; the client gets only one
                player = packet.getInt(base + 1);
                out.add(packet);
            }
            case 0x08 -> dead = packet.getByte(base + 1) <= 0; // health: byte
            case 0x09 -> { // respawn
                for (int i = 0; i < INVENTORY.length; i++) {
                    final ByteBuf o = out.begin(0x05).writeInt(-1 - i).writeShort(INVENTORY[i]);
                    for (int slot = 0; slot < INVENTORY[i]; slot++) {
                        o.writeShort(EMPTY);
                    }
                }
                out.begin(0x12).writeInt(player).writeByte(NOT_BURNING_A1_2_2);
            }
            case 0x12 -> { // animation: int entity, byte animation
                final int animation = switch (packet.getByte(base + 5)) {
                    case SWING -> SWING;
                    case BURNING -> BURNING_A1_2_2;
                    case NOT_BURNING -> NOT_BURNING_A1_2_2;
                    default -> 0;
                };
                if (animation != 0) {
                    out.begin(0x12).writeInt(packet.getInt(base + 1)).writeByte(animation);
                }
            }
            case 0x26 -> { // entity status
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        if (dead) {
            dead = false;
            out.begin(0x09);
        }
        final int id = packet.getUnsignedByte(packet.readerIndex());
        out.add(packet);
        if (id == 0x07) { // use entity: int player, int entity; from Alpha 1.2.3 on also: bool left click
            out.buf().writeBoolean(swung);
        }
        if (id != 0x10) { // held item: between a swing and what it hits
            swung = id == 0x12;
        }
    }
}
