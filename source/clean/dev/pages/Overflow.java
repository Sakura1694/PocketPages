package dev.pages;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;

/** Server-side remainder handling. Vanilla owns the visible slots and all result-slot callbacks. */
public final class Overflow {
  private static final Set<ServerPlayer> dirty = Collections.newSetFromMap(new WeakHashMap<>());
  private static final ThreadLocal<Boolean> writing = new ThreadLocal<>();

  static Inventory recipient(AbstractContainerMenu menu, ItemStack stack, int first, int end) {
    if (first < 0 || end > menu.f_38839_.size() || end - first < 27 || end - first > 36)
      return null;
    Inventory inv = PlayerSlots.inventory(menu.m_38853_(first));
    if (inv == null) return null;
    int mask = 0;
    for (int i = first; i < end; i++) {
      var slot = menu.m_38853_(i);
      int index = slot.getSlotIndex();
      if (PlayerSlots.inventory(slot) != inv || index < 0 || index >= 36 || !slot.m_6659_())
        return null;
      mask = Rows.includePlayerSlot(mask, index);
    }
    if (!Rows.completeBag(mask)) return null;
    // Only the main inventory can overflow. An incoming hotbar stack is a valid source.
    for (int i = 9; i < 36; i++) if (inv.m_8020_(i) == stack) return null;
    return inv;
  }

  public static boolean fromMenu(AbstractContainerMenu menu, ItemStack stack, int first, int end) {
    Inventory inv = recipient(menu, stack, first, end);
    return inv != null
        && inv.f_35978_ instanceof ServerPlayer p
        && p.f_36096_ == menu
        && add(inv, stack, true);
  }

  public static boolean add(Inventory inv, ItemStack stack, boolean partial) {
    return accept(inv, stack, partial, false);
  }

  public static boolean pickup(Inventory inv, ItemStack stack) {
    return inv.f_35978_ instanceof ServerPlayer p
        && !(p instanceof FakePlayer)
        && p.m_150109_() == inv
        && stack.m_41613_() <= 64
        && GroundPickup.claim(p, stack);
  }

  public static boolean accept(Inventory inv, ItemStack stack, boolean partial, boolean ground) {
    if (stack.m_41619_()
        || !(inv.f_35978_ instanceof ServerPlayer player)
        || player instanceof FakePlayer
        || player.m_150109_() != inv
        || !player.m_6084_()
        || player.m_5833_()
        || player.m_20194_() == null
        || !player.m_20194_().m_18695_()
        || writing.get() != null
        || EndlessFood.returningContainer(player, stack)) return false;
    writing.set(true);
    try {
      if (!BagIntake.receive(
          player,
          PageInventory.state(player),
          stack,
          ground,
          !ground || GroundPickup.auto(player),
          partial)) return false;
      inv.m_6596_();
      Undo.clear(player);
      dirty.add(player);
      return true;
    } finally {
      writing.remove();
    }
  }

  static void tick(TickEvent.PlayerTickEvent event) {
    if (event.phase == TickEvent.Phase.END
        && event.player instanceof ServerPlayer player
        && dirty.remove(player)) {
      Organize.sync(player, PageInventory.state(player));
    }
  }
}
