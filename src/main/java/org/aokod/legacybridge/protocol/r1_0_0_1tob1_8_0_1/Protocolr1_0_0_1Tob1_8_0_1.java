package org.aokod.legacybridge.protocol.r1_0_0_1tob1_8_0_1;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyEntityData;
import org.aokod.legacybridge.protocol.io.LegacyItems1_2;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolr1_0_0_1Tob1_8_0_1 implements LegacyStep {

    private static final int SKELETON = 51;
    private static final int SLIME = 55;
    private static final int GHAST = 56;
    private static final int ZOMBIE_PIGMAN = 57;
    private static final int ENDERMAN = 58;
    private static final int BLAZE = 61;
    private static final int MAGMA_CUBE = 62;
    private static final int ENDER_DRAGON = 63;
    private static final int SHEEP = 91;
    private static final int COW = 92;
    private static final int MOOSHROOM = 96;
    private static final int SNOW_GOLEM = 97;
    private static final int VILLAGER = 120;

    private static final int END_CRYSTAL = 51;
    private static final int SNOWBALL = 61;
    private static final int FIREBALL = 63;
    private static final int SMALL_FIREBALL = 64;
    private static final int ENDER_PEARL = 65;
    private static final int EYE_OF_ENDER = 72;
    private static final int POTION = 73;

    private static final int OWN_DATA = 16;
    private static final int LAST_BLOCK = 109;
    private static final int GRASS = 2;

    private static final int ENCHANTING_WINDOW = 4;
    private static final int BREWING_WINDOW = 5;
    private static final int CREDITS = 4;
    private static final int RESPAWN = 13;
    private static final int NONE = Integer.MIN_VALUE;

    private final Map<Integer, Integer> mobs = new HashMap<>();
    private int dimension;
    private int closeDue = NONE;
    private boolean respawnDue;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x01 -> { // login: int entity, string username, long seed, int game mode, byte dimension, ...
                mobs.clear();
                closeDue = NONE;
                respawnDue = false;
                dimension = packet.getByte(base + 1 + 4 + 2 + packet.getShort(base + 5) * 2 + 8 + 4);
                out.add(packet);
            }
            case 0x09 -> { // respawn: byte dimension, ...
                if (packet.getByte(base + 1) != dimension) { // else the client keeps its world
                    dimension = packet.getByte(base + 1);
                    mobs.clear();
                }
                respawnDue = false;
                out.add(packet);
            }
            case 0x17 -> { // spawn object: int entity, byte type, ...
                final int type = packet.getUnsignedByte(base + 5);
                if (type == END_CRYSTAL) {
                    return;
                }
                final int mark = out.buf().writerIndex();
                out.add(packet);
                out.buf().setByte(mark + 5, switch (type) {
                    case SMALL_FIREBALL -> FIREBALL;
                    case ENDER_PEARL, EYE_OF_ENDER, POTION -> SNOWBALL;
                    default -> type;
                });
            }
            case 0x18 -> spawnMob(packet, out);
            case 0x1D -> { // destroy entity
                mobs.remove(packet.getInt(base + 1));
                out.add(packet);
            }
            case 0x28 -> { // entity metadata: int entity, entity data
                final Integer type = mobs.get(packet.getInt(base + 1));
                if (type == null) {
                    out.add(packet);
                } else {
                    final int mark = out.buf().writerIndex();
                    out.begin(0x28).writeBytes(packet, base + 1, 4);
                    if (!entityData(type, packet, base + 5, out.buf())) {
                        out.truncate(mark);
                    }
                }
            }
            case 0x2B -> { // experience: float bar, short level, short total; now byte points, byte level
                final int level = Math.clamp(packet.getShort(base + 5), 0, Byte.MAX_VALUE);
                final int points = Math.round(packet.getFloat(base + 1) * (level + 1) * 10); // that many to the next level
                final ByteBuf o = out.begin(0x2B);
                o.writeByte(Math.clamp(points, 0, Byte.MAX_VALUE));
                o.writeByte(level);
                o.writeShort(packet.getShort(base + 7));
            }
            case 0x46 -> { // game state: byte reason, byte value
                if (packet.getUnsignedByte(base + 1) == CREDITS) {
                    respawnDue = true;
                } else {
                    out.add(packet);
                }
            }
            case 0x64 -> { // open window: byte window, byte type, ...
                final int type = packet.getUnsignedByte(base + 2);
                if (type == ENCHANTING_WINDOW || type == BREWING_WINDOW) {
                    closeDue = packet.getByte(base + 1);
                } else {
                    closeDue = NONE; // the server closed the last one itself
                    out.add(packet);
                }
            }
            case 0x65 -> { // close window
                closeDue = NONE;
                out.add(packet);
            }
            case 0x67 -> { // set slot: byte window, short slot, item
                final ByteBuf o = out.begin(0x67);
                o.writeBytes(packet, base + 1, 3);
                packet.readerIndex(base + 4);
                itemToB1_8(packet, o);
            }
            case 0x68 -> { // window items: byte window, short count, items
                final ByteBuf o = out.begin(0x68);
                o.writeBytes(packet, base + 1, 3);
                final int count = packet.getShort(base + 2);
                packet.readerIndex(base + 4);
                for (int i = 0; i < count; i++) {
                    itemToB1_8(packet, o);
                }
            }
            default -> out.add(packet);
        }
    }

    private void spawnMob(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int entity = in.getInt(base + 1);
        final int type = in.getUnsignedByte(base + 5);
        final int shown = switch (type) {
            case BLAZE -> SKELETON;
            case MAGMA_CUBE -> SLIME;
            case ENDER_DRAGON -> GHAST;
            case MOOSHROOM -> COW;
            case SNOW_GOLEM -> SHEEP;
            case VILLAGER -> ZOMBIE_PIGMAN;
            default -> type;
        };
        if (type == ENDERMAN || shown != type && type != MAGMA_CUBE) { // a magma cube's data is a slime's
            mobs.put(entity, type);
        } else {
            mobs.remove(entity);
        }
        final ByteBuf o = out.begin(0x18);
        o.writeInt(entity);
        o.writeByte(shown);
        o.writeBytes(in, base + 6, 12 + 2);
        entityData(mobs.getOrDefault(entity, NONE), in, base + 20, o);
    }

    private static boolean entityData(int type, ByteBuf in, int start, ByteBuf out) {
        final boolean own = type == ENDERMAN || type == NONE;
        int at = out.writerIndex();
        final boolean any = LegacyEntityData.copyBelow(own ? 32 : OWN_DATA, in, start, out);
        if (type == ENDERMAN) { // of the blocks they pick up, Beta 1.8 lacks mycelium
            for (; out.getUnsignedByte(at) != LegacyEntityData.END; at += LegacyEntityData.entryLength(out, at)) {
                if (out.getUnsignedByte(at) == OWN_DATA && out.getUnsignedByte(at + 1) > LAST_BLOCK) {
                    out.setByte(at + 1, GRASS);
                }
            }
        }
        return any;
    }

    private static void itemToB1_8(ByteBuf in, ByteBuf out) {
        final short id = in.readShort();
        out.writeShort(id);
        if (id < 0) {
            return;
        }
        out.writeBytes(in, 3); // count, damage
        if (LegacyItems1_2.hasNbt(id)) {
            in.skipBytes(Math.max(0, in.readShort()));
        }
    }

    private static void itemTo1_0(ByteBuf in, ByteBuf out) {
        final short id = in.readShort();
        out.writeShort(id);
        if (id < 0) {
            return;
        }
        out.writeBytes(in, 3); // count, damage
        if (LegacyItems1_2.hasNbt(id)) {
            out.writeShort(-1);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (respawnDue) {
            respawnDue = false;
            if (id != 0x09) {
                out.begin(0x09).writeZero(RESPAWN); // later steps only use that it was sent
            }
        }
        if (closeDue != NONE) {
            if (id != 0x65) {
                out.begin(0x65).writeByte(closeDue);
            }
            closeDue = NONE;
        }
        switch (id) {
            case 0x0F -> { // block placement: int x, byte y, int z, byte direction, item
                final ByteBuf o = out.begin(0x0F);
                o.writeBytes(packet, base + 1, 10);
                packet.readerIndex(base + 11);
                itemTo1_0(packet, o);
            }
            case 0x66 -> { // click window: byte window, short slot, byte button, short action, byte shift, item
                final ByteBuf o = out.begin(0x66);
                o.writeBytes(packet, base + 1, 7);
                packet.readerIndex(base + 8);
                itemTo1_0(packet, o);
            }
            case 0x6B -> { // creative inventory action: short slot, short id, short count, short damage; now an item
                final ByteBuf o = out.begin(0x6B);
                final short item = packet.getShort(base + 3);
                o.writeShort(packet.getShort(base + 1));
                o.writeShort(item);
                if (item >= 0) {
                    o.writeByte(packet.getShort(base + 5));
                    o.writeShort(packet.getShort(base + 7));
                    if (LegacyItems1_2.hasNbt(item)) {
                        o.writeShort(-1);
                    }
                }
            }
            default -> out.add(packet);
        }
    }
}
