package org.aokod.legacybridge.protocol.r1_4_2tor1_3_1_2;

import io.netty.buffer.ByteBuf;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolr1_4_2Tor1_3_1_2 implements LegacyStep {

    private static final int ITEM_TYPE = 5;
    private static final int SPAWN_MOB_DATA = 1 + 26;
    private static final int ENTITY_METADATA_DATA = 1 + 4;
    private static final int FIRST_MOB_INDEX = 12;
    private static final int ANY_INDEX = Integer.MAX_VALUE;

    private static final int BLAZE = 61;
    private static final int WITHER = 64;
    private static final int BAT = 65;
    private static final int WITCH = 66;
    private static final int VILLAGER = 120;

    private static final int SMALL_FIREBALL = 64;
    private static final int WITHER_SKULL = 66;
    private static final int ITEM_FRAME = 71;

    private static final int HURT = 2;
    private static final int CRITICAL_HIT = 6;

    private static final String NEW_PAINTING = "Wither";
    private static final String OLD_PAINTING = "SkullAndRoses";

    private static final int LAST_POTION = 19;

    private static final int FURNACE_WINDOW = 2;
    private static final int BEACON_WINDOW = 7;
    private static final int ANVIL_WINDOW = 8;
    private static final int NONE = Integer.MIN_VALUE;

    private static final Map<String, String> SOUNDS = Map.ofEntries(
            Map.entry("damage.hit", "damage.hurtflesh"),
            Map.entry("mob.chicken.say", "mob.chicken"),
            Map.entry("mob.chicken.hurt", "mob.chickenhurt"),
            Map.entry("mob.chicken.plop", "mob.chickenplop"),
            Map.entry("mob.cow.say", "mob.cow"),
            Map.entry("mob.cow.hurt", "mob.cowhurt"),
            Map.entry("mob.creeper.say", "mob.creeper"),
            Map.entry("mob.creeper.death", "mob.creeperdeath"),
            Map.entry("mob.pig.say", "mob.pig"),
            Map.entry("mob.pig.death", "mob.pigdeath"),
            Map.entry("mob.sheep.say", "mob.sheep"),
            Map.entry("mob.skeleton.say", "mob.skeleton"),
            Map.entry("mob.skeleton.death", "mob.skeletondeath"),
            Map.entry("mob.skeleton.hurt", "mob.skeletonhurt"),
            Map.entry("mob.slime.small", "mob.slime"),
            Map.entry("mob.slime.big", "mob.slime"),
            Map.entry("mob.slime.attack", "mob.slimeattack"),
            Map.entry("mob.spider.say", "mob.spider"),
            Map.entry("mob.spider.death", "mob.spiderdeath"),
            Map.entry("mob.zombie.say", "mob.zombie"),
            Map.entry("mob.zombie.death", "mob.zombiedeath"),
            Map.entry("mob.zombie.hurt", "mob.zombiehurt"));

    private final Set<Integer> standIns = new HashSet<>();
    private final Set<Integer> players = new HashSet<>();
    private int anvilWindow = NONE;

    // ---------------------------------------------------------------------------------------------

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x01, 0x09 -> { // login, respawn: a new world
                standIns.clear();
                anvilWindow = NONE;
                if (id == 0x01) {
                    players.clear();
                    players.add(packet.getInt(base + 1));
                }
                out.add(packet);
            }
            case 0x04 -> // time: 1.4 has the world's age, then the time of day; 1.3 only the time
                out.begin(0x04).writeLong(packet.getLong(base + 9));
            case 0x12 -> { // animation: int entity, byte animation
                final int animation = packet.getByte(base + 5);
                if (animation == HURT || animation >= CRITICAL_HIT || players.contains(packet.getInt(base + 1))) {
                    out.add(packet);
                }
            }
            case 0x14 -> { // spawn player: int, string, 3 ints, 2 bytes, short, entity data
                players.add(packet.getInt(base + 1));
                final int nameLength = packet.getShort(base + 5);
                rewriteEntityData(packet, base + 1 + 4 + 2 + Math.max(0, nameLength) * 2 + 12 + 2 + 2, ANY_INDEX, out);
            }
            case 0x15 -> spawnItem(packet, out);
            case 0x17 -> spawnObject(packet, out);
            case 0x18 -> spawnMob(packet, out);
            case 0x19 -> painting(packet, out);
            case 0x1D -> { // destroy entities
                final int count = packet.getUnsignedByte(base + 1);
                for (int i = 0; i < count; i++) {
                    standIns.remove(packet.getInt(base + 2 + i * 4));
                    players.remove(packet.getInt(base + 2 + i * 4));
                }
                out.add(packet);
            }
            case 0x28 -> {
                final boolean standIn = standIns.contains(packet.getInt(base + 1));
                final int mark = out.buf().writerIndex();
                final int written = rewriteEntityData(packet, base + ENTITY_METADATA_DATA,
                        standIn ? FIRST_MOB_INDEX : ANY_INDEX, out);
                if (written == 0) {
                    out.truncate(mark);
                }
            }
            case 0x29, 0x2A -> { // entity effect, remove entity effect: int entity, byte effect, ...
                if (packet.getUnsignedByte(base + 5) <= LAST_POTION) {
                    out.add(packet);
                }
            }
            case 0x3D -> // effect: 1.4 ends it with a bool, "play at full volume everywhere"
                out.begin(0x3D).writeBytes(packet, base + 1, 17);
            case 0x3E -> namedSound(packet, out);
            case 0x64 -> openWindow(packet, out);
            case 0x65 -> { // close window
                if (packet.getByte(base + 1) == anvilWindow) {
                    anvilWindow = NONE;
                }
                out.add(packet);
            }
            case 0x69 -> { // window property: an anvil's is its cost, which a furnace would show as progress
                if (packet.getByte(base + 1) != anvilWindow) {
                    out.add(packet);
                }
            }
            case 0x83 -> mapData(packet, out);
            case 0xFA -> pluginMessage(packet, out);
            default -> out.add(packet);
        }
    }

    private static void spawnItem(ByteBuf in, LegacyPacketBuffer out) {
        final int mark = out.buf().writerIndex();
        in.skipBytes(1);
        final ByteBuf o = out.begin(0x15);
        o.writeInt(in.readInt());
        if (!plainItem(in, o)) {
            out.truncate(mark); // the client would crash drawing an empty item
            return;
        }
        in.skipBytes(Math.max(0, in.readShort())); // NBT, which 1.4.2 has here but not in entity data
        o.writeBytes(in, 3 * 4 + 3);
    }

    private static void spawnObject(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int type = in.getUnsignedByte(base + 5);
        if (type == ITEM_FRAME) {
            return;
        }
        if (type != WITHER_SKULL) {
            out.add(in);
            return;
        }
        final ByteBuf o = out.begin(0x17);
        o.writeBytes(in, base + 1, 4);
        o.writeByte(SMALL_FIREBALL);
        o.writeBytes(in, base + 6, in.writerIndex() - base - 6);
    }

    private void spawnMob(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int entityId = in.getInt(base + 1);
        final int type = in.getUnsignedByte(base + 5);
        if (type == BAT) {
            return;
        }
        final int shown = type == WITHER ? BLAZE : type == WITCH ? VILLAGER : type;
        final int mark = out.buf().writerIndex();
        rewriteEntityData(in, base + SPAWN_MOB_DATA, shown == type ? ANY_INDEX : FIRST_MOB_INDEX, out);
        if (shown == type) {
            standIns.remove(entityId);
        } else {
            standIns.add(entityId);
            out.buf().setByte(mark + 5, shown);
        }
    }

    private static void painting(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final ByteBuf o = out.begin(0x19);
        o.writeInt(in.readInt());
        final String title = LegacyTypes.readString(in, LegacyTypes.MAX_STRING);
        LegacyTypes.writeString(o, title.equals(NEW_PAINTING) ? OLD_PAINTING : title, LegacyTypes.MAX_STRING);
        o.writeBytes(in, 3 * 4);
        final int direction = in.readInt();
        o.writeInt(direction == 0 ? 2 : direction == 2 ? 0 : direction);
    }

    private static void namedSound(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final String name = LegacyTypes.readString(in, 256);
        final ByteBuf o = out.begin(0x3E);
        LegacyTypes.writeString(o, SOUNDS.getOrDefault(name, name), 256);
        o.writeBytes(in);
    }

    private void openWindow(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int type = in.getUnsignedByte(base + 2);
        anvilWindow = NONE;
        if (type == BEACON_WINDOW) {
            return; // 1.3 has nothing to choose its powers with
        }
        if (type != ANVIL_WINDOW) {
            out.add(in);
            return;
        }
        anvilWindow = in.getByte(base + 1);
        final ByteBuf o = out.begin(0x64);
        o.writeByte(anvilWindow);
        o.writeByte(FURNACE_WINDOW);
        o.writeBytes(in, base + 3, in.writerIndex() - base - 3);
    }

    private static void mapData(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int length = in.getUnsignedByte(base + 5);
        final int kind = length == 0 ? -1 : in.getUnsignedByte(base + 6);
        if (kind == 2) {
            return; // the map's scale: 1.4
        }
        final int start = out.buf().writerIndex();
        out.add(in);
        if (kind == 1) {
            for (int i = 1; i + 2 < length; i += 3) {
                final int at = start + 6 + i;
                final int icon = out.buf().getUnsignedByte(at);
                out.buf().setByte(at, icon << 4 | icon >> 4);
            }
        }
    }

    private static void pluginMessage(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        in.skipBytes(1);
        final String channel = LegacyTypes.readString(in, 20);
        if (!channel.equals("MC|TrList")) {
            in.readerIndex(base);
            out.add(in);
            return;
        }
        in.skipBytes(2); // length
        final ByteBuf o = out.begin(0xFA);
        LegacyTypes.writeString(o, channel, 20);
        final int lengthAt = o.writerIndex();
        o.writeShort(0);
        o.writeInt(in.readInt()); // window
        final int trades = in.readUnsignedByte();
        o.writeByte(trades);
        for (int i = 0; i < trades; i++) {
            copyItem(in, o); // first price
            copyItem(in, o); // what is sold
            final boolean second = in.readBoolean();
            o.writeBoolean(second);
            if (second) {
                copyItem(in, o);
            }
            in.skipBytes(1); // disabled
        }
        o.setShort(lengthAt, o.writerIndex() - lengthAt - 2);
    }

    private static int rewriteEntityData(ByteBuf in, int dataStart, int maxIndex, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final ByteBuf o = out.begin(in.getUnsignedByte(base));
        o.writeBytes(in, base + 1, dataStart - base - 1);
        in.readerIndex(dataStart);
        int written = 0;
        for (int key = in.readUnsignedByte(); key != 0x7F; key = in.readUnsignedByte()) {
            final int type = key >> 5;
            final int mark = o.writerIndex();
            o.writeByte(key);
            if (type == ITEM_TYPE) {
                plainItem(in, o);
            } else {
                o.writeBytes(in, switch (type) {
                    case 0 -> 1;
                    case 1 -> 2;
                    case 2, 3 -> 4;
                    case 4 -> 2 + Math.max(0, in.getShort(in.readerIndex())) * 2;
                    case 6 -> 12;
                    default -> throw new LegacyProtocolException("Unknown entity data type " + type);
                });
            }
            if ((key & 0x1F) < maxIndex) {
                written++;
            } else {
                o.writerIndex(mark);
            }
        }
        o.writeByte(0x7F);
        return written;
    }

    private static boolean plainItem(ByteBuf in, ByteBuf out) {
        final short id = in.readShort();
        out.writeShort(id);
        if (id < 0) {
            out.writeZero(3);
            return false;
        }
        out.writeBytes(in, 3);
        return true;
    }

    private static void copyItem(ByteBuf in, ByteBuf out) {
        final int start = in.readerIndex();
        if (in.readShort() >= 0) {
            in.skipBytes(3);
            in.skipBytes(Math.max(0, in.readShort()));
        }
        out.writeBytes(in, start, in.readerIndex() - start);
    }

    // ---------------------------------------------------------------------------------------------

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x65 -> { // close window
                if (packet.getByte(base + 1) == anvilWindow) {
                    anvilWindow = NONE;
                }
                out.add(packet);
            }
            case 0xCC -> { // client settings: 1.4 adds "show cape"
                out.add(packet);
                out.buf().writeBoolean(true);
            }
            default -> out.add(packet);
        }
    }
}
