package io.github.sparkleeop.grabgui.capture;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotLayoutTest {
    private static List<SlotLayout.SlotPosition> chest(int rows) {
        List<SlotLayout.SlotPosition> positions = new ArrayList<>();
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < 9; column++) {
                positions.add(new SlotLayout.SlotPosition(8 + column * 18, 18 + row * 18));
            }
        }
        return positions;
    }

    @Test
    void standardChestKeepsExactGrid() {
        for (int rows = 1; rows <= 6; rows++) {
            SlotLayout layout = SlotLayout.compute(chest(rows));
            assertEquals(rows, layout.rows());
            assertEquals(rows * 9, layout.size());
            assertFalse(layout.reflowed());
            assertEquals(0, layout.droppedCount());
            for (int i = 0; i < rows * 9; i++) {
                assertEquals(i, layout.slotForTopSlot(i));
            }
        }
    }

    @Test
    void standardChestSlotsCanBeInAnyInputOrder() {
        List<SlotLayout.SlotPosition> positions = List.of(
                new SlotLayout.SlotPosition(8 + 18, 18 + 18),   // row 1, col 1 -> slot 10
                new SlotLayout.SlotPosition(8, 18),             // row 0, col 0 -> slot 0
                new SlotLayout.SlotPosition(8 + 18 * 8, 18)     // row 0, col 8 -> slot 8
        );
        SlotLayout layout = SlotLayout.compute(positions);
        assertEquals(2, layout.rows());
        assertEquals(18, layout.size());
        assertEquals(10, layout.slotForTopSlot(0));
        assertEquals(0, layout.slotForTopSlot(1));
        assertEquals(8, layout.slotForTopSlot(2));
        assertFalse(layout.reflowed());
    }

    @Test
    void hopperIsReflowedIntoOneRow() {
        List<SlotLayout.SlotPosition> positions = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            positions.add(new SlotLayout.SlotPosition(44 + i * 18, 20));
        }
        SlotLayout layout = SlotLayout.compute(positions);
        assertTrue(layout.reflowed());
        assertEquals(1, layout.rows());
        assertEquals(9, layout.size());
        for (int i = 0; i < 5; i++) {
            assertEquals(i, layout.slotForTopSlot(i));
        }
    }

    @Test
    void dispenserGridIsReflowedInVisualOrder() {
        List<SlotLayout.SlotPosition> positions = List.of(
                new SlotLayout.SlotPosition(80, 35), // row 1, col 1
                new SlotLayout.SlotPosition(62, 17), // row 0, col 0
                new SlotLayout.SlotPosition(80, 17), // row 0, col 1
                new SlotLayout.SlotPosition(62, 35), // row 1, col 0
                new SlotLayout.SlotPosition(98, 17), // row 0, col 2
                new SlotLayout.SlotPosition(98, 35)  // row 1, col 2
        );
        SlotLayout layout = SlotLayout.compute(positions);
        assertTrue(layout.reflowed());
        assertEquals(1, layout.rows());
        // Visual order: (0,0), (0,1), (0,2), (1,0), (1,1), (1,2) -> DeluxeMenus slots 0..5.
        assertEquals(4, layout.slotForTopSlot(0));
        assertEquals(0, layout.slotForTopSlot(1));
        assertEquals(1, layout.slotForTopSlot(2));
        assertEquals(3, layout.slotForTopSlot(3));
        assertEquals(2, layout.slotForTopSlot(4));
        assertEquals(5, layout.slotForTopSlot(5));
        assertEquals(9, layout.size());
    }

    @Test
    void irregularFurnacePositionsAreOrderedTopToBottom() {
        List<SlotLayout.SlotPosition> positions = List.of(
                new SlotLayout.SlotPosition(56, 17),  // input
                new SlotLayout.SlotPosition(56, 53),  // fuel
                new SlotLayout.SlotPosition(116, 35)  // result
        );
        SlotLayout layout = SlotLayout.compute(positions);
        assertTrue(layout.reflowed());
        assertEquals(1, layout.rows());
        assertEquals(0, layout.slotForTopSlot(0));
        assertEquals(2, layout.slotForTopSlot(1));
        assertEquals(1, layout.slotForTopSlot(2));
    }

    @Test
    void nineWideGridsLargerThanSixRowsAreTruncated() {
        List<SlotLayout.SlotPosition> positions = chest(7);
        SlotLayout layout = SlotLayout.compute(positions);
        assertEquals(6, layout.rows());
        assertEquals(54, layout.size());
        assertEquals(9, layout.droppedCount());
        assertFalse(layout.reflowed());
        assertEquals(53, layout.slotForTopSlot(53));
        for (int i = 54; i < 63; i++) {
            assertEquals(-1, layout.slotForTopSlot(i));
        }
    }

    @Test
    void reflowedLayoutsAlsoRespectThe54SlotLimit() {
        List<SlotLayout.SlotPosition> positions = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            positions.add(new SlotLayout.SlotPosition(i * 18, 20));
        }
        SlotLayout layout = SlotLayout.compute(positions);
        assertTrue(layout.reflowed());
        assertEquals(6, layout.rows());
        assertEquals(54, layout.size());
        assertEquals(6, layout.droppedCount());
        assertEquals(0, layout.slotForTopSlot(0));
        assertEquals(53, layout.slotForTopSlot(53));
        assertEquals(-1, layout.slotForTopSlot(54));
    }

    @Test
    void emptyLayoutIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> SlotLayout.compute(List.of()));
    }
}
