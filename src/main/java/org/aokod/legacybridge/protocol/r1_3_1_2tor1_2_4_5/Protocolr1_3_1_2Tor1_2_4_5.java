package org.aokod.legacybridge.protocol.r1_3_1_2tor1_2_4_5;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyItems1_2;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolr1_3_1_2Tor1_2_4_5 implements LegacyStep {

    private static final int FALLING_BLOCK = 70;
    private static final int FALLING_GRAVEL = 71;
    private static final int FALLING_DRAGON_EGG = 74;
    private static final int TRADE_WINDOW = 6;
    private static final int LAST_GAME_STATE = 4;
    private static final int GAME_MODE_CHANGE = 3;
    private static final int SPAWNER = 1;
    private static final int MAX_TILE_NBT = 1 << 16;
    private static final byte[] ENTITY_ID_TAG = "\u0008\u0000\u0008EntityId".getBytes(StandardCharsets.ISO_8859_1);
    private static final double RIDING = -999.0D;
    private static final int NONE = Integer.MIN_VALUE;

    private static final Map<String, Integer> MOBS = Map.ofEntries(
            Map.entry("Creeper", 50), Map.entry("Skeleton", 51), Map.entry("Spider", 52), Map.entry("Giant", 53),
            Map.entry("Zombie", 54), Map.entry("Slime", 55), Map.entry("Ghast", 56), Map.entry("PigZombie", 57),
            Map.entry("Enderman", 58), Map.entry("CaveSpider", 59), Map.entry("Silverfish", 60),
            Map.entry("Blaze", 61), Map.entry("LavaSlime", 62), Map.entry("EnderDragon", 63), Map.entry("Pig", 90),
            Map.entry("Sheep", 91), Map.entry("Cow", 92), Map.entry("Chicken", 93), Map.entry("Squid", 94),
            Map.entry("Wolf", 95), Map.entry("MushroomCow", 96), Map.entry("SnowMan", 97), Map.entry("Ozelot", 98),
            Map.entry("VillagerGolem", 99), Map.entry("Villager", 120));

    private final Set<Long> loadedChunks = new HashSet<>();
    private int dimension;
    private float yaw;
    private float pitch;
    private boolean settingsDue;
    private int closeDue = NONE;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x01 -> login(packet, out);
            case 0x05 -> { // entity equipment: int entity, short slot, item; now short id, short damage
                final ByteBuf o = out.begin(0x05);
                o.writeBytes(packet, base + 1, 6);
                final short item = packet.getShort(base + 7);
                o.writeShort(item);
                o.writeShort(item < 0 ? 0 : packet.getShort(base + 10));
            }
            case 0x09 -> { // respawn: int dimension, byte difficulty, byte game mode, ...
                changeWorld(packet.getInt(base + 1));
                out.add(packet);
                final ByteBuf o = out.buf();
                final int gameModeAt = o.writerIndex() - packet.readableBytes() + 6;
                o.setByte(gameModeAt, gameMode(o.getUnsignedByte(gameModeAt)));
            }
            case 0x0D -> { // position and look
                yaw = packet.getFloat(base + 33);
                pitch = packet.getFloat(base + 37);
                out.add(packet);
            }
            case 0x14 -> spawnPlayer(packet, out);
            case 0x17 -> spawnObject(packet, out);
            case 0x18 -> { // spawn mob: 3 shorts of velocity between the head yaw and the entity data
                final ByteBuf o = out.begin(0x18);
                o.writeBytes(packet, base + 1, 20);
                o.writeBytes(packet, base + 27, packet.writerIndex() - base - 27);
            }
            case 0x1D -> { // destroy entities: one packet each
                final int count = packet.getUnsignedByte(base + 1);
                for (int i = 0; i < count; i++) {
                    out.begin(0x1D).writeInt(packet.getInt(base + 2 + i * 4));
                }
            }
            case 0x33 -> chunk(packet, out);
            case 0x35 -> { // block change: int x, byte y, int z, short id (now a byte), byte metadata
                final ByteBuf o = out.begin(0x35);
                o.writeBytes(packet, base + 1, 9);
                o.writeByte(packet.getUnsignedShort(base + 10));
                o.writeByte(packet.getUnsignedByte(base + 12));
            }
            case 0x36 -> out.begin(0x36).writeBytes(packet, base + 1, 12); // block action: without the block id
            case 0x37, 0x3E, 0xCB -> { // block break animation, named sound, tab completion: 1.3
            }
            case 0x38 -> throw new LegacyProtocolException("1.2.5 has no chunk bulks");
            case 0x3C -> // explosion: without what it does to the player's motion
                out.begin(0x3C).writeBytes(packet, base + 1, packet.readableBytes() - 1 - 12);
            case 0x46 -> { // game state: byte reason, byte value
                final int reason = packet.getUnsignedByte(base + 1);
                if (reason <= LAST_GAME_STATE) {
                    final int value = packet.getUnsignedByte(base + 2);
                    final ByteBuf o = out.begin(0x46);
                    o.writeByte(reason);
                    o.writeByte(reason == GAME_MODE_CHANGE ? gameMode(value) : value);
                }
            }
            case 0x64 -> { // open window: byte window, byte type, ...
                if (packet.getUnsignedByte(base + 2) == TRADE_WINDOW) {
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
                itemTo1_2(packet, o);
            }
            case 0x68 -> { // window items: byte window, short count, items
                final ByteBuf o = out.begin(0x68);
                o.writeBytes(packet, base + 1, 3);
                final int count = packet.getShort(base + 2);
                packet.readerIndex(base + 4);
                for (int i = 0; i < count; i++) {
                    itemTo1_2(packet, o);
                }
            }
            case 0x84 -> tileEntity(packet, out);
            case 0xCA -> { // player abilities: flags and two speeds; now 4 bools
                final int flags = packet.getUnsignedByte(base + 1);
                final ByteBuf o = out.begin(0xCA);
                for (int bit = 1; bit <= 8; bit <<= 1) { // invulnerable, flying, may fly, creative
                    o.writeBoolean((flags & bit) != 0);
                }
            }
            default -> out.add(packet);
        }
    }

    private void login(ByteBuf in, LegacyPacketBuffer out) {
        loadedChunks.clear();
        settingsDue = true;
        closeDue = NONE;
        in.skipBytes(1);
        final ByteBuf o = out.begin(0x01);
        o.writeInt(in.readInt());
        LegacyTypes.writeString(o, "", 16); // username: vanilla servers leave it empty too
        LegacyTypes.writeString(o, LegacyTypes.readString(in, 16), 16);
        o.writeInt(gameMode(in.readUnsignedByte()));
        dimension = in.readByte();
        o.writeInt(dimension);
        o.writeBytes(in, 3); // difficulty, world height, max players
    }

    private void changeWorld(int newDimension) {
        if (newDimension != dimension) {
            dimension = newDimension;
            loadedChunks.clear();
        }
    }

    private static int gameMode(int mode) {
        return (mode & 7) == 1 ? 1 : 0;
    }

    private static void spawnPlayer(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int dataStart = base + 1 + 4 + 2 + Math.max(0, in.getShort(base + 5)) * 2 + 12 + 2 + 2;
        out.begin(0x14).writeBytes(in, base + 1, dataStart - base - 1);
        if (in.getUnsignedByte(dataStart) != 0x7F) {
            final ByteBuf o = out.begin(0x28);
            o.writeBytes(in, base + 1, 4);
            o.writeBytes(in, dataStart, in.writerIndex() - dataStart);
        }
    }

    private static void spawnObject(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int start = out.buf().writerIndex();
        out.add(in);
        if (in.getUnsignedByte(base + 5) == FALLING_BLOCK) {
            out.buf().setByte(start + 5, switch (in.getInt(base + 18) & 0xFFFF) {
                case 12 -> FALLING_BLOCK; // which is sand
                case 122 -> FALLING_DRAGON_EGG;
                default -> FALLING_GRAVEL;
            });
        }
    }

    private void chunk(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int x = in.getInt(base + 1);
        final int z = in.getInt(base + 5);
        final boolean full = in.getBoolean(base + 9);
        final long key = (long) x << 32 | z & 0xFFFFFFFFL;
        if (full && in.getUnsignedShort(base + 10) == 0) { // a full column without sections: unload
            if (loadedChunks.remove(key)) {
                preChunk(x, z, false, out);
            }
            return;
        }
        if (full && loadedChunks.add(key)) {
            preChunk(x, z, true, out);
        }
        final ByteBuf o = out.begin(0x33);
        o.writeBytes(in, base + 1, 17);
        o.writeInt(0);
        o.writeBytes(in, base + 18, in.writerIndex() - base - 18);
    }

    private static void preChunk(int x, int z, boolean load, LegacyPacketBuffer out) {
        final ByteBuf o = out.begin(0x32);
        o.writeInt(x);
        o.writeInt(z);
        o.writeBoolean(load);
    }

    private static void tileEntity(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int length = in.getShort(base + 12);
        if (in.getUnsignedByte(base + 11) != SPAWNER || length <= 0) {
            return;
        }
        final Integer mob = MOBS.get(entityId(in.slice(base + 14, length)));
        if (mob == null) {
            return; // the client's spawner keeps showing a pig
        }
        final ByteBuf o = out.begin(0x84);
        o.writeBytes(in, base + 1, 11);
        o.writeInt(mob);
        o.writeZero(8);
    }

    private static String entityId(ByteBuf compressed) {
        final byte[] nbt;
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteBufInputStream(compressed))) {
            nbt = gzip.readNBytes(MAX_TILE_NBT);
        } catch (IOException e) {
            throw new LegacyProtocolException("Unreadable tile entity data", e);
        }
        for (int i = 0; i + ENTITY_ID_TAG.length + 2 <= nbt.length; i++) {
            int matched = 0;
            while (matched < ENTITY_ID_TAG.length && nbt[i + matched] == ENTITY_ID_TAG[matched]) {
                matched++;
            }
            if (matched == ENTITY_ID_TAG.length) {
                final int at = i + matched;
                final int length = (nbt[at] & 0xFF) << 8 | nbt[at + 1] & 0xFF;
                return new String(nbt, at + 2, Math.min(length, nbt.length - at - 2), StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    private static void itemTo1_2(ByteBuf in, ByteBuf out) {
        final short id = in.readShort();
        out.writeShort(id);
        if (id < 0) {
            return;
        }
        out.writeBytes(in, 3); // count, damage
        final short nbt = in.readShort();
        if (LegacyItems1_2.hasNbt(id)) {
            out.writeShort(nbt);
            out.writeBytes(in, Math.max(0, nbt));
        } else {
            in.skipBytes(Math.max(0, nbt));
        }
    }

    private static void itemTo1_3(ByteBuf in, ByteBuf out) {
        final short id = in.readShort();
        out.writeShort(id);
        if (id < 0) {
            return;
        }
        out.writeBytes(in, 3); // count, damage
        if (LegacyItems1_2.hasNbt(id)) {
            final short nbt = in.readShort();
            out.writeShort(nbt);
            out.writeBytes(in, Math.max(0, nbt));
        } else {
            out.writeShort(-1);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        // What we owe the server goes ahead of whatever the client sends next (it sends something every tick).
        if (settingsDue) {
            settingsDue = false;
            final ByteBuf o = out.begin(0xCC);
            LegacyTypes.writeString(o, "en_US", 16);
            o.writeByte(0); // view distance: far. 1.2.5 servers never knew it; without it, modern ones assume 2 chunks
            o.writeByte(8); // chat: all of it, with colours
            o.writeByte(2); // difficulty: unused
        }
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (closeDue != NONE) {
            if (id != 0x65) {
                out.begin(0x65).writeByte(closeDue);
            }
            closeDue = NONE;
        }
        switch (id) {
            case 0x09 -> out.begin(0xCD).writeByte(1); // respawn: client status "perform respawn"
            case 0x0B -> { // position: x, y, stance, z, on ground
                if (packet.getDouble(base + 9) == RIDING && packet.getDouble(base + 17) == RIDING) {
                    // Riding without turning: the later steps expect the look as well.
                    final ByteBuf o = out.begin(0x0D);
                    o.writeBytes(packet, base + 1, 32);
                    o.writeFloat(yaw);
                    o.writeFloat(pitch);
                    o.writeBoolean(packet.getBoolean(base + 33));
                } else {
                    out.add(packet);
                }
            }
            case 0x0C -> { // look: yaw, pitch, on ground
                yaw = packet.getFloat(base + 1);
                pitch = packet.getFloat(base + 5);
                out.add(packet);
            }
            case 0x0D -> { // position and look
                yaw = packet.getFloat(base + 33);
                pitch = packet.getFloat(base + 37);
                out.add(packet);
            }
            case 0x0F -> { // block placement: int x, byte y, int z, byte direction, item; 1.3 adds the cursor
                final ByteBuf o = out.begin(0x0F);
                o.writeBytes(packet, base + 1, 10);
                packet.readerIndex(base + 11);
                itemTo1_3(packet, o);
                cursor(packet.getUnsignedByte(base + 10), o);
            }
            case 0x66 -> { // click window: byte window, short slot, byte button, short action, byte shift, item
                final ByteBuf o = out.begin(0x66);
                o.writeBytes(packet, base + 1, 7);
                packet.readerIndex(base + 8);
                itemTo1_3(packet, o);
            }
            case 0x6B -> { // creative inventory action: short slot, item
                final ByteBuf o = out.begin(0x6B);
                o.writeBytes(packet, base + 1, 2);
                packet.readerIndex(base + 3);
                itemTo1_3(packet, o);
            }
            case 0xCA -> { // player abilities: 4 bools; now flags, then fly and walk speed as bytes (x 255)
                int flags = 0;
                for (int i = 0; i < 4; i++) {
                    flags |= packet.getBoolean(base + 1 + i) ? 1 << i : 0;
                }
                final ByteBuf o = out.begin(0xCA);
                o.writeByte(flags);
                o.writeByte((byte) (0.05F * 255));
                o.writeByte((byte) (0.1F * 255));
            }
            default -> out.add(packet);
        }
    }

    private static void cursor(int direction, ByteBuf out) {
        final int axis = direction >> 1; // 0: y, 1: z, 2: x; above that, not a block but "use item"
        final int face = (direction & 1) << 4;
        out.writeByte(axis > 2 ? 0 : axis == 2 ? face : 8);
        out.writeByte(axis > 2 ? 0 : axis == 0 ? face : 8);
        out.writeByte(axis > 2 ? 0 : axis == 1 ? face : 8);
    }
}
