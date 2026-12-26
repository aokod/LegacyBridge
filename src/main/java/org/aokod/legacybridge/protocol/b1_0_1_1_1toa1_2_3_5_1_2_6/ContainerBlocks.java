package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import java.util.Set;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.WatchedBlocks;

public final class ContainerBlocks extends WatchedBlocks {

    static final int CHEST = 54;
    public static final int WORKBENCH = 58;
    static final int FURNACE = 61;
    static final int LIT_FURNACE = 62;

    public ContainerBlocks() {
        super(Set.of(CHEST, WORKBENCH, FURNACE, LIT_FURNACE));
    }

    static boolean isFurnace(int id) {
        return id == FURNACE || id == LIT_FURNACE;
    }
}
