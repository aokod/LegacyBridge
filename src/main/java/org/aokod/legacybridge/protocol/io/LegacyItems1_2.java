package org.aokod.legacybridge.protocol.io;

public final class LegacyItems1_2 {

    private LegacyItems1_2() {
    }

    public static boolean hasNbt(int id) {
        return (id >= 256 && id <= 259) // iron shovel, pickaxe, axe; flint and steel
            || id == 261 // bow
            || (id >= 267 && id <= 279) // iron sword; wooden, stone and diamond tools
            || (id >= 283 && id <= 286) // golden tools
            || (id >= 290 && id <= 294) // hoes
            || (id >= 298 && id <= 317) // armour
            || id == 346 // fishing rod
            || id == 359; // shears
    }
}
