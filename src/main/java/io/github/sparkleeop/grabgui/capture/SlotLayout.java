package io.github.sparkleeop.grabgui.capture;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Converts the top-container slots of an open screen into DeluxeMenus chest slots.
 *
 * <p>DeluxeMenus chest menus are always 9 columns wide and at most 6 rows (54 slots), numbered
 * left-to-right, top-to-bottom. Standard chest-like GUIs already use that grid. Smaller or
 * irregular containers (hoppers, furnaces, 3x3 grids, ...) are re-flowed in visual order into
 * rows of 9 so their items are still usable in a DeluxeMenus menu.</p>
 */
public final class SlotLayout {
    public static final int COLUMNS = 9;
    public static final int MAX_ROWS = 6;
    public static final int MAX_SLOTS = COLUMNS * MAX_ROWS;
    private static final int SLOT_SPACING = 18;

    private final int rows;
    private final boolean reflowed;
    private final int droppedCount;
    private final int[] slotForTopSlot;

    private SlotLayout(int rows, boolean reflowed, int droppedCount, int[] slotForTopSlot) {
        this.rows = rows;
        this.reflowed = reflowed;
        this.droppedCount = droppedCount;
        this.slotForTopSlot = slotForTopSlot;
    }

    /**
     * One top-container slot, in menu order, with its position inside the container menu.
     */
    public record SlotPosition(int x, int y) {
    }

    /**
     * @param topSlots positions of all top-container slots (including empty ones), in menu order
     */
    public static SlotLayout compute(java.util.List<SlotPosition> topSlots) {
        if (topSlots == null || topSlots.isEmpty()) {
            throw new IllegalArgumentException("A layout needs at least one top-container slot");
        }

        int count = topSlots.size();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        for (SlotPosition position : topSlots) {
            minX = Math.min(minX, position.x());
            minY = Math.min(minY, position.y());
        }

        int[] columns = new int[count];
        int[] rowsBySlot = new int[count];
        boolean regular = true;
        for (int i = 0; i < count; i++) {
            SlotPosition position = topSlots.get(i);
            int dx = position.x() - minX;
            int dy = position.y() - minY;
            if (dx < 0 || dy < 0 || dx % SLOT_SPACING != 0 || dy % SLOT_SPACING != 0) {
                regular = false;
                break;
            }
            columns[i] = dx / SLOT_SPACING;
            rowsBySlot[i] = dy / SLOT_SPACING;
        }

        if (regular) {
            int maxColumn = 0;
            int maxRow = 0;
            for (int i = 0; i < count; i++) {
                maxColumn = Math.max(maxColumn, columns[i]);
                maxRow = Math.max(maxRow, rowsBySlot[i]);
            }

            if (maxColumn == COLUMNS - 1) {
                // Already a 9-column grid: keep the exact rows and columns.
                int layoutRows = Math.min(MAX_ROWS, maxRow + 1);
                int[] mapping = new int[count];
                Arrays.fill(mapping, -1);
                int dropped = 0;
                for (int i = 0; i < count; i++) {
                    if (rowsBySlot[i] < MAX_ROWS) {
                        mapping[i] = rowsBySlot[i] * COLUMNS + columns[i];
                    } else {
                        dropped++;
                    }
                }
                return new SlotLayout(Math.max(1, layoutRows), false, dropped, mapping);
            }
        }

        // Not a 9-column chest grid: order slots visually and re-flow them into rows of 9.
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }

        if (regular) {
            Comparator<Integer> byGrid = Comparator
                    .comparingInt((Integer index) -> rowsBySlot[index])
                    .thenComparingInt(index -> columns[index])
                    .thenComparingInt(index -> index);
            Arrays.sort(order, byGrid);
        } else {
            Comparator<Integer> byPosition = Comparator
                    .comparingInt((Integer index) -> topSlots.get(index).y())
                    .thenComparingInt(index -> topSlots.get(index).x())
                    .thenComparingInt(index -> index);
            Arrays.sort(order, byPosition);
        }

        int kept = Math.min(count, MAX_SLOTS);
        int layoutRows = Math.max(1, (kept + COLUMNS - 1) / COLUMNS);
        int[] mapping = new int[count];
        Arrays.fill(mapping, -1);
        for (int visualIndex = 0; visualIndex < kept; visualIndex++) {
            mapping[order[visualIndex]] = visualIndex;
        }
        return new SlotLayout(layoutRows, true, count - kept, mapping);
    }

    public int rows() {
        return this.rows;
    }

    public int size() {
        return this.rows * COLUMNS;
    }

    /**
     * True when the original screen was not a 9-column grid and slots were re-flowed.
     */
    public boolean reflowed() {
        return this.reflowed;
    }

    public int droppedCount() {
        return this.droppedCount;
    }

    /**
     * @param topSlotIndex index into the list passed to {@link #compute}
     * @return the DeluxeMenus slot (0..53), or -1 when the slot is beyond the 54-slot limit
     */
    public int slotForTopSlot(int topSlotIndex) {
        return this.slotForTopSlot[topSlotIndex];
    }
}
