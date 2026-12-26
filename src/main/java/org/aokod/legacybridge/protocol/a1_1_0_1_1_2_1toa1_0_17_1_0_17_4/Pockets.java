package org.aokod.legacybridge.protocol.a1_1_0_1_1_2_1toa1_0_17_1_0_17_4;

import io.netty.buffer.ByteBuf;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.Recipes;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.Stack;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class Pockets {

    static final int HOTBAR = 9;
    private static final int SLOTS = 36;
    private static final int LIMIT = 64;
    private static final int MAIN = 0;
    private static final int[] SIZES = {37, 4, 4};
    private static final int REPORT_TICKS = 20;
    private static final int TURN_TICKS = 2;
    private static final int REFUSAL_TICKS = 80;

    private static final int PICK_UP_TICKS = 20;
    private static final int MAKING_TICKS = 200;

    private static final int EMPTYING_TICKS = 60;

    private static final int ATTEMPTS = 3;
    private static final int RETRY_TICKS = 40;

    private record Refusal(int attempts, int tick) {
    }

    private record Doubt(int id, int tick) {
    }

    private Stack[][] parts = nothing();
    private Stack[][] reported = nothing();
    private Stack[][] given = nothing();
    private final Map<Integer, Integer> client = new HashMap<>();
    private final Deque<Doubt> doubts = new ArrayDeque<>();
    private final Map<Integer, Integer> unplaced = new HashMap<>();
    private boolean due;
    private Stack pickedUp = Stack.EMPTY;
    private int pickedUpAt;
    private final Map<Integer, Integer> made = new HashMap<>();
    private final Map<Integer, Refusal> refused = new HashMap<>();

    private int slot;
    private int tick;
    private final int[] emptied = new int[HOTBAR];
    private int sinceReport;
    private boolean hurry;
    private int lastUsed;
    private int lastUse = -TURN_TICKS;

    Pockets() {
        Arrays.fill(emptied, -EMPTYING_TICKS);
    }

    private static Stack[][] nothing() {
        final Stack[][] parts = new Stack[SIZES.length][];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = new Stack[SIZES[i]];
            Arrays.fill(parts[i], Stack.EMPTY);
        }
        return parts;
    }

    private static Stack[][] copy(Stack[][] parts) {
        return Arrays.stream(parts).map(Stack[]::clone).toArray(Stack[][]::new);
    }

    void write(ByteBuf in) {
        final int part = -1 - in.readInt();
        final int count = in.readShort();
        final Map<Integer, Integer> before = count(parts);
        for (int i = 0; i < count; i++) {
            parts[part][i] = Stack.read(in);
        }
        due = true;
        final Map<Integer, Integer> now = count(parts);
        for (Map.Entry<Integer, Integer> entry : now.entrySet()) {
            final int id = entry.getKey();
            int more = entry.getValue() - before.getOrDefault(id, 0);
            if (more > 0 && pickedUp.id() == id && tick - pickedUpAt <= PICK_UP_TICKS) {
                more -= pickedUp.count();
                pickedUp = Stack.EMPTY;
            }
            for (int i = 0; i < more; i++) { // it refused those, and the client may have done so, too
                doubts.stream().filter(doubt -> doubt.id == id).findFirst().ifPresent(doubt -> {
                    doubts.remove(doubt);
                    unplaced.merge(id, 1, Integer::sum);
                });
            }
        }
        if (now.isEmpty()) { // a new player, maybe on another server
            doubts.forEach(doubt -> take(doubt.id, 1));
            doubts.clear();
            otherWorld();
        }
        made.keySet().removeIf(id -> {
            final boolean gone = before.containsKey(id) && !now.containsKey(id);
            if (gone) {
                refused.put(id, new Refusal(refused.containsKey(id) ? refused.get(id).attempts + 1 : 1, tick));
            }
            return gone;
        });
    }

    void pickUp(Stack stack) {
        pickedUp = stack.withCount(stack.count() + (tick - pickedUpAt <= PICK_UP_TICKS && pickedUp.id() == stack.id() ? pickedUp.count() : 0));
        pickedUpAt = tick;
    }

    private void otherWorld() {
        refused.clear();
        made.clear();
    }

    void newPlayer() {
        client.clear();
        doubts.clear();
        unplaced.clear();
        otherWorld();
        given = nothing();
        due = true;
    }

    void give(LegacyPacketBuffer out) {
        if (!due) {
            return;
        }
        due = false;
        final Map<Integer, Integer> lacking = count(parts);
        lacking.replaceAll((id, count) -> count - client.getOrDefault(id, 0));
        for (boolean isNew : new boolean[] {true, false}) { // as there may be several of the same kind
            for (int part = 0; part < parts.length; part++) {
                for (int i = 0; i < parts[part].length; i++) {
                    final Stack stack = parts[part][i];
                    final int count = Math.min(stack.count(), lacking.getOrDefault(stack.id(), 0));
                    if (count <= 0 || isNew == stack.equals(given[part][i])) {
                        continue;
                    }
                    out.begin(0x11).writeShort(stack.id()).writeByte(count).writeShort(stack.damage());
                    lacking.merge(stack.id(), -count, Integer::sum);
                    client.merge(stack.id(), count, Integer::sum);
                }
            }
        }
        given = copy(parts);
    }

    private static Map<Integer, Integer> count(Stack[]... parts) {
        final Map<Integer, Integer> counts = new HashMap<>();
        for (Stack[] part : parts) {
            for (Stack stack : part) {
                if (!stack.isEmpty()) {
                    counts.merge(stack.id(), stack.count(), Integer::sum);
                }
            }
        }
        return counts;
    }

    void tick(LegacyPacketBuffer out) {
        tick++;
        for (Doubt doubt = doubts.peek(); doubt != null && tick - doubt.tick > REFUSAL_TICKS; doubt = doubts.peek()) {
            doubts.remove();
            take(doubt.id, 1); // the server did take it, so the client had room for it as well
        }
        made.values().removeIf(since -> tick - since > MAKING_TICKS);
        if (++sinceReport > REPORT_TICKS || hurry) {
            report(out);
        }
    }

    void reportNow(LegacyPacketBuffer out) {
        if (hurry) {
            report(out);
        }
    }

    private void report(LegacyPacketBuffer out) {
        sinceReport = 0;
        hurry = false;
        if (Arrays.deepEquals(parts, reported)) {
            return;
        }
        for (int part = 0; part < parts.length; part++) {
            final ByteBuf o = out.begin(0x05).writeInt(-1 - part).writeShort(parts[part].length);
            for (Stack stack : parts[part]) {
                stack.write(o);
            }
        }
        reported = copy(parts);
    }

    int hold(int id, int grid) {
        if (id != 0 && tick - lastUse <= TURN_TICKS && Stack.turnsInto(lastUsed, id) && parts[MAIN][slot].id() == lastUsed) {
            take(lastUsed, 1);
            client.merge(id, 1, Integer::sum);
            parts[MAIN][slot] = new Stack(id, 1, 0);
            return id;
        }
        if (id == 0 && tick - lastUse <= TURN_TICKS && Stack.isPlaced(lastUsed)) {
            ranOut(lastUsed);
        }
        if (choose(id)) {
            return id;
        }
        if (id != 0 && !count(parts).containsKey(id) && make(id, grid)) {
            return id;
        }
        choose(0);
        return 0;
    }

    private void ranOut(int id) {
        final int pending = (int) doubts.stream().filter(doubt -> doubt.id == id).count();
        doubts.removeIf(doubt -> doubt.id == id);
        final Integer refusedOnes = unplaced.remove(id);
        take(id, pending + (refusedOnes == null ? 0 : refusedOnes));
        due = true;
    }

    void broke(int id) {
        take(id, 1);
        due = true;
    }

    int held() {
        return parts[MAIN][slot].heldId();
    }

    private boolean choose(int id) {
        final Stack[] main = parts[MAIN];
        final int nearest = nearest(id);
        if (nearest >= 0) {
            slot = nearest;
            return true;
        }
        for (int i = HOTBAR; i < SLOTS; i++) {
            if (main[i].heldId() == id) {
                final int empty = id == 0 ? -1 : nearestEmpty();
                slot = empty >= 0 ? empty : slot;
                final Stack other = main[slot];
                main[slot] = main[i];
                main[i] = other;
                hurry = true;
                return true;
            }
        }
        return false;
    }

    private int nearest(int id) {
        return nearest(id, Integer.MAX_VALUE);
    }

    private int nearestEmpty() {
        final int empty = nearest(0, tick - EMPTYING_TICKS);
        return empty >= 0 ? empty : nearest(0);
    }

    private int nearest(int id, int emptiedUntil) {
        for (int i = 0; i < HOTBAR; i++) {
            final int candidate = Math.floorMod(slot + (i % 2 == 0 ? -i / 2 : (i + 1) / 2), HOTBAR);
            if (parts[MAIN][candidate].heldId() == id && emptied[candidate] <= emptiedUntil) {
                return candidate;
            }
        }
        return -1;
    }

    void use(int id) {
        lastUsed = id;
        lastUse = tick;
        final Stack[] main = parts[MAIN];
        if (id == Stack.BOW) {
            for (int i = 0; i < SLOTS; i++) {
                if (main[i].id() == Stack.ARROW) {
                    main[i] = main[i].minus(1);
                    take(Stack.ARROW, 1);
                    return;
                }
            }
            return;
        }
        final boolean eaten = Stack.isEatenOrThrown(id);
        if (!eaten && !Stack.isPlaced(id)) {
            return;
        }
        if (main[slot].id() == id) {
            main[slot] = main[slot].minus(1);
            emptied[slot] = main[slot].isEmpty() ? tick : emptied[slot];
        }
        if (eaten) {
            take(id, 1);
        } else {
            doubts.add(new Doubt(id, tick));
        }
    }

    int drop(int id, int count) {
        take(id, count);
        final Stack[] main = parts[MAIN];
        if (main[slot].id() == id && (count == 1 || main[slot].count() == count)) {
            main[slot] = main[slot].minus(count);
            return count;
        }
        hurry = true;
        for (int i = 0; i < SLOTS; i++) {
            if (main[i].id() == id && main[i].count() == count) {
                main[i] = Stack.EMPTY;
                return count;
            }
        }
        return count - remove(id, count);
    }

    private void take(int id, int count) {
        client.computeIfPresent(id, (key, n) -> n > count ? n - count : null);
    }

    private int remove(int id, int count) {
        int rest = count;
        for (int i = SLOTS - 1; i >= 0 && rest > 0; i--) {
            final Stack stack = parts[MAIN][i];
            if (stack.id() == id) {
                final int n = Math.min(rest, stack.count());
                parts[MAIN][i] = stack.minus(n);
                rest -= n;
            }
        }
        return rest;
    }

    boolean needsWorkbench(int id) {
        final Stack[] main = parts[MAIN];
        return !isRefused(id) && !count(parts).containsKey(id) && !Recipes.make(id, count(main), 2) && Recipes.make(id, count(main), 3);
    }

    private boolean isRefused(int id) {
        final Refusal refusal = refused.get(id);
        return refusal != null && (refusal.attempts >= ATTEMPTS || tick - refusal.tick < RETRY_TICKS);
    }

    private boolean make(int id, int grid) {
        final Map<Integer, Integer> before = count(parts[MAIN]);
        final Map<Integer, Integer> after = new HashMap<>(before);
        if (isRefused(id) || !Recipes.make(id, after, grid)) {
            return false;
        }
        final Stack[] slots = parts[MAIN].clone();
        after.forEach((item, count) -> remove(item, before.getOrDefault(item, 0) - count));
        final int hand = nearestEmpty();
        slot = hand < 0 ? slot : hand;
        boolean room = hand >= 0 || put(parts[MAIN][slot], slot);
        if (room) {
            parts[MAIN][slot] = new Stack(id, after.get(id), 0);
            for (Map.Entry<Integer, Integer> entry : after.entrySet()) {
                final int more = entry.getValue() - before.getOrDefault(entry.getKey(), 0);
                room &= entry.getKey() == id || more <= 0 || put(new Stack(entry.getKey(), more, 0), slot);
            }
        }
        if (!room) {
            parts[MAIN] = slots;
            return false;
        }
        if (!refused.containsKey(id)) { // else the client has got back what it made it of, and still has the product
            after.forEach((item, count) -> {
                final int more = count - before.getOrDefault(item, 0);
                if (more > 0) {
                    client.merge(item, more, Integer::sum);
                } else {
                    take(item, -more);
                }
            });
        }
        made.put(id, tick);
        hurry = true;
        return true;
    }

    private boolean put(Stack stack, int hand) {
        final Stack[] main = parts[MAIN];
        for (int i = 0; i < SLOTS; i++) {
            if (i != hand && stack.isStackable() && main[i].id() == stack.id() && main[i].count() + stack.count() <= LIMIT) {
                main[i] = main[i].withCount(main[i].count() + stack.count());
                return true;
            }
        }
        for (int i = SLOTS - 1; i >= 0; i--) {
            if (i != hand && main[i].isEmpty()) {
                main[i] = stack;
                return true;
            }
        }
        return false;
    }
}
