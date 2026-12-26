package org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4;

import java.util.Map;
import org.aokod.legacybridge.protocol.LegacyProtocolVersion;

public final class Remapper1_6_4 {

    private static final int STONE = 1;
    private static final int WOOL = 35;
    private static final int FENCE = 85;
    private static final int PUMPKIN = 86;

    /** (id &lt;&lt; 4 | meta) -> (id &lt;&lt; 4 | meta), for 1.7.2 block ids 0..255. */
    private static final short[] BLOCKS = new short[256 << 4];
    private static final boolean[] BLOCK_NEEDS_REMAP = new boolean[256];
    private static final boolean[] VALID_BLOCK = new boolean[256];

    private static final byte[] BIOMES = new byte[256];
    private static final boolean[] BIOME_NEEDS_REMAP = new boolean[256];

    private static final Map<String, String> SOUNDS = Map.ofEntries(
        Map.entry("game.neutral.hurt.fall.big", "damage.fallbig"),
        Map.entry("game.player.hurt.fall.big", "damage.fallbig"),
        Map.entry("game.hostile.hurt.fall.big", "damage.fallbig"),
        Map.entry("game.neutral.hurt.fall.small", "damage.fallsmall"),
        Map.entry("game.player.hurt.fall.small", "damage.fallsmall"),
        Map.entry("game.hostile.hurt.fall.small", "damage.fallsmall"),
        Map.entry("game.neutral.hurt", "damage.hit"),
        Map.entry("game.player.hurt", "damage.hit"),
        Map.entry("game.hostile.hurt", "damage.hit"),
        Map.entry("game.neutral.die", "damage.hit"),
        Map.entry("game.player.die", "damage.hit"),
        Map.entry("game.hostile.die", "damage.hit"),
        Map.entry("game.neutral.swim.splash", "liquid.splash"),
        Map.entry("game.player.swim.splash", "liquid.splash"),
        Map.entry("game.hostile.swim.splash", "liquid.splash"),
        Map.entry("game.neutral.swim", "liquid.swim"),
        Map.entry("game.player.swim", "liquid.swim"),
        Map.entry("game.hostile.swim", "liquid.swim"),
        Map.entry("creeper.primed", "random.fuse"),
        Map.entry("game.tnt.primed", "random.fuse"),
        Map.entry("dig.glass", "random.glass"),
        Map.entry("game.potion.smash", "random.glass")
    );

    static {
        for (int i = 0; i < BLOCKS.length; i++) {
            BLOCKS[i] = (short) i;
        }
        for (int id = 0; id <= 159; id++) {
            VALID_BLOCK[id] = true;
        }
        for (int id = 170; id <= 173; id++) {
            VALID_BLOCK[id] = true;
        }

        for (int id = 0; id < 256; id++) {
            if (!VALID_BLOCK[id]) {
                for (int meta = 0; meta < 16; meta++) {
                    block(id, meta, STONE, 0);
                }
            }
        }
        block(3, 1, 3, 0);
        block(3, 2, 3, 0);
        for (int id : new int[] {5, 125}) {
            block(id, 4, id, 0);
            block(id, 5, id, 1);
        }
        for (int stage : new int[] {0, 8}) {
            block(6, 4 | stage, 6, stage);
            block(6, 5 | stage, 6, 1 | stage);
        }
        for (int half : new int[] {0, 8}) {
            block(126, 4 | half, 126, half);
            block(126, 5 | half, 126, 1 | half);
        }
        block(12, 1, 12, 0);
        for (int meta = 1; meta < 16; meta++) {
            block(38, meta, 38, 0);
        }
        for (int meta = 3; meta < 16; meta++) {
            block(97, meta, 97, 2);
        }
        for (int meta = 0; meta < 16; meta++) {
            block(95, meta, 20, 0);
            block(160, meta, 102, 0);
        }
        for (int meta = 0; meta < 16; meta++) {
            final int type = (meta & 3) == 1 ? 1 : 0;
            block(161, meta, 18, (meta & 0xC) | type);
            block(162, meta, 17, (meta & 0xC) | type);
        }
        for (int meta = 0; meta < 16; meta++) {
            block(163, meta, 53, meta);
            block(164, meta, 134, meta);
        }
        for (int meta = 0; meta < 16; meta++) {
            block(174, meta, 79, 0);
        }
        block(175, 0, 37, 0); // sunflower -> dandelion
        block(175, 1, 38, 0); // lilac -> rose
        block(175, 2, 31, 1); // double grass -> tall grass
        block(175, 3, 31, 2); // large fern -> fern
        block(175, 4, 38, 0); // rose bush -> rose
        block(175, 5, 38, 0); // peony -> rose
        block(175, 6, 31, 1);
        block(175, 7, 31, 1);
        for (int meta = 8; meta < 16; meta++) {
            block(175, meta, 0, 0);
        }

        for (int id = 0; id < 256; id++) {
            BIOMES[id] = (byte) id;
        }
        final int[][] biomeMap = {
            {23, 21}, {24, 0}, {25, 16}, {26, 16}, {27, 4}, {28, 18}, {29, 4}, {30, 5}, {31, 19},
            {32, 5}, {33, 19}, {34, 3}, {35, 1}, {36, 1}, {37, 2}, {38, 2}, {39, 2}
        };
        for (int[] entry : biomeMap) {
            BIOMES[entry[0]] = (byte) entry[1];
        }
        for (int id = 128; id < 255; id++) {
            final int base = id - 128;
            BIOMES[id] = base <= 22 ? (byte) base : BIOMES[base];
        }
        for (int id = 40; id < 128; id++) {
            BIOMES[id] = 1; // unknown -> plains
        }
        BIOMES[255] = (byte) 255; // "not computed yet": the client works it out itself
        for (int id = 0; id < 256; id++) {
            BIOME_NEEDS_REMAP[id] = (BIOMES[id] & 0xFF) != id;
        }
    }

    private static final int TIER_1_6 = 0;
    private static final int TIER_1_5 = 1;
    private static final int TIER_1_4_6 = 2;
    private static final int TIER_1_4_4 = 3;
    private static final int TIER_1_4_2 = 4;
    private static final int TIER_1_3 = 5;
    private static final int TIER_1_2_4 = 6;
    private static final int TIER_1_2_1 = 7;
    private static final int TIER_1_1 = 8;
    private static final int TIER_1_0 = 9;
    private static final int TIER_B1_8 = 10;
    private static final int TIER_B1_7 = 11;
    private static final int TIER_B1_6 = 12;
    private static final int TIER_B1_5 = 13;
    private static final int TIER_B1_4 = 14;
    private static final int TIER_B1_3 = 15;
    private static final int TIER_B1_2 = 16;
    private static final int TIER_B1_1 = 17;
    private static final int TIER_A1_2 = 18;
    private static final int TIER_A1_1 = 19;
    private static final int TIER_A1_0_17 = 20;
    private static final int TIER_A1_0_16 = 21;

    private static final Remapper1_6_4 R1_6 = new Remapper1_6_4(TIER_1_6);
    private static final Remapper1_6_4 R1_5 = new Remapper1_6_4(TIER_1_5);
    private static final Remapper1_6_4 R1_4_6 = new Remapper1_6_4(TIER_1_4_6);
    private static final Remapper1_6_4 R1_4_4 = new Remapper1_6_4(TIER_1_4_4);
    private static final Remapper1_6_4 R1_4_2 = new Remapper1_6_4(TIER_1_4_2);
    private static final Remapper1_6_4 R1_3 = new Remapper1_6_4(TIER_1_3);
    private static final Remapper1_6_4 R1_2_4 = new Remapper1_6_4(TIER_1_2_4);
    private static final Remapper1_6_4 R1_2_1 = new Remapper1_6_4(TIER_1_2_1);
    private static final Remapper1_6_4 R1_1 = new Remapper1_6_4(TIER_1_1);
    private static final Remapper1_6_4 R1_0 = new Remapper1_6_4(TIER_1_0);
    private static final Remapper1_6_4 B1_8 = new Remapper1_6_4(TIER_B1_8);
    private static final Remapper1_6_4 B1_7 = new Remapper1_6_4(TIER_B1_7);
    private static final Remapper1_6_4 B1_6 = new Remapper1_6_4(TIER_B1_6);
    private static final Remapper1_6_4 B1_5 = new Remapper1_6_4(TIER_B1_5);
    private static final Remapper1_6_4 B1_4 = new Remapper1_6_4(TIER_B1_4);
    private static final Remapper1_6_4 B1_3 = new Remapper1_6_4(TIER_B1_3);
    private static final Remapper1_6_4 B1_2 = new Remapper1_6_4(TIER_B1_2);
    private static final Remapper1_6_4 B1_1 = new Remapper1_6_4(TIER_B1_1);
    private static final Remapper1_6_4 A1_2 = new Remapper1_6_4(TIER_A1_2);
    private static final Remapper1_6_4 A1_1 = new Remapper1_6_4(TIER_A1_1);
    private static final Remapper1_6_4 A1_0_17 = new Remapper1_6_4(TIER_A1_0_17);
    private static final Remapper1_6_4 A1_0_16 = new Remapper1_6_4(TIER_A1_0_16);

    public static Remapper1_6_4 forClient(int protocol) {
        if (protocol <= LegacyProtocolVersion.A1_0_16) {
            return A1_0_16;
        }
        if (protocol <= LegacyProtocolVersion.A1_0_17) {
            return A1_0_17;
        }
        if (protocol <= LegacyProtocolVersion.A1_1) {
            return A1_1;
        }
        if (protocol <= LegacyProtocolVersion.A1_2_2) {
            return A1_2;
        }
        if (protocol <= LegacyProtocolVersion.B1_1) {
            return B1_1;
        }
        if (protocol <= LegacyProtocolVersion.B1_2) {
            return B1_2;
        }
        if (protocol <= LegacyProtocolVersion.B1_3) {
            return B1_3;
        }
        if (protocol <= LegacyProtocolVersion.B1_4) {
            return B1_4;
        }
        if (protocol <= LegacyProtocolVersion.B1_5) {
            return B1_5;
        }
        if (protocol <= LegacyProtocolVersion.B1_6) {
            return B1_6;
        }
        if (protocol <= LegacyProtocolVersion.B1_7) {
            return B1_7;
        }
        if (protocol <= LegacyProtocolVersion.B1_8) {
            return B1_8;
        }
        if (protocol <= LegacyProtocolVersion.R1_0) {
            return R1_0;
        }
        if (protocol <= LegacyProtocolVersion.R1_1) {
            return R1_1;
        }
        if (protocol <= LegacyProtocolVersion.R1_2_3) {
            return R1_2_1;
        }
        if (protocol <= LegacyProtocolVersion.R1_2_5) {
            return R1_2_4;
        }
        if (protocol <= LegacyProtocolVersion.R1_3_2) {
            return R1_3;
        }
        if (protocol <= LegacyProtocolVersion.R1_4_2) {
            return R1_4_2;
        }
        if (protocol <= LegacyProtocolVersion.R1_4_5) {
            return R1_4_4;
        }
        if (protocol <= LegacyProtocolVersion.R1_4_7) {
            return R1_4_6;
        }
        return protocol <= LegacyProtocolVersion.R1_5_2 ? R1_5 : R1_6;
    }

    private final int tier;
    private final short[] blocks;
    private final boolean[] blockNeedsRemap;
    private final boolean[] validBlock;

    private Remapper1_6_4(int tier) {
        this.tier = tier;
        if (tier == TIER_1_6) {
            blocks = BLOCKS;
            blockNeedsRemap = BLOCK_NEEDS_REMAP;
            validBlock = VALID_BLOCK;
            return;
        }
        blocks = BLOCKS.clone();
        blockNeedsRemap = BLOCK_NEEDS_REMAP.clone();
        validBlock = VALID_BLOCK.clone();
        validBlock[159] = false;
        for (int id = 170; id <= 173; id++) {
            validBlock[id] = false;
        }
        if (tier >= TIER_1_4_6) {
            for (int id = 146; id <= 158; id++) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_1_3) {
            for (int id = 137; id <= 145; id++) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_1_2_4) {
            for (int id = 125; id <= 136; id++) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_1_1) {
            validBlock[123] = false; // redstone lamps: 1.2
            validBlock[124] = false;
        }
        if (tier >= TIER_B1_8) {
            for (int id = 110; id <= 122; id++) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_B1_7) {
            for (int id = 97; id <= 109; id++) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_B1_6) {
            for (int id : new int[] {29, 33, 34, 36}) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_B1_5) {
            for (int id : new int[] {31, 32, 96}) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_B1_4) {
            for (int id : new int[] {27, 28, 30}) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_B1_3) {
            validBlock[95] = false; // locked chest: Beta 1.4
        }
        if (tier >= TIER_B1_2) {
            for (int id : new int[] {26, 93, 94}) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_B1_1) {
            for (int id : new int[] {21, 22, 23, 24, 25, 92}) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_A1_2) {
            validBlock[90] = false; // portal: see below
        }
        if (tier >= TIER_A1_1) {
            for (int id = 86; id <= 91; id++) {
                validBlock[id] = false;
            }
        }
        if (tier >= TIER_A1_0_16) {
            validBlock[FENCE] = false; // Alpha 1.0.17
        }
        for (int state = 0; state < blocks.length; state++) {
            final int mapped = blocks[state];
            int downgraded = downgradeTo1_5_2(mapped >>> 4, mapped & 0xF);
            if (tier >= TIER_1_4_6) {
                downgraded = downgradeTo1_4_6(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_1_4_4) {
                downgraded = downgradeTo1_4_4(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_1_3) {
                downgraded = downgradeTo1_3(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_1_2_4) {
                downgraded = downgradeTo1_2_4(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_1_2_1) {
                downgraded = downgradeTo1_2_1(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_1_1) {
                downgraded = downgradeTo1_1(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_8) {
                downgraded = downgradeToB1_8(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_7) {
                downgraded = downgradeToB1_7(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_6) {
                downgraded = downgradeToB1_6(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_5) {
                downgraded = downgradeToB1_5(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_4) {
                downgraded = downgradeToB1_4(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_2) {
                downgraded = downgradeToB1_2(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_B1_1) {
                downgraded = downgradeToB1_1(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_A1_2) {
                downgraded = downgradeToA1_2(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_A1_1) {
                downgraded = downgradeToA1_1(downgraded >>> 4, downgraded & 0xF);
            }
            if (tier >= TIER_A1_0_16 && downgraded >>> 4 == FENCE) {
                downgraded = 5 << 4; // planks: nobody can stand where a fence is, either
            }
            if (downgraded != mapped) {
                blocks[state] = (short) downgraded;
                blockNeedsRemap[state >>> 4] = true;
            }
        }
    }

    private static int downgradeTo1_5_2(int id, int meta) {
        return switch (id) {
            case 159 -> WOOL << 4 | meta; // stained clay -> wool of the same colour
            case 170 -> WOOL << 4 | 4; // hay bale -> yellow wool
            case 171 -> 78 << 4; // carpet -> the thinnest snow layer: flat, and walked through
            case 172 -> WOOL << 4 | 1; // hardened clay -> orange wool
            case 173 -> WOOL << 4 | 15; // block of coal -> black wool
            default -> id << 4 | meta;
        };
    }

    private static int downgradeTo1_4_6(int id, int meta) {
        return switch (id) {
            case 23, 158 -> 23 << 4 | (meta & 7); // dispenser, dropper -> dispenser without 1.5's "triggered" bit
            case 43, 44 -> (meta & 7) == 7 ? id << 4 | (meta & 8) | 1 : id << 4 | meta; // quartz slabs -> sandstone
            case 146 -> 54 << 4 | meta; // trapped chest -> chest
            case 147, 148 -> 70 << 4 | (meta > 0 ? 1 : 0); // weighted pressure plates -> stone, pressed while powered
            case 149 -> 93 << 4 | (meta & 3); // comparator -> repeater facing the same way
            case 150 -> 94 << 4 | (meta & 3);
            case 151 -> 126 << 4; // daylight sensor -> oak slab
            case 152 -> WOOL << 4 | 14; // block of redstone -> red wool
            case 153 -> 87 << 4; // nether quartz ore -> netherrack
            case 154 -> 118 << 4; // hopper -> cauldron
            case 155 -> 24 << 4 | (meta == 1 ? 1 : 2); // quartz -> chiseled or smooth sandstone
            case 156 -> 128 << 4 | meta; // quartz stairs -> sandstone stairs
            case 157 -> 27 << 4 | meta; // activator rail -> powered rail
            default -> id << 4 | meta;
        };
    }

    private static int downgradeTo1_4_4(int id, int meta) {
        if ((id == 43 || id == 44) && (meta & 7) == 6) {
            return id << 4 | (meta & 8) | 4; // nether brick slab -> brick slab, same half
        }
        return id << 4 | meta;
    }

    private static int downgradeTo1_3(int id, int meta) {
        return switch (id) {
            case 137 -> 84 << 4; // command block -> jukebox
            case 138 -> 20 << 4; // beacon -> glass
            case 139 -> 113 << 4; // cobblestone wall -> nether brick fence: as high, and also connects
            case 140 -> 38 << 4; // flower pot -> a flower
            case 141, 142 -> 59 << 4 | meta; // carrots, potatoes -> wheat of the same age
            case 143 -> 77 << 4 | meta; // wooden button -> stone button
            case 144 -> PUMPKIN << 4 | switch (meta & 7) { // head -> pumpkin, facing the same way on a wall
                case 2 -> 2; // north
                case 4 -> 1; // west
                case 5 -> 3; // east
                default -> 0; // south, or on the floor (the angle is in the tile entity)
            };
            case 145 -> 42 << 4; // anvil -> block of iron
            default -> id << 4 | meta;
        };
    }

    private static int downgradeTo1_2_4(int id, int meta) {
        return switch (id) {
            case 17 -> 17 << 4 | (meta & 3); // logs all stand upright
            case 125 -> 5 << 4 | (meta & 3); // double wooden slab -> planks
            case 126 -> 44 << 4 | (meta & 8) | 2; // wooden slab -> the stone-like slab that looks like oak
            case 127 -> 77 << 4 | switch (meta & 3) { // cocoa -> button on the same log
                case 0 -> 4; // the log is to the south
                case 1 -> 1; // west
                case 2 -> 3; // north
                default -> 2; // east
            };
            case 128, 134, 135, 136 -> 53 << 4 | meta; // sandstone, spruce, birch, jungle stairs -> oak stairs
            case 129 -> 56 << 4; // emerald ore -> diamond ore
            case 130 -> 54 << 4 | meta; // ender chest -> chest
            case 131 -> 77 << 4 | switch (meta & 3) { // tripwire hook -> button on the same block
                case 0 -> 3; // the block is to the north
                case 1 -> 2; // east
                case 2 -> 4; // south
                default -> 1; // west
            };
            case 132 -> 55 << 4; // tripwire -> redstone wire: flat, and can be broken
            case 133 -> WOOL << 4 | 5; // block of emerald -> lime wool
            default -> id << 4 | meta;
        };
    }

    private static int downgradeTo1_2_1(int id, int meta) {
        return id == 5 || id == 24 ? id << 4 : id << 4 | meta;
    }

    private static int downgradeTo1_1(int id, int meta) {
        return switch (id) {
            case 6, 17, 18 -> id << 4 | ((meta & 3) == 3 ? meta & ~3 : meta); // jungle sapling, log, leaves -> oak
            case 44 -> (meta & 8) != 0 ? 43 << 4 | (meta & 7) : id << 4 | meta;
            case 53 -> (meta & 4) != 0 ? 5 << 4 : id << 4 | (meta & 3); // oak -> planks
            case 67 -> (meta & 4) != 0 ? 4 << 4 : id << 4 | (meta & 3); // cobblestone
            case 98 -> id << 4 | (meta == 3 ? 0 : meta); // chiseled -> plain stone bricks
            case 108 -> (meta & 4) != 0 ? 45 << 4 : id << 4 | (meta & 3); // bricks
            case 109 -> (meta & 4) != 0 ? 98 << 4 : id << 4 | (meta & 3); // stone bricks
            case 114 -> (meta & 4) != 0 ? 112 << 4 : id << 4 | (meta & 3); // nether bricks
            case 123 -> 25 << 4; // redstone lamp, off -> note block
            case 124 -> 89 << 4; // redstone lamp, on -> glowstone
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_8(int id, int meta) {
        return switch (id) {
            case 110 -> 2 << 4; // mycelium -> grass
            case 111 -> 96 << 4; // lily pad -> closed trapdoor: flat, and can be stood on
            case 112 -> 45 << 4; // nether brick -> bricks
            case 113 -> 85 << 4; // nether brick fence -> fence
            case 114 -> 108 << 4 | meta; // nether brick stairs -> brick stairs
            case 115 -> 40 << 4; // nether wart -> red mushroom
            case 116 -> 49 << 4; // enchanting table -> obsidian
            case 117 -> 61 << 4 | 3; // brewing stand -> furnace
            case 118 -> 42 << 4; // cauldron -> block of iron
            case 119 -> 90 << 4; // end portal -> nether portal: seen, and walked through
            case 120 -> 48 << 4; // end portal frame -> mossy cobblestone
            case 121 -> 24 << 4; // end stone -> sandstone
            case 122 -> 49 << 4; // dragon egg -> obsidian
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_7(int id, int meta) {
        return switch (id) {
            case 43 -> switch (meta) {
                case 4 -> 45 << 4; // double brick slab -> bricks
                case 5 -> 43 << 4; // double stone brick slab -> double stone slab
                default -> id << 4 | meta;
            };
            case 44 -> id << 4 | (meta == 4 ? 3 : meta == 5 ? 0 : meta); // brick slab -> cobblestone, stone brick -> stone
            case 97 -> meta == 1 ? 4 << 4 : STONE << 4; // silverfish blocks -> what they pretend to be
            case 98 -> switch (meta) { // stone bricks -> stone, as hard
                case 1 -> 48 << 4; // mossy -> mossy cobblestone
                case 2 -> 4 << 4; // cracked -> cobblestone
                default -> STONE << 4;
            };
            case 99, 100 -> WOOL << 4 | (meta == 10 || meta == 15 ? 0 : id == 99 ? 12 : 14); // huge mushrooms -> white stem, brown or red cap
            case 101, 102 -> 20 << 4; // iron bars, glass pane -> glass
            case 103 -> PUMPKIN << 4; // melon -> pumpkin
            case 104, 105 -> 59 << 4 | meta; // pumpkin and melon stems -> wheat of the same age
            case 106 -> 65 << 4 | ( // vines -> ladder on the same block, which can be climbed as well
                (meta & 1) != 0 ? 2 // the block is to the south
                : (meta & 4) != 0 ? 3 // north
                : (meta & 8) != 0 ? 4 // east
                : (meta & 2) != 0 ? 5 // west
                : 2); // only above
            case 107 -> (meta & 4) == 0 ? 85 << 4 // fence gate, closed -> fence, as high
                : 96 << 4 | 4 | ((meta & 1) == 0 ? 2 : 0); // open -> open trapdoor, at the side of the way through
            case 108, 109 -> 67 << 4 | meta; // brick and stone brick stairs -> cobblestone stairs
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_6(int id, int meta) {
        return switch (id) {
            case 29, 33 -> 4 << 4; // piston -> cobblestone
            case 34 -> 5 << 4; // piston head -> planks
            case 36 -> 0; // moved by a piston -> air, for a moment
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_5(int id, int meta) {
        return switch (id) {
            case 31, 32 -> 0; // tall grass, fern, dead bush -> air: they are only there to look at
            case 96 -> (meta & 4) != 0 ? 65 << 4 | (meta & 3) + 2 // trapdoor, open -> ladder on the same side
                : (meta & 8) != 0 ? 5 << 4 // closed at the top -> planks
                : 44 << 4 | 2; // closed -> wooden slab, to stand on
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_4(int id, int meta) {
        return switch (id) {
            case 6 -> 6 << 4; // spruce and birch sapling -> the only one there was
            case 27, 28 -> 66 << 4 | (meta & 7); // powered and detector rail -> rail; bit 8 is "powered"
            case 30 -> 20 << 4; // web -> glass: keeps the player out of what would slow it down on the server
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_2(int id, int meta) {
        return switch (id) {
            // Bed -> wool, white at the pillow. A stone slab would be closer in height, but lower than the
            // bed: whoever walks onto it would be inside the bed for the server, and be sent back.
            case 26 -> WOOL << 4 | ((meta & 8) != 0 ? 0 : 14);
            case 43 -> switch (meta & 7) { // double slabs -> what they are made of
                case 1 -> 24 << 4; // sandstone
                case 2 -> 5 << 4; // planks
                case 3 -> 4 << 4; // cobblestone
                default -> 43 << 4;
            };
            case 44, 93, 94 -> 44 << 4; // slabs -> the only one there was; repeaters, too: the same stone, and can be stood on
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToB1_1(int id, int meta) {
        return switch (id) {
            case 17, 18, WOOL -> id << 4; // one kind of logs and leaves, and only white wool
            case 21 -> 56 << 4; // lapis lazuli ore -> diamond ore
            case 22 -> 57 << 4; // block of lapis lazuli -> block of diamond, the only other blue one
            case 23 -> 61 << 4 | (meta >= 2 && meta <= 5 ? meta : 3); // dispenser -> furnace, facing the same way
            case 24 -> 12 << 4; // sandstone -> sand
            case 25 -> 84 << 4; // note block -> jukebox
            case 92 -> 44 << 4; // cake -> slab, as high
            default -> id << 4 | meta;
        };
    }

    private static int downgradeToA1_2(int id, int meta) {
        return id == 90 ? 9 << 4 | 1 : id << 4 | meta;
    }

    private static int downgradeToA1_1(int id, int meta) {
        return switch (id) {
            case PUMPKIN, 91 -> 17 << 4; // pumpkin, jack-o'-lantern -> log, also best cut with an axe
            case 87 -> 45 << 4; // netherrack -> bricks: red, and nothing can be made of them
            case 88 -> 3 << 4; // soul sand -> dirt
            case 89 -> 19 << 4; // glowstone -> sponge, also yellow and soft
            default -> id << 4 | meta;
        };
    }

    private static int downgradeItemToB1_8(int id, int damage) {
        return switch (id) {
            case 369 -> 280 << 16; // blaze rod -> stick
            case 370 -> 353 << 16; // ghast tear -> sugar
            case 371 -> 266 << 16; // gold nugget -> gold ingot
            case 372 -> 40 << 16; // nether wart, brewing stand, cauldron -> what their blocks become
            case 373 -> (damage & 0x4000) != 0 ? 332 << 16 : 282 << 16; // splash potion -> snowball; others -> mushroom stew
            case 374 -> 281 << 16; // glass bottle -> bowl, as stew leaves one behind
            case 375 -> 367 << 16; // spider eye -> rotten flesh: food, though bad
            case 376 -> 39 << 16; // fermented spider eye -> brown mushroom
            case 377 -> 348 << 16; // blaze powder -> glowstone dust
            case 378 -> 341 << 16; // magma cream -> slimeball
            case 379 -> 61 << 16;
            case 380 -> 42 << 16;
            case 381 -> 368 << 16; // eye of ender -> ender pearl
            case 382 -> 360 << 16; // glistering melon -> melon slice
            default -> id > 2257 ? 2256 << 16 : id << 16 | (damage & 0xFFFF); // records other than "13" and "cat"
        };
    }

    private static int downgradeItemToB1_7(int id, int damage) {
        return switch (id) {
            case 360 -> 260 << 16; // melon slice -> apple
            case 361, 362 -> 295 << 16; // pumpkin and melon seeds -> wheat seeds
            case 363, 365, 367 -> 319 << 16; // raw beef and chicken, rotten flesh -> raw porkchop
            case 364, 366 -> 320 << 16; // steak, cooked chicken -> cooked porkchop
            case 368 -> 332 << 16; // ender pearl -> snowball: thrown, and used up
            default -> id << 16 | (damage & 0xFFFF);
        };
    }

    private static int downgradeItemToB1_6(int id, int damage) {
        return id == 359 ? 267 << 16 | (damage & 0xFFFF) : id << 16 | (damage & 0xFFFF); // iron sword: does nothing when used
    }

    private static int downgradeItemToB1_5(int id, int damage) {
        return id == 358 ? 339 << 16 : id << 16 | (damage & 0xFFFF); // paper
    }

    private static int downgradeItemToB1_3(int id, int damage) {
        return id == 357 ? 297 << 16 : id << 16 | (damage & 0xFFFF); // bread
    }

    private static int downgradeItemToB1_2(int id, int damage) {
        return switch (id) {
            case 355 -> WOOL << 16 | 14; // bed -> red wool, as its block
            case 356 -> 76 << 16; // repeater -> redstone torch
            default -> id << 16 | (damage & 0xFFFF);
        };
    }

    private static int downgradeItemToB1_1(int id, int damage) {
        return switch (id) {
            case 351 -> 337 << 16; // dyes -> clay
            case 352 -> 280 << 16; // bone -> stick
            case 353 -> 289 << 16; // sugar -> gunpowder
            case 354 -> 44 << 16; // cake -> slab, as its block
            default -> id << 16 | damageForB1_1(id, damage) & 0xFFFF;
        };
    }

    private static int downgradeItemToA1_1(int id, int damage) {
        return switch (id) {
            case 347 -> 345 << 16; // clock -> compass
            case 348 -> 289 << 16; // glowstone dust -> gunpowder
            case 349 -> 319 << 16; // raw fish -> raw porkchop
            case 350 -> 320 << 16; // cooked fish -> cooked porkchop
            default -> id > 85 && id < 256 ? downgradeToA1_1(id, 0) >>> 4 << 16 : id << 16 | (damage & 0xFFFF);
        };
    }

    private static int damageForB1_1(int id, int damage) {
        return switch (id) {
            case 268, 269, 270, 271, 290 -> damage * 32 / 59; // wood
            case 272, 273, 274, 275, 291 -> damage * 64 / 131; // stone
            case 256, 257, 258, 267, 292 -> damage * 128 / 250; // iron
            case 276, 277, 278, 279 -> damage * 1024 / 1561; // diamond
            case 293 -> damage * 256 / 1561; // diamond hoe
            case 294 -> damage * 2; // gold hoe
            case 283, 284, 285, 286, 259, 346 -> damage; // gold; flint and steel, fishing rod
            case 298, 299, 300, 301 -> damage * 3 / 5; // leather
            case 302, 303, 304, 305 -> damage * 6 / 15; // chain
            case 306, 307, 308, 309 -> damage * 12 / 15; // iron
            case 310, 311, 312, 313 -> damage * 24 / 33; // diamond
            case 314, 315, 316, 317 -> damage * 6 / 7; // gold
            default -> 0;
        };
    }

    private static void block(int id, int meta, int newId, int newMeta) {
        BLOCKS[id << 4 | meta] = (short) (newId << 4 | newMeta);
        BLOCK_NEEDS_REMAP[id] = true;
    }

    public boolean blockNeedsRemap(int id) {
        return id < 0 || id > 255 || blockNeedsRemap[id];
    }

    public int block(int idAndMeta) {
        final int id = idAndMeta >>> 4;
        if (id > 255 || idAndMeta < 0) {
            return STONE << 4;
        }
        return blocks[idAndMeta];
    }

    public boolean isValidBlock(int id) {
        return id >= 0 && id < 256 && validBlock[id];
    }

    public static boolean biomeNeedsRemap(int biome) {
        return BIOME_NEEDS_REMAP[biome & 0xFF];
    }

    public static int biome(int biome) {
        return BIOMES[biome & 0xFF] & 0xFF;
    }

    public boolean isValidItem(int id) {
        return isValidItem(id, tier);
    }

    private boolean isValidItem(int id, int tier) {
        return (id > 0 && id < 256 && validBlock[id])
            || (id >= 256 && id <= (tier >= TIER_A1_0_17 ? 344 : tier >= TIER_A1_1 ? 346 : tier >= TIER_B1_1 ? 350 : tier >= TIER_B1_2 ? 354 : tier >= TIER_B1_3 ? 356 : tier >= TIER_B1_5 ? 357 : tier >= TIER_B1_6 ? 358 : tier >= TIER_B1_7 ? 359 : tier >= TIER_B1_8 ? 368 : tier >= TIER_1_0 ? 382 : tier >= TIER_1_1 ? 383 : tier >= TIER_1_2_4 ? 385 : tier >= TIER_1_3 ? 388 : tier >= TIER_1_4_4 ? 400 : tier >= TIER_1_4_6 ? 403 : 408))
            || (id >= 417 && id <= 421 && tier == TIER_1_6)
            || (id >= 2256 && id <= (tier >= TIER_B1_8 ? 2257 : tier >= TIER_1_4_2 ? 2266 : 2267));
    }

    public int item(int id, int damage) {
        int mapped = itemTo1_0(id, damage);
        if (tier >= TIER_B1_8) {
            mapped = downgradeItemToB1_8(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_B1_7) {
            mapped = downgradeItemToB1_7(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_B1_6) {
            mapped = downgradeItemToB1_6(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_B1_5) {
            mapped = downgradeItemToB1_5(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_B1_3) {
            mapped = downgradeItemToB1_3(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_B1_2) {
            mapped = downgradeItemToB1_2(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_B1_1) {
            mapped = downgradeItemToB1_1(mapped >>> 16, mapped & 0xFFFF);
        }
        if (tier >= TIER_A1_1) {
            mapped = downgradeItemToA1_1(mapped >>> 16, mapped & 0xFFFF);
        }
        return switch (mapped >>> 16) {
            case 345 -> tier >= TIER_A1_0_17 ? 341 << 16 : mapped; // compass -> slime ball: round, and good for nothing
            case 346 -> tier >= TIER_A1_0_17 ? 280 << 16 : mapped; // fishing rod -> stick
            case FENCE -> tier >= TIER_A1_0_16 ? 5 << 16 : mapped;
            default -> mapped;
        };
    }

    private int itemTo1_0(int id, int damage) {
        if (id == 154 && tier >= TIER_1_4_6) {
            return 380 << 16; // hopper -> the cauldron item, not the cauldron block
        }
        if (id > 0 && id < 256) {
            // Block items use the block tables; damage carries the block metadata.
            if (blockNeedsRemap[id]) {
                final int meta = damage >= 0 && damage < 16 ? damage : 0;
                final int mapped = blocks[id << 4 | meta];
                if (mapped == (id << 4 | meta)) {
                    return id << 16 | (damage & 0xFFFF);
                }
                final int newId = mapped >>> 4;
                if (newId == 0) {
                    return 38 << 16; // a block that maps to air (upper plant half): hand out a flower
                }
                return newId << 16 | (mapped & 0xF);
            }
            return id << 16 | (damage & 0xFFFF);
        }
        switch (id) {
            case 349: // raw fish: salmon, clownfish, pufferfish -> fish
                if (damage >= 1 && damage <= 3) {
                    return 349 << 16;
                }
                break;
            case 350: // cooked salmon -> cooked fish
                if (damage == 1) {
                    return 350 << 16;
                }
                break;
            case 422: // minecart with command block -> minecart
                return 328 << 16;
            default:
                break;
        }
        if (tier >= TIER_1_1) {
            switch (id) { // 1.2 items, and in 1.0 1.1's
                case 383: // spawn egg -> egg; an ocelot's -> a wolf's
                    if (tier >= TIER_1_0) {
                        return 344 << 16;
                    }
                    return 383 << 16 | (damage == 98 ? 95 : damage & 0xFFFF);
                case 384: // bottle o' enchanting -> glass bottle
                    return 374 << 16;
                case 385: // fire charge -> blaze powder
                    return 377 << 16;
                default:
                    break;
            }
        }
        if (tier >= TIER_1_2_4) {
            switch (id) { // 1.3 items
                case 322: // enchanted golden apple -> golden apple
                    return 322 << 16;
                case 386, 387: // book and quill, written book -> book
                    return 340 << 16;
                case 388: // emerald -> lime dye
                    return 351 << 16 | 10;
                default:
                    break;
            }
        }
        if (tier >= TIER_1_3) {
            switch (id) { // 1.4 items; food stays food, so that the client lets the player eat it
                case 389: // item frame -> painting
                    return 321 << 16;
                case 390: // flower pot -> bowl
                    return 281 << 16;
                case 391: // carrot -> apple
                    return 260 << 16;
                case 392: // potato -> melon slice
                    return 360 << 16;
                case 393: // baked potato -> bread
                    return 297 << 16;
                case 394: // poisonous potato -> rotten flesh
                    return 367 << 16;
                case 395: // empty map -> paper
                    return 339 << 16;
                case 396: // golden carrot -> golden apple
                    return 322 << 16;
                case 397: // head -> pumpkin, which can also be worn
                    return PUMPKIN << 16;
                case 398: // carrot on a stick -> fishing rod
                    return 346 << 16;
                case 399: // nether star -> ghast tear
                    return 370 << 16;
                case 400: // pumpkin pie -> cookie
                    return 357 << 16;
                default:
                    break;
            }
        }
        if (tier >= TIER_1_4_2 && id == 2267) {
            return 2256 << 16; // record "wait" (1.4.4) -> record "13"
        }
        if (tier >= TIER_1_4_4) {
            switch (id) { // 1.4.6 items
                case 401: // firework rocket -> paper
                    return 339 << 16;
                case 402: // firework star -> gunpowder
                    return 289 << 16;
                case 403: // enchanted book -> book
                    return 340 << 16;
                default:
                    break;
            }
        }
        if (tier >= TIER_1_4_6) {
            switch (id) { // 1.5 items
                case 404: // comparator -> repeater
                    return 356 << 16;
                case 405: // nether brick (item) -> brick
                    return 336 << 16;
                case 406: // nether quartz -> sugar, the nearest white crystal
                    return 353 << 16;
                case 407, 408: // TNT and hopper minecarts -> minecart
                    return 328 << 16;
                default:
                    break;
            }
        }
        if (tier >= TIER_1_5) {
            switch (id) { // 1.6 items
                case 417: // horse armour -> the chestplate of the same material
                    return 307 << 16;
                case 418:
                    return 315 << 16;
                case 419:
                    return 311 << 16;
                case 420: // lead -> string
                    return 287 << 16;
                case 421: // name tag -> paper
                    return 339 << 16;
                default:
                    break;
            }
        }
        if (!isValidItem(id, Math.min(tier, TIER_1_0))) {
            return STONE << 16;
        }
        return id << 16 | (damage & 0xFFFF);
    }

    public static String sound(String name) {
        return SOUNDS.getOrDefault(name, name);
    }

    public String particle(String name) {
        try {
            if (name.startsWith("blockcrack_") || name.startsWith("blockdust_") || name.startsWith("tilecrack_")) {
                final String[] parts = name.split("_", 3);
                final int id = Integer.parseInt(parts[1]);
                final int meta = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
                final int mapped = block(id << 4 | (meta & 0xF));
                final int newId = mapped >>> 4;
                if (newId == 0 || !isValidBlock(newId)) {
                    return null;
                }
                return "tilecrack_" + newId + "_" + (mapped & 0xF);
            }
            if (name.startsWith("iconcrack_")) {
                final String[] parts = name.split("_", 3);
                final int id = Integer.parseInt(parts[1]);
                final int damage = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
                final int newId = item(id, damage) >>> 16;
                return "iconcrack_" + newId;
            }
        } catch (RuntimeException e) {
            return null;
        }
        return name;
    }
}
