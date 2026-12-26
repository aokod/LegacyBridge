package org.aokod.legacybridge.protocol.a1_1_0_1_1_2_1toa1_0_17_1_0_17_4;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.ContainerBlocks;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.Stack;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.WatchedBlocks;

public final class Protocola1_1_0_1_1_2_1Toa1_0_17_1_0_17_4 implements LegacyStep {

    private static final int WOODEN_DOOR = 64;
    private static final int LEVER = 69;
    private static final int BUTTON = 77;
    public static final Set<Integer> SWITCHES = Set.of(WOODEN_DOOR, LEVER, BUTTON);

    private static final Set<Integer> KNOWN = Set.of(0x00, 0x01, 0x03, 0x04, 0x0A, 0x0B, 0x0C, 0x0D, 0x10, 0x11, 0x12, 0x14, 0x15, 0x16,
            0x17, 0x18, 0x1D, 0x1E, 0x1F, 0x20, 0x21, 0x22, 0x32, 0x33, 0x34, 0x35, 0xFF);

    private static final int CLICKED = 0;
    private static final int HIT = 1;
    private static final int BROKEN = 3;

    private static final int NOTHING = -1;
    private static final int TOP = 1;
    private static final double REACH = 5;
    private static final int OWN_GRID = 2;
    private static final int WORKBENCH_GRID = 3;

    private static final int DROPPED_BY_DEATH = 25;
    private static final int DEATH_TICKS = 3;
    private static final int BREAK_TICKS = 2;
    private static final int RETRY_TICKS = 20;

    private record Drop(ByteBuf packet, int tick) {
    }

    private final ContainerBlocks containers;
    private final WatchedBlocks switches;
    private final Pockets pockets = new Pockets();
    private final Body body = new Body();
    private final Deque<Drop> drops = new ArrayDeque<>();
    private final Map<Integer, Stack> items = new HashMap<>();

    private int player;
    private int held;
    private boolean digging;
    private int lastBroken = -BREAK_TICKS - 1;
    private int tick;

    public Protocola1_1_0_1_1_2_1Toa1_0_17_1_0_17_4(ContainerBlocks containers, WatchedBlocks switches) {
        this.containers = containers;
        this.switches = switches;
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x01 -> player = packet.getInt(base + 1);
            case 0x05 -> { // inventory: int part, short count, items
                packet.skipBytes(1);
                pockets.write(packet);
            }
            case 0x0D -> {
                if (!body.put(packet)) {
                    return;
                }
            }
            case 0x15 -> items.put(packet.getInt(base + 1), new Stack(packet.getShort(base + 5), packet.getByte(base + 7), 0)); // spawn item
            case 0x16 -> { // collect item: int item, int collector
                final Stack item = items.remove(packet.getInt(base + 1));
                if (item != null && packet.getInt(base + 5) == player) {
                    pockets.pickUp(item);
                }
            }
            case 0x1D -> items.remove(packet.getInt(base + 1)); // destroy entity
            default -> {
            }
        }
        if (KNOWN.contains(id)) {
            out.add(packet.readerIndex(base));
        }
    }

    @Override
    public void answer(LegacyPacketBuffer out) {
        body.answer(out);
        if (body.isAlive()) {
            pockets.give(out);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x0A, 0x0B, 0x0C, 0x0D -> {
                tick(out);
                if (body.move(packet, out)) {
                    pockets.newPlayer();
                    held = 0;
                }
                if (!body.isAlive()) {
                    drops.clear();
                }
            }
            case 0x0E, 0x0F, 0x10, 0x12, 0x15 -> {
                if (body.isAlive()) {
                    act(id, packet, out);
                }
            }
            default -> out.add(packet);
        }
    }

    @Override
    public void idle(LegacyPacketBuffer out) {
        if (body.isDead()) {
            pockets.tick(out);
            body.stand(out);
        }
    }

    private void tick(LegacyPacketBuffer out) {
        tick++;
        while (!drops.isEmpty() && tick - drops.peek().tick > DEATH_TICKS) {
            drop(drops.poll().packet, out);
        }
        pockets.tick(out);
        if (body.isAlive() && tick % RETRY_TICKS == 0 && held != pockets.held()) {
            hold(out);
        }
    }

    private void act(int id, ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (id) {
            case 0x0E -> { // digging: byte status, int x, byte y, int z, byte face
                final int status = packet.getByte(base + 1);
                final boolean clicked = status == CLICKED && !digging;
                digging = status == CLICKED || status == HIT;
                if (status == BROKEN) {
                    lastBroken = tick;
                }
                out.add(packet);
                if (clicked && switches.at(packet.getInt(base + 2), packet.getUnsignedByte(base + 6), packet.getInt(base + 7)) != 0) {
                    out.begin(0x0F).writeShort(NOTHING).writeBytes(packet, base + 2, 4 + 1 + 4 + 1);
                }
            }
            case 0x0F -> { // placement: short item, int x, byte y, int z, byte direction
                final int item = Math.max(0, packet.getShort(base + 1));
                if (item != held || item != pockets.held()) {
                    held = item;
                    hold(out);
                }
                if (pockets.held() == item) {
                    out.add(packet);
                    if (item != 0) {
                        pockets.use(item);
                    }
                } else if (pockets.held() == 0 || switches.at(packet.getInt(base + 3), packet.getUnsignedByte(base + 7), packet.getInt(base + 8)) != 0) {
                    // the server has no such item, but the block may do something
                    out.begin(0x0F).writeShort(NOTHING).writeBytes(packet, base + 3, 4 + 1 + 4 + 1);
                }
            }
            case 0x10 -> { // held item: int entity (always 0), short item (0: none)
                final int before = held;
                held = packet.getShort(base + 5);
                if (held == 0 && tick - lastBroken <= BREAK_TICKS && !new Stack(before, 1, 0).isStackable()
                        && !Stack.isPlaced(before) && !Stack.isEatenOrThrown(before)) {
                    pockets.broke(before);
                }
                hold(out);
            }
            case 0x12 -> out.begin(0x12).writeInt(player).writeByte(packet.getByte(base + 5)); // the client does not know its number
            case 0x15 -> { // an item the client threw away: int entity, short item, byte count, 3 ints, 3 bytes
                if (packet.getByte(base + 21) == DROPPED_BY_DEATH) {
                    drops.add(new Drop(Unpooled.copiedBuffer(packet), tick));
                } else {
                    drop(packet, out);
                }
            }
            default -> throw new IllegalArgumentException("Packet " + id);
        }
    }

    private void drop(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int count = pockets.drop(packet.getShort(base + 5), packet.getByte(base + 7));
        if (count > 0) {
            final int start = out.buf().writerIndex();
            out.add(packet);
            out.buf().setByte(start + 7, count);
        }
    }

    private void hold(LegacyPacketBuffer out) {
        final int before = pockets.held();
        int grid = OWN_GRID;
        if (held != 0 && pockets.needsWorkbench(held)) {
            final int[] workbench = containers.nearest(ContainerBlocks.WORKBENCH, body.x(), body.eyes(), body.z(), REACH);
            if (workbench != null) {
                grid = WORKBENCH_GRID;
                final ByteBuf click = out.begin(0x0F).writeShort(before == 0 ? NOTHING : before);
                click.writeInt(workbench[0]).writeByte(workbench[1]).writeInt(workbench[2]).writeByte(TOP);
            }
        }
        final int item = pockets.hold(held, grid);
        pockets.reportNow(out);
        out.begin(0x10).writeInt(0).writeShort(item);
    }
}
