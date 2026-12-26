package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolb1_0_1_1_1Toa1_2_3_5_1_2_6 implements LegacyStep {

    private static final int EGG = 62;
    private static final int SNOWBALL = 61;
    private static final Set<Integer> OBJECTS = Set.of(1, 10, 11, 12, 50, 60, SNOWBALL, 90);

    private static final int PLAYER_WINDOW = 0;
    private static final int NO_WINDOW = -1;
    private static final int PLAYER_SLOTS = 36;
    private static final int FIRST_PLAYER_SLOT = 9;
    private static final int HAND = 0;

    private static final int NO_BLOCK = 255;
    private static final int BROKEN_OFF = 2;
    private static final int BROKEN = 3;
    private static final int DROP_ITEM = 4;

    private static final int SWING = 1;

    private static final int MAX_HEALTH = Byte.MAX_VALUE;

    private final ContainerBlocks world;
    private final boolean respawns;
    private final AlphaInventory inventory;
    private int slot;

    private boolean loggedIn;
    private int serverPlayer;
    private int clientPlayer;
    private boolean respawned;

    private final Set<Integer> entities = new HashSet<>();
    private final Set<Integer> players = new HashSet<>();
    private final Set<Long> chunks = new HashSet<>();

    private final Queue<Integer> closing = new ArrayDeque<>();
    private final Queue<int[]> refused = new ArrayDeque<>();
    private int window = PLAYER_WINDOW;
    private int windowSize;

    private final Deque<ByteBuf> waiting = new ArrayDeque<>();
    private boolean opening;
    private int openingSince;
    private final Queue<ByteBuf> waitingBlocks = new ArrayDeque<>();

    private float yaw;
    private float pitch;
    private ByteBuf position;
    private int positionSince;

    public Protocolb1_0_1_1_1Toa1_2_3_5_1_2_6(ContainerBlocks world, boolean respawns) {
        this.world = world;
        this.respawns = respawns;
        inventory = new AlphaInventory(world);
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (id != 0x67 && id != 0x68 && id != 0x69 && inventory.isDue()) { // several of those may follow each other
            inventory.write(out);
        }
        if (id != 0x01 && id != 0x04 && id != 0x09) {
            respawned = false;
        }
        switch (id) {
            case 0x01 -> login(packet, out);
            case 0x05 -> { // equipment: int entity, short slot, short item
                final int entity = packet.getInt(base + 1);
                if (packet.getShort(base + 5) == HAND && players.contains(entity)) { // the client expects a player
                    out.begin(0x10).writeInt(swap(entity)).writeShort(Math.max(0, packet.getShort(base + 7)));
                }
            }
            case 0x08 -> { // health: short
                final int health = Math.clamp(packet.getShort(base + 1), 0, MAX_HEALTH);
                inventory.setDead(health == 0);
                out.begin(0x08).writeByte(health);
            }
            case 0x09 -> { // respawn
                newPlayer();
                if (!respawned) {
                    respawned = true;
                    out.begin(0x09);
                }
            }
            case 0x0D -> { // position and look: double x, double stance, double y, double z, float yaw, float pitch, bool
                position = Unpooled.copiedBuffer(packet);
                positionSince = inventory.now();
                out.add(packet);
            }
            case 0x12, 0x1C, 0x1E, 0x1F, 0x20, 0x21, 0x22, 0x26 -> withEntity(packet, out); // int entity, ...
            case 0x14 -> { // spawn player: int entity, ...
                entities.add(packet.getInt(base + 1));
                players.add(packet.getInt(base + 1));
                withEntity(packet, out);
            }
            case 0x15, 0x18 -> spawn(packet, out); // item, mob: int entity, ...
            case 0x16, 0x27 -> withEntities(packet, out); // collect item, attach entity: int entity, int entity
            case 0x17 -> { // spawn object: int entity, byte type, 3 ints
                final int type = packet.getUnsignedByte(base + 5);
                final int shown = type == EGG ? SNOWBALL : type;
                if (OBJECTS.contains(shown)) {
                    spawn(packet, out);
                    out.buf().setByte(out.buf().writerIndex() - 3 * Integer.BYTES - 1, shown);
                }
            }
            case 0x1D -> { // destroy entity: int entity
                entities.remove(packet.getInt(base + 1));
                players.remove(packet.getInt(base + 1));
                withEntity(packet, out);
            }
            case 0x32 -> { // pre-chunk: int x, int z, bool load
                final long chunk = chunk(packet.getInt(base + 1), packet.getInt(base + 5));
                if (packet.getBoolean(base + 9)) {
                    chunks.add(chunk);
                } else {
                    chunks.remove(chunk);
                }
                out.add(packet);
            }
            case 0x34 -> changes(packet, out);
            case 0x35 -> { // block change: int x, byte y, int z, byte id, byte metadata
                final OpenContainer open = inventory.container();
                if (open == null || !open.keep(packet.getInt(base + 1), packet.getUnsignedByte(base + 5), packet.getInt(base + 6),
                        packet.getUnsignedByte(base + 10), packet.getByte(base + 11))) {
                    out.add(packet);
                }
            }
            case 0x64 -> { // open window: byte window, byte type, string title, byte slots
                window = packet.getByte(base + 1);
                windowSize = 0;
                final OpenContainer open = inventory.container();
                if (open == null || open.isOpen()
                        || !open.open(window, packet.getByte(base + 2), packet.getUnsignedByte(packet.writerIndex() - 1))) {
                    inventory.leaveContainer();
                    closing.add(window);
                }
            }
            case 0x65 -> { // close window: byte window; a Beta client would answer
                final int closed = packet.getByte(base + 1);
                if (closed == PLAYER_WINDOW) {
                    closing.add(PLAYER_WINDOW);
                } else if (isContainer(closed)) {
                    inventory.leaveContainer();
                }
            }
            case 0x67 -> { // set slot: byte window, short slot, short item, [byte count, byte damage]
                final int from = packet.getByte(base + 1);
                final int item = packet.getShort(base + 4);
                final Stack stack = item < 0 ? Stack.EMPTY : new Stack(item, packet.getByte(base + 6), packet.getByte(base + 7));
                if (from == NO_WINDOW) {
                    inventory.setPointer(stack);
                } else {
                    inventory.set(slot(from, packet.getShort(base + 2)), stack, true);
                }
            }
            case 0x68 -> { // window items: byte window, short count, items
                packet.skipBytes(1);
                final int from = packet.readByte();
                final int count = packet.readShort();
                if (from == window) {
                    windowSize = count;
                }
                for (int i = 0; i < count; i++) {
                    inventory.set(slot(from, i), Stack.read(packet), false);
                }
            }
            case 0x69 -> { // furnace progress: byte window, short bar, short value
                if (isContainer(packet.getByte(base + 1))) {
                    inventory.container().setBar(packet.getShort(base + 2), packet.getShort(base + 4));
                }
            }
            case 0x6A -> { // transaction: byte window, short number, bool accepted
                final short number = packet.getShort(base + 2);
                final boolean accepted = packet.getBoolean(base + 4);
                inventory.confirm(number, accepted);
                if (!accepted) {
                    refused.add(new int[] {packet.getByte(base + 1), number});
                }
            }
            case 0x82 -> { // sign: int x, short y, int z, 4 strings
                packet.skipBytes(1);
                final int x = packet.readInt();
                final int y = packet.readShort();
                final int z = packet.readInt();
                final String[] lines = new String[SignData.LINES];
                for (int i = 0; i < lines.length; i++) {
                    lines[i] = LegacyTypes.readUtf(packet);
                }
                SignData.write(x, y, z, lines, out.begin(0x3B).writeInt(x).writeShort(y).writeInt(z));
            }
            default -> out.add(packet);
        }
    }

    private void changes(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int start = out.buf().writerIndex();
        out.add(packet);
        final OpenContainer open = inventory.container();
        final int count = packet.getShort(base + 9);
        for (int i = 0; open != null && i < count; i++) {
            final int at = packet.getUnsignedShort(base + 11 + 2 * i);
            final int id = 11 + 2 * count + i;
            if (open.keep(packet.getInt(base + 1) * 16 + (at >> 12), at & 0xFF, packet.getInt(base + 5) * 16 + (at >> 8 & 0xF),
                    packet.getUnsignedByte(base + id), packet.getByte(base + id + count))) {
                out.buf().setByte(start + id, open.id());
            }
        }
    }

    private void login(ByteBuf packet, LegacyPacketBuffer out) {
        serverPlayer = packet.getInt(packet.readerIndex() + 1);
        newPlayer();
        if (!loggedIn) {
            loggedIn = true;
            clientPlayer = serverPlayer;
            out.add(packet);
            return;
        }
        for (int entity : entities) {
            out.begin(0x1D).writeInt(entity);
        }
        for (long chunk : chunks) {
            out.begin(0x32).writeInt((int) (chunk >> 32)).writeInt((int) chunk).writeBoolean(false);
        }
        entities.clear();
        players.clear();
        chunks.clear();
    }

    private void newPlayer() {
        inventory.newPlayer(respawns);
        slot = 0;
        window = PLAYER_WINDOW;
        waiting.clear();
        opening = false;
        waitingBlocks.clear();
        position = null;
        closing.removeIf(id -> id != PLAYER_WINDOW); // the server has closed them itself
    }

    private static long chunk(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private boolean isContainer(int id) {
        final OpenContainer open = inventory.container();
        return open != null && open.isOpen() && open.window() == id;
    }

    private int slot(int from, int slot) {
        if (from == PLAYER_WINDOW) {
            return slot < AlphaInventory.SIZE ? slot : -1; // newer servers have more
        }
        if (isContainer(from) && inventory.container().windowSlot(inventory.container().slot(slot)) == slot) {
            return AlphaInventory.SIZE + inventory.container().slot(slot);
        }
        final int index = slot - (windowSize - PLAYER_SLOTS);
        return from == window && windowSize >= PLAYER_SLOTS && index >= 0 ? FIRST_PLAYER_SLOT + index : -1;
    }

    private void spawn(ByteBuf packet, LegacyPacketBuffer out) {
        final int entity = packet.getInt(packet.readerIndex() + 1);
        entities.add(entity);
        players.remove(entity);
        withEntity(packet, out);
    }

    @Override
    public void answer(LegacyPacketBuffer out) {
        if (inventory.isDue()) {
            inventory.write(out);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        for (Integer id = closing.poll(); id != null; id = closing.poll()) {
            out.begin(0x65).writeByte(id);
        }
        for (int[] number = refused.poll(); number != null; number = refused.poll()) {
            out.begin(0x6A).writeByte(number[0]).writeShort(number[1]).writeBoolean(true);
        }
        translate(packet, out);
        inventory.act(out);
        while (waiting.size() > (opening ? 1 : 0) && inventory.isNextUseKnown()) {
            place(waiting.poll(), inventory.useNext(), out);
        }
        if (opening && waiting.size() == 1 && (!inventory.isUnsettled() || inventory.isKnown(openingSince))) {
            inventory.giveUp();
            opening = false;
            open(waiting.poll(), out);
            for (ByteBuf block = waitingBlocks.poll(); block != null; block = waitingBlocks.poll()) {
                tileEntity(block, out);
            }
        }
    }

    private void translate(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x05 -> { // inventory: int part, short count, items
                packet.skipBytes(1);
                inventory.report(packet);
                tellSlot(out);
            }
            case 0x07 -> { // use entity: int player, int entity, bool left click
                sign();
                inventory.use();
                withEntities(packet, out);
            }
            case 0x0A, 0x0B -> tick(packet, out); // one of these every tick
            case 0x0C -> { // look: float yaw, float pitch, bool
                look(packet.getFloat(base + 1), packet.getFloat(base + 5));
                tick(packet, out);
            }
            case 0x0D -> { // position and look, as above
                if (position != null && packet.getLong(base + 1) == position.getLong(1) && packet.getLong(base + 25) == position.getLong(25)
                        && packet.getLong(base + 33) == position.getLong(33)) { // the server's own x, z, yaw and pitch
                    inventory.measured(inventory.now() - positionSince);
                    yaw = position.getFloat(33);
                    pitch = position.getFloat(37);
                    position = null;
                }
                look(packet.getFloat(base + 33), packet.getFloat(base + 37));
                tick(packet, out);
            }
            case 0x0E -> { // digging: byte status, int x, byte y, int z, byte face
                final int status = packet.getByte(base + 1);
                if (status != BROKEN_OFF) {
                    sign();
                }
                if (status == BROKEN) { // and maybe the tool, too
                    inventory.use();
                }
                out.add(packet);
            }
            case 0x0F -> { // placement: short item (-1: none), int x, byte y, int z, byte direction
                sign();
                final int item = Math.max(0, packet.getShort(base + 1));
                inventory.hold(item);
                tellSlot(out);
                final boolean onBlock = packet.getUnsignedByte(base + 12) != NO_BLOCK;
                if (!isOnContainer(packet)) {
                    if (item != 0 && (!waiting.isEmpty() || !inventory.isInHand(item, onBlock))) {
                        inventory.useLater(item, onBlock);
                        waiting.add(Unpooled.copiedBuffer(packet));
                        return;
                    }
                    if (item != 0) {
                        inventory.use(item, onBlock);
                    }
                    place(packet, item == 0 ? inventory.emptySlot() : inventory.slot(), out);
                    return;
                }
                inventory.act(out);
                if (inventory.reopen(OpenContainer.at(packet.getInt(base + 3), packet.getUnsignedByte(base + 7),
                        packet.getInt(base + 8), null, world))) {
                    return;
                }
                if (opening) {
                    waiting.removeLast();
                }
                if (inventory.isUnsettled() || !waiting.isEmpty()) {
                    waiting.add(Unpooled.copiedBuffer(packet));
                    opening = true;
                    openingSince = inventory.now();
                } else {
                    open(packet, out);
                }
            }
            case 0x10 -> { // held item: int entity (always 0), short item (0: none)
                inventory.hold(packet.getShort(base + 5));
                tellSlot(out);
            }
            case 0x12 -> { // animation: int entity, byte animation
                if (packet.getByte(base + 5) == SWING) {
                    sign();
                }
                withEntity(packet, out);
            }
            case 0x15 -> { // an item the client dropped: int entity, short item, byte count, 3 ints, 3 bytes
                if (inventory.drop(packet.getShort(base + 5), packet.getByte(base + 7))) {
                    out.begin(0x0E).writeByte(DROP_ITEM).writeZero(4 + 1 + 4 + 1);
                }
            }
            case 0x3B -> tileEntity(packet, out);
            default -> out.add(packet);
        }
    }

    private void tick(ByteBuf packet, LegacyPacketBuffer out) {
        inventory.tick();
        tellSlot(out);
        out.add(packet);
    }

    private void look(float yaw, float pitch) {
        if (yaw != this.yaw || pitch != this.pitch) {
            this.yaw = yaw;
            this.pitch = pitch;
            sign();
        }
    }

    private void sign() {
        inventory.sign();
        if (opening && inventory.now() != openingSince) { // so it has closed that one already
            opening = false;
            waiting.removeLast();
            for (ByteBuf block = waitingBlocks.poll(); block != null; block = waitingBlocks.poll()) {
                inventory.empty(block.getInt(1), block.getShort(5), block.getInt(7));
            }
        }
    }

    private boolean isOnContainer(ByteBuf packet) {
        final int base = packet.readerIndex();
        return packet.getUnsignedByte(base + 12) != NO_BLOCK
                && world.at(packet.getInt(base + 3), packet.getUnsignedByte(base + 7), packet.getInt(base + 8)) != 0;
    }

    private void open(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int start = out.buf().writerIndex();
        place(in, inventory.slot(), out);
        final OpenContainer opened = OpenContainer.at(in.getInt(base + 3), in.getUnsignedByte(base + 7), in.getInt(base + 8),
                out.buf().copy(start, out.buf().writerIndex() - start), world);
        if (opened != null) { // else it is gone by now
            inventory.open(opened);
        }
    }

    private void place(ByteBuf in, int with, LegacyPacketBuffer out) {
        if (slot != with) {
            slot = with;
            out.begin(0x10).writeShort(with);
        }
        final int base = in.readerIndex();
        final int item = in.getShort(base + 1);
        final ByteBuf o = out.begin(0x0F).writeBytes(in, base + 3, 10).writeShort(item);
        if (item >= 0) {
            final Stack stack = inventory.hotbar(with);
            final boolean known = stack.id() == item;
            o.writeByte(known ? stack.count() : 1).writeByte(known ? Math.min(stack.damage(), Byte.MAX_VALUE) : 0);
        }
    }

    private void tileEntity(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final ByteBuf data = SavedData.unpack(packet.slice(base + 13, packet.getUnsignedShort(base + 11)));
        if (data == null) {
            return;
        }
        final String[] lines = SignData.read(data.duplicate());
        if (lines != null) {
            final ByteBuf o = out.begin(0x82).writeBytes(packet, base + 1, 10);
            for (String line : lines) {
                LegacyTypes.writeUtf(o, line);
            }
        } else if (opening) { // in a window the server does not know of yet
            waitingBlocks.add(Unpooled.copiedBuffer(packet));
        } else {
            inventory.report(packet.getInt(base + 1), packet.getShort(base + 5), packet.getInt(base + 7), data);
        }
    }

    private void tellSlot(LegacyPacketBuffer out) {
        if (slot != inventory.slot()) {
            slot = inventory.slot();
            out.begin(0x10).writeShort(slot);
        }
    }

    private int swap(int entity) {
        return entity == serverPlayer ? clientPlayer : entity == clientPlayer ? serverPlayer : entity;
    }

    private void withEntity(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        out.begin(in.getUnsignedByte(base)).writeInt(swap(in.getInt(base + 1))).writeBytes(in, base + 5, in.readableBytes() - 5);
    }

    private void withEntities(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        out.begin(in.getUnsignedByte(base)).writeInt(swap(in.getInt(base + 1))).writeInt(swap(in.getInt(base + 5)))
                .writeBytes(in, base + 9, in.readableBytes() - 9);
    }
}
