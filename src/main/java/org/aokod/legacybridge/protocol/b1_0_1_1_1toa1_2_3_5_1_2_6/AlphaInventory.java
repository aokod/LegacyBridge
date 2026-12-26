package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class AlphaInventory {

    static final int SIZE = 45;
    static final int HOTBAR = 36;
    static final int HOTBAR_SIZE = 9;
    private static final int PRODUCT = 0;
    private static final int CRAFTING = 1;
    private static final int ARMOUR = 5;
    private static final int MAIN = 9;
    private static final int OWN_GRID = 2;
    private static final int WORKBENCH_GRID = 3;

    private static final int MAIN_PART = -1;
    private static final int CRAFTING_PART = -2;
    private static final int ARMOUR_PART = -3;
    private static final int MAIN_PART_SIZE = 37;
    private static final int SMALL_PART_SIZE = 4;

    private static final int PLAYER_WINDOW = 0;

    private static final int MAX_SLOT_DAMAGE = Byte.MAX_VALUE;

    static final int USE_TICKS = 50;
    static final int REPORT_TICKS = 23;
    private static final int TURN_TICKS = 2;
    private static final int STALE_TICKS = 20;
    private static final int MAX_USES = 8;

    private static final int WINDOW_TICKS = 2;
    private static final int DEFAULT_DELAY = 10;
    private static final int JITTER = 3;

    private static final int ANSWER_GAP = 5;
    private static final int ANSWER_TICKS = 40;
    private static final int MAX_SENT = 256;
    private static final int DROP_TICKS = 20;
    private static final int MISSING_TICKS = 200;
    private static final int OPEN_TICKS = 60;
    private static final int LATE_TICKS = 60;
    private static final int MAKING_TICKS = 200;
    private static final int MAX_LOAD_CLICKS = 80;
    private static final int MAX_TAKES = 32;
    private static final int MAX_LATE_USES = 6;

    private static final int NOTHING = -1;
    private static final int NEVER = Integer.MIN_VALUE / 2;

    private record Sent(short action, Map<Integer, Stack> left, Stack pointer) {
    }

    private record Use(int id, boolean onBlock, boolean consumes, int tick) {
    }

    private static final class Version {
        private Stack[] slots;
        private Stack[] next;
        private int until = Integer.MAX_VALUE;

        private Version(Stack[] slots) {
            this.slots = slots;
        }
    }

    private static final class Area {
        private final int from;
        private final Deque<Version> old = new ArrayDeque<>();
        private boolean due;
        private int dueSince;
        private boolean everything;

        private Area(int from) {
            this.from = from;
        }

        private void due(int tick) {
            if (!due) {
                due = true;
                dueSince = tick;
            }
        }

        private void reset() {
            old.clear();
            due = false;
            everything = false;
        }
    }

    private final ContainerBlocks world;

    private Stack[] server = nothing(SIZE);
    private Stack[] client = nothing(SIZE);
    private Stack[] agreed = nothing(SIZE);
    private final Area pockets = new Area(CRAFTING); // but not the crafting result

    private OpenContainer container;
    private Area contents;
    private int openedAt;
    private boolean closed;
    private int closedAt;
    private final Queue<OpenContainer> left = new ArrayDeque<>();
    private final Queue<OpenContainer> strays = new ArrayDeque<>();

    private final Stack[] report = nothing(SIZE);
    private Stack[] reported = nothing(SIZE);

    private final Set<Integer> used = new HashSet<>();
    private final List<Stack> thrown = new ArrayList<>();
    private Map<Integer, Integer> missingItems = Map.of();
    private int missingSince;
    private final List<Use> later = new ArrayList<>();

    private boolean tellsProducts;
    private final Set<Recipe> refused = new HashSet<>();
    private boolean clearing;
    private int clearingSince;

    private Stack pointer = Stack.EMPTY;
    private Deque<Sent> sent = new ArrayDeque<>();
    private short action;
    private boolean clicking;
    private boolean answered;
    private int answers;
    private boolean confirms;
    private int lastClick;
    private int lastAnswer;
    private final Map<Integer, Integer> unheard = new HashMap<>();
    private final Set<Integer> usedSince = new HashSet<>();
    private boolean puttingAway;

    private int dropSlot;
    private int lastDrop;
    private int lastGuess;
    private final Set<Integer> doubtful = new HashSet<>();
    private int asked;
    private boolean told;

    private int slot;
    private int held;
    private int replaced;

    private int tick;
    private int lastUse;
    private int lastClickedWith;
    private boolean placed;
    private int lastWrite;
    private int lastReport;
    private int exactAt;
    private int lastSign;
    /** When it last may have had one open. */
    private int lastWindow;
    private int delay = DEFAULT_DELAY;
    private boolean dead;

    AlphaInventory(ContainerBlocks world) {
        this.world = world;
        newPlayer(true);
    }

    private static Stack[] nothing(int size) {
        final Stack[] slots = new Stack[size];
        Arrays.fill(slots, Stack.EMPTY);
        return slots;
    }

    void newPlayer(boolean firstSlot) {
        if (container != null) {
            left.add(container);
            container = null;
            contents = null;
        }
        server = nothing(SIZE);
        client = nothing(SIZE);
        agreed = nothing(SIZE);
        reported = nothing(SIZE);
        pockets.reset();
        used.clear();
        thrown.clear();
        later.clear();
        refused.clear();
        clearing = false;
        confirms = false; // it may be another server
        tellsProducts = false;
        missingItems = Map.of();
        pointer = Stack.EMPTY;
        sent.clear();
        clicking = false;
        puttingAway = false;
        usedSince.clear();
        unheard.clear();
        lastDrop = NEVER;
        lastGuess = NEVER;
        doubtful.clear();
        asked = NOTHING;
        slot = firstSlot ? 0 : slot;
        replaced = NOTHING;
        lastUse = tick - USE_TICKS;
        lastClickedWith = NEVER;
        lastWrite = tick;
        lastReport = tick;
        exactAt = tick;
        lastSign = tick;
        lastWindow = tick;
        dead = false;
    }

    void setDead(boolean dead) {
        this.dead = dead;
    }

    /** @param damageIsByte whether the damage comes from a packet that cannot say more than 127 */
    void set(int slot, Stack stack, boolean damageIsByte) {
        if (slot < 0 || slot >= server.length) {
            return;
        }
        final Stack before = server[slot];
        server[slot] = damageIsByte && stack.damage() == MAX_SLOT_DAMAGE && before.id() == stack.id()
                && before.damage() > MAX_SLOT_DAMAGE ? new Stack(stack.id(), stack.count(), before.damage()) : stack;
        lastAnswer = tick;
        if (isProduct(slot)) {
            tellsProducts |= damageIsByte; // else that is everything in the window, which old servers do tell
            return;
        }
        due(slot);
        told |= slot == asked;
        if (!clicking || !usedSince.contains(slot)) {
            unheard.remove(slot);
        }
        if (!confirms && slot == dropSlot && tick - lastDrop < DROP_TICKS && !stack.isAlike(before)) {
            doubtful.add(slot);
        }
    }

    private void due(int slot) {
        if (slot < SIZE) {
            pockets.due(tick);
        } else if (contents != null) {
            contents.due(tick);
        }
    }

    void setPointer(Stack stack) {
        pointer = stack;
        answered = true;
        lastAnswer = tick;
        if (clicking && --answers == 0) {
            answersEnd();
        }
    }

    void confirm(short action, boolean accepted) {
        if (sent.stream().noneMatch(click -> click.action == action)) {
            return;
        }
        confirms = true;
        doubtful.clear();
        if (accepted) {
            for (boolean last = false; !last; ) {
                final Sent click = sent.poll();
                last = click.action == action;
                pointer = click.pointer;
                click.left.forEach((slot, stack) -> set(slot, stack, false));
            }
        } else {
            sent.clear(); // it ignores the others, and tells everything
        }
        answered = true;
        lastAnswer = tick;
        answers = NOTHING; // which this server tells after each
        if (accepted && sent.isEmpty()) {
            answersEnd();
        }
    }

    private boolean isClicking() {
        if (clicking && (answered && tick - lastAnswer >= ANSWER_GAP || tick - lastClick >= ANSWER_TICKS)) {
            answersEnd();
        }
        return clicking;
    }

    private void answersEnd() {
        clicking = false;
        if (asked != NOTHING && !told) { // or the server would have said that it is empty now
            server[asked] = Stack.EMPTY;
            pockets.due(tick);
        }
        asked = NOTHING;
    }

    void open(OpenContainer opened) {
        container = opened;
        contents = opened.isWorkbench() ? null : new Area(SIZE);
        openedAt = tick;
        closed = false;
        server = with(server, opened.size());
        client = with(client, opened.size());
        agreed = with(agreed, opened.size());
    }

    boolean reopen(OpenContainer opened) {
        if (container == null || !container.isSame(opened)) {
            return false;
        }
        openedAt = tick;
        closed = false;
        return true;
    }

    private static Stack[] with(Stack[] slots, int more) {
        final Stack[] result = nothing(SIZE + more);
        System.arraycopy(slots, 0, result, 0, SIZE);
        return result;
    }

    OpenContainer container() {
        return container;
    }

    void leaveContainer() {
        if (container == null) {
            return;
        }
        left.add(container);
        container = null;
        contents = null;
        final Deque<Sent> clicks = new ArrayDeque<>();
        for (Sent click : sent) {
            final Map<Integer, Stack> slots = new HashMap<>(click.left);
            slots.keySet().removeIf(slot -> slot >= SIZE);
            clicks.add(new Sent(click.action, slots, click.pointer));
        }
        sent = clicks;
        server = Arrays.copyOf(server, SIZE);
        client = Arrays.copyOf(client, SIZE);
        agreed = Arrays.copyOf(agreed, SIZE);
    }

    void giveUp() {
        if (container != null) {
            leaveContainer();
            undo();
        }
    }

    void empty(int x, int y, int z) {
        final OpenContainer stray = OpenContainer.at(x, y, z, null, world);
        if (stray != null && !dead) {
            strays.add(stray);
        }
    }

    boolean isUnsettled() {
        return container != null || !thrown.isEmpty() || !changed().isEmpty();
    }

    boolean isKnown(int since) {
        return !isClicking() && (lastReport >= since || tick - since >= REPORT_TICKS)
                && (container == null || container.isOpen() || tick - openedAt >= OPEN_TICKS);
    }

    void report(ByteBuf in) {
        final int part = in.readInt();
        final int count = in.readShort();
        for (int i = 0; i < count; i++) {
            final Stack stack = Stack.read(in);
            final int slot = slot(part, i);
            if (slot >= 0) {
                report[slot] = stack;
            }
        }
        if (part != ARMOUR_PART || dead) { // the last of the three
            return;
        }
        final Stack[] hotbar = Arrays.copyOfRange(client, HOTBAR, HOTBAR + HOTBAR_SIZE);
        reported = report.clone();
        lastReport = tick;
        exactAt = tick;
        final Stack[] now = Arrays.copyOfRange(report, pockets.from, SIZE);
        apply(pockets, version(pockets, 0, now), now);
        findSlot(hotbar);
    }

    private static int slot(int part, int index) {
        return switch (part) {
            case MAIN_PART -> index < HOTBAR_SIZE ? HOTBAR + index : index < HOTBAR ? index : -1;
            case CRAFTING_PART -> index < SMALL_PART_SIZE ? CRAFTING + index : -1;
            case ARMOUR_PART -> index < SMALL_PART_SIZE ? ARMOUR + SMALL_PART_SIZE - 1 - index : -1; // boots first
            default -> -1;
        };
    }

    void report(int x, int y, int z, ByteBuf data) {
        final int first = container == null ? -1 : container.slotsOf(x, y, z);
        if (first < 0) {
            empty(x, y, z);
            return;
        }
        final Stack[] block = ContainerData.read(data, container.blockSize());
        if (block == null || dead) {
            return;
        }
        final Stack[] slots = Arrays.copyOfRange(client, SIZE, client.length);
        System.arraycopy(block, 0, slots, first, block.length);
        final Version version = version(contents, first, block);
        final Stack[] before = version == null ? slots(contents) : version.slots;
        if (differences(before, first, block) == 0) {
            return;
        }
        if (version != null) {
            System.arraycopy(version.slots, 0, slots, 0, slots.length);
            System.arraycopy(block, 0, slots, first, block.length);
        }
        apply(contents, version, slots);
        exactAt = Math.max(exactAt, tick + REPORT_TICKS);
    }

    private Stack[] slots(Area area) {
        return Arrays.copyOfRange(client, area.from, area == pockets ? SIZE : client.length);
    }

    private Version version(Area area, int from, Stack[] now) {
        area.old.removeIf(version -> version.until != Integer.MAX_VALUE && tick - version.until > delay + JITTER);
        int fewest = differences(slots(area), from, now);
        Version best = null;
        for (Version version : area.old) {
            final int differences = differences(version.slots, from, now);
            if (differences < fewest) {
                fewest = differences;
                best = version;
            }
        }
        if (!area.old.isEmpty()) {
            final Version last = area.old.getLast();
            if (last.next != null && differences(last.next, from, now) == 0 && differences(last.slots, from, now) > 0) {
                delay = Math.min(delay, tick - last.until); // our change has arrived
            }
        }
        return best;
    }

    private static int differences(Stack[] slots, int from, Stack[] now) {
        int count = 0;
        for (int i = 0; i < now.length; i++) {
            if (!slots[from + i].isAlike(now[i])) {
                count++;
            }
        }
        return count;
    }

    private void apply(Area area, Version version, Stack[] now) {
        if (version == null) {
            System.arraycopy(now, 0, client, area.from, now.length);
            return;
        }
        final Stack[] before = version.slots;
        version.slots = now;
        final Stack[] slots = slots(area);
        for (int i = 0; i < now.length; i++) {
            final int slot = area.from + i;
            if (!now[i].isAlike(before[i]) && client[slot].isAlike(before[i])) {
                client[slot] = now[i];
                area.everything = true;
            }
        }
        if (area.everything) {
            supersede(area, slots);
        }
    }

    private static void supersede(Area area, Stack[] slots) {
        if (area.old.isEmpty() || area.old.getLast().until != Integer.MAX_VALUE) {
            area.old.add(new Version(slots));
        }
    }

    void tick() {
        tick++;
        placed = false;
        if (tick - lastSign > WINDOW_TICKS) {
            lastWindow = tick;
        }
        if (unheard.values().removeIf(since -> tick - since >= USE_TICKS) || tick - lastUse == USE_TICKS) {
            pockets.due(tick); // we or the client may be wrong; the server is not
        }
        if (heldId(slot) != held && tick - lastWrite >= STALE_TICKS) {
            hold(held);
        }
    }

    void sign() {
        lastSign = tick;
        if (container != null && !closed && openedAt != tick) { // else it did that right before
            closed = true;
            closedAt = tick;
            if (container.isWorkbench()) { // we have yet to hear what it did there last
                exactAt = Math.max(exactAt, tick + REPORT_TICKS);
            }
        }
    }

    void measured(int delay) {
        this.delay = delay;
    }

    int now() {
        return tick;
    }

    void use() {
        lastUse = tick;
        used.add(held);
    }

    void use(int id, boolean onBlock) {
        lastUse = tick;
        lastClickedWith = tick;
        used.add(id);
        if (id == Stack.BOW) {
            used.add(Stack.ARROW);
        }
        final int index = HOTBAR + slot;
        if (client[index].id() != id) {
            return;
        }
        if (isUsedUp(id, onBlock)) {
            add(index, id, -1);
            usedSince.add(index);
            unheard.put(index, tick);
            placed = onBlock;
        } else if (!onBlock && placed) {
            add(index, id, 1);
            placed = false;
        }
    }

    private static boolean isUsedUp(int id, boolean onBlock) {
        return onBlock ? Stack.isPlaced(id) : Stack.isEatenOrThrown(id);
    }

    boolean isInHand(int id, boolean onBlock) {
        final int index = HOTBAR + slot;
        if (dead || replaced == id && tick - lastWrite < STALE_TICKS) {
            return true;
        }
        if (client[index].id() == id && client[index].count() == 0 && isUsedUp(id, onBlock)) {
            return false;
        }
        return server[index].id() == id || client[index].id() == id && client[index].isAlike(agreed[index]);
    }

    void useLater(int id, boolean onBlock) {
        later.add(new Use(id, onBlock, isUsedUp(id, onBlock), tick));
    }

    private boolean isReported(Use use) {
        return lastReport >= use.tick || tick - use.tick >= REPORT_TICKS;
    }

    boolean isNextUseKnown() {
        final Use use = later.getFirst();
        if (isClicking()) {
            return false;
        }
        if (!isReported(use)) {
            return isInHand(use.id, use.onBlock);
        }
        return tick - use.tick >= LATE_TICKS || changed().isEmpty() && thrown.isEmpty() || server[HOTBAR + slotWith(use.id)].id() == use.id;
    }

    int useNext() {
        final Use use = later.removeFirst();
        if (use.tick > lastReport && isInHand(use.id, use.onBlock)) {
            use(use.id, use.onBlock);
            return slot;
        }
        lastUse = tick;
        lastClickedWith = tick;
        used.add(use.id);
        final int with = slotWith(use.id);
        if (server[HOTBAR + with].id() != use.id) { // it has none, and must not take what it has in the hand for it
            return emptySlot();
        }
        if (use.consumes) {
            usedSince.add(HOTBAR + with);
            unheard.put(HOTBAR + with, tick);
        }
        if (heldId(with) == held) {
            slot = with;
        }
        return with;
    }

    int emptySlot() {
        return slotWith(Stack.EMPTY.id());
    }

    private int slotWith(int id) {
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            final int candidate = Math.floorMod(slot + (i % 2 == 0 ? i / 2 : -(i + 1) / 2), HOTBAR_SIZE);
            if (server[HOTBAR + candidate].id() == id) {
                return candidate;
            }
        }
        return slot;
    }

    private void add(int index, int id, int count) {
        client[index] = add(client[index], id, count);
        agreed[index] = add(agreed[index], id, count);
        for (Version version : pockets.old) {
            version.slots[index - pockets.from] = add(version.slots[index - pockets.from], id, count);
        }
    }

    private static Stack add(Stack stack, int id, int count) {
        return stack.id() == id ? new Stack(id, Math.max(0, stack.count() + count), stack.damage()) : stack;
    }

    void hold(int id) {
        held = id;
        if (heldId(slot) == id) {
            replaced = NOTHING; // it knows
            return;
        }
        if (replaced == id && tick - lastWrite < STALE_TICKS) {
            return;
        }
        final int index = HOTBAR + slot;
        if (tick - lastUse <= TURN_TICKS && turnsInto(client[index], id)) {
            used.add(id);
            client[index] = id == 0 ? Stack.EMPTY : new Stack(id, 1, 0);
            agreed[index] = client[index];
            return;
        }
        for (int distance = 1; distance <= HOTBAR_SIZE / 2; distance++) {
            for (int direction = 1; direction >= -1; direction -= 2) {
                final int candidate = Math.floorMod(slot + direction * distance, HOTBAR_SIZE);
                if (heldId(candidate) == id) {
                    slot = candidate;
                    return;
                }
            }
        }
    }

    private int heldId(int hotbarSlot) {
        return client[HOTBAR + hotbarSlot].heldId();
    }

    private static boolean turnsInto(Stack stack, int id) {
        return Stack.turnsInto(stack.id(), id) || id == 0 && stack.count() <= 0;
    }

    private void findSlot(Stack[] before) {
        if (heldId(slot) == held && !before[slot].equals(client[HOTBAR + slot])) {
            return;
        }
        int used = -1;
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            final Stack now = client[HOTBAR + i];
            if (heldId(i) == held && isUsed(before[i], now)) {
                if (used >= 0) {
                    return;
                }
                used = i;
            }
        }
        if (used >= 0) {
            slot = used;
        } else if (heldId(slot) != held) {
            hold(held);
        }
    }

    private static boolean isUsed(Stack before, Stack now) {
        if (before.isEmpty() || now.count() > before.count() || before.count() - now.count() > MAX_USES) {
            return false;
        }
        return now.isEmpty() || now.id() == before.id() && (now.count() < before.count() || now.damage() > before.damage());
    }

    Stack hotbar(int slot) {
        return server[HOTBAR + slot];
    }

    int slot() {
        return slot;
    }

    boolean drop(int id, int count) {
        if (dead) {
            return false;
        }
        final int index = HOTBAR + slot;
        final boolean noWindow = tick - lastSign <= WINDOW_TICKS && (container == null || closed);
        if (count == 1 && id == held && server[index].id() == id && client[index].id() == id
                && (noWindow || (container == null || closed) && !mayBeOnPointer(id))) {
            if (!confirms && (isClicking() || tick - lastClickedWith < DROP_TICKS)) { // what it says next is about that
                doubtful.add(index);
            }
            dropSlot = index;
            lastDrop = tick;
            lastUse = tick;
            if (!noWindow) {
                lastGuess = tick;
            }
            server[index] = server[index].minus(1);
            add(index, id, -1);
            return true;
        }
        thrown.add(new Stack(id, count, 0));
        exactAt = Math.max(exactAt, tick + REPORT_TICKS);
        return false;
    }

    private boolean mayBeOnPointer(int id) {
        if (missingItems.isEmpty() || missingItems.containsKey(id)) {
            return !missingItems.isEmpty();
        }
        final Map<Integer, Integer> without = new HashMap<>(missingItems);
        without.put(id, -1);
        final Recipes.Making making = Recipes.explain(without, WORKBENCH_GRID, any -> 0);
        return making != null;
    }

    void act(LegacyPacketBuffer out) {
        if (isClicking() || dead) {
            return;
        }
        if (!pointer.isEmpty()) {
            if (!isOpening() || tick - openedAt >= OPEN_TICKS) {
                putAway(out);
            }
            return;
        }
        puttingAway = false;
        if (clearing) {
            clear(out);
            return;
        }
        if (!doubtful.isEmpty() && tick - lastDrop >= DROP_TICKS && !isOpening()) {
            ask(out);
            return;
        }
        if (tick < exactAt) {
            return;
        }
        check(out);
        if (container == null || clicking) {
            return;
        }
        if (closed && !(isOpening() && tick - openedAt < OPEN_TICKS) && isDone()) {
            closeWindow(out);
            leaveContainer();
        } else if (!closed && container.isSuspended() && changed().stream().noneMatch(slot -> slot < MAIN)) {
            resume(out);
        }
    }

    private boolean isDone() {
        if (container.isWorkbench()) {
            return tick - closedAt >= MAKING_TICKS || !hasLoaded() && later.stream().allMatch(this::isReported)
                    && thrown.isEmpty() && missing(changed(), Map.of()).values().stream().allMatch(count -> count >= 0);
        }
        return thrown.isEmpty() && changed().stream().noneMatch(slot -> slot >= SIZE);
    }

    private List<Integer> changed() {
        final List<Integer> slots = new ArrayList<>();
        for (int i = CRAFTING; i < client.length; i++) {
            if (!client[i].isAlike(agreed[i])) {
                slots.add(i);
            }
        }
        return slots;
    }

    private void check(LegacyPacketBuffer out) {
        final Stack[] last = Arrays.copyOfRange(reported, CRAFTING, SIZE);
        boolean reportDue = differences(client, CRAFTING, last) > 0;
        if (reportDue && tick - Math.max(lastReport, lastUse) >= REPORT_TICKS && tick - lastWrite >= REPORT_TICKS + delay + JITTER) {
            final Stack[] hotbar = Arrays.copyOfRange(client, HOTBAR, HOTBAR + HOTBAR_SIZE);
            apply(pockets, null, last);
            findSlot(hotbar);
            reportDue = false;
        }
        agree(false);
        if (make(out)) {
            return;
        }
        agree(true);
        final Map<Integer, Stack> uses = new HashMap<>();
        settleLateUses(uses);
        settleUses(uses);
        List<Integer> changed = with(changed(), uses);
        if (changed.isEmpty() && thrown.isEmpty()) {
            forgetUses();
            missingItems = Map.of();
            return;
        }
        if (!changed.isEmpty() && changed.getFirst() < MAIN && changed.getLast() >= SIZE) {
            final List<Integer> own = changed.stream().filter(slot -> slot < SIZE).toList();
            final List<Integer> other = changed.stream().filter(slot -> slot >= MAIN).toList();
            final List<Integer> first = container.isSuspended() ? own : other;
            final List<Integer> second = container.isSuspended() ? other : own;
            changed = missing(first, uses).isEmpty() ? first : missing(second, uses).isEmpty() ? second : changed;
        }
        final Map<Integer, Integer> missing = missing(changed, uses);
        final boolean atWorkbench = container != null && container.isWorkbench() && !closed;
        if (missing.values().stream().anyMatch(count -> count < 0)) {
            fail(out);
            return;
        }
        Map<Integer, Stack> kept = Map.of();
        if (!missing.isEmpty()) {
            forgetUses();
            if (!missing.equals(missingItems)) {
                missingItems = missing;
                missingSince = tick;
            }
            if (reportDue) {
                return;
            }
            if (!atWorkbench && (lastReport == tick && tick - lastSign <= 1 || tick - lastWindow >= REPORT_TICKS
                    || tick - missingSince >= MISSING_TICKS && lastSign > missingSince)) {
                fail(out);
                return;
            }
            kept = keep(changed, missing);
            if (kept == null || thrown.isEmpty() && kept.keySet().containsAll(changed)
                    && kept.entrySet().stream().allMatch(e -> client[e.getKey()].count() + e.getValue().count() == agreed[e.getKey()].count())) {
                return;
            }
        } else {
            missingItems = Map.of();
        }
        for (int slot : changed) {
            if (!server[slot].isAlike(agreed[slot])) {
                if (tick - lastUse < USE_TICKS) { // the server may have yet to hear of what the client used up
                    return;
                }
                if (isMixedUp(slot)) {
                    fail(out);
                    return;
                }
            }
        }
        if (isOpening()) {
            await();
            return;
        }
        if (!changed.isEmpty() && changed.getLast() >= SIZE) {
            if (container.isSuspended()) {
                resume(out);
                return;
            }
            if (changed.getFirst() < MAIN) {
                fail(out);
                return;
            }
        } else if (!changed.isEmpty() && changed.getFirst() < MAIN) {
            suspend(out);
        }
        if (!arrange(changed, uses, kept, out)) {
            fail(out);
        }
    }

    private void agree(boolean all) {
        for (int i = CRAFTING; i < client.length; i++) {
            if (server[i].isAlike(client[i])) {
                if (all || !used.contains(client[i].id()) || client[i].count() <= (agreed[i].id() == client[i].id() ? agreed[i].count() : 0)) {
                    agreed[i] = client[i];
                }
            } else if (agreed[i].isAlike(client[i]) && tick - lastUse >= USE_TICKS) {
                due(i);
            }
        }
    }

    private static List<Integer> with(List<Integer> changed, Map<Integer, Stack> uses) {
        final Set<Integer> slots = new TreeSet<>(changed);
        slots.addAll(uses.keySet());
        return List.copyOf(slots);
    }

    private Map<Integer, Stack> keep(List<Integer> changed, Map<Integer, Integer> missing) {
        final Map<Integer, Stack> kept = new HashMap<>();
        for (Map.Entry<Integer, Integer> entry : missing.entrySet()) {
            final int id = entry.getKey();
            int rest = entry.getValue();
            for (int slot : changed) {
                final int less = agreed[slot].count() - client[slot].count();
                if (rest > 0 && less > 0 && agreed[slot].id() == id && (client[slot].id() == id || client[slot].count() == 0) && !isResult(slot)) {
                    kept.put(slot, new Stack(id, Math.min(less, rest), 0));
                    rest -= Math.min(less, rest);
                }
            }
            if (rest > 0) {
                return null;
            }
        }
        return kept;
    }

    private Map<Integer, Integer> missing(List<Integer> changed, Map<Integer, Stack> uses) {
        final Map<Integer, Integer> missing = new HashMap<>();
        for (int slot : changed) {
            missing.merge(agreed[slot].id(), agreed[slot].count(), Integer::sum);
            missing.merge(client[slot].id(), -client[slot].count(), Integer::sum);
            final Stack used = uses.getOrDefault(slot, Stack.EMPTY);
            missing.merge(used.id(), -used.count(), Integer::sum);
        }
        for (Stack stack : thrown) {
            missing.merge(stack.id(), -stack.count(), Integer::sum);
        }
        missing.values().removeIf(count -> count == 0);
        return missing;
    }

    private void settleUses(Map<Integer, Stack> uses) {
        if (used.isEmpty()) {
            return;
        }
        final int hand = HOTBAR + slot;
        if (used.contains(agreed[hand].id()) && turnsInto(agreed[hand], client[hand].heldId())) {
            agreed[hand] = client[hand];
        }
        missing(with(changed(), uses), uses).forEach((id, count) -> {
            if (!used.contains(id) || Math.abs(count) > MAX_USES) {
                return;
            }
            int rest = count;
            for (int i = 0; i < SIZE - MAIN && rest != 0; i++) { // from the hand on
                final int slot = MAIN + Math.floorMod(hand - MAIN + i, SIZE - MAIN);
                final int less = agreed[slot].count() - client[slot].count();
                if (agreed[slot].id() == id && (client[slot].id() == id || client[slot].count() == 0) && less * rest > 0) {
                    final int n = Math.abs(less) < Math.abs(rest) ? less : rest;
                    agreed[slot] = new Stack(id, agreed[slot].count() - n, agreed[slot].damage());
                    rest -= n;
                }
            }
            for (int i = 0; i < SIZE - MAIN && rest > 0; i++) {
                final int slot = MAIN + Math.floorMod(hand - MAIN + i, SIZE - MAIN);
                if (client[slot].id() == id && !client[slot].isAlike(agreed[slot])) {
                    uses.merge(slot, new Stack(id, rest, 0), Stack::plus);
                    rest = 0;
                }
            }
        });
    }

    private void settleLateUses(Map<Integer, Stack> uses) {
        if (later.isEmpty()) {
            return;
        }
        final Map<Integer, Integer> missing = missing(changed(), uses);
        for (Use use : later) {
            final int slot = use.consumes && isReported(use) && missing.getOrDefault(use.id, 0) > 0 ? lateSlot(use.id) : NOTHING;
            if (slot != NOTHING) {
                missing.merge(use.id, -1, Integer::sum);
                uses.merge(slot, new Stack(use.id, 1, 0), Stack::plus);
            }
        }
    }

    private int lateSlot(int id) {
        int best = NOTHING;
        int bestRank = Integer.MAX_VALUE;
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            final int index = HOTBAR + (slot + i) % HOTBAR_SIZE;
            final int rank = client[index].count() > 0 ? client[index].id() == id ? 0 : Integer.MAX_VALUE
                    : agreed[index].id() == id && agreed[index].count() > 0 ? 1 : server[index].isEmpty() ? 2
                    : server[index].isAlike(agreed[index]) ? 3 : Integer.MAX_VALUE; // which the client has moved away
            if (rank < bestRank) {
                best = index;
                bestRank = rank;
            }
        }
        return best;
    }

    private void undo() {
        thrown.clear();
        refused.clear();
        clearing = false;
        forgetUses();
        missingItems = Map.of();
        undo(pockets, SIZE);
        if (contents != null) {
            undo(contents, client.length);
        } else {
            Arrays.fill(client, SIZE, client.length, Stack.EMPTY);
            Arrays.fill(agreed, SIZE, agreed.length, Stack.EMPTY);
        }
    }

    private void undo(Area area, int to) {
        supersede(area, slots(area));
        for (int i = area.from; i < to; i++) {
            client[i] = server[i];
            agreed[i] = server[i];
        }
        area.everything = true;
    }

    private boolean arrange(List<Integer> changed, Map<Integer, Stack> uses, Map<Integer, Stack> kept, LegacyPacketBuffer out) {
        final Map<Stack, Integer> all = new HashMap<>(); // by item and damage, of which the client may know another
        for (int slot : changed) {
            if (!server[slot].isEmpty()) {
                all.merge(server[slot].withCount(1), server[slot].count(), Integer::sum);
            }
        }
        final Stack[] goal = server.clone();
        for (int slot : changed) {
            final Stack mine = client[slot].plus(kept.getOrDefault(slot, Stack.EMPTY)).plus(uses.getOrDefault(slot, Stack.EMPTY));
            final int given = server[slot].count() - agreed[slot].count();
            Stack stack = given == 0 ? mine : mine.plus(new Stack(server[slot].isEmpty() ? agreed[slot].id() : server[slot].id(), given, 0));
            if (stack.count() < 0) {
                return false;
            }
            if (stack.count() > 0) {
                stack = take(all, stack);
                final boolean more = !stack.isSameItem(server[slot]) || stack.count() > server[slot].count();
                if (more && (stack.count() > stack.limit() || slot >= SIZE && !container.takes(slot - SIZE, stack))) {
                    return false;
                }
            }
            goal[slot] = stack.count() > 0 ? stack : Stack.EMPTY;
        }
        final List<Stack> outside = thrown.stream().map(stack -> take(all, stack)).toList();
        final List<ClickPlan.Click> clicks = ClickPlan.find(server, pointer, goal, outside, this::isSpare, this::isResult);
        if (clicks == null) {
            return false;
        }
        click(clicks, out);
        for (int slot : changed) {
            agreed[slot] = client[slot].plus(kept.getOrDefault(slot, Stack.EMPTY));
        }
        forgetUses();
        thrown.clear();
        return true;
    }

    private void forgetUses() {
        if (lastReport >= lastUse || tick - lastUse >= REPORT_TICKS) {
            used.clear();
        }
    }

    private static Stack take(Map<Stack, Integer> all, Stack stack) {
        Stack best = null;
        for (Map.Entry<Stack, Integer> entry : all.entrySet()) {
            final Stack item = entry.getKey();
            if (item.id() == stack.id() && entry.getValue() > 0
                    && (best == null || Math.abs(item.damage() - stack.damage()) < Math.abs(best.damage() - stack.damage()))) {
                best = item;
            }
        }
        if (best == null) {
            return stack;
        }
        all.merge(best, -stack.count(), Integer::sum);
        return best.withCount(stack.count());
    }

    private boolean isMixedUp(int slot) {
        int id = NOTHING;
        for (Stack stack : new Stack[] {server[slot], agreed[slot], client[slot]}) {
            if (stack.count() > 0 && id != NOTHING && stack.id() != id && !server[slot].isAlike(agreed[slot])) {
                return true;
            }
            id = stack.count() > 0 ? stack.id() : id;
        }
        return false;
    }

    private boolean isSpare(int slot) {
        return slot >= MAIN && (slot < SIZE || isOpen() && container.size() > container.blockSize() && container.takes(slot - SIZE, Stack.EMPTY));
    }

    private void ask(LegacyPacketBuffer out) {
        final int slot = doubtful.iterator().next();
        doubtful.remove(slot);
        final ClickPlan.Click click = new ClickPlan.Click(slot, false);
        click(List.of(click, click), out);
        asked = slot;
        told = false;
    }

    private boolean isResult(int slot) {
        return isProduct(slot) || slot >= SIZE && container.isResult(slot - SIZE);
    }

    private boolean isProduct(int slot) {
        return slot == PRODUCT || slot == SIZE && container != null && container.isWorkbench();
    }

    private boolean make(LegacyPacketBuffer out) {
        final List<Integer> changed = changed();
        final Recipes.Making making = explain(missing(changed, Map.of()));
        if (making == null || making.recipes().isEmpty()) {
            return false;
        }
        if (isOpening()) {
            await();
            return true;
        }
        final int[] spare = new int[server.length];
        final int[] first = new int[server.length]; // those the client has put something else in since come first
        for (int slot : changed) {
            if (isMixedUp(slot) && tick - lastUse >= USE_TICKS) {
                fail(out);
                return true;
            }
            if (isMixedUp(slot) || unheard.containsKey(slot)) { // the server may have yet to hear of what the client used up
                return true;
            }
            final int left = client[slot].id() == agreed[slot].id() ? client[slot].count() : 0;
            spare[slot] = isResult(slot) || agreed[slot].isEmpty() ? 0 : Math.clamp(agreed[slot].count() - left, 0, server[slot].count());
            first[slot] = left == 0 && client[slot].count() > 0 ? 1 : 0;
        }
        for (Map.Entry<Recipe, Integer> entry : making.recipes().entrySet()) {
            if (take(entry.getKey(), entry.getValue(), spare, out)) {
                return true;
            }
        }
        final Recipe recipe = making.recipes().keySet().iterator().next();
        final int times = making.recipes().get(recipe);
        final boolean onGrid = changed.stream().anyMatch(slot -> slot < ARMOUR && spare[slot] > 0);
        final boolean workbench = container != null && container.isWorkbench()
                && (hasLoaded() || !recipe.fits(OWN_GRID) || !onGrid && !container.isSuspended());
        final List<Integer> elsewhere = changed.stream()
                .filter(slot -> spare[slot] > 0 && recipe.needs(server[slot].id()) > 0 && (workbench ? slot < MAIN : slot >= SIZE)).toList();
        if (!elsewhere.isEmpty() && !hasLoaded()) {
            fetch(elsewhere, spare, out);
            return true;
        }
        if (!workbench) {
            suspend(out);
        } else if (container.isSuspended()) {
            resume(out);
            return true;
        }
        for (Recipe kind = recipe; kind != null; kind = tellsProducts ? kind.smaller() : null) {
            if (!refused.contains(kind)
                    && load(kind, workbench ? SIZE + 1 : CRAFTING, workbench ? WORKBENCH_GRID : OWN_GRID, times, spare, first, out)) {
                return true;
            }
        }
        if (!makeRoom(workbench ? SIZE + 1 : CRAFTING, workbench ? WORKBENCH_GRID * WORKBENCH_GRID : OWN_GRID * OWN_GRID, spare, out)) {
            fail(out);
        }
        return true;
    }

    private boolean take(Recipe recipe, int times, int[] spare, LegacyPacketBuffer out) {
        final int product = isOpen() ? SIZE : PRODUCT;
        final int size = isOpen() ? WORKBENCH_GRID : OWN_GRID;
        if (isOpen() && !container.isWorkbench()) {
            return false;
        }
        for (Recipe kind = recipe; kind != null; kind = tellsProducts ? kind.smaller() : null) {
            for (int[] placement : refused.contains(kind) ? List.<int[]>of() : kind.placements(size)) {
                if (!CraftPlan.isLoaded(server, product + 1, placement)) {
                    continue;
                }
                if (tellsProducts && server[product].id() != recipe.product()) {
                    refused.add(kind);
                    break;
                }
                take(recipe, kind, product, Math.min(times, CraftPlan.times(server, product + 1, placement)), placement.length, spare, out);
                return true;
            }
        }
        return false;
    }

    private Recipes.Making explain(Map<Integer, Integer> missing) {
        final int size = container != null && container.isWorkbench() ? WORKBENCH_GRID : OWN_GRID;
        final List<Integer> uses = later.stream().filter(use -> use.consumes && isReported(use)).map(Use::id).toList();
        final int unknown = Math.min(uses.size(), MAX_LATE_USES);
        for (int most : new int[] {0, MAX_USES}) {
            Recipes.Making best = null;
            for (int mask = (1 << unknown) - 1; mask >= 0; mask--) { // which of the late clicks used something up
                final Map<Integer, Integer> left = new HashMap<>(missing);
                for (int i = 0; i < uses.size(); i++) {
                    if (i >= unknown || (mask & 1 << i) != 0) {
                        left.merge(uses.get(i), -1, Integer::sum);
                    }
                }
                final Recipes.Making making = Recipes.explain(left, size, id -> used.contains(id) ? most : 0);
                if (making != null && making.exact()) {
                    return making;
                }
                best = best == null ? making : best;
            }
            if (best != null) {
                return best;
            }
            if (missing.entrySet().stream().allMatch(entry -> entry.getValue() >= (used.contains(entry.getKey()) ? -MAX_USES : 0))) {
                return null; // the client has not used up what we thought it would
            }
        }
        return null;
    }

    private boolean hasLoaded() {
        return isOpen() && container.isWorkbench()
                && Arrays.stream(server, SIZE + 1, server.length).anyMatch(stack -> !stack.isEmpty());
    }

    private boolean isFree(int slot) {
        return client[slot].count() == 0;
    }

    private void fetch(List<Integer> slots, int[] spare, LegacyPacketBuffer out) {
        if (slots.getFirst() < MAIN) {
            suspend(out);
        } else if (container.isSuspended()) {
            resume(out);
            return;
        }
        final Stack[] goal = CraftPlan.move(server, slots, spare, this::isFree);
        final List<ClickPlan.Click> clicks = goal == null ? null
                : ClickPlan.find(server, pointer, goal, List.of(), this::isSpare, this::isResult);
        if (clicks == null) {
            fail(out);
            return;
        }
        click(clicks, out);
        follow(goal);
    }

    private void follow(Stack[] goal) {
        for (int i = CRAFTING; i < goal.length; i++) {
            final int more = goal[i].count() - server[i].count();
            if (!goal[i].isEmpty() && goal[i].id() == agreed[i].id() && goal[i].id() == server[i].id()) {
                agreed[i] = agreed[i].withCount(agreed[i].count() + more);
            } else if (!goal[i].equals(server[i])) {
                agreed[i] = goal[i];
            }
        }
    }

    private boolean load(Recipe kind, int grid, int size, int times, int[] spare, int[] first, LegacyPacketBuffer out) {
        int n = times;
        for (int ingredient : kind.ingredients()) {
            final Stack stack = new Stack(ingredient, 1, 0);
            n = Math.min(n, stack.isStackable() ? stack.limit() : 1);
        }
        for (; n > 0; n /= 2) {
            Stack[] goal = null;
            List<ClickPlan.Click> clicks = null;
            for (int[] placement : kind.placements(size)) {
                final Stack[] slots = CraftPlan.load(server, grid, placement, n, spare, first, this::isFree);
                final List<ClickPlan.Click> way = slots == null ? null
                        : ClickPlan.find(server, pointer, slots, List.of(), this::isSpare, this::isResult);
                if (way != null && (clicks == null || way.size() < clicks.size())) {
                    goal = slots;
                    clicks = way;
                }
            }
            if (clicks != null && (clicks.size() <= MAX_LOAD_CLICKS || n == 1)) {
                click(clicks, out);
                follow(goal);
                return true;
            }
        }
        return false;
    }

    private void take(Recipe recipe, Recipe kind, int product, int times, int cells, int[] spare, LegacyPacketBuffer out) {
        if (!tellsProducts) {
            server[product] = new Stack(recipe.product(), recipe.count(), 0);
        }
        final Stack made = server[product];
        final int[] wanted = new int[SIZE];
        for (int i = MAIN; i < SIZE; i++) {
            if (client[i].id() == made.id()) {
                wanted[i] = client[i].count() - (agreed[i].id() == made.id() ? agreed[i].count() : 0);
            }
        }
        final int hand = later.stream().anyMatch(use -> use.id == made.id() && isReported(use)) ? lateSlot(made.id()) : NOTHING;
        List<CraftPlan.Taken> taken = CraftPlan.take(server, made, Math.min(times, MAX_TAKES), wanted, recipe.count(), hand, this::isFree);
        if (taken.isEmpty()) {
            final int away = thrown.stream().filter(stack -> stack.id() == made.id()).mapToInt(Stack::count).sum() / recipe.count();
            final int most = Math.min(Math.min(times, away), made.isStackable() ? Math.max(1, made.limit() / made.count()) : 1);
            if (most == 0) {
                if (!makeRoom(product + 1, cells, spare, out)) {
                    fail(out);
                }
                return;
            }
            taken = List.of(new CraftPlan.Taken(ClickPlan.OUTSIDE, most));
            throwAway(made.id(), most * recipe.count());
        }
        final List<ClickPlan.Click> clicks = new ArrayList<>();
        int all = 0;
        for (CraftPlan.Taken some : taken) {
            clicks.addAll(Collections.nCopies(some.times(), new ClickPlan.Click(product, false)));
            clicks.add(new ClickPlan.Click(some.slot(), false));
            all += some.times();
            if (some.slot() == ClickPlan.OUTSIDE) {
                continue;
            }
            final int before = agreed[some.slot()].id() == made.id() ? agreed[some.slot()].count() : 0;
            agreed[some.slot()] = new Stack(made.id(), before + some.times() * recipe.count(), 0);
        }
        click(clicks, out);
        for (int i = product + 1; i <= product + cells; i++) {
            agreed[i] = agreed[i].minus(all);
        }
        for (int ingredient : recipe.ingredients()) {
            int less = all * (recipe.needs(ingredient) - kind.needs(ingredient));
            for (int i = CRAFTING; i < agreed.length && less > 0; i++) {
                if (agreed[i].id() == ingredient) {
                    final int n = Math.clamp(agreed[i].count() - (client[i].id() == ingredient ? client[i].count() : 0), 0, less);
                    agreed[i] = agreed[i].minus(n);
                    less -= n;
                }
            }
        }
        refused.clear();
    }

    private void throwAway(int id, int count) {
        for (int i = 0; i < thrown.size() && count > 0; i++) {
            final int n = thrown.get(i).id() == id ? Math.min(count, thrown.get(i).count()) : 0;
            thrown.set(i, thrown.get(i).minus(n));
            count -= n;
        }
        thrown.removeIf(Stack::isEmpty);
    }

    private boolean makeRoom(int grid, int cells, int[] spare, LegacyPacketBuffer out) {
        for (int i = grid; i < grid + cells; i++) {
            final Stack[] goal = server.clone();
            final int slot = CraftPlan.vacate(goal, i);
            final List<ClickPlan.Click> clicks = slot < 0 ? null
                    : ClickPlan.find(server, pointer, goal, List.of(), this::isSpare, this::isResult);
            if (clicks != null) {
                click(clicks, out);
                follow(goal);
                return true;
            }
        }
        for (int i = MAIN; i < SIZE; i++) {
            if (server[i].isEmpty() || spare[i] < server[i].count()) {
                continue;
            }
            final Stack stack = server[i];
            final Stack[] goal = server.clone();
            goal[i] = Stack.EMPTY;
            List<Stack> outside = List.of();
            if (thrown.stream().filter(other -> other.id() == stack.id()).mapToInt(Stack::count).sum() >= stack.count()) {
                outside = List.of(stack);
            } else {
                final int slot = i;
                final int with = IntStream.range(MAIN, SIZE).filter(j -> j != slot && CraftPlan.isRoom(server[j], stack)).findFirst().orElse(NOTHING);
                if (with == NOTHING) {
                    continue;
                }
                goal[with] = stack.withCount(server[with].count() + stack.count());
            }
            final List<ClickPlan.Click> clicks = ClickPlan.find(server, pointer, goal, outside, this::isSpare, this::isResult);
            if (clicks != null) {
                click(clicks, out);
                follow(goal);
                outside.forEach(away -> throwAway(away.id(), away.count()));
                return true;
            }
        }
        return false;
    }

    private void fail(LegacyPacketBuffer out) {
        if (hasLoaded()) {
            clear(out);
        } else {
            undo();
        }
    }

    private void clear(LegacyPacketBuffer out) {
        if (!clearing) {
            clearing = true;
            clearingSince = tick;
        }
        if (hasLoaded()) {
            final List<Integer> slots = IntStream.range(SIZE + 1, server.length).filter(slot -> !server[slot].isEmpty()).boxed().toList();
            final int[] all = Arrays.stream(server).mapToInt(Stack::count).toArray();
            final Stack[] goal = CraftPlan.move(server, slots, all, this::isFree);
            final List<ClickPlan.Click> clicks = goal == null || tick - clearingSince >= ANSWER_TICKS ? null
                    : ClickPlan.find(server, pointer, goal, List.of(), this::isSpare, this::isResult);
            if (clicks != null) {
                click(clicks, out);
                return;
            }
            closeWindow(out); // servers give it back, or drop it
            leaveContainer();
        }
        undo();
    }

    private boolean isOpen() {
        return container != null && container.isOpen();
    }

    private boolean isOpening() {
        return container != null && !container.isOpen() && !container.isSuspended();
    }

    private void await() {
        if (tick - openedAt >= OPEN_TICKS) {
            leaveContainer();
            undo();
        }
    }

    private void suspend(LegacyPacketBuffer out) {
        if (isOpen()) {
            closeWindow(out);
            container.suspend();
        }
    }

    private void resume(LegacyPacketBuffer out) {
        container.resume(out);
        openedAt = tick;
    }

    private int window() {
        return isOpen() ? container.window() : PLAYER_WINDOW;
    }

    private void closeWindow(LegacyPacketBuffer out) {
        if (isOpen()) {
            out.begin(0x65).writeByte(container.window());
        }
    }

    private void click(List<ClickPlan.Click> clicks, LegacyPacketBuffer out) {
        final Stack[] slots = server.clone();
        Stack onPointer = pointer;
        answers = 0;
        for (ClickPlan.Click click : clicks) {
            final int slot = click.slot();
            final boolean outside = slot == ClickPlan.OUTSIDE;
            final Stack before = outside ? Stack.EMPTY : slots[slot];
            final Stack pointerBefore = onPointer;
            final Map<Integer, Stack> left = new HashMap<>();
            if (!outside && isProduct(slot)) { // takes all of it, and one of each ingredient
                onPointer = before.withCount(onPointer.count() + before.count());
                for (int i = slot + 1; i <= slot + (slot == PRODUCT ? OWN_GRID * OWN_GRID : WORKBENCH_GRID * WORKBENCH_GRID); i++) {
                    if (!slots[i].isEmpty()) {
                        slots[i] = slots[i].minus(1);
                        left.put(i, slots[i]);
                        if (slots[i].isEmpty()) {
                            slots[slot] = Stack.EMPTY;
                            left.put(slot, Stack.EMPTY);
                        }
                    }
                }
            } else {
                onPointer = ClickPlan.click(slots, onPointer, click);
                if (!outside) {
                    left.put(slot, slots[slot]);
                }
            }
            answers += onPointer.equals(pointerBefore) ? 0 : 1;
            action++;
            final ByteBuf o = out.begin(0x66).writeByte(window())
                    .writeShort(outside ? slot : windowSlot(slot)).writeBoolean(click.right()).writeShort(action).writeShort(before.id());
            if (!before.isEmpty()) {
                o.writeByte(before.count()).writeByte(Math.min(before.damage(), MAX_SLOT_DAMAGE));
            }
            sent.add(new Sent(action, left, onPointer));
            if (sent.size() > MAX_SENT) {
                sent.poll();
            }
        }
        clicking = !clicks.isEmpty();
        usedSince.clear();
        answered = false;
        lastClick = tick;
    }

    private int windowSlot(int slot) {
        return !isOpen() ? slot : slot < SIZE ? container.playerWindowSlot(slot) : container.windowSlot(slot - SIZE);
    }

    private void putAway(LegacyPacketBuffer out) {
        if (isOpening()) {
            leaveContainer();
        }
        if (!puttingAway) {
            puttingAway = true;
            for (int slot = SIZE - 1; slot >= MAIN; slot--) {
                if (server[slot].isEmpty()) {
                    click(List.of(new ClickPlan.Click(slot, false)), out);
                    return;
                }
            }
        }
        puttingAway = false;
        pointer = Stack.EMPTY; // servers give it back, or drop it
        out.begin(0x65).writeByte(window());
        if (isOpen()) {
            leaveContainer();
        }
    }

    boolean isDue() {
        return !left.isEmpty() || !strays.isEmpty() || !isClicking() && (isDue(pockets) || contents != null && isDue(contents));
    }

    private boolean isDue(Area area) {
        if (area.everything) {
            return true;
        }
        if (area == contents) {
            return area.due || container.barsMoved() && tick - area.dueSince >= STALE_TICKS;
        }
        final boolean guessing = lastGuess > lastReport && tick - lastGuess < REPORT_TICKS;
        final boolean moved = lastWindow > lastReport && tick - lastWindow < REPORT_TICKS
                && Arrays.stream(client).anyMatch(stack -> stack.count() > 0);
        return area.due && !guessing && later.isEmpty()
                && (tick - lastSign <= WINDOW_TICKS && !moved || lastReport == tick || tick - area.dueSince > REPORT_TICKS);
    }

    void write(LegacyPacketBuffer out) {
        for (OpenContainer closed = left.poll(); closed != null; closed = left.poll()) {
            closed.close(world, out);
        }
        for (OpenContainer stray = strays.poll(); stray != null; stray = strays.poll()) {
            stray.close(world, out);
            undo();
        }
        if (isClicking()) {
            return;
        }
        if (isDue(pockets)) {
            final int before = heldId(slot);
            final boolean everything = pockets.everything;
            final boolean[] dirty = update(pockets, SIZE);
            boolean written = write(MAIN_PART, MAIN_PART_SIZE, everything, dirty, out);
            written |= write(CRAFTING_PART, SMALL_PART_SIZE, everything, dirty, out);
            written |= write(ARMOUR_PART, SMALL_PART_SIZE, everything, dirty, out);
            if (written) {
                replaced = heldId(slot) == before ? NOTHING : before;
                lastWrite = tick;
            }
        }
        if (contents != null && isDue(contents)) {
            final boolean everything = contents.everything;
            final boolean[] dirty = Arrays.copyOfRange(update(contents, client.length), SIZE, client.length);
            contents.dueSince = tick;
            container.write(Arrays.copyOfRange(client, SIZE, client.length), everything ? null : dirty, world, out);
        }
    }

    private boolean[] update(Area area, int to) {
        final boolean[] dirty = new boolean[client.length];
        final Stack[] slots = slots(area);
        boolean any = area.everything;
        for (int i = area.from; i < to; i++) {
            if (client[i].isAlike(agreed[i]) && !unheard.containsKey(i)) {
                dirty[i] = !server[i].equals(client[i]);
                any |= dirty[i];
                client[i] = server[i];
                agreed[i] = server[i];
            }
        }
        if (any) {
            supersede(area, slots);
            area.old.getLast().until = tick;
            area.old.getLast().next = slots(area);
        }
        area.due = false;
        area.everything = false;
        return dirty;
    }

    private boolean write(int part, int size, boolean everything, boolean[] dirty, LegacyPacketBuffer out) {
        boolean needed = everything;
        for (int i = 0; i < size && !needed; i++) {
            final int slot = slot(part, i);
            needed = slot >= 0 && dirty[slot];
        }
        if (!needed) {
            return false;
        }
        final ByteBuf o = out.begin(0x05).writeInt(part).writeShort(size);
        for (int i = 0; i < size; i++) {
            final int slot = slot(part, i);
            (slot < 0 || client[slot].count() == 0 ? Stack.EMPTY : client[slot]).write(o);
        }
        return true;
    }
}
