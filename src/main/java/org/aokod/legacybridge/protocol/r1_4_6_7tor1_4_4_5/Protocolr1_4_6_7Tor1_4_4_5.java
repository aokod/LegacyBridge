package org.aokod.legacybridge.protocol.r1_4_6_7tor1_4_4_5;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolr1_4_6_7Tor1_4_4_5 implements LegacyStep {

    private static final int ITEM = 2;
    private static final int FIREWORK = 76;
    private static final int ITEM_INDEX = 10;
    private static final int ITEM_TYPE = 5;
    private static final int MAX_PENDING = 1024;

    private record PendingItem(int x, int y, int z, int motionX, int motionY, int motionZ) {
    }

    private final Map<Integer, PendingItem> pendingItems = new HashMap<>();
    private int slot;
    private boolean slotDue;


    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x01, 0x09 -> { // login, respawn: a new world
                pendingItems.clear();
                slot = 0;
                slotDue = false;
                out.add(packet);
            }
            case 0x10 -> // held item change (short slot): serverbound only in 1.4.5
                slotDue = packet.getShort(packet.readerIndex() + 1) != slot;
            case 0x17 -> spawnObject(packet, out);
            case 0x1D -> { // destroy entities: byte count, ints
                final int count = packet.getUnsignedByte(packet.readerIndex() + 1);
                for (int i = 0; i < count; i++) {
                    pendingItems.remove(packet.getInt(packet.readerIndex() + 2 + i * 4));
                }
                out.add(packet);
            }
            case 0x28 -> entityData(packet, out);
            case 0x38 -> mapChunkBulk(packet, out);
            default -> out.add(packet);
        }
    }

    private void spawnObject(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int type = in.getUnsignedByte(base + 5);
        final int data = in.getInt(base + 20);
        if (type == FIREWORK) {
            return; // 1.4.6
        }
        if (type == ITEM) {
            if (pendingItems.size() >= MAX_PENDING) {
                pendingItems.clear();
            }
            final boolean moving = data > 0;
            pendingItems.put(in.getInt(base + 1), new PendingItem(in.getInt(base + 6), in.getInt(base + 10),
                in.getInt(base + 14), moving ? in.getShort(base + 24) : 0, moving ? in.getShort(base + 26) : 0,
                moving ? in.getShort(base + 28) : 0));
            return;
        }
        final ByteBuf o = out.begin(0x17);
        o.writeBytes(in, base + 1, 17); // entity id, type, x, y, z
        o.writeBytes(in, base + 20, in.writerIndex() - base - 20); // data and velocity
    }

    private void entityData(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int entityId = in.getInt(base + 1);
        final PendingItem pending = pendingItems.get(entityId);
        if (pending == null) {
            out.add(in);
            return;
        }
        in.readerIndex(base + 5);
        int itemStart = -1;
        int itemEnd = -1;
        boolean others = false;
        for (int key = in.readUnsignedByte(); key != 0x7F; key = in.readUnsignedByte()) {
            final int start = in.readerIndex();
            skipValue(in, key >> 5);
            if ((key & 0x1F) == ITEM_INDEX && key >> 5 == ITEM_TYPE) {
                itemStart = start;
                itemEnd = in.readerIndex();
            } else {
                others = true;
            }
        }
        if (itemStart < 0) {
            return; // the client does not know this entity yet
        }
        pendingItems.remove(entityId);
        final ByteBuf spawn = out.begin(0x15);
        spawn.writeInt(entityId);
        spawn.writeBytes(in, itemStart, itemEnd - itemStart);
        spawn.writeInt(pending.x());
        spawn.writeInt(pending.y());
        spawn.writeInt(pending.z());
        // Velocity: 1/8000 block per tick as a short, 1/128 as a byte here.
        spawn.writeByte(motionByte(pending.motionX()));
        spawn.writeByte(motionByte(pending.motionY()));
        spawn.writeByte(motionByte(pending.motionZ()));
        if (!others) {
            return;
        }
        final ByteBuf rest = out.begin(0x28);
        rest.writeInt(entityId);
        in.readerIndex(base + 5);
        for (int key = in.readUnsignedByte(); key != 0x7F; key = in.readUnsignedByte()) {
            final int start = in.readerIndex();
            skipValue(in, key >> 5);
            if (start != itemStart) {
                rest.writeByte(key);
                rest.writeBytes(in, start, in.readerIndex() - start);
            }
        }
        rest.writeByte(0x7F);
    }

    private static int motionByte(int motion) {
        return Math.max(Byte.MIN_VALUE, Math.min(Byte.MAX_VALUE, Math.round(motion * 128F / 8000F)));
    }

    private static void skipValue(ByteBuf in, int type) {
        switch (type) {
            case 0 -> in.skipBytes(1);
            case 1 -> in.skipBytes(2);
            case 2, 3 -> in.skipBytes(4);
            case 4 -> in.skipBytes(Math.max(0, in.readShort()) * 2);
            case ITEM_TYPE -> {
                if (in.readShort() >= 0) {
                    in.skipBytes(3);
                    final int nbt = in.readShort();
                    if (nbt > 0) {
                        in.skipBytes(nbt);
                    }
                }
            }
            case 6 -> in.skipBytes(12);
            default -> throw new LegacyProtocolException("Unknown entity data type " + type);
        }
    }

    private static void mapChunkBulk(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        if (!in.getBoolean(base + 7)) {
            // The first step sends these as single chunks; one that could not be split is malformed.
            throw new LegacyProtocolException("Chunk bulk without sky light");
        }
        final ByteBuf o = out.begin(0x38);
        o.writeBytes(in, base + 1, 6);
        o.writeBytes(in, base + 8, in.writerIndex() - base - 8);
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        if (packet.getUnsignedByte(packet.readerIndex()) == 0x10) {
            slot = packet.getShort(packet.readerIndex() + 1);
            slotDue = false;
        } else if (slotDue) {
            slotDue = false;
            out.begin(0x10).writeShort(slot);
        }
        out.add(packet);
    }

    /** For tests: entities spawned as dropped items, still waiting for their stack. */
    int pendingItems() {
        return pendingItems.size();
    }
}
