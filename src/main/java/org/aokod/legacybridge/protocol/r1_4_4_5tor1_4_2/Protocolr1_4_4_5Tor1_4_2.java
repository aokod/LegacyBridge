package org.aokod.legacybridge.protocol.r1_4_4_5tor1_4_2;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolr1_4_4_5Tor1_4_2 implements LegacyStep {

    private static final int ITEM_TYPE = 5;
    private static final int SPAWN_MOB_DATA = 1 + 26;
    private static final int ENTITY_METADATA_DATA = 1 + 4;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x14 -> { // spawn player: int, string, 3 ints, 2 bytes, short, entity data
                final int nameLength = packet.getShort(base + 5);
                rewriteEntityData(packet, base + 1 + 4 + 2 + Math.max(0, nameLength) * 2 + 12 + 2 + 2, out);
            }
            case 0x18 -> rewriteEntityData(packet, base + SPAWN_MOB_DATA, out);
            case 0x28 -> rewriteEntityData(packet, base + ENTITY_METADATA_DATA, out);
            case 0x83 -> mapData(packet, out);
            default -> out.add(packet);
        }
    }

    /** Copies the packet up to {@code dataStart}, then its entity data without item NBT. */
    private static void rewriteEntityData(ByteBuf in, int dataStart, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final ByteBuf o = out.begin(in.getUnsignedByte(base));
        o.writeBytes(in, base + 1, dataStart - base - 1);
        in.readerIndex(dataStart);
        for (int key = in.readUnsignedByte(); key != 0x7F; key = in.readUnsignedByte()) {
            o.writeByte(key);
            final int type = key >> 5;
            final int start = in.readerIndex();
            switch (type) {
                case 0 -> in.skipBytes(1);
                case 1 -> in.skipBytes(2);
                case 2, 3 -> in.skipBytes(4);
                case 4 -> in.skipBytes(Math.max(0, in.readShort()) * 2);
                case ITEM_TYPE -> {
                    final short itemId = in.readShort();
                    o.writeShort(itemId);
                    if (itemId >= 0) {
                        o.writeBytes(in, 3); // count, damage
                        final int nbt = in.readShort();
                        if (nbt > 0) {
                            in.skipBytes(nbt); // 1.4.2 has none here
                        }
                    }
                    continue;
                }
                case 6 -> in.skipBytes(12);
                default -> throw new LegacyProtocolException("Unknown entity data type " + type);
            }
            o.writeBytes(in, start, in.readerIndex() - start);
        }
        o.writeByte(0x7F);
        o.writeBytes(in, in.readerIndex(), in.writerIndex() - in.readerIndex());
    }

    /** Item Data (maps): short item, short map, then the data with a short length; 1.4.2 has a byte. */
    private static void mapData(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int length = in.getUnsignedShort(base + 5);
        if (length > 255) {
            return; // no map update 1.7 sends is this long
        }
        final ByteBuf o = out.begin(0x83);
        o.writeBytes(in, base + 1, 4);
        o.writeByte(length);
        o.writeBytes(in, base + 7, length);
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        out.add(packet); // 1.4.2's packets are 1.4.4's
    }
}
