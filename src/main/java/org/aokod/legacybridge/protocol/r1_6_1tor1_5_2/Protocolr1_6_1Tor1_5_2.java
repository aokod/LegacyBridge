package org.aokod.legacybridge.protocol.r1_6_1tor1_5_2;

import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.text.LegacyText;

public final class Protocolr1_6_1Tor1_5_2 implements LegacyStep {

    /** The 1.5.2 client disconnects on chat lines longer than this. */
    public static final int CHAT_MAX = 119;

    private static final int PLAYER = 0x100;
    private static final int OBJECT = 0x200;
    private static final int ENDER_DRAGON = 63;
    private static final int WITHER = 64;
    private static final int WOLF = 95;
    private static final int HORSE = 100;
    private static final int BOAT = OBJECT | 1;
    private static final int MINECART = OBJECT | 10;
    private static final int LEASH_KNOT = 77;
    private static final int HORSE_WINDOW = 11;
    private static final int SOUND_MAX = 32;
    private static final int LAST_POTION = 20;

    private static final int BYTE = 0;
    private static final int INT = 2;
    private static final int FLOAT = 3;
    private static final int STRING = 4;
    private static final int ITEM = 5;
    private static final int COORDINATES = 6;

    private static final Map<String, String> SOUNDS = Map.of(
            "mob.ghast.affectionate_scream", "mob.ghast.affectionate scream",
            "mob.villager.idle", "mob.villager.default",
            "mob.villager.hit", "mob.villager.defaulthurt",
            "mob.villager.death", "mob.villager.defaultdeath",
            "random.wood_click", "random.wood click");

    private final boolean narrowChat;
    private final Map<Integer, Integer> entities = new HashMap<>();
    private int playerId = -1;
    private int vehicleId = -1;
    private boolean sneaking;

    public Protocolr1_6_1Tor1_5_2(boolean narrowChat) {
        this.narrowChat = narrowChat;
    }

    // ---------------------------------------------------------------------------------------------

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x01 -> { // login: a new world, maybe on another server
                playerId = packet.getInt(packet.readerIndex() + 1);
                resetWorld();
                out.add(packet);
            }
            case 0x03 -> chat(packet, out);
            case 0x04 -> { // time: long world age, long time of day
                packet.skipBytes(1);
                final ByteBuf o = out.begin(0x04);
                o.writeLong(packet.readLong());
                // Negative means "daylight does not move" since 1.6; 1.5.2 would show the wrong hour.
                o.writeLong(Math.abs(packet.readLong()));
            }
            case 0x08 -> health(packet, out);
            case 0x09 -> { // respawn
                resetWorld();
                out.add(packet);
            }
            case 0x14 -> spawnPlayer(packet, out);
            case 0x17 -> { // spawn object
                final int entityId = packet.getInt(packet.readerIndex() + 1);
                final int type = packet.getUnsignedByte(packet.readerIndex() + 5);
                if (type != LEASH_KNOT) {
                    entities.put(entityId, OBJECT | type);
                    out.add(packet);
                }
            }
            case 0x18 -> spawnMob(packet, out);
            case 0x1D -> { // destroy entities
                final int count = packet.getUnsignedByte(packet.readerIndex() + 1);
                for (int i = 0; i < count; i++) {
                    final int entityId = packet.getInt(packet.readerIndex() + 2 + i * 4);
                    entities.remove(entityId);
                    if (entityId == vehicleId) {
                        vehicleId = -1;
                    }
                }
                out.add(packet);
            }
            case 0x27 -> attachEntity(packet, out);
            case 0x28 -> entityMetadata(packet, out);
            case 0x29, 0x2A -> { // entity effect, remove entity effect: int entity, byte effect, ...
                if (packet.getUnsignedByte(packet.readerIndex() + 5) <= LAST_POTION) {
                    out.add(packet);
                }
            }
            case 0x2C -> { // entity properties: 1.6
            }
            case 0x3E -> namedSound(packet, out);
            case 0x64 -> { // open window: byte window, byte type, ...
                if (packet.getUnsignedByte(packet.readerIndex() + 2) != HORSE_WINDOW) {
                    out.add(packet);
                }
            }
            case 0xC8 -> { // increment statistic: the amount is a byte in 1.5.2
                packet.skipBytes(1);
                final ByteBuf o = out.begin(0xC8);
                o.writeInt(packet.readInt());
                o.writeByte(Math.max(Byte.MIN_VALUE, Math.min(Byte.MAX_VALUE, packet.readInt())));
            }
            case 0xCA -> { // player abilities: flags, then fly and walk speed as bytes (x 255)
                packet.skipBytes(1);
                final ByteBuf o = out.begin(0xCA);
                o.writeByte(packet.readByte());
                o.writeByte((byte) (packet.readFloat() * 255F));
                o.writeByte((byte) (packet.readFloat() * 255F));
            }
            case 0xFA -> pluginMessage(packet, out);
            default -> out.add(packet);
        }
    }

    private void resetWorld() {
        entities.clear();
        entities.put(playerId, PLAYER);
        vehicleId = -1;
    }

    private void chat(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final String text = LegacyText.jsonToLegacy(LegacyTypes.readString(in, LegacyTypes.MAX_STRING));
        final List<String> lines = narrowChat
                ? LegacyText.splitChat(LegacyText.colorsOnly(text, 'f'), CHAT_MAX)
                : LegacyText.splitLines(text, CHAT_MAX);
        for (String line : lines) {
            LegacyTypes.writeString(out.begin(0x03), line, CHAT_MAX);
        }
    }

    private static void health(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final ByteBuf o = out.begin(0x08);
        o.writeShort(Math.min(Short.MAX_VALUE, wholeHealth(in.readFloat())));
        o.writeShort(in.readShort());
        o.writeFloat(in.readFloat());
    }

    private static int wholeHealth(float health) {
        return health > 0 ? (int) Math.ceil(Math.min(health, Integer.MAX_VALUE)) : 0;
    }

    private void spawnPlayer(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final int entityId = in.readInt();
        entities.put(entityId, PLAYER);
        final ByteBuf o = out.begin(0x14);
        o.writeInt(entityId);
        copyString(in, o); // name
        o.writeBytes(in, 3 * 4 + 2 + 2); // x, y, z, yaw, pitch, held item
        entityData(in, o, PLAYER);
    }

    private void spawnMob(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final int entityId = in.readInt();
        final int type = in.readUnsignedByte();
        if (type == HORSE) {
            in.skipBytes(in.readableBytes());
            return;
        }
        entities.put(entityId, type);
        final ByteBuf o = out.begin(0x18);
        o.writeInt(entityId);
        o.writeByte(type);
        o.writeBytes(in, 3 * 4 + 3 + 3 * 2); // x, y, z, yaw, pitch, head yaw, velocity
        entityData(in, o, type);
    }

    private void attachEntity(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final int rider = in.readInt();
        final int vehicle = in.readInt();
        if (in.readUnsignedByte() != 0) {
            return; // a leash: 1.5.2 has none
        }
        if (rider == playerId) {
            vehicleId = vehicle;
        }
        final ByteBuf o = out.begin(0x27);
        o.writeInt(rider);
        o.writeInt(vehicle);
    }

    private void entityMetadata(ByteBuf in, LegacyPacketBuffer out) {
        final int entityId = in.getInt(in.readerIndex() + 1);
        final Integer kind = entities.get(entityId);
        if (kind == null) {
            return; // a horse or leash knot we did not spawn, or an entity the client does not have
        }
        in.skipBytes(5);
        final int mark = out.buf().writerIndex();
        final ByteBuf o = out.begin(0x28);
        o.writeInt(entityId);
        if (entityData(in, o, kind) == 0) {
            out.truncate(mark); // everything in it was 1.6-only (such as a mob's health)
        }
    }

    private static int entityData(ByteBuf in, ByteBuf out, int kind) {
        int written = 0;
        for (int guard = 0; guard < 256; guard++) {
            final int key = in.readUnsignedByte();
            if (key == 0x7F) {
                out.writeByte(0x7F);
                return written;
            }
            final int type = key >> 5;
            final int index = key & 0x1F;
            final int start = in.readerIndex();
            skipValue(in, type);
            if (entry(kind, type, index, in.slice(start, in.readerIndex() - start), out)) {
                written++;
            }
        }
        throw new LegacyProtocolException("Entity data list too long");
    }

    private static boolean entry(int kind, int type, int index, ByteBuf value, ByteBuf out) {
        final boolean living = kind < OBJECT;
        if (living) {
            switch (index) {
                case 6 -> { // health (float, 1.6): 1.5.2 keeps only the bosses', as an int at 16
                    if (type == FLOAT && (kind == WITHER || kind == ENDER_DRAGON)) {
                        key(out, INT, 16).writeInt(wholeHealth(value.getFloat(0)));
                        return true;
                    }
                    return false;
                }
                case 7 -> index = 8; // potion effect colour
                case 8 -> index = 9; // potion effect ambient
                case 9 -> index = 10; // arrows stuck in the body
                case 10 -> index = 5; // custom name
                case 11 -> index = 6; // custom name always visible
                default -> {
                }
            }
            if (kind == PLAYER && index == 17 && type == FLOAT) { // absorption: a byte in 1.5.2
                key(out, BYTE, 17).writeByte((byte) value.getFloat(0));
                return true;
            }
            if (kind == WOLF && index == 18 && type == FLOAT) { // health, which the tail shows
                key(out, INT, 18).writeInt(wholeHealth(value.getFloat(0)));
                return true;
            }
        } else if ((kind == BOAT || kind == MINECART) && index == 19 && type == FLOAT) { // damage taken
            key(out, INT, 19).writeInt((int) value.getFloat(0));
            return true;
        }
        key(out, type, index).writeBytes(value);
        return true;
    }

    private static ByteBuf key(ByteBuf out, int type, int index) {
        out.writeByte(type << 5 | index & 0x1F);
        return out;
    }

    private static void skipValue(ByteBuf in, int type) {
        switch (type) {
            case BYTE -> in.skipBytes(1);
            case 1 -> in.skipBytes(2); // short
            case INT, FLOAT -> in.skipBytes(4);
            case STRING -> in.skipBytes(Math.max(0, in.readShort()) * 2);
            case ITEM -> {
                if (in.readShort() >= 0) {
                    in.skipBytes(1 + 2); // count, damage
                    in.skipBytes(Math.max(0, in.readShort())); // NBT
                }
            }
            case COORDINATES -> in.skipBytes(3 * 4);
            default -> throw new LegacyProtocolException("Unknown entity data type " + type);
        }
    }

    private static void namedSound(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final String name = LegacyTypes.readString(in, 256);
        if (name.length() > SOUND_MAX) {
            in.skipBytes(in.readableBytes());
            return;
        }
        final ByteBuf o = out.begin(0x3E);
        LegacyTypes.writeString(o, SOUNDS.getOrDefault(name, name), SOUND_MAX);
        o.writeBytes(in);
    }

    /** 1.6's MC|RPack (a URL) is 1.5.2's MC|TPack ("url\0resolution"). */
    private static void pluginMessage(ByteBuf in, LegacyPacketBuffer out) {
        final int start = in.readerIndex();
        in.skipBytes(1);
        final String channel = LegacyTypes.readString(in, 20);
        if (!channel.equals("MC|RPack")) {
            in.readerIndex(start);
            out.add(in);
            return;
        }
        final int length = in.readShort();
        final String url = in.readCharSequence(Math.max(0, length), StandardCharsets.UTF_8).toString();
        final byte[] data = (url + "\0" + "16").getBytes(StandardCharsets.UTF_8);
        final ByteBuf o = out.begin(0xFA);
        LegacyTypes.writeString(o, "MC|TPack", 20);
        o.writeShort(data.length);
        o.writeBytes(data);
    }

    private static void copyString(ByteBuf in, ByteBuf out) {
        final int length = in.readShort();
        out.writeShort(length);
        out.writeBytes(in, Math.max(0, length) * 2);
    }

    // ---------------------------------------------------------------------------------------------

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x07 -> { // use entity: int player, int target, bool attack
                final int target = packet.getInt(packet.readerIndex() + 5);
                final boolean attack = packet.getBoolean(packet.readerIndex() + 9);
                if (!attack && vehicleId != -1 && target == vehicleId) {
                    // Right-clicking its own vehicle is how a 1.5.2 player gets off; 1.6 says so with Steer Vehicle.
                    steerVehicle(out, 0F, 0F, true);
                } else {
                    out.add(packet);
                }
            }
            case 0x0D -> positionAndLook(packet, out);
            case 0x13 -> { // entity action: 1.6 adds an int (horse jump boost)
                final int action = packet.getByte(packet.readerIndex() + 5);
                if (action == 1 || action == 2) {
                    sneaking = action == 1;
                }
                out.add(packet);
                out.buf().writeInt(0);
            }
            case 0xCA -> { // player abilities: flags, then fly and walk speed as bytes (/ 255)
                packet.skipBytes(1);
                final ByteBuf o = out.begin(0xCA);
                o.writeByte(packet.readByte());
                o.writeFloat(packet.readByte() / 255F);
                o.writeFloat(packet.readByte() / 255F);
            }
            default -> out.add(packet);
        }
    }

    private void positionAndLook(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex() + 1;
        if (in.getDouble(base + 8) != -999.0D || in.getDouble(base + 16) != -999.0D) {
            out.add(in);
            return;
        }
        final double motionX = in.getDouble(base);
        final double motionZ = in.getDouble(base + 24);
        final float yaw = in.getFloat(base + 32);
        final ByteBuf look = out.begin(0x0C);
        look.writeFloat(yaw);
        look.writeFloat(in.getFloat(base + 36)); // pitch
        look.writeBoolean(in.getBoolean(base + 40)); // on ground
        // The client turned its input into motion along its yaw (Entity.moveFlying); turn it back.
        final double radians = Math.toRadians(yaw);
        final double sin = Math.sin(radians);
        final double cos = Math.cos(radians);
        final double forward = motionZ * cos - motionX * sin;
        final double strafe = motionX * cos + motionZ * sin;
        final double scale = Math.max(Math.abs(forward), Math.abs(strafe));
        if (scale < 1.0E-4) {
            steerVehicle(out, 0F, 0F, sneaking);
        } else {
            // Inputs are -1, 0 or 1 times 0.98 (EntityLivingBase damps them before use).
            steerVehicle(out, (float) (strafe / scale * 0.98), (float) (forward / scale * 0.98), sneaking);
        }
    }

    private static void steerVehicle(LegacyPacketBuffer out, float strafe, float forward, boolean unmount) {
        final ByteBuf o = out.begin(0x1B);
        o.writeFloat(strafe);
        o.writeFloat(forward);
        o.writeBoolean(false); // jump
        o.writeBoolean(unmount);
    }

    /** For tests: the vehicle the player rides, or -1. */
    int vehicleId() {
        return vehicleId;
    }

    /** For tests. */
    List<Integer> trackedEntityIds() {
        return List.copyOf(entities.keySet());
    }
}
