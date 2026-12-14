package dev.pages;

import net.minecraft.world.item.ItemStack;

/**
 * Client-side clipboard for Copy / Cut / Paste item stacks (including reserve count).
 */
public final class ClientClipboard {
    private static ItemStack stored = ItemStack.EMPTY;
    private static int totalCount = 0;

    public static void copy(ItemStack stack, int total) {
        if (stack == null || stack.isEmpty()) return;
        stored = stack.copyWithCount(1);
        totalCount = Math.max(1, total);
    }

    public static boolean hasItem() {
        return !stored.isEmpty() && totalCount > 0;
    }

    public static ItemStack getTemplate() {
        return stored.isEmpty() ? ItemStack.EMPTY : stored.copy();
    }

    public static int getTotalCount() {
        return totalCount;
    }

    public static void clear() {
        stored = ItemStack.EMPTY;
        totalCount = 0;
    }
}
