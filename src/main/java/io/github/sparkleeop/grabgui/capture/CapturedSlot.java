package io.github.sparkleeop.grabgui.capture;

import java.util.Objects;

/**
 * An occupied slot in a {@link CapturedMenu}.
 */
public record CapturedSlot(int slot, int row, int column, CapturedItem item) {
    public CapturedSlot {
        Objects.requireNonNull(item, "item");
        if (slot < 0 || slot >= SlotLayout.MAX_SLOTS) {
            throw new IllegalArgumentException("slot must be between 0 and 53");
        }
        if (row != slot / SlotLayout.COLUMNS || column != slot % SlotLayout.COLUMNS) {
            throw new IllegalArgumentException("row/column do not match slot " + slot);
        }
    }

    public static CapturedSlot at(int slot, CapturedItem item) {
        return new CapturedSlot(slot, slot / SlotLayout.COLUMNS, slot % SlotLayout.COLUMNS, item);
    }
}
