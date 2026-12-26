package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

final class ContainerData {

    private static final String ID = "id";
    private static final String CHEST = "Chest";
    private static final String FURNACE = "Furnace";
    private static final String ITEMS = "Items";
    private static final String SLOT = "Slot";
    private static final String COUNT = "Count";
    private static final String DAMAGE = "Damage";

    private ContainerData() {
    }

    static void writeChest(int x, int y, int z, Stack[] slots, ByteBuf out) {
        final ByteBuf nbt = SavedData.block(CHEST, x, y, z);
        writeItems(slots, nbt);
        SavedData.pack(nbt, out);
    }

    static void writeFurnace(int x, int y, int z, Stack[] slots, int burning, int cooked, ByteBuf out) {
        final ByteBuf nbt = SavedData.block(FURNACE, x, y, z);
        SavedData.tag(SavedData.SHORT, "BurnTime", nbt).writeShort(burning);
        SavedData.tag(SavedData.SHORT, "CookTime", nbt).writeShort(cooked);
        writeItems(slots, nbt);
        SavedData.pack(nbt, out);
    }

    private static void writeItems(Stack[] slots, ByteBuf nbt) {
        SavedData.tag(SavedData.LIST, ITEMS, nbt).writeByte(SavedData.COMPOUND);
        nbt.writeInt((int) Arrays.stream(slots).filter(stack -> !stack.isEmpty()).count());
        for (int i = 0; i < slots.length; i++) {
            if (!slots[i].isEmpty()) {
                SavedData.tag(SavedData.BYTE, SLOT, nbt).writeByte(i);
                SavedData.tag(SavedData.SHORT, ID, nbt).writeShort(slots[i].id());
                SavedData.tag(SavedData.BYTE, COUNT, nbt).writeByte(slots[i].count());
                SavedData.tag(SavedData.SHORT, DAMAGE, nbt).writeShort(slots[i].damage());
                nbt.writeByte(SavedData.END);
            }
        }
        nbt.writeByte(SavedData.END);
    }

    static Stack[] read(ByteBuf in, int size) {
        if (in.readByte() != SavedData.COMPOUND) {
            return null;
        }
        LegacyTypes.readUtf(in);
        final Stack[] slots = new Stack[size];
        Arrays.fill(slots, Stack.EMPTY);
        boolean known = false;
        for (byte type = in.readByte(); type != SavedData.END; type = in.readByte()) {
            final String name = LegacyTypes.readUtf(in);
            switch (type) {
                case SavedData.SHORT -> in.skipBytes(2);
                case SavedData.INT -> in.skipBytes(4);
                case SavedData.STRING -> {
                    final String value = LegacyTypes.readUtf(in);
                    known |= name.equals(ID) && (value.equals(CHEST) || value.equals(FURNACE));
                }
                case SavedData.LIST -> {
                    final byte content = in.readByte();
                    final int count = in.readInt();
                    if (count > 0 && content != SavedData.COMPOUND) {
                        return null;
                    }
                    for (int i = 0; i < count; i++) {
                        readItem(in, slots);
                    }
                }
                default -> { // neither has anything else
                    return null;
                }
            }
        }
        return known ? slots : null;
    }

    private static void readItem(ByteBuf in, Stack[] slots) {
        int slot = -1;
        int id = -1;
        int count = 0;
        int damage = 0;
        for (byte type = in.readByte(); type != SavedData.END; type = in.readByte()) {
            final String name = LegacyTypes.readUtf(in);
            final int value = switch (type) {
                case SavedData.BYTE -> in.readByte();
                case SavedData.SHORT -> in.readShort();
                default -> throw new IllegalArgumentException("Tag of type " + type + " in an item");
            };
            switch (name) {
                case SLOT -> slot = value;
                case ID -> id = value;
                case COUNT -> count = value;
                case DAMAGE -> damage = value;
                default -> {
                }
            }
        }
        if (slot >= 0 && slot < slots.length && id > 0 && count > 0) {
            slots[slot] = new Stack(id, count, damage);
        }
    }
}
