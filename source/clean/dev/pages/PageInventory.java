package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;

final class PageInventory {
  static CompoundTag state(Player p) {
    CompoundTag root = p.getPersistentData();
    String key = "PlayerPersisted";
    if (!root.m_128441_(key)) {
      root.m_128365_(key, new CompoundTag());
    }

    CompoundTag keep = root.m_128469_(key);
    if (!keep.m_128441_("pocketpages")) {
      keep.m_128365_("pocketpages", new CompoundTag());
    }

    CompoundTag data = keep.m_128469_("pocketpages");
    if (p instanceof ServerPlayer server) {
      CategoryUpgrade.migrate(data);
      HiddenInventory.settle(server, data);
    }

    return data;
  }

  static final String TOO_LARGE = "背包中有超过 127 件的单格物品，请拆分后再翻页";

  static boolean swap(Player p, CompoundTag data, int next, int nextFirst) {
    int active = data.m_128451_("active");
    int oldFirst = Storage.first(data, active);
    if (active != next || oldFirst != nextFirst) {
      Inventory inv = p.m_150109_();
      // ItemStack.save narrows Count to a signed byte. Check the entire outgoing
      // window before the first save, forget or inventory mutation.
      for (int i = 9; i < 36; i++) {
        boolean leaving = active != next || Rows.physical(Rows.logical(i, oldFirst), nextFirst) < 0;
        if (leaving && inv.m_8020_(i).m_41613_() > Byte.MAX_VALUE) return false;
      }
      CompoundTag outgoing = data.m_128469_("p" + active);
      CompoundTag incoming = active == next ? outgoing : data.m_128469_("p" + next);
      ItemStack[] window = new ItemStack[27];
      Rows.move(
          active == next,
          oldFirst,
          nextFirst,
          window,
          inv::m_8020_,
          id ->
              incoming.m_128441_(id + "")
                  ? SavedRecovery.decode(incoming.m_128469_(id + ""))
                  : ItemStack.f_41583_,
          (id, item) -> {
            if (item.m_41619_()) {
              outgoing.m_128473_(id + "");
            } else {
              outgoing.m_128365_(id + "", item.m_41739_(new CompoundTag()));
            }
          },
          id -> {
            String key = Integer.toString(id);
            if (incoming.m_128441_(key)
                && window[Rows.physical(id, nextFirst) - 9].m_41619_()
                && (active != next || Rows.physical(id, oldFirst) < 0))
              SavedRecovery.preserve(data, next, key, incoming.m_128423_(key));
            incoming.m_128473_(key);
          },
          inv::m_6836_);
      if (outgoing.m_128456_()) {
        data.m_128473_("p" + active);
      } else {
        data.m_128365_("p" + active, outgoing);
      }

      if (incoming.m_128456_()) {
        data.m_128473_("p" + next);
      } else {
        data.m_128365_("p" + next, incoming);
      }

      if (nextFirst == 0) {
        data.m_128473_("first" + next);
      } else {
        data.m_128405_("first" + next, nextFirst);
      }

      data.m_128405_("active", next);
    }
    return true;
  }

  static void logout(PlayerLoggedOutEvent event) {
    if (event.getEntity() instanceof ServerPlayer p) {
      ManualMoves.clear(p);
      HiddenInventory.logout(p);
      Operations.logout(p);
      Undo.clear(p);
      PacketLimiter.clear(p.m_20148_());
    }
  }

  static void death(LivingDeathEvent event) {
    if (event.getEntity() instanceof ServerPlayer dead) {
      ManualMoves.clear(dead);
      HiddenInventory.logout(dead);
      Operations.clear(dead);
      Undo.clear(dead);
    }

    if (event.getEntity() instanceof ServerPlayer p
        && !p.m_5833_()
        && !p.m_9236_().m_46469_().m_46207_(GameRules.f_46133_)) {
      dropSavedPages(state(p), EnchantmentHelper::m_44924_, stack -> p.m_7197_(stack, true, false));
    }
  }

  // Vanilla handles visible slots. Keep unknown item records for a future load.
  static void dropSavedPages(
      CompoundTag data,
      java.util.function.Predicate<ItemStack> vanishes,
      java.util.function.Consumer<ItemStack> drop) {
    for (int i : Layout.used(data)) {
      CompoundTag page = data.m_128469_("p" + i);

      for (String k : new java.util.HashSet<>(page.m_128431_())) {
        ItemStack s = SavedRecovery.decode(page.m_128469_(k));
        if (s.m_41619_()) continue;
        if (!vanishes.test(s)) drop.accept(s);
        page.m_128473_(k);
      }

      if (page.m_128456_()) data.m_128473_("p" + i);
      data.m_128473_("first" + i);
    }

    data.m_128405_("active", 0);
  }
}
