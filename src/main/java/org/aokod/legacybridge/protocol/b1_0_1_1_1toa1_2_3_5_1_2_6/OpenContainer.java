package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class OpenContainer {

    private static final int FIRST_PLAYER_SLOT = 9;

    private static final int CHEST_WINDOW = 0;
    private static final int WORKBENCH_WINDOW = 1;
    private static final int FURNACE_WINDOW = 2;
    private static final int CHEST_SIZE = 27;
    private static final int FURNACE_SIZE = 3;
    private static final int WORKBENCH_SIZE = 1 + 9;
    private static final int NOWHERE = -1;

    private static final int FUEL = 1;
    private static final int RESULT = 2;
    private static final int COAL = 263;
    private static final int STICK = 280;
    private static final int LAVA_BUCKET = 327;
    private static final Set<Integer> WOODEN = Set.of(5, 6, 17, 47, 53, 54, 58, 72, 84, 85);
    private static final Set<Integer> ALSO_BURNS = Set.of(65, 268, 269, 270, 271, 290, 323, 261, 281, 324, 346);
    private static final int WOOD_TICKS = 300;
    private static final int OTHER_TICKS = 200;
    private static final int COOKING_TICKS = 200;

    record Position(int x, int y, int z) {
    }

    private final List<Position> blocks = new ArrayList<>();
    private final int clicked;
    private final boolean furnace;
    private final boolean workbench;
    private final ByteBuf click;

    private int window = NOWHERE;
    private int windowSlots;
    private int first;
    private boolean suspended;

    private final int[] bars = new int[3];
    private boolean barsMoved;

    private final int id;
    private int[] change;

    private OpenContainer(int x, int y, int z, ByteBuf click, ContainerBlocks world) {
        id = world.at(x, y, z);
        furnace = ContainerBlocks.isFurnace(id);
        workbench = id == ContainerBlocks.WORKBENCH;
        this.click = click;
        blocks.add(new Position(x, y, z));
        if (!furnace && !workbench) {
            for (int[] side : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
                if (world.at(x + side[0], y, z + side[1]) == ContainerBlocks.CHEST) {
                    blocks.add(side[0] + side[1] < 0 ? 0 : blocks.size(), new Position(x + side[0], y, z + side[1]));
                }
            }
        }
        clicked = blocks.indexOf(new Position(x, y, z));
    }

    static OpenContainer at(int x, int y, int z, ByteBuf click, ContainerBlocks world) {
        return world.at(x, y, z) == 0 ? null : new OpenContainer(x, y, z, click, world);
    }

    boolean isSame(OpenContainer other) {
        return other != null && blocks.equals(other.blocks);
    }

    int size() {
        return workbench ? WORKBENCH_SIZE : furnace ? FURNACE_SIZE : blocks.size() * CHEST_SIZE;
    }

    boolean isWorkbench() {
        return workbench;
    }

    boolean open(int window, int type, int slots) {
        if (type != (workbench ? WORKBENCH_WINDOW : furnace ? FURNACE_WINDOW : CHEST_WINDOW)) {
            return false;
        }
        this.window = window;
        suspended = false;
        windowSlots = workbench ? WORKBENCH_SIZE : slots;
        first = furnace || workbench || slots <= CHEST_SIZE || clicked + 1 < blocks.size() ? clicked : Math.max(0, clicked - 1);
        return true;
    }

    boolean isOpen() {
        return window != NOWHERE;
    }

    int window() {
        return window;
    }

    void suspend() {
        window = NOWHERE;
        suspended = true;
    }

    boolean isSuspended() {
        return suspended;
    }

    void resume(LegacyPacketBuffer out) {
        suspended = false;
        out.add(click.duplicate());
    }

    int slot(int windowSlot) {
        final int slot = first * CHEST_SIZE + windowSlot;
        return furnace ? windowSlot : slot < size() ? slot : NOWHERE;
    }

    int windowSlot(int slot) {
        final int windowSlot = furnace ? slot : slot - first * CHEST_SIZE;
        return windowSlot >= 0 && windowSlot < windowSlots ? windowSlot : NOWHERE;
    }

    int playerWindowSlot(int slot) {
        return slot < FIRST_PLAYER_SLOT ? NOWHERE : windowSlots + slot - FIRST_PLAYER_SLOT;
    }

    boolean takes(int slot, Stack stack) {
        return isOpen() && windowSlot(slot) != NOWHERE && !workbench
                && (!furnace || slot != RESULT && (slot != FUEL || burningTicks(stack) != OTHER_TICKS || ALSO_BURNS.contains(stack.id())));
    }

    boolean isResult(int slot) {
        return furnace && slot == RESULT;
    }

    int slotsOf(int x, int y, int z) {
        final int block = blocks.indexOf(new Position(x, y, z));
        return block < 0 || workbench ? NOWHERE : block * CHEST_SIZE;
    }

    int blockSize() {
        return furnace ? FURNACE_SIZE : CHEST_SIZE;
    }

    void setBar(int id, int value) {
        if (furnace && id >= 0 && id < bars.length && bars[id] != value) {
            bars[id] = value;
            barsMoved = true;
        }
    }

    boolean barsMoved() {
        return barsMoved;
    }

    void write(Stack[] all, boolean[] dirty, ContainerBlocks world, LegacyPacketBuffer out) {
        for (int i = 0; i < blocks.size() && !workbench; i++) {
            final Position at = blocks.get(i);
            final int from = i * CHEST_SIZE;
            final int id = world.at(at.x, at.y, at.z);
            if (furnace ? !ContainerBlocks.isFurnace(id) : id != ContainerBlocks.CHEST) {
                continue;
            }
            boolean needed = dirty == null || furnace && barsMoved;
            for (int slot = from; slot < from + blockSize() && !needed; slot++) {
                needed = dirty[slot];
            }
            if (!needed) {
                continue;
            }
            final Stack[] slots = Arrays.copyOfRange(all, from, from + blockSize());
            final ByteBuf o = out.begin(0x3B).writeInt(at.x).writeShort(at.y).writeInt(at.z);
            if (furnace) {
                final int left = bars[2] <= 0 ? 0 : (int) ((long) bars[1] * burningTicks(slots[FUEL]) / bars[2]);
                ContainerData.writeFurnace(at.x, at.y, at.z, slots, Math.clamp(left, 0, Short.MAX_VALUE),
                        Math.clamp(bars[0], 0, COOKING_TICKS), o);
            } else {
                ContainerData.writeChest(at.x, at.y, at.z, slots, o);
            }
        }
        barsMoved = false;
    }

    private static int burningTicks(Stack fuel) {
        return switch (fuel.id()) {
            case COAL -> 1600;
            case STICK -> 100;
            case LAVA_BUCKET -> 20_000;
            default -> WOODEN.contains(fuel.id()) ? WOOD_TICKS : OTHER_TICKS;
        };
    }

    boolean keep(int x, int y, int z, int id, int metadata) {
        if (furnace && blocks.getFirst().equals(new Position(x, y, z)) && ContainerBlocks.isFurnace(id)) {
            change = new int[] {id, metadata};
            return true;
        }
        return false;
    }

    int id() {
        return id;
    }

    void close(ContainerBlocks world, LegacyPacketBuffer out) {
        Arrays.fill(bars, 0);
        final Stack[] nothing = new Stack[size()];
        Arrays.fill(nothing, Stack.EMPTY);
        write(nothing, null, world, out);
        final Position at = blocks.getFirst();
        if (change != null && ContainerBlocks.isFurnace(world.at(at.x, at.y, at.z))) {
            out.begin(0x35).writeInt(at.x).writeByte(at.y).writeInt(at.z).writeByte(change[0]).writeByte(change[1]);
        }
    }
}
