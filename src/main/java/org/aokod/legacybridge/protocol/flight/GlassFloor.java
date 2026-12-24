package org.aokod.legacybridge.protocol.flight;

import io.netty.buffer.ByteBuf;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class GlassFloor implements LegacyStep {

    private static final int AIR = 0;
    private static final int GLASS = 20;

    private static final int REACH = 2;
    private static final int REACH_OLD = 3;

    private static final double HALF_WIDTH = 0.3;
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;
    private static final double JUMP = 0.3;
    private static final double STEP = 0.4;
    private static final double EPSILON = 1.0E-3;
    private static final double RIDING = -500;

    private static final int DOUBLE_SNEAK = 8;
    private static final int DOUBLE_JUMP = 20;
    private static final double SAME_PLACE = 0.2;
    private static final int TELEPORT_TICKS = 40;
    private static final int START_TICKS = 2;

    private static final int SNEAK = 1;
    private static final int STAND_UP = 2;
    private static final int FINISH_DIGGING = 2;
    private static final int NO_FACE = 255;

    private static final int PING_TICKS = 20;
    private static final int UNKNOWN_LEAD = 4;
    private static final int MAX_LEAD = 9;
    private static final int PING_NUMBERS = 256;
    private static final int MAX_TRANSACTIONS = 64;

    private record Transaction(int window, int number, boolean ours, int ticks, int ping) {
    }

    private final OpenAir air;
    private final Takeoff takeoff;

    private int player;
    private int dimension;
    private boolean invulnerable;
    private boolean mayFly;
    private boolean creative;

    private boolean active;
    private boolean starting;
    private int top;
    private final Set<Long> glass = new LinkedHashSet<>();
    private final Set<Long> wrong = new LinkedHashSet<>();
    private boolean due;

    private int ticks;
    private boolean known;
    private double x;
    private double y;
    private double z;
    private double motionX;
    private double motionY;
    private double motionZ;
    private int airTicks;
    private double groundY;
    private int lastJump = -DOUBLE_JUMP - 1;
    private double jumpedFrom;
    private double walked;
    private boolean jumping;
    private boolean sinking;
    private boolean sneaking;
    private int lastSneak = -DOUBLE_SNEAK - 1;
    private boolean sinkDue;
    private int teleporting;

    private final Deque<Transaction> transactions = new ArrayDeque<>();
    private int pings;
    private int lastPing = -PING_TICKS;
    private int answered;
    private int lowered;
    private int lead = UNKNOWN_LEAD;

    public GlassFloor(OpenAir air, Takeoff takeoff) {
        this.air = air;
        this.takeoff = takeoff;
    }

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (id == 0xCA) { // player abilities: invulnerable, flying, may fly, creative
            abilities(packet.getBoolean(base + 1), packet.getBoolean(base + 2), packet.getBoolean(base + 3),
                    packet.getBoolean(base + 4));
            return;
        }
        out.add(packet);
        switch (id) {
            case 0x01 -> { // login: int entity, ..., byte dimension
                player = packet.getInt(base + 1);
                dimension = packet.getByte(packet.writerIndex() - 1);
                mayFly = false;
                newPlayer();
                glass.clear();
                wrong.clear();
            }
            case 0x09 -> { // respawn: byte dimension
                newPlayer();
                if (packet.getByte(base + 1) != dimension) { // else the client keeps its world
                    dimension = packet.getByte(base + 1);
                    glass.clear();
                    wrong.clear();
                }
            }
            case 0x0D -> teleport(packet.getDouble(base + 1), packet.getDouble(base + 17), packet.getDouble(base + 25), out);
            case 0x27 -> { // attach entity: int entity, int vehicle
                if (packet.getInt(base + 1) == player && packet.getInt(base + 5) != -1) {
                    stop();
                }
            }
            case 0x32 -> { // pre-chunk: int x, int z, bool load
                final int chunkX = packet.getInt(base + 1);
                final int chunkZ = packet.getInt(base + 5);
                forgetColumn(chunkX, chunkZ, 0, OpenAir.HEIGHT);
            }
            case 0x33 -> { // map chunk: int x, short y, int z, 3 bytes size - 1, ...
                final int bottom = packet.getShort(base + 5);
                forgetColumn(packet.getInt(base + 1) >> 4, packet.getInt(base + 7) >> 4, bottom,
                        bottom + packet.getUnsignedByte(base + 12) + 1);
            }
            case 0x34 -> { // multi block change: int chunk x, int chunk z, short count, a short for each position, ...
                final int cornerX = packet.getInt(base + 1) << 4;
                final int cornerZ = packet.getInt(base + 5) << 4;
                final int count = packet.getShort(base + 9);
                for (int i = 0; i < count; i++) {
                    final int position = packet.getUnsignedShort(base + 11 + i * 2);
                    forget(cornerX | position >> 12, position & 0xFF, cornerZ | position >> 8 & 0xF);
                }
            }
            // block change: int x, byte y, int z, ...
            case 0x35 -> forget(packet.getInt(base + 1), packet.getUnsignedByte(base + 5), packet.getInt(base + 6));
            case 0x3C -> { // explosion: 3 doubles, float size, int count, 3 bytes for each block the client destroys
                final int centerX = (int) packet.getDouble(base + 1);
                final int centerY = (int) packet.getDouble(base + 9);
                final int centerZ = (int) packet.getDouble(base + 17);
                final int count = packet.getInt(base + 29);
                for (int i = 0; i < count; i++) {
                    final int at = base + 33 + i * 3;
                    forget(centerX + packet.getByte(at), centerY + packet.getByte(at + 1), centerZ + packet.getByte(at + 2));
                }
            }
            case 0x6A -> { // transaction: byte window, short number, bool accepted
                if (!packet.getBoolean(base + 4)) {
                    sent(new Transaction(packet.getByte(base + 1), packet.getShort(base + 2), false, 0, 0));
                }
            }
            default -> {
            }
        }
    }

    private void abilities(boolean invulnerable, boolean flying, boolean mayFly, boolean creative) {
        this.invulnerable = invulnerable;
        this.mayFly = mayFly;
        this.creative = creative;
        if (!mayFly || !flying) {
            stop();
        } else if (!active) {
            starting = true;
            airTicks = 0;
        }
    }

    private void newPlayer() {
        stop();
        known = false;
        teleporting = 0;
        sneaking = false;
        sinkDue = false;
        lastJump = ticks - DOUBLE_JUMP - 1;
        motionX = motionY = motionZ = 0;
    }

    private void teleport(double toX, double toY, double toZ, LegacyPacketBuffer out) {
        known = true;
        x = toX;
        y = toY;
        z = toZ;
        motionX = motionY = motionZ = 0;
        groundY = toY;
        airTicks = 0;
        teleporting = TELEPORT_TICKS;
        if (active) {
            jumping = false;
            sinking = false;
            top = floorAt(toY);
            move(out);
        }
    }

    private void forget(int blockX, int blockY, int blockZ) {
        glass.remove(cell(blockX, blockY, blockZ));
    }

    private void forgetColumn(int chunkX, int chunkZ, int from, int to) {
        glass.removeIf(cell -> cellX(cell) >> 4 == chunkX && cellZ(cell) >> 4 == chunkZ && cellY(cell) >= from && cellY(cell) < to);
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        switch (id) {
            case 0x0A, 0x0B, 0x0C, 0x0D -> { // one of these every tick
                out.add(packet);
                moved(id, packet, out);
            }
            case 0x0E -> { // digging: byte status, int x, byte y, int z, byte face
                final int status = packet.getUnsignedByte(base + 1);
                final long cell = cell(packet.getInt(base + 2), packet.getUnsignedByte(base + 6), packet.getInt(base + 7));
                if (status > FINISH_DIGGING || !glass.contains(cell)) {
                    out.add(packet);
                } else if (status == FINISH_DIGGING) { // broken, for the client; it gets it back
                    glass.remove(cell);
                    due = true;
                }
            }
            case 0x0F -> { // block placement: int x, byte y, int z, byte direction, item
                out.add(packet);
                placed(packet.getInt(base + 1), packet.getUnsignedByte(base + 5), packet.getInt(base + 6),
                        packet.getUnsignedByte(base + 10));
            }
            case 0x13 -> { // entity action: int entity, byte action
                out.add(packet);
                final int action = packet.getByte(base + 5);
                if (action == SNEAK) {
                    sneaked(out);
                } else if (action == STAND_UP) {
                    sneaking = false;
                }
            }
            case 0x6A -> { // transaction: byte window, short number, bool accepted
                if (!confirmed(packet.getByte(base + 1), packet.getShort(base + 2))) {
                    out.add(packet);
                }
            }
            default -> out.add(packet);
        }
    }

    private void placed(int blockX, int blockY, int blockZ, int face) {
        if (face == NO_FACE || !glass.contains(cell(blockX, blockY, blockZ))) {
            return;
        }
        final int besideX = blockX + (face == 4 ? -1 : face == 5 ? 1 : 0);
        final int besideY = blockY + (face == 0 ? -1 : face == 1 ? 1 : 0);
        final int besideZ = blockZ + (face == 2 ? -1 : face == 3 ? 1 : 0);
        if (air.isAir(besideX, besideY, besideZ)) {
            wrong.add(cell(besideX, besideY, besideZ));
            due = true;
        }
    }

    private void sneaked(LegacyPacketBuffer out) {
        if (!mayFly) {
            return;
        }
        final boolean twice = takeoff == Takeoff.SNEAK && ticks - lastSneak <= DOUBLE_SNEAK;
        lastSneak = twice ? ticks - DOUBLE_SNEAK - 1 : ticks;
        if (!twice) {
            sneaking = true;
            sinkDue = true;
            return;
        }
        if (active) {
            stop();
            tell(false, out);
        } else if (known) {
            start();
            tell(true, out);
        }
    }

    private void jumped(LegacyPacketBuffer out) {
        if (ticks - lastJump <= DOUBLE_JUMP && walked < SAME_PLACE && Math.abs(groundY - jumpedFrom) < EPSILON) {
            start();
            top = floorAt(groundY); // goes up with this jump
            tell(true, out);
        }
        lastJump = ticks;
        jumpedFrom = groundY;
        walked = 0;
    }

    private void start() {
        active = true;
        starting = false;
        jumping = false;
        sinking = false;
        sneaking = false;
        sinkDue = false;
        top = airTicks == 0 ? floorAt(y) : fallsTo();
        due = true;
    }

    private void stop() {
        active = false;
        starting = false;
        due = true;
    }

    private void tell(boolean flying, LegacyPacketBuffer out) {
        out.begin(0xCA).writeBoolean(invulnerable).writeBoolean(flying).writeBoolean(mayFly).writeBoolean(creative);
    }

    private void moved(int id, ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final boolean hasPosition = id == 0x0B || id == 0x0D;
        final double newX = hasPosition ? in.getDouble(base + 1) : x;
        final double newY = hasPosition ? in.getDouble(base + 9) : y;
        final double newZ = hasPosition ? in.getDouble(base + 25) : z;
        final boolean onGround = in.getBoolean(in.writerIndex() - 1);
        ticks++;
        due = true;
        if (newY < RIDING) {
            if (active) {
                stop();
                tell(false, out);
            }
            known = false;
            return;
        }
        if (teleporting > 0) {
            final boolean arrived = id == 0x0D && Math.abs(newX - x) < EPSILON && Math.abs(newY - y) < EPSILON
                    && Math.abs(newZ - z) < EPSILON;
            teleporting = arrived ? 0 : teleporting - 1;
            return;
        }
        if (!known && !hasPosition) {
            return;
        }
        motionX = known ? newX - x : 0;
        motionY = known ? newY - y : 0;
        motionZ = known ? newZ - z : 0;
        known = true;
        x = newX;
        y = newY;
        z = newZ;
        walked += Math.hypot(motionX, motionZ);
        if (takeoff == Takeoff.JUMP && mayFly && !active && !onGround && airTicks == 0 && motionY > JUMP) {
            jumped(out);
        }
        airTicks = onGround ? 0 : airTicks + 1;
        if (starting) {
            if (onGround) { // flying ends on the ground
                starting = false;
                tell(false, out);
            } else if (airTicks >= START_TICKS) {
                start();
            }
        }
        if (!active) {
            groundY = onGround ? y : groundY;
        } else if (onGround) {
            stands(out);
        } else {
            airborne();
        }
    }

    private void stands(LegacyPacketBuffer out) {
        if (answered < lowered) {
            return; // on what has been taken away since
        }
        groundY = y;
        jumping = false;
        final boolean onGlass = isOnGlass();
        final boolean sneaked = sneaking || sinkDue;
        if (!onGlass && (sinking || sneaked && takeoff != Takeoff.SNEAK)) { // back on the ground
            stop();
            tell(false, out);
            return;
        }
        sinking = false;
        top = floorAt(y);
        if (sneaked && onGlass && top > 1) {
            top--;
            sinking = true;
            lowered = pings + 1; // goes out with the change
        }
        sinkDue = false;
    }

    private void airborne() {
        if (motionY > 0) {
            if (!jumping && !sinking && y > groundY + JUMP) {
                jumping = true;
                final int above = floorAt(groundY) + 1;
                if (hasRoom(above)) {
                    top = above;
                }
            }
            return;
        }
        if (jumping && y < top - EPSILON && top > floorAt(groundY)) { // did not get that high
            top = floorAt(groundY);
        }
        final int landing = fallsTo();
        if (y < top - EPSILON || landing > top) { // missed the floor, or was thrown far above it
            top = landing;
        }
    }

    private static int floorAt(double height) {
        return Math.max(1, Math.min(OpenAir.HEIGHT, (int) Math.floor(height + STEP)));
    }

    private int fallsTo() {
        return Math.max(1, Math.min(OpenAir.HEIGHT, (int) Math.floor(heightIn(lead))));
    }

    private double heightIn(int ticks) {
        double height = y;
        double motion = motionY;
        for (int i = 0; i < ticks; i++) {
            motion = (motion - GRAVITY) * DRAG;
            height += motion;
        }
        return height;
    }

    private boolean hasRoom(int newTop) {
        if (newTop > OpenAir.HEIGHT) {
            return false;
        }
        for (long cell : under(x, z, newTop)) {
            for (int up = 0; up < 2; up++) {
                if (newTop + up < OpenAir.HEIGHT && !air.isAir(cellX(cell), newTop + up, cellZ(cell))) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isOnGlass() {
        for (long cell : under(x, z, (int) Math.ceil(y - EPSILON) - 1)) {
            if (glass.contains(cell)) {
                return true;
            }
        }
        return false;
    }

    private static Set<Long> under(double centerX, double centerZ, int blockY) {
        final Set<Long> cells = new LinkedHashSet<>();
        for (int side = 0; side < 4; side++) {
            cells.add(cell(block(centerX + ((side & 1) == 0 ? -HALF_WIDTH : HALF_WIDTH)), blockY,
                    block(centerZ + ((side & 2) == 0 ? -HALF_WIDTH : HALF_WIDTH))));
        }
        return cells;
    }

    @Override
    public void answer(LegacyPacketBuffer out) {
        if (due && teleporting == 0) {
            due = false;
            move(out);
        }
        if (mayFly && known && (pings < lowered || pings == answered && ticks - lastPing >= PING_TICKS)) {
            ping(out);
        }
    }

    private void move(LegacyPacketBuffer out) {
        for (long cell : wrong) {
            if (!glass.contains(cell) && air.isAir(cellX(cell), cellY(cell), cellZ(cell))) {
                blockChange(cell, AIR, out);
            }
        }
        wrong.clear();
        if (!active && glass.isEmpty()) {
            return;
        }
        final Set<Long> floor = active ? floor() : Set.of();
        for (long cell : floor) {
            if (!glass.contains(cell) && air.isAir(cellX(cell), cellY(cell), cellZ(cell))) {
                glass.add(cell);
                blockChange(cell, GLASS, out);
            }
        }
        for (final Iterator<Long> cells = glass.iterator(); cells.hasNext(); ) {
            final long cell = cells.next();
            if (!floor.contains(cell)) {
                cells.remove();
                blockChange(cell, AIR, out);
            }
        }
    }

    private Set<Long> floor() {
        final int blockY = top - 1;
        final Set<Long> floor = new LinkedHashSet<>();
        final double nextX = x + motionX * lead;
        final double nextZ = z + motionZ * lead;
        if (jumping && y < top - EPSILON && heightIn(lead - 1) < top - EPSILON) {
            floor.addAll(under(x + motionX * (lead - 1), z + motionZ * (lead - 1), blockY));
        } else {
            addSquare(floor, nextX, blockY, nextZ);
            addSquare(floor, x, blockY, z);
        }
        if (jumping) { // to land on again if the new one comes too late
            final int oldY = floorAt(groundY) - 1;
            for (long cell : glass) {
                if (cellY(cell) == oldY && Math.abs(cellX(cell) - block(x)) <= REACH_OLD && Math.abs(cellZ(cell) - block(z)) <= REACH_OLD) {
                    floor.add(cell);
                }
            }
        }
        return floor;
    }

    private static void addSquare(Set<Long> floor, double centerX, int blockY, double centerZ) {
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                floor.add(cell(block(centerX) + dx, blockY, block(centerZ) + dz));
            }
        }
    }

    private static void blockChange(long cell, int id, LegacyPacketBuffer out) {
        out.begin(0x35).writeInt(cellX(cell)).writeByte(cellY(cell)).writeInt(cellZ(cell)).writeByte(id).writeByte(0);
    }

    private void ping(LegacyPacketBuffer out) {
        final int number = Short.MIN_VALUE + pings % PING_NUMBERS;
        pings++;
        lastPing = ticks;
        sent(new Transaction(0, number, true, ticks, pings));
        out.begin(0x6A).writeByte(0).writeShort(number).writeByte(0);
    }

    private void sent(Transaction transaction) {
        if (transactions.size() == MAX_TRANSACTIONS) {
            final Transaction lost = transactions.poll();
            answered = Math.max(answered, lost.ping());
        }
        transactions.add(transaction);
    }

    private boolean confirmed(int window, int number) {
        if (transactions.stream().noneMatch(t -> t.window() == window && t.number() == number)) {
            return false;
        }
        while (true) {
            final Transaction transaction = transactions.poll();
            if (transaction.ours()) {
                answered = transaction.ping();
            }
            if (transaction.window() == window && transaction.number() == number) {
                if (transaction.ours()) {
                    lead = Math.max(1, Math.min(MAX_LEAD, Math.max(lead - 1, ticks - transaction.ticks() + 1)));
                }
                return transaction.ours();
            }
        }
    }

    private static int block(double coordinate) {
        return (int) Math.floor(coordinate);
    }

    private static long cell(int blockX, int blockY, int blockZ) {
        return (long) blockX << 38 | (blockZ & 0x3FFFFFFL) << 12 | blockY & 0xFFF;
    }

    private static int cellX(long cell) {
        return (int) (cell >> 38);
    }

    private static int cellY(long cell) {
        return (int) (cell << 52 >> 52);
    }

    private static int cellZ(long cell) {
        return (int) (cell << 26 >> 38);
    }
}
