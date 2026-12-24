package org.aokod.legacybridge.protocol.b1_2_0_2tob1_1_2;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyEntityData;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolb1_2_0_2Tob1_1_2 implements LegacyStep {

    private static final int CREEPER = 50;
    private static final int SQUID = 94;

    private static final int CHEST_WINDOW = 0;
    private static final int DISPENSER_WINDOW = 3;

    private static final int FLAGS = 0;
    private static final int CREEPER_STATE = 16;
    private static final int[] FLAG_ANIMATIONS = {102, 104, 100};

    private static final int FUSE_LIT = 4;
    private static final int FUSE_OUT = 5;

    private static final int SNEAK = 104;
    private static final int STAND_UP = 105;
    private static final int ACTION_SNEAK = 1;
    private static final int ACTION_STAND_UP = 2;

    private static final int SPAWN_MOB = 4 + 1 + 12 + 2;

    private int player;
    private final Map<Integer, Integer> flags = new HashMap<>();
    private final Map<Integer, Integer> creepers = new HashMap<>();

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x01 -> { // login: int entity, ...
                player = packet.getInt(base + 1);
                flags.clear();
                creepers.clear();
                out.add(packet);
            }
            case 0x05 -> out.begin(0x05).writeBytes(packet, base + 1, 8); // equipment: int entity, short slot, item, damage
            case 0x09 -> { // respawn: the client makes a new player
                flags.remove(player);
                out.add(packet);
            }
            case 0x14, 0x17, 0x1D -> { // spawn player, spawn object, destroy entity: int entity, ...
                forget(packet.getInt(base + 1));
                out.add(packet);
            }
            case 0x15 -> { // spawn item: int entity, short item, byte count, short damage, 3 ints, 3 bytes
                forget(packet.getInt(base + 1));
                out.begin(0x15).writeBytes(packet, base + 1, 7).writeBytes(packet, base + 10, 15);
            }
            case 0x18 -> spawnMob(packet, out);
            case 0x19, 0x36 -> { // painting, note block: Beta 1.2
            }
            case 0x28 -> entityData(packet.getInt(base + 1), packet, base + 5, out);
            case 0x64 -> { // open window: byte window, byte type, string title, byte slots
                final int type = packet.getByte(base + 2);
                out.begin(0x64).writeByte(packet.getByte(base + 1)).writeByte(type == DISPENSER_WINDOW ? CHEST_WINDOW : type)
                        .writeBytes(packet, base + 3, packet.readableBytes() - 3);
            }
            case 0x67 -> { // set slot: byte window, short slot, item
                if (packet.getShort(base + 4) < 0) {
                    out.add(packet);
                    return;
                }
                out.begin(0x67).writeBytes(packet, base + 1, 6)
                        .writeByte(Math.min(packet.getUnsignedShort(base + 7), Byte.MAX_VALUE));
            }
            default -> out.add(packet);
        }
    }

    private void forget(int entity) {
        flags.remove(entity);
        creepers.remove(entity);
    }

    private void spawnMob(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int entity = in.getInt(base + 1);
        final int type = in.getUnsignedByte(base + 5);
        forget(entity);
        if (type == SQUID) {
            return;
        }
        if (type == CREEPER) {
            creepers.put(entity, FUSE_OUT);
        }
        out.begin(0x18).writeBytes(in, base + 1, SPAWN_MOB);
        entityData(entity, in, base + 1 + SPAWN_MOB, out);
    }

    private void entityData(int entity, ByteBuf in, int start, LegacyPacketBuffer out) {
        final int before = flags.getOrDefault(entity, 0);
        final int now = LegacyEntityData.byteUtf(FLAGS, in, start, before) & (1 << FLAG_ANIMATIONS.length) - 1;
        for (int flag = 0; flag < FLAG_ANIMATIONS.length; flag++) {
            final int bit = 1 << flag;
            if (((before ^ now) & bit) != 0) {
                out.begin(0x12).writeInt(entity).writeByte(FLAG_ANIMATIONS[flag] + ((now & bit) != 0 ? 0 : 1));
            }
        }
        if (now == 0) {
            flags.remove(entity);
        } else {
            flags.put(entity, now);
        }
        final Integer fuse = creepers.get(entity);
        if (fuse != null) {
            final int state = LegacyEntityData.byteUtf(CREEPER_STATE, in, start, fuse == FUSE_LIT ? 1 : -1);
            final int newFuse = state > 0 ? FUSE_LIT : FUSE_OUT;
            if (newFuse != fuse) {
                creepers.put(entity, newFuse);
                out.begin(0x26).writeInt(entity).writeByte(newFuse);
            }
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x0F -> itemAt(1 + 4 + 1 + 4 + 1, packet, out); // block placement: int x, byte y, int z, byte direction, item
            case 0x12 -> { // animation: int entity, byte animation
                switch (packet.getByte(base + 5)) {
                    case SNEAK -> out.begin(0x13).writeInt(packet.getInt(base + 1)).writeByte(ACTION_SNEAK);
                    case STAND_UP -> out.begin(0x13).writeInt(packet.getInt(base + 1)).writeByte(ACTION_STAND_UP);
                    default -> out.add(packet);
                }
            }
            case 0x66 -> itemAt(1 + 1 + 2 + 1 + 2, packet, out); // click window: byte window, short slot, byte button, short action, item
            default -> out.add(packet);
        }
    }

    private static void itemAt(int offset, ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        if (in.getShort(base + offset) < 0) {
            out.add(in);
            return;
        }
        final int damage = offset + 2 + 1;
        out.begin(in.getUnsignedByte(base)).writeBytes(in, base + 1, damage - 1).writeShort(in.getByte(base + damage));
    }
}
