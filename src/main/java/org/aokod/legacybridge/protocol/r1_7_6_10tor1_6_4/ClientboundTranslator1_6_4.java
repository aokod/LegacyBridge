package org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolVersion;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.io.ModernTypes;
import org.aokod.legacybridge.protocol.text.LegacyText;

public final class ClientboundTranslator1_6_4 {

    /** 1.6.4 kick reasons are read with a 256-character limit. */
    public static final int KICK_REASON_MAX = 256;

    private static final int MAX = Short.MAX_VALUE;
    /** Eye height the 1.6.4 client expects between the "stance" and feet values. */
    private static final double EYE_HEIGHT = 1.62F;

    private final Remapper1_6_4 remap;
    private final UnderwaterPlants plants = new UnderwaterPlants();
    private final ChunkRewriter1_6_4 chunks;
    private int playerEntityId = -1;
    private int dimension;
    private boolean raining;

    public ClientboundTranslator1_6_4(int chunkCompressionLevel) {
        this(LegacyProtocolVersion.R1_6_4, chunkCompressionLevel);
    }

    public ClientboundTranslator1_6_4(int clientProtocol, int chunkCompressionLevel) {
        this.remap = Remapper1_6_4.forClient(clientProtocol);
        this.chunks = new ChunkRewriter1_6_4(remap, plants,
            // 1.1's step takes every chunk apart again and compresses it itself.
            clientProtocol <= LegacyProtocolVersion.R1_1 ? 0 : chunkCompressionLevel,
            clientProtocol <= LegacyProtocolVersion.R1_4_5, clientProtocol <= LegacyProtocolVersion.R1_2_5);
    }

    public void release() {
        chunks.release();
    }

    public int playerEntityId() {
        return playerEntityId;
    }

    public int dimension() {
        return dimension;
    }

    public static void writeDisconnect(ByteBuf out, String legacyText) {
        out.writeByte(0xFF);
        LegacyTypes.writeString(out, legacyText, KICK_REASON_MAX);
    }

    private static void writeDisconnect(LegacyPacketBuffer packets, String legacyText) {
        packets.begin(0xFF);
        LegacyTypes.writeString(packets.buf(), legacyText, KICK_REASON_MAX);
    }

    public void translate(int id, ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        switch (id) {
            case 0x00 -> { // keep alive
                packets.begin(0x00);
                out.writeInt(in.readInt());
            }
            case 0x01 -> joinGame(in, packets);
            case 0x02 -> { // chat
                packets.begin(0x03);
                LegacyTypes.writeString(out, LegacyText.chatJsonToLegacyChatJson(ModernTypes.readString(in, MAX)), MAX);
            }
            case 0x03 -> { // time update: world age, time of day
                packets.begin(0x04);
                out.writeLong(in.readLong());
                out.writeLong(in.readLong());
            }
            case 0x04 -> { // entity equipment
                packets.begin(0x05);
                out.writeInt(in.readInt());
                out.writeShort(in.readShort());
                Types1_6_4.copyItemToLegacy(remap, in, out);
            }
            case 0x05 -> { // spawn position
                packets.begin(0x06);
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
            }
            case 0x06 -> { // update health
                packets.begin(0x08);
                out.writeFloat(in.readFloat());
                out.writeShort(in.readShort());
                out.writeFloat(in.readFloat());
            }
            case 0x07 -> respawn(in, packets);
            case 0x08 -> { // player position and look; 1.7 sends eye height as y
                final double x = in.readDouble();
                final double y = in.readDouble();
                final double z = in.readDouble();
                packets.begin(0x0D);
                out.writeDouble(x);
                out.writeDouble(y); // the client reads this as its (eye-level) position
                out.writeDouble(y - EYE_HEIGHT); // feet; the client ignores it
                out.writeDouble(z);
                out.writeFloat(in.readFloat());
                out.writeFloat(in.readFloat());
                out.writeBoolean(in.readBoolean());
            }
            case 0x09 -> { // held item change
                packets.begin(0x10);
                out.writeShort(in.readByte());
            }
            case 0x0A -> { // use bed
                packets.begin(0x11);
                out.writeInt(in.readInt());
                out.writeByte(0);
                out.writeInt(in.readInt());
                out.writeByte(in.readByte());
                out.writeInt(in.readInt());
            }
            case 0x0B -> animation(in, packets);
            case 0x0C -> { // spawn player
                final int entityId = ModernTypes.readVarInt(in);
                ModernTypes.readString(in, 36); // uuid, not in 1.6.4
                final String name = ModernTypes.readString(in, MAX);
                final int properties = ModernTypes.readVarInt(in); // 1.7.6+: profile properties (skins), not in 1.6.4
                for (int i = 0; i < properties; i++) {
                    ModernTypes.readString(in, MAX); // name
                    ModernTypes.readString(in, MAX); // value
                    ModernTypes.readString(in, MAX); // signature
                }
                packets.begin(0x14);
                out.writeInt(entityId);
                LegacyTypes.writeString(out, name, 16);
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeByte(in.readByte()); // yaw
                out.writeByte(in.readByte()); // pitch
                final int heldItem = in.readShort();
                out.writeShort(heldItem <= 0 ? 0 : remap.item(heldItem, 0) >>> 16);
                Types1_6_4.copyMetadataToLegacy(remap, in, out);
            }
            case 0x0D -> { // collect item
                packets.begin(0x16);
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
            }
            case 0x0E -> spawnObject(in, packets);
            case 0x0F -> { // spawn mob
                packets.begin(0x18);
                out.writeInt(ModernTypes.readVarInt(in));
                out.writeByte(in.readUnsignedByte()); // type
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeByte(in.readByte()); // yaw
                out.writeByte(in.readByte()); // pitch
                out.writeByte(in.readByte()); // head yaw
                out.writeShort(in.readShort());
                out.writeShort(in.readShort());
                out.writeShort(in.readShort());
                Types1_6_4.copyMetadataToLegacy(remap, in, out);
            }
            case 0x10 -> { // spawn painting
                packets.begin(0x19);
                out.writeInt(ModernTypes.readVarInt(in));
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 13);
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt()); // direction
            }
            case 0x11 -> { // spawn experience orb
                packets.begin(0x1A);
                out.writeInt(ModernTypes.readVarInt(in));
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeShort(in.readShort());
            }
            case 0x12 -> copy(0x1C, in, packets); // entity velocity: int, 3 shorts
            case 0x13 -> { // destroy entities; the 1.6.4 client reads the count as a signed byte
                int remaining = in.readUnsignedByte();
                while (remaining > 0) {
                    final int count = Math.min(remaining, 127);
                    packets.begin(0x1D);
                    out.writeByte(count);
                    out.writeBytes(in, count * 4);
                    remaining -= count;
                }
            }
            case 0x14 -> copy(0x1E, in, packets); // entity
            case 0x15 -> copy(0x1F, in, packets); // entity relative move
            case 0x16 -> copy(0x20, in, packets); // entity look
            case 0x17 -> copy(0x21, in, packets); // entity look and relative move
            case 0x18 -> copy(0x22, in, packets); // entity teleport
            case 0x19 -> copy(0x23, in, packets); // entity head look
            case 0x1A -> copy(0x26, in, packets); // entity status
            case 0x1B -> copy(0x27, in, packets); // attach entity
            case 0x1C -> { // entity metadata
                packets.begin(0x28);
                out.writeInt(in.readInt());
                Types1_6_4.copyMetadataToLegacy(remap, in, out);
            }
            case 0x1D -> copy(0x29, in, packets); // entity effect
            case 0x1E -> copy(0x2A, in, packets); // remove entity effect
            case 0x1F -> copy(0x2B, in, packets); // set experience
            case 0x20 -> entityProperties(in, packets);
            case 0x21 -> chunks.chunkData(in, packets);
            case 0x22 -> multiBlockChange(in, packets);
            case 0x23 -> { // block change
                final int x = in.readInt();
                final int y = in.readUnsignedByte();
                final int z = in.readInt();
                final int blockId = ModernTypes.readVarInt(in);
                final int meta = in.readUnsignedByte();
                final int mapped = remap.block(plants.block(x, y, z, blockId << 4 | (meta & 0xF)));
                packets.begin(0x35);
                out.writeInt(x);
                out.writeByte(y);
                out.writeInt(z);
                out.writeShort(mapped >>> 4);
                out.writeByte(mapped & 0xF);
            }
            case 0x24 -> { // block action
                packets.begin(0x36);
                out.writeInt(in.readInt());
                out.writeShort(in.readShort());
                out.writeInt(in.readInt());
                out.writeByte(in.readUnsignedByte());
                out.writeByte(in.readUnsignedByte());
                out.writeShort(remap.block((ModernTypes.readVarInt(in) & 0xFFF) << 4) >>> 4);
            }
            case 0x25 -> { // block break animation
                packets.begin(0x37);
                out.writeInt(ModernTypes.readVarInt(in));
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeByte(in.readByte());
            }
            case 0x26 -> chunks.mapChunkBulk(in, packets);
            case 0x27 -> explosion(in, packets);
            case 0x28 -> effect(in, packets);
            case 0x29 -> { // named sound effect
                final String sound = Remapper1_6_4.sound(ModernTypes.readString(in, MAX));
                packets.begin(0x3E);
                LegacyTypes.writeString(out, sound, 256);
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeFloat(in.readFloat());
                out.writeByte(in.readUnsignedByte());
            }
            case 0x2A -> { // particle
                final String particle = remap.particle(ModernTypes.readString(in, MAX));
                if (particle == null) {
                    in.skipBytes(in.readableBytes());
                    return;
                }
                packets.begin(0x3F);
                LegacyTypes.writeString(out, particle, 64);
                out.writeBytes(in, 7 * 4 + 4); // position, offset, speed, count
            }
            case 0x2B -> { // change game state
                final int reason = in.readUnsignedByte();
                final float value = in.readFloat();
                switch (reason) {
                    case 1 -> rainStrength(0, packets); // "rain starts", and 1.7 clients set the strength to 0
                    case 2 -> rainStrength(1, packets); // "rain ends", from full strength
                    case 7 -> rainStrength(value, packets);
                    default -> {
                    }
                }
                if (reason == 1 || reason == 2 || reason > 6) {
                    return; // 7/8 (rain and thunder strength) are 1.7 additions
                }
                packets.begin(0x46);
                out.writeByte(reason);
                out.writeByte((int) value);
            }
            case 0x2C -> { // spawn global entity (lightning)
                packets.begin(0x47);
                out.writeInt(ModernTypes.readVarInt(in));
                out.writeByte(in.readByte());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
            }
            case 0x2D -> { // open window
                final int windowId = in.readUnsignedByte();
                final int type = in.readUnsignedByte();
                final String title = ModernTypes.readString(in, MAX);
                packets.begin(0x64);
                out.writeByte(windowId);
                out.writeByte(type);
                LegacyTypes.writeString(out, title, 32);
                out.writeByte(in.readUnsignedByte()); // slots
                out.writeBoolean(in.readBoolean()); // use provided title
                if (type == 11) {
                    out.writeInt(in.readInt()); // horse entity id
                }
            }
            case 0x2E -> copy(0x65, in, packets); // close window
            case 0x2F -> { // set slot
                packets.begin(0x67);
                out.writeByte(in.readByte());
                out.writeShort(in.readShort());
                Types1_6_4.copyItemToLegacy(remap, in, out);
            }
            case 0x30 -> { // window items
                packets.begin(0x68);
                out.writeByte(in.readUnsignedByte());
                final int count = in.readShort();
                out.writeShort(count);
                for (int i = 0; i < count; i++) {
                    Types1_6_4.copyItemToLegacy(remap, in, out);
                }
            }
            case 0x31 -> copy(0x69, in, packets); // window property
            case 0x32 -> copy(0x6A, in, packets); // confirm transaction
            case 0x33 -> { // update sign
                packets.begin(0x82);
                out.writeInt(in.readInt());
                out.writeShort(in.readShort());
                out.writeInt(in.readInt());
                for (int i = 0; i < 4; i++) {
                    LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 15);
                }
            }
            case 0x34 -> { // map data
                final int mapId = ModernTypes.readVarInt(in);
                final int length = in.readUnsignedShort();
                packets.begin(0x83);
                out.writeShort(358); // filled map item id
                out.writeShort(mapId);
                out.writeShort(length);
                out.writeBytes(in, length);
            }
            case 0x35 -> { // update tile entity
                packets.begin(0x84);
                out.writeInt(in.readInt());
                out.writeShort(in.readShort());
                out.writeInt(in.readInt());
                out.writeByte(in.readUnsignedByte());
                final int length = in.readShort();
                out.writeShort(length);
                if (length > 0) {
                    out.writeBytes(in, length);
                }
            }
            case 0x36 -> { // sign editor open
                packets.begin(0x85);
                out.writeByte(0); // tile entity type: sign
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
                out.writeInt(in.readInt());
            }
            case 0x37 -> // statistics: 1.6.4 increments numeric stat ids instead; nothing useful to send
                in.skipBytes(in.readableBytes());
            case 0x38 -> { // player list item
                packets.begin(0xC9);
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
                out.writeBoolean(in.readBoolean());
                out.writeShort(in.readShort());
            }
            case 0x39 -> copy(0xCA, in, packets); // player abilities
            case 0x3A -> { // tab complete: 1.6.4 wants one NUL-separated string
                final int count = ModernTypes.readVarInt(in);
                final StringBuilder sb = new StringBuilder();
                for (int i = 0; i < count; i++) {
                    if (i > 0) {
                        sb.append('\0');
                    }
                    sb.append(ModernTypes.readString(in, MAX));
                }
                packets.begin(0xCB);
                LegacyTypes.writeString(out, sb.toString(), MAX);
            }
            case 0x3B -> { // scoreboard objective
                packets.begin(0xCE);
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 32);
                out.writeByte(in.readByte());
            }
            case 0x3C -> { // update score
                packets.begin(0xCF);
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
                final byte action = in.readByte();
                out.writeByte(action);
                if (action != 1) {
                    LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
                    out.writeInt(in.readInt());
                }
            }
            case 0x3D -> { // display scoreboard
                packets.begin(0xD0);
                out.writeByte(in.readByte());
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
            }
            case 0x3E -> teams(in, packets);
            case 0x3F -> pluginMessage(in, packets);
            case 0x40 -> writeDisconnect(packets, LegacyText.jsonToLegacy(ModernTypes.readString(in, MAX)));
            default -> // unknown to 1.7.2 as well; drop
                in.skipBytes(in.readableBytes());
        }
    }

    private void rainStrength(float strength, LegacyPacketBuffer packets) {
        final boolean rains = strength > 0.2; // as World.isRaining
        if (rains != raining) { // told twice, the client would restart its fade
            raining = rains;
            packets.begin(0x46);
            packets.buf().writeByte(rains ? 1 : 2);
            packets.buf().writeByte(0);
        }
    }

    private void joinGame(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        final int entityId = in.readInt();
        final int gamemode = in.readUnsignedByte();
        final int dim = in.readByte();
        final int difficulty = in.readUnsignedByte();
        final int maxPlayers = in.readUnsignedByte();
        final String levelType = ModernTypes.readString(in, MAX);
        this.playerEntityId = entityId;
        this.dimension = dim;
        this.raining = false;
        plants.clear();
        packets.begin(0x01);
        out.writeInt(entityId);
        LegacyTypes.writeString(out, legacyLevelType(levelType), 16);
        out.writeByte(gamemode); // bit 3 is hardcore, as in 1.7
        out.writeByte(dim);
        out.writeByte(difficulty);
        out.writeByte(0); // world height, unused by the client
        out.writeByte(Math.min(maxPlayers, 127)); // read as a signed byte; negative breaks the tab list
    }

    private void respawn(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        final int dim = in.readInt();
        final int difficulty = in.readUnsignedByte();
        final int gamemode = in.readUnsignedByte();
        final String levelType = ModernTypes.readString(in, MAX);
        if (dim != dimension) { // else the client keeps its world, and the weather in it
            this.raining = false;
            plants.clear();
        }
        this.dimension = dim;
        packets.begin(0x09);
        out.writeInt(dim);
        out.writeByte(difficulty);
        out.writeByte(gamemode);
        out.writeShort(256); // world height
        LegacyTypes.writeString(out, legacyLevelType(levelType), 16);
    }

    private static String legacyLevelType(String levelType) {
        return switch (levelType.toLowerCase(java.util.Locale.ROOT)) {
            case "flat" -> "flat";
            case "largebiomes" -> "largeBiomes";
            case "default_1_1" -> "default_1_1";
            default -> "default";
        };
    }

    private static void animation(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        final int entityId = ModernTypes.readVarInt(in);
        final int animation = in.readUnsignedByte();
        final int legacy = switch (animation) {
            case 0 -> 1; // swing arm
            case 1 -> 2; // damage
            case 2 -> 3; // leave bed
            case 3 -> 5; // eat food
            case 4 -> 6; // critical hit
            case 5 -> 7; // magic critical hit
            default -> -1;
        };
        if (legacy < 0) {
            return;
        }
        packets.begin(0x12);
        out.writeInt(entityId);
        out.writeByte(legacy);
    }

    private void spawnObject(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        final int entityId = ModernTypes.readVarInt(in);
        final int type = in.readByte();
        final int x = in.readInt();
        final int y = in.readInt();
        final int z = in.readInt();
        final byte pitch = in.readByte();
        final byte yaw = in.readByte();
        final int originalData = in.readInt();
        int data = originalData;
        if (type == 70) { // falling block: id | meta << 16
            final int mapped = remap.block((data & 0xFFFF) << 4 | (data >>> 16 & 0xF));
            data = (mapped >>> 4) == 0 ? 1 : (mapped >>> 4) | (mapped & 0xF) << 16;
        } else if (type == 10 && data == 6) { // minecart with command block -> plain minecart
            data = 0;
        }
        packets.begin(0x17);
        out.writeInt(entityId);
        out.writeByte(type);
        out.writeInt(x);
        out.writeInt(y);
        out.writeInt(z);
        out.writeByte(pitch);
        out.writeByte(yaw);
        out.writeInt(data);
        // Both versions carry three velocity shorts exactly when the data field is positive.
        if (data > 0) {
            if (originalData > 0) {
                out.writeBytes(in, 6);
            } else {
                out.writeZero(6);
            }
        } else if (originalData > 0) {
            in.skipBytes(6);
        }
    }

    private void entityProperties(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        packets.begin(0x2C);
        out.writeInt(in.readInt());
        final int count = in.readInt();
        out.writeInt(count);
        for (int i = 0; i < count; i++) {
            LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 64);
            out.writeDouble(in.readDouble());
            final int modifiers = in.readShort();
            out.writeShort(modifiers);
            out.writeBytes(in, Math.max(0, modifiers) * 25); // uuid, amount, operation
        }
    }

    private void multiBlockChange(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        packets.begin(0x34);
        final int chunkX = in.readInt();
        final int chunkZ = in.readInt();
        out.writeInt(chunkX);
        out.writeInt(chunkZ);
        final int count = in.readUnsignedShort();
        final int size = in.readInt();
        out.writeShort(count);
        out.writeInt(size);
        final int records = size / 4;
        for (int i = 0; i < records; i++) {
            final int record = in.readInt(); // x:4 z:4 y:8 id:12 meta:4
            final int mapped = remap.block(plants.block(chunkX << 4 | record >>> 28, record >>> 16 & 0xFF,
                    chunkZ << 4 | record >>> 24 & 0xF, record & 0xFFFF));
            out.writeInt(record & 0xFFFF0000 | mapped & 0xFFFF);
        }
        out.writeBytes(in, size - records * 4);
    }

    private static void explosion(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        packets.begin(0x3C);
        out.writeDouble(in.readFloat());
        out.writeDouble(in.readFloat());
        out.writeDouble(in.readFloat());
        out.writeFloat(in.readFloat()); // radius
        final int records = in.readInt();
        out.writeInt(records);
        out.writeBytes(in, records * 3);
        out.writeFloat(in.readFloat());
        out.writeFloat(in.readFloat());
        out.writeFloat(in.readFloat());
    }

    private void effect(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        final int effectId = in.readInt();
        final int x = in.readInt();
        final int y = in.readUnsignedByte();
        final int z = in.readInt();
        int data = in.readInt();
        final boolean global = in.readBoolean();
        if (effectId == 2001) { // block break: id | meta << 12
            final int mapped = remap.block((data & 0xFFF) << 4 | (data >>> 12 & 0xF));
            if (mapped >>> 4 == 0) {
                return; // the 1.6.4 client dereferences the block and would crash on air
            }
            data = (mapped >>> 4) | (mapped & 0xF) << 12;
        }
        packets.begin(0x3D);
        out.writeInt(effectId);
        out.writeInt(x);
        out.writeByte(y);
        out.writeInt(z);
        out.writeInt(data);
        out.writeBoolean(global);
    }

    private static void teams(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        packets.begin(0xD1);
        LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
        final byte mode = in.readByte();
        out.writeByte(mode);
        if (mode == 0 || mode == 2) {
            LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 32);
            LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
            LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
            out.writeByte(in.readByte()); // friendly fire
        }
        if (mode == 0 || mode == 3 || mode == 4) {
            final int count = in.readShort();
            out.writeShort(count);
            for (int i = 0; i < count; i++) {
                LegacyTypes.writeString(out, ModernTypes.readString(in, MAX), 16);
            }
        }
    }

    private void pluginMessage(ByteBuf in, LegacyPacketBuffer packets) {
        final ByteBuf out = packets.buf();
        final String channel = ModernTypes.readString(in, MAX);
        final int length = in.readUnsignedShort();
        if (channel.length() > 20 || length >= Short.MAX_VALUE) {
            in.skipBytes(length);
            return; // the 1.6.4 client could not read it
        }
        packets.begin(0xFA);
        LegacyTypes.writeString(out, channel, 20);
        if (channel.equals("MC|TrList")) {
            final ByteBuf payload = in.readSlice(length);
            final int lengthIndex = out.writerIndex();
            out.writeShort(0);
            final int start = out.writerIndex();
            out.writeInt(payload.readInt()); // window id
            final int recipes = payload.readUnsignedByte();
            out.writeByte(recipes);
            for (int i = 0; i < recipes; i++) {
                Types1_6_4.copyItemToLegacy(remap, payload, out); // buy 1
                Types1_6_4.copyItemToLegacy(remap, payload, out); // sell
                final boolean hasSecond = payload.readBoolean();
                out.writeBoolean(hasSecond);
                if (hasSecond) {
                    Types1_6_4.copyItemToLegacy(remap, payload, out); // buy 2
                }
                out.writeBoolean(payload.readBoolean()); // disabled
            }
            out.setShort(lengthIndex, out.writerIndex() - start);
            return;
        }
        out.writeShort(length);
        out.writeBytes(in, length);
    }

    private static void copy(int legacyId, ByteBuf in, LegacyPacketBuffer packets) {
        packets.begin(legacyId).writeBytes(in);
    }
}
