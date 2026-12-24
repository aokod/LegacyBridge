package org.aokod.legacybridge.protocol.b1_8_0_1tob1_7_0_3;

import io.netty.buffer.ByteBuf;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyEntityData;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.text.LegacyText;

public final class Protocolb1_8_0_1Tob1_7_0_3 implements LegacyStep {

    public static final int KICK_MAX = 100;

    private static final int SPIDER = 52;
    private static final int ZOMBIE = 54;
    private static final int SLIME = 55;
    private static final int ENDERMAN = 58;
    private static final int CAVE_SPIDER = 59;
    private static final int SILVERFISH = 60;

    private static final int OWN_DATA = 16;

    private static final int LAST_GAME_STATE = 2;
    private static final int RESPAWN_REST = 12;

    private static final int FULL_HEALTH = 20;
    private static final Set<Integer> FOOD = Set.of(260, 282, 297, 319, 320, 322, 335, 349, 350, 357);
    private static final int NO_BLOCK = 255;
    private static final int LET_GO = 5;
    private static final int USE_TICKS = 26;

    private final Set<Integer> standIns = new HashSet<>();
    private final Queue<Integer> keepAlives = new ArrayDeque<>();
    private int health = FULL_HEALTH;
    private boolean healthDue;
    private int letGoIn;
    private int dimension;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (healthDue && id != 0x01 && id != 0x08 && id != 0xFF) {
            healthDue = false;
            out.begin(0x08).writeShort(health);
        }
        switch (id) {
            case 0x00 -> { // keep alive: int id
                keepAlives.add(packet.getInt(base + 1));
                out.begin(0x00);
            }
            case 0x01 -> { // login: int entity, string username, long seed, int game mode, byte dimension, 3 bytes
                standIns.clear();
                health = FULL_HEALTH;
                healthDue = false;
                letGoIn = 0;
                final int seedEnd = base + 1 + 4 + 2 + packet.getShort(base + 5) * 2 + 8;
                dimension = packet.getByte(seedEnd + 4);
                final ByteBuf o = out.begin(0x01);
                o.writeBytes(packet, base + 1, seedEnd - base - 1);
                o.writeByte(dimension);
            }
            case 0x08 -> { // health: short health, short food, float saturation
                health = packet.getShort(base + 1);
                healthDue = false;
                out.begin(0x08).writeShort(health);
            }
            case 0x09 -> { // respawn: byte dimension, ...
                if (packet.getByte(base + 1) != dimension) { // else the client keeps its world
                    dimension = packet.getByte(base + 1);
                    standIns.clear();
                }
                letGoIn = 0;
                out.begin(0x09).writeByte(dimension);
            }
            case 0x18 -> spawnMob(packet, out);
            case 0x1D -> { // destroy entity
                standIns.remove(packet.getInt(base + 1));
                out.add(packet);
            }
            case 0x28 -> { // entity metadata: int entity, entity data
                if (!standIns.contains(packet.getInt(base + 1))) {
                    out.add(packet);
                    return;
                }
                final int mark = out.buf().writerIndex();
                out.begin(0x28).writeBytes(packet, base + 1, 4);
                if (!LegacyEntityData.copyBelow(OWN_DATA, packet, base + 5, out.buf())) {
                    out.truncate(mark);
                }
            }
            case 0x1A, 0x29, 0x2A, 0x2B, 0xC9 -> { // experience orb, effects, experience, player list: Beta 1.8
            }
            case 0x46 -> { // game state: byte reason, byte value
                final int reason = packet.getUnsignedByte(base + 1);
                if (reason <= LAST_GAME_STATE) {
                    out.begin(0x46).writeByte(reason);
                }
            }
            case 0x64 -> { // open window: byte window, byte type, string title, byte slots
                packet.skipBytes(3);
                final String title = LegacyTypes.readString(packet, LegacyTypes.MAX_STRING);
                final ByteBuf o = out.begin(0x64);
                o.writeBytes(packet, base + 1, 2);
                LegacyTypes.writeUtf(o, title);
                o.writeByte(packet.readByte());
            }
            case 0xFF -> {
                packet.skipBytes(1);
                LegacyTypes.writeString(out.begin(0xFF), kickReason(LegacyTypes.readString(packet, LegacyTypes.MAX_STRING)), KICK_MAX);
            }
            default -> out.add(packet);
        }
    }

    public static String kickReason(String text) {
        return LegacyText.withoutTrailingCodes(LegacyTypes.truncate(text, KICK_MAX));
    }

    private void spawnMob(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int entity = in.getInt(base + 1);
        final int type = in.getUnsignedByte(base + 5);
        final int shown = switch (type) {
            case ENDERMAN -> ZOMBIE;
            case CAVE_SPIDER -> SPIDER;
            case SILVERFISH -> SLIME; // a tiny one
            default -> type;
        };
        if (shown == type) {
            standIns.remove(entity);
            out.add(in);
            return;
        }
        standIns.add(entity);
        final ByteBuf o = out.begin(0x18);
        o.writeInt(entity);
        o.writeByte(shown);
        o.writeBytes(in, base + 6, 12 + 2);
        LegacyEntityData.copyBelow(OWN_DATA, in, base + 20, o);
        if (type == SILVERFISH) { // without a size, the client picks a random one
            o.setByte(o.writerIndex() - 1, OWN_DATA);
            o.writeByte(1);
            o.writeByte(LegacyEntityData.END);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        for (Integer keepAlive = keepAlives.poll(); keepAlive != null; keepAlive = keepAlives.poll()) {
            out.begin(0x00).writeInt(keepAlive);
        }
        switch (id) {
            case 0x00 -> out.begin(0x00).writeInt(0); // sent every second while loading terrain; Beta 1.8 has id 0
            case 0x09 -> { // respawn: byte dimension
                out.add(packet);
                out.buf().writeZero(RESPAWN_REST);
            }
            case 0x0A, 0x0B, 0x0C, 0x0D -> { // one of these every tick
                out.add(packet);
                if (letGoIn > 0 && --letGoIn == 0) { // digging: byte status, int x, byte y, int z, byte face
                    out.begin(0x0E).writeByte(LET_GO).writeZero(4 + 1 + 4).writeByte(255);
                }
            }
            case 0x0F -> { // block placement: int x, byte y, int z, byte direction, item
                out.add(packet);
                healthDue = health > 0 && health < FULL_HEALTH; // cake heals the client at once, too
                if (packet.getUnsignedByte(base + 10) == NO_BLOCK) {
                    if (FOOD.contains((int) packet.getShort(base + 11))) {
                        letGoIn = 0;
                    } else if (letGoIn == 0) { // held down, the button sends this again and again
                        letGoIn = USE_TICKS;
                    }
                }
            }
            case 0x10 -> { // held item change; the server stops using the item by itself
                letGoIn = 0;
                out.add(packet);
            }
            default -> out.add(packet);
        }
    }
}
