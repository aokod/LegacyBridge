package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

final class CraftPlan {

    private static final int FIRST_SLOT = 9;
    private static final int LAST_SLOT = AlphaInventory.SIZE - 1;

    record Taken(int slot, int times) {
    }

    private CraftPlan() {
    }

    static boolean isLoaded(Stack[] slots, int grid, int[] placement) {
        for (int i = 0; i < placement.length; i++) {
            if (slots[grid + i].heldId() != placement[i]) {
                return false;
            }
        }
        return true;
    }

    static int times(Stack[] slots, int grid, int[] placement) {
        int times = Integer.MAX_VALUE;
        for (int i = 0; i < placement.length; i++) {
            if (placement[i] != 0) {
                times = Math.min(times, slots[grid + i].count());
            }
        }
        return times;
    }

    static Stack[] load(Stack[] slots, int grid, int[] placement, int times, int[] spare, int[] first, IntPredicate isFree) {
        final Stack[] goal = slots.clone();
        final int[] left = spare.clone();
        final List<Stack> inTheWay = new ArrayList<>();
        for (int i = 0; i < placement.length; i++) {
            final int cell = grid + i;
            if (!goal[cell].isEmpty() && goal[cell].id() != placement[i]) {
                inTheWay.add(goal[cell]);
                goal[cell] = Stack.EMPTY;
            }
            left[cell] = placement[i] == 0 ? 0 : Math.min(left[cell], goal[cell].count() - times);
        }
        for (int i = 0; i < placement.length; i++) {
            final int cell = grid + i;
            while (placement[i] != 0 && goal[cell].count() < times) {
                final int lack = times - goal[cell].count();
                Stack from = null;
                for (int j = 0; j < inTheWay.size() && from == null; j++) {
                    if (fits(inTheWay.get(j), placement[i], goal[cell])) {
                        from = inTheWay.remove(j);
                        if (from.count() > lack) {
                            inTheWay.add(from.minus(lack));
                        }
                    }
                }
                if (from == null) {
                    final int source = source(goal, left, first, placement[i], goal[cell]);
                    if (source < 0) {
                        return null;
                    }
                    from = goal[source].withCount(Math.min(lack, left[source] > 0 ? left[source] : goal[source].count()));
                    goal[source] = goal[source].minus(from.count());
                    left[source] -= from.count();
                }
                goal[cell] = from.withCount(goal[cell].count() + Math.min(lack, from.count()));
            }
        }
        for (Stack stack : inTheWay) {
            int slot = empty(goal, isFree);
            for (int i = 0; i < placement.length && slot < 0; i++) {
                slot = vacate(goal, grid + i);
            }
            for (int i = FIRST_SLOT; i <= LAST_SLOT && slot < 0; i++) {
                slot = isRoom(goal[i], stack) ? i : slot;
            }
            if (slot < 0) {
                return null;
            }
            goal[slot] = stack.withCount(goal[slot].count() + stack.count());
        }
        return goal;
    }

    static int vacate(Stack[] slots, int cell) {
        for (int i = FIRST_SLOT; i <= LAST_SLOT && !slots[cell].isEmpty(); i++) {
            if (isRoom(slots[cell], slots[i])) {
                slots[cell] = slots[cell].withCount(slots[i].count() + slots[cell].count());
                slots[i] = Stack.EMPTY;
                return i;
            }
        }
        return -1;
    }

    static Stack[] move(Stack[] slots, List<Integer> from, int[] counts, IntPredicate isFree) {
        final Stack[] goal = slots.clone();
        for (int slot : from) {
            final int to = empty(goal, isFree);
            if (to < 0) {
                return null;
            }
            goal[to] = goal[slot].withCount(counts[slot]);
            goal[slot] = goal[slot].minus(counts[slot]);
        }
        return goal;
    }

    static boolean isRoom(Stack stack, Stack more) {
        return stack.isSameItem(more) && stack.isStackable() && stack.count() + more.count() <= stack.limit();
    }

    private static boolean fits(Stack stack, int id, Stack with) {
        return stack.id() == id && (with.isEmpty() || with.isSameItem(stack));
    }

    private static int source(Stack[] slots, int[] left, int[] first, int id, Stack with) {
        int best = -1;
        for (int i = 0; i < slots.length; i++) {
            if (fits(slots[i], id, with) && left[i] > 0
                    && (best < 0 || first[i] > first[best] || first[i] == first[best] && left[i] < left[best])) {
                best = i;
            }
        }
        for (int i = FIRST_SLOT; i <= LAST_SLOT && best < 0; i++) {
            if (fits(slots[i], id, with)) {
                best = i;
            }
        }
        return best;
    }

    private static int empty(Stack[] slots, IntPredicate isFree) {
        int best = -1;
        for (int i = FIRST_SLOT; i <= LAST_SLOT; i++) {
            if (slots[i].isEmpty() && (best < 0 || isFree.test(i) && !isFree.test(best))) {
                best = i;
            }
        }
        return best;
    }

    static List<Taken> take(Stack[] slots, Stack made, int times, int[] wanted, int count, int hand, IntPredicate isFree) {
        final Stack[] now = slots.clone();
        final List<Taken> all = new ArrayList<>();
        for (int i = FIRST_SLOT; i <= LAST_SLOT && times > 0; i++) {
            if (wanted[i] > 0) {
                times -= take(now, made, i, Math.min(times, Math.ceilDiv(wanted[i], count)), all);
            }
        }
        if (hand >= 0) {
            times -= take(now, made, hand, times, all);
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int i = FIRST_SLOT; i <= LAST_SLOT && times > 0; i++) {
                if (pass == 0 ? isFree.test(i) : now[i].isEmpty()) {
                    times -= take(now, made, i, times, all);
                }
            }
        }
        return all;
    }

    private static int take(Stack[] now, Stack made, int slot, int times, List<Taken> all) {
        final Stack there = now[slot];
        final int room = there.isEmpty() ? made.isStackable() ? Math.max(1, made.limit() / made.count()) : 1
                : made.isStackable() && there.isSameItem(made) ? (made.limit() - there.count()) / made.count() : 0;
        final int n = Math.min(times, room);
        if (n > 0) {
            now[slot] = made.withCount(there.count() + n * made.count());
            all.add(new Taken(slot, n));
        }
        return Math.max(0, n);
    }
}
