package org.aokod.legacybridge.protocol.r1_2_1_3tor1_1;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyEntityData;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolr1_2_1_3Tor1_1 implements LegacyStep {

    /** The height of 1.1's world. */
    private static final int HEIGHT = 128;
    private static final String FLAT = "flat";
    private static final long UNKNOWN_SEED = 0;

    private static final int WOLF = 95;
    private static final int SNOW_GOLEM = 97;
    private static final int OCELOT = 98;
    private static final int IRON_GOLEM = 99;
    private static final int SNOWBALL = 61;
    private static final int BOTTLE_O_ENCHANTING = 75;
    private static final int WOLF_DATA_END = 18;
    private static final int GOLEM_DATA_END = 16;

    private static final int BREAK_BLOCK = 2001;

    private final OldDoors doors = new OldDoors();
    private final OldChunkWriter chunks;
    private final boolean brightEnd;
    private final BlockWatcher watcher;
    private final Map<Integer, Integer> standIns = new HashMap<>();
    private int dimension;

    public Protocolr1_2_1_3Tor1_1(int chunkCompressionLevel, boolean brightEnd, BlockWatcher watcher) {
        this.brightEnd = brightEnd;
        this.watcher = watcher;
        chunks = new OldChunkWriter(chunkCompressionLevel);
    }

    @Override
    public void release() {
        chunks.release();
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x01 -> login(packet, out);
            case 0x09 -> respawn(packet, out);
            case 0x17 -> { // spawn object: int entity, byte type, ...
                final int mark = out.buf().writerIndex();
                out.add(packet);
                if (packet.getUnsignedByte(base + 5) == BOTTLE_O_ENCHANTING) {
                    out.buf().setByte(mark + 5, SNOWBALL);
                }
            }
            case 0x18 -> spawnMob(packet, out);
            case 0x1D -> { // destroy entity
                standIns.remove(packet.getInt(base + 1));
                out.add(packet);
            }
            case 0x23, 0x84 -> { // head rotation, tile entity data: 1.2
            }
            case 0x28 -> { // entity metadata: int entity, entity data
                final Integer end = standIns.get(packet.getInt(base + 1));
                if (end == null) {
                    out.add(packet);
                } else {
                    final int mark = out.buf().writerIndex();
                    out.begin(0x28).writeBytes(packet, base + 1, 4);
                    if (!LegacyEntityData.copyBelow(end, packet, base + 5, out.buf())) {
                        out.truncate(mark);
                    }
                }
            }
            case 0x32 -> { // pre-chunk: int x, int z, bool load
                final int chunkX = packet.getInt(base + 1);
                final int chunkZ = packet.getInt(base + 5);
                if (packet.getBoolean(base + 9)) {
                    doors.load(chunkX, chunkZ);
                    if (watcher != null) {
                        watcher.load(chunkX, chunkZ);
                    }
                } else {
                    doors.unload(chunkX, chunkZ);
                    if (watcher != null) {
                        watcher.unload(chunkX, chunkZ);
                    }
                }
                out.add(packet);
            }
            case 0x33 -> chunks.write(packet, dimension == 0, brightEnd && dimension == 1, doors, watcher, out);
            case 0x34 -> multiBlockChange(packet, out);
            case 0x35 -> blockChange(packet, out);
            case 0x3D -> { // effect: int effect, int x, byte y, int z, int data
                final int mark = out.buf().writerIndex();
                out.add(packet);
                if (packet.getInt(base + 1) == BREAK_BLOCK) { // metadata moved up from bit 8 to bit 12
                    final int data = packet.getInt(base + 14);
                    out.buf().setInt(mark + 14, data & 0xFF | (data >> 12 & 0xF) << 8);
                }
            }
            default -> out.add(packet);
        }
    }

    private void login(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final ByteBuf o = out.begin(0x01);
        o.writeInt(in.readInt()); // entity
        LegacyTypes.writeString(o, LegacyTypes.readString(in, 16), 16);
        o.writeLong(UNKNOWN_SEED);
        LegacyTypes.readString(in, 16);
        LegacyTypes.writeString(o, FLAT, 16);
        o.writeInt(in.readInt()); // game mode
        newWorld();
        dimension = in.readInt();
        o.writeByte(dimension);
        o.writeByte(in.readByte()); // difficulty
        in.skipBytes(1);
        o.writeByte(HEIGHT);
        o.writeByte(in.readByte()); // max players
    }

    private void newWorld() {
        doors.clear();
        standIns.clear();
        if (watcher != null) {
            watcher.clear();
        }
    }

    private void respawn(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int newDimension = in.getInt(base + 1);
        if (newDimension != dimension) { // else the client keeps its world
            dimension = newDimension;
            newWorld();
        }
        final ByteBuf o = out.begin(0x09);
        o.writeByte(dimension);
        o.writeBytes(in, base + 5, 2);
        o.writeShort(HEIGHT);
        o.writeLong(UNKNOWN_SEED);
        LegacyTypes.writeString(o, FLAT, 16);
    }

    private void spawnMob(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int entity = in.getInt(base + 1);
        final int type = in.getUnsignedByte(base + 5);
        final ByteBuf o = out.begin(0x18);
        o.writeInt(entity);
        o.writeByte(type == OCELOT ? WOLF : type == IRON_GOLEM ? SNOW_GOLEM : type);
        o.writeBytes(in, base + 6, 12 + 2);
        final int dataStart = base + 1 + 20;
        if (type == OCELOT || type == IRON_GOLEM) {
            final int end = type == OCELOT ? WOLF_DATA_END : GOLEM_DATA_END;
            standIns.put(entity, end);
            LegacyEntityData.copyBelow(end, in, dataStart, o);
        } else {
            standIns.remove(entity);
            o.writeBytes(in, dataStart, in.writerIndex() - dataStart);
        }
    }

    private void blockChange(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int x = in.getInt(base + 1);
        final int y = in.getUnsignedByte(base + 5);
        final int z = in.getInt(base + 6);
        final int id = in.getUnsignedByte(base + 10);
        final Map<Integer, Integer> column = doors.column(x >> 4, z >> 4);
        final int position = OldDoors.position(x, y, z);
        OldDoors.set(column, position, id, in.getUnsignedByte(base + 11));
        if (watcher != null) {
            watcher.set(x, y, z, id);
        }
        if (!OldDoors.isDoor(id)) {
            if (y < HEIGHT) {
                out.add(in);
            }
            return;
        }
        blockChange(x, y, z, id, OldDoors.metadata(column, position), out);
        final int other = OldDoors.otherHalf(column, position);
        if (other >= 0) {
            blockChange(x, other >> 8, z, id, OldDoors.metadata(column, other), out);
        }
    }

    private static void blockChange(int x, int y, int z, int id, int metadata, LegacyPacketBuffer out) {
        if (y < HEIGHT) {
            final ByteBuf o = out.begin(0x35);
            o.writeInt(x);
            o.writeByte(y);
            o.writeInt(z);
            o.writeByte(id);
            o.writeByte(metadata);
        }
    }

    private void multiBlockChange(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final int chunkX = in.readInt();
        final int chunkZ = in.readInt();
        in.skipBytes(2);
        final int count = in.readInt() / 4;
        final int records = in.readerIndex();
        final Map<Integer, Integer> column = doors.column(chunkX, chunkZ);
        for (int i = 0; i < count; i++) {
            final int record = in.getInt(records + i * 4);
            OldDoors.set(column, position(record), record >> 4 & 0xFF, record & 0xF);
            if (watcher != null) {
                watcher.set(chunkX << 4 | record >>> 28, record >> 16 & 0xFF, chunkZ << 4 | record >> 24 & 0xF, record >> 4 & 0xFF);
            }
        }
        final int[] changes = new int[count * 2];
        int size = 0;
        for (int i = 0; i < count; i++) {
            final int record = in.getInt(records + i * 4);
            final int id = record >> 4 & 0xFF;
            if (!OldDoors.isDoor(id)) {
                changes[size++] = record;
                continue;
            }
            final int position = position(record);
            final Integer door = column.get(position);
            if (door == null) {
                continue; // replaced by a later record
            }
            changes[size++] = record(position, id, OldDoors.metadata(column, position));
            final int other = OldDoors.otherHalf(column, position);
            if (other >= 0) {
                changes[size++] = record(other, id, OldDoors.metadata(column, other));
            }
        }
        int kept = 0;
        for (int i = 0; i < size; i++) {
            if ((changes[i] >> 16 & 0xFF) < HEIGHT) {
                changes[kept++] = changes[i];
            }
        }
        if (kept == 0) {
            return;
        }
        final ByteBuf o = out.begin(0x34);
        o.writeInt(chunkX);
        o.writeInt(chunkZ);
        o.writeShort(kept);
        for (int i = 0; i < kept; i++) {
            o.writeShort(changes[i] >>> 16);
        }
        for (int i = 0; i < kept; i++) {
            o.writeByte(changes[i] >> 4);
        }
        for (int i = 0; i < kept; i++) {
            o.writeByte(changes[i] & 0xF);
        }
    }

    private static int position(int record) {
        return OldDoors.position(record >>> 28, record >> 16 & 0xFF, record >> 24 & 0xF);
    }

    private static int record(int position, int id, int metadata) {
        return (position & 0xF) << 28 | (position >> 4 & 0xF) << 24 | position >> 8 << 16 | id << 4 | metadata;
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        if (packet.getUnsignedByte(packet.readerIndex()) != 0x09) {
            out.add(packet);
            return;
        }
        final int base = packet.readerIndex();
        final ByteBuf o = out.begin(0x09);
        o.writeInt(packet.getByte(base + 1));
        o.writeBytes(packet, base + 2, 4);
        o.writeBytes(packet, base + 14, packet.writerIndex() - base - 14);
    }
}
