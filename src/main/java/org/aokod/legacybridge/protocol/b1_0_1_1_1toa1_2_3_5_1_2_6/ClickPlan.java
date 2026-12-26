package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

final class ClickPlan {

    static final int OUTSIDE = -999;
    private static final int MAX_CLICKS = 128;

    record Click(int slot, boolean right) {
    }

    private final Stack[] slots;
    private final Stack[] goal;
    private final List<Stack> thrown;
    private final IntPredicate isSpare;
    private final IntPredicate isResult;
    private Stack pointer;
    private final List<Click> clicks = new ArrayList<>();

    private ClickPlan(Stack[] slots, Stack pointer, Stack[] goal, List<Stack> thrown, IntPredicate isSpare,
                      IntPredicate isResult) {
        this.slots = slots.clone();
        this.pointer = pointer;
        this.goal = goal;
        this.thrown = new ArrayList<>(thrown);
        this.isSpare = isSpare;
        this.isResult = isResult;
    }

    static List<Click> find(Stack[] slots, Stack pointer, Stack[] goal, List<Stack> thrown, IntPredicate isSpare,
                            IntPredicate isResult) {
        final ClickPlan plan = new ClickPlan(slots, pointer, goal, thrown, isSpare, isResult);
        return plan.solve() ? plan.clicks : null;
    }

    static Stack click(Stack[] slots, Stack pointer, Click click) {
        if (click.slot == OUTSIDE) {
            return click.right ? pointer.minus(1) : Stack.EMPTY;
        }
        final Stack stack = slots[click.slot];
        if (pointer.isEmpty()) {
            final int taken = click.right ? (stack.count() + 1) / 2 : stack.count();
            slots[click.slot] = stack.minus(taken);
            return stack.withCount(taken);
        }
        if (!stack.isEmpty() && !stack.isSameItem(pointer)) {
            slots[click.slot] = pointer;
            return stack;
        }
        final int put = Math.min(click.right ? 1 : pointer.count(), pointer.limit() - stack.count());
        if (put <= 0) {
            return pointer;
        }
        slots[click.slot] = pointer.withCount(stack.count() + put);
        return pointer.minus(put);
    }

    private void click(int slot, boolean right) {
        final Click click = new Click(slot, right);
        clicks.add(click);
        pointer = click(slots, pointer, click);
    }

    private boolean solve() {
        while (clicks.size() < MAX_CLICKS) {
            if (pointer.isEmpty() && thrown.isEmpty() && Arrays.equals(slots, goal)) {
                return true;
            }
            if (pointer.isEmpty() ? !take() : !put()) {
                return false;
            }
        }
        return false;
    }

    private int surplus(int slot) {
        final Stack stack = slots[slot];
        return stack.isSameItem(goal[slot]) ? stack.count() - goal[slot].count() : stack.count();
    }

    private int need(int slot, Stack item, boolean taken) {
        final Stack stack = slots[slot];
        if (!goal[slot].isSameItem(item) || taken == (stack.isEmpty() || stack.isSameItem(item))) {
            return 0;
        }
        return goal[slot].count() - (taken ? 0 : stack.count());
    }

    private boolean take() {
        int best = -1;
        int bestRank = Integer.MAX_VALUE;
        for (int i = 0; i < slots.length; i++) {
            if (surplus(i) <= 0) {
                continue;
            }
            final Stack item = slots[i];
            final int places = places(i, item, false);
            final int rank = places >= surplus(i) ? surplus(i) == item.count() ? 0 : 1 : places > 0 ? 2 : places(i, item, true) > 0 ? 3 : 4;
            if (rank < bestRank) {
                best = i;
                bestRank = rank;
            }
        }
        if (best < 0) {
            return false;
        }
        final int count = slots[best].count();
        final int half = (count + 1) / 2;
        final int surplus = surplus(best);
        final boolean result = isResult.test(best);
        click(best, surplus < count && (surplus == half || result));
        return !result || surplus == count || surplus >= half;
    }

    private int places(int from, Stack item, boolean taken) {
        int places = 0;
        for (int i = 0; i < slots.length; i++) {
            places += i == from ? 0 : need(i, item, taken);
        }
        return taken ? places : places + thrown.stream().filter(item::isSameItem).mapToInt(Stack::count).sum();
    }

    private boolean put() {
        int best = -1;
        int need = Integer.MAX_VALUE;
        for (int i = 0; i < slots.length; i++) {
            final int n = need(i, pointer, false);
            if (n > 0 && n < need) {
                best = i;
                need = n;
            }
        }
        for (int i = 0; i < thrown.size(); i++) {
            final Stack stack = thrown.get(i);
            if (stack.isSameItem(pointer) && stack.count() <= need) {
                final boolean all = pointer.count() <= stack.count();
                final Stack left = stack.minus(all ? pointer.count() : 1);
                thrown.set(i, left);
                thrown.removeIf(Stack::isEmpty);
                click(OUTSIDE, !all);
                return true;
            }
        }
        if (best >= 0) {
            click(best, pointer.count() > need && goal[best].count() < pointer.limit());
            return true;
        }
        for (int i = 0; i < slots.length; i++) {
            if (need(i, pointer, true) >= pointer.count()) {
                click(i, false);
                return true;
            }
        }
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].isEmpty() && goal[i].isEmpty() && isSpare.test(i)) {
                click(i, false);
                return true;
            }
        }
        return false;
    }
}
