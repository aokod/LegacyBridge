package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import java.util.Set;

public record Stack(int id, int count, int damage) {

    public static final Stack EMPTY = new Stack(-1, 0, 0);

    private static final Set<Integer> SIXTEEN = Set.of(323, 325, 332, 344);
    private static final Set<Integer> SINGLE = Set.of(259, 261, 323, 324, 330, 325, 328, 342, 343, 333, 346,
            260, 282, 297, 319, 320, 322, 349, 350);

    public static final int BOW = 261;
    public static final int ARROW = 262;
    private static final int BOWL = 281;
    private static final int STEW = 282;
    private static final int BUCKET = 325;
    private static final int WATER_BUCKET = 326;
    private static final int LAVA_BUCKET = 327;
    private static final int MILK = 335;
    private static final Set<Integer> PLACED = Set.of(295, 321, 323, 324, 328, 330, 331, 338, 342, 343);
    private static final Set<Integer> EATEN_OR_THROWN = Set.of(260, 297, 319, 320, 322, 332, 333, 344, 349, 350);

    public static boolean isPlaced(int id) {
        return id < 256 || PLACED.contains(id);
    }

    public static boolean isEatenOrThrown(int id) {
        return EATEN_OR_THROWN.contains(id);
    }

    public static boolean turnsInto(int id, int other) {
        return switch (id) {
            case BUCKET -> other == WATER_BUCKET || other == LAVA_BUCKET || other == MILK;
            case WATER_BUCKET, LAVA_BUCKET, MILK -> other == BUCKET;
            case STEW -> other == BOWL;
            default -> false;
        };
    }

    public boolean isEmpty() {
        return id < 0;
    }

    public int heldId() {
        return Math.max(id, 0);
    }

    boolean isAlike(Stack other) {
        return count == other.count && (id == other.id || count == 0);
    }

    boolean isSameItem(Stack other) {
        return id == other.id && damage == other.damage;
    }

    public int limit() {
        return SIXTEEN.contains(id) ? 16 : 64;
    }

    public boolean isStackable() {
        return !SINGLE.contains(id) && !(id >= 256 && id <= 258) && !(id >= 267 && id <= 279) && !(id >= 283 && id <= 286)
                && !(id >= 290 && id <= 294) && !(id >= 298 && id <= 317);
    }

    public Stack withCount(int count) {
        return count > 0 ? new Stack(id, count, damage) : EMPTY;
    }

    Stack plus(Stack other) {
        if (other.count == 0) {
            return this;
        }
        if (count != 0 && id != other.id) {
            return new Stack(id, Integer.MIN_VALUE / 2, damage);
        }
        return new Stack(other.id, count + other.count, count == 0 ? other.damage : damage);
    }

    public Stack minus(int n) {
        return withCount(count - n);
    }

    public static Stack read(ByteBuf in) {
        final int id = in.readShort();
        return id < 0 ? EMPTY : new Stack(id, in.readByte(), in.readShort());
    }

    public void write(ByteBuf out) {
        out.writeShort(id);
        if (id >= 0) {
            out.writeByte(count).writeShort(damage);
        }
    }
}
