package dev.pages;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;

/** Match a 3 x 3 crafting menu by input containers. The result cannot be an insertion target. */
final class Workbench {
  static boolean input(Slot slot) {
    return slot.f_40218_ instanceof CraftingContainer && !(slot instanceof ResultSlot);
  }

  static boolean matches(AbstractContainerMenu menu) {
    if (menu.f_38840_ <= 0) return false;
    if (menu instanceof CraftingMenu) return true;
    int inputs = 0;
    boolean result = false;
    for (Slot slot : menu.f_38839_) {
      if (input(slot)) inputs++;
      if (slot instanceof ResultSlot) result = true;
    }
    return result && inputs == 9;
  }

  static List<Slot> targets(Player player) {
    List<Slot> slots = new ArrayList<>();
    for (Slot slot : player.f_36096_.f_38839_) if (input(slot)) slots.add(slot);
    if (slots.size() != 9) return List.of();
    for (Slot slot : player.f_36096_.f_38839_)
      if (PlayerSlots.belongs(slot, player) && slot.getSlotIndex() >= 0 && slot.getSlotIndex() < 9)
        slots.add(slot);
    return slots;
  }
}
