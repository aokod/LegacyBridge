package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

record Recipe(int product, int count, int width, int[] cells, Recipe smaller) {

    int height() {
        return cells.length / width;
    }

    boolean fits(int size) {
        return width <= size && height() <= size;
    }

    int needs(int id) {
        return (int) Arrays.stream(cells).filter(cell -> cell == id).count();
    }

    int[] ingredients() {
        return Arrays.stream(cells).filter(cell -> cell != 0).distinct().toArray();
    }

    List<int[]> placements(int size) {
        final List<int[]> placements = new ArrayList<>();
        for (int y = 0; y <= size - height(); y++) {
            for (int x = 0; x <= size - width; x++) {
                final int[] placement = new int[size * size];
                final int[] mirrored = new int[size * size];
                for (int i = 0; i < cells.length; i++) {
                    final int row = (y + i / width) * size + x;
                    placement[row + i % width] = cells[i];
                    mirrored[row + width - 1 - i % width] = cells[i];
                }
                placements.add(placement);
                if (!Arrays.equals(placement, mirrored)) {
                    placements.add(mirrored);
                }
            }
        }
        return placements;
    }
}
