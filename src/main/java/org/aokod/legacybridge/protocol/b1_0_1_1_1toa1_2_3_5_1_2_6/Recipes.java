package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

public final class Recipes {

    private static final int STONE = 1;
    private static final int COBBLESTONE = 4;
    private static final int PLANKS = 5;
    private static final int LOG = 17;
    private static final int WOOL = 35;
    private static final int GOLD_BLOCK = 41;
    private static final int IRON_BLOCK = 42;
    private static final int DIAMOND_BLOCK = 57;
    private static final int COAL = 263;
    private static final int DIAMOND = 264;
    private static final int IRON = 265;
    private static final int GOLD = 266;
    private static final int STICK = 280;
    private static final int BOWL = 281;
    private static final int STRING = 287;
    private static final int GUNPOWDER = 289;
    private static final int MINECART = 328;
    private static final int REDSTONE = 331;
    private static final int LEATHER = 334;
    private static final int PAPER = 339;
    private static final int BOOK = 340;

    private static final List<Recipe> ALL = new ArrayList<>();
    private static final Map<Integer, Recipe> BY_PRODUCT = new HashMap<>();

    record Making(Map<Recipe, Integer> recipes, boolean exact) {
    }

    static {
        final int[] materials = {PLANKS, COBBLESTONE, IRON, DIAMOND, GOLD};
        final int[][] tools = { // pickaxe, shovel, axe, hoe, sword
                {270, 269, 271, 290, 268}, {274, 273, 275, 291, 272}, {257, 256, 258, 292, 267}, {278, 277, 279, 293, 276},
                {285, 284, 286, 294, 283}};
        for (int i = 0; i < materials.length; i++) {
            final int x = materials[i];
            add(tools[i][0], 1, 3, x, x, x, 0, STICK, 0, 0, STICK, 0);
            add(tools[i][1], 1, 1, x, STICK, STICK);
            add(tools[i][2], 1, 2, x, x, x, STICK, 0, STICK);
            add(tools[i][3], 1, 2, x, x, 0, STICK, 0, STICK);
            add(tools[i][4], 1, 1, x, x, STICK);
        }
        final int[][] armour = {{LEATHER, 298}, {IRON, 306}, {DIAMOND, 310}, {GOLD, 314}}; // helmet, chestplate, leggings, boots
        for (int[] kind : armour) {
            final int x = kind[0];
            add(kind[1], 1, 3, x, x, x, x, 0, x);
            add(kind[1] + 1, 1, 3, x, 0, x, x, x, x, x, x, x);
            add(kind[1] + 2, 1, 3, x, x, x, x, 0, x, x, 0, x);
            add(kind[1] + 3, 1, 3, x, 0, x, x, 0, x);
        }
        add(261, 1, 3, 0, STICK, STRING, STICK, 0, STRING, 0, STICK, STRING); // bow
        add(262, 4, 1, 318, STICK, 288); // arrows: flint, stick, feather
        final int[][] blocks = {{GOLD_BLOCK, GOLD}, {IRON_BLOCK, IRON}, {DIAMOND_BLOCK, DIAMOND}};
        for (int[] kind : blocks) {
            square(kind[0], 3, kind[1], 0);
        }
        add(282, 1, 1, 40, 39, BOWL); // mushroom stew
        add(54, 1, 3, PLANKS, PLANKS, PLANKS, PLANKS, 0, PLANKS, PLANKS, PLANKS, PLANKS); // chest
        add(61, 1, 3, COBBLESTONE, COBBLESTONE, COBBLESTONE, COBBLESTONE, 0, COBBLESTONE, COBBLESTONE, COBBLESTONE, COBBLESTONE); // furnace
        square(58, 2, PLANKS, 0); // workbench
        add(PAPER, 3, 3, 338, 338, 338);
        add(BOOK, 1, 1, PAPER, PAPER, PAPER);
        add(85, 2, 3, STICK, STICK, STICK, STICK, STICK, STICK); // fence
        add(84, 1, 3, PLANKS, PLANKS, PLANKS, PLANKS, DIAMOND, PLANKS, PLANKS, PLANKS, PLANKS); // jukebox
        add(47, 1, 3, PLANKS, PLANKS, PLANKS, BOOK, BOOK, BOOK, PLANKS, PLANKS, PLANKS); // bookshelf
        square(80, 2, 332, 0); // snow
        square(82, 2, 337, 0); // clay
        square(45, 2, 336, 0); // bricks
        square(89, 3, 348, 2); // glowstone
        square(WOOL, 3, STRING, 2);
        add(46, 1, 3, GUNPOWDER, 12, GUNPOWDER, 12, GUNPOWDER, 12, GUNPOWDER, 12, GUNPOWDER); // TNT
        add(44, 3, 3, COBBLESTONE, COBBLESTONE, COBBLESTONE); // slabs
        add(65, 1, 3, STICK, 0, STICK, STICK, STICK, STICK, STICK, 0, STICK); // ladder
        add(324, 1, 2, PLANKS, PLANKS, PLANKS, PLANKS, PLANKS, PLANKS); // doors
        add(330, 1, 2, IRON, IRON, IRON, IRON, IRON, IRON);
        add(323, 1, 3, PLANKS, PLANKS, PLANKS, PLANKS, PLANKS, PLANKS, 0, STICK, 0); // sign
        add(PLANKS, 4, 1, LOG);
        add(STICK, 4, 1, PLANKS, PLANKS);
        add(50, 4, 1, COAL, STICK); // torches
        add(BOWL, 4, 3, PLANKS, 0, PLANKS, 0, PLANKS, 0);
        add(66, 16, 3, IRON, 0, IRON, IRON, STICK, IRON, IRON, 0, IRON); // rails
        add(MINECART, 1, 3, IRON, 0, IRON, IRON, IRON, IRON);
        add(91, 1, 1, 86, 50); // jack o'lantern: pumpkin, torch
        add(342, 1, 1, 54, MINECART);
        add(343, 1, 1, 61, MINECART);
        add(333, 1, 3, PLANKS, 0, PLANKS, PLANKS, PLANKS, PLANKS); // boat
        add(325, 1, 3, IRON, 0, IRON, 0, IRON, 0); // bucket
        add(259, 1, 2, IRON, 0, 0, 318); // flint and steel
        add(297, 1, 3, 296, 296, 296); // bread
        stairs(53, PLANKS);
        stairs(67, COBBLESTONE);
        add(346, 1, 3, 0, 0, STICK, 0, STICK, STRING, STICK, 0, STRING); // fishing rod
        around(321, STICK, WOOL); // painting
        around(322, GOLD_BLOCK, 260); // golden apple
        add(69, 1, 1, STICK, COBBLESTONE); // lever
        add(76, 1, 1, REDSTONE, STICK); // redstone torch
        add(347, 1, 3, 0, GOLD, 0, GOLD, REDSTONE, GOLD, 0, GOLD, 0); // clock
        add(345, 1, 3, 0, IRON, 0, IRON, REDSTONE, IRON, 0, IRON, 0); // compass
        add(new Recipe(77, 1, 1, new int[] {STONE, STONE}, new Recipe(77, 1, 1, new int[] {STONE}, null))); // button
        add(new Recipe(70, 1, 3, new int[] {STONE, STONE, STONE}, new Recipe(70, 1, 2, new int[] {STONE, STONE}, null))); // plates
        add(new Recipe(72, 1, 3, new int[] {PLANKS, PLANKS, PLANKS}, new Recipe(72, 1, 2, new int[] {PLANKS, PLANKS}, null)));

        ALL.sort(Comparator.comparingInt(recipe -> -steps(recipe.product())));
        for (int[] kind : blocks) { // last, as they turn round what others need
            ALL.add(new Recipe(kind[1], 9, 1, new int[] {kind[0]}, null));
        }
    }

    private Recipes() {
    }

    private static void add(int product, int count, int width, int... cells) {
        add(new Recipe(product, count, width, cells, null));
    }

    private static void add(Recipe recipe) {
        ALL.add(recipe);
        BY_PRODUCT.put(recipe.product(), recipe);
    }

    /** @param smaller the size it has on newer servers, or 0 */
    private static void square(int product, int size, int x, int smaller) {
        add(new Recipe(product, 1, size, filled(size, x), smaller == 0 ? null : new Recipe(product, 1, smaller, filled(smaller, x), null)));
    }

    private static int[] filled(int size, int x) {
        final int[] cells = new int[size * size];
        Arrays.fill(cells, x);
        return cells;
    }

    private static void stairs(int product, int x) {
        add(product, 4, 3, x, 0, 0, x, x, 0, x, x, x);
    }

    private static void around(int product, int x, int middle) {
        add(product, 1, 3, x, x, x, x, middle, x, x, x, x);
    }

    private static int steps(int id) {
        final Recipe recipe = BY_PRODUCT.get(id);
        int most = -1;
        if (recipe != null) {
            for (int ingredient : recipe.ingredients()) {
                most = Math.max(most, steps(ingredient));
            }
        }
        return most + 1;
    }

    static Making explain(Map<Integer, Integer> missing, int size, IntUnaryOperator unsure) {
        final Map<Integer, Integer> left = new HashMap<>(missing);
        final List<Map.Entry<Recipe, Integer>> made = new ArrayList<>();
        for (Recipe recipe : ALL) {
            final int more = -left.getOrDefault(recipe.product(), 0);
            if (more <= 0 || !recipe.fits(size)) {
                continue;
            }
            final int times = Math.ceilDiv(more, recipe.count());
            made.addFirst(Map.entry(recipe, times));
            left.merge(recipe.product(), times * recipe.count(), Integer::sum);
            for (int ingredient : recipe.ingredients()) {
                left.merge(ingredient, -times * recipe.needs(ingredient), Integer::sum);
            }
        }
        boolean exact = true;
        for (Map.Entry<Integer, Integer> entry : left.entrySet()) {
            final int most = unsure.applyAsInt(entry.getKey());
            if (entry.getValue() < -most) {
                return null;
            }
            exact &= entry.getValue() <= most;
        }
        final Map<Recipe, Integer> recipes = new LinkedHashMap<>();
        made.forEach(entry -> recipes.put(entry.getKey(), entry.getValue()));
        return new Making(recipes, exact);
    }

    public static boolean make(int id, Map<Integer, Integer> have, int size) {
        final Recipe recipe = BY_PRODUCT.get(id);
        if (recipe == null || !recipe.fits(size)) {
            return false;
        }
        final int[] ingredients = Arrays.stream(recipe.ingredients()).boxed()
                .sorted(Comparator.comparingInt(ingredient -> -steps(ingredient))).mapToInt(Integer::intValue).toArray();
        for (int ingredient : ingredients) { // those first that may take some of the others
            while (have.getOrDefault(ingredient, 0) < recipe.needs(ingredient)) {
                if (!make(ingredient, have, size)) {
                    return false;
                }
            }
        }
        for (int ingredient : ingredients) {
            have.merge(ingredient, -recipe.needs(ingredient), Integer::sum);
        }
        have.merge(id, recipe.count(), Integer::sum);
        return true;
    }

    static List<Recipe> all() {
        return List.copyOf(ALL);
    }
}
