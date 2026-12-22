package dev.pages;

import java.util.List;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Only automate known input layouts. Taking results stays on the menu's own quick-move path. */
final class MachineSlots {
  static int inputs(AbstractContainerMenu menu) {
    if (menu instanceof FurnaceRoute) return 2;
    if (menu instanceof BrewingStandMenu || menu instanceof HopperMenu) return 5;
    if (menu instanceof DispenserMenu) return 9;
    return 0;
  }

  static boolean matches(AbstractContainerMenu menu) {
    int count = inputs(menu);
    return count > 0 && menu.f_38840_ > 0 && menu.f_38839_.size() >= count;
  }

  static List<Slot> targets(AbstractContainerMenu menu) {
    return List.copyOf(menu.f_38839_.subList(0, inputs(menu)));
  }

  static int preferred(AbstractContainerMenu menu, ItemStack item) {
    if (menu instanceof FurnaceRoute furnace) return furnace.pocketpages$target(item);
    if (menu instanceof BrewingStandMenu) {
      if (menu.m_38853_(4).m_5857_(item)) return 4;
      if (menu.m_38853_(3).m_5857_(item)) return 3;
    }
    return -1;
  }
}
