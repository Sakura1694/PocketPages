package dev.pages;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;

/** Preserve the used stack after the normal food, potion and completion effects have run. */
final class EndlessFood {
  private static final String KEY = "PocketPagesEndlessFood";

  static boolean supports(ItemStack item) {
    if (item.m_41619_() || item.m_41720_() instanceof ThrowablePotionItem) return false;
    try {
      UseAnim use = item.m_41780_();
      return use == UseAnim.EAT || use == UseAnim.DRINK || item.m_41614_();
    } catch (RuntimeException | LinkageError unsupported) {
      return false;
    }
  }

  static boolean enabled(ItemStack item) {
    return item.m_41782_() && item.m_41783_().m_128471_(KEY) && supports(item);
  }

  static boolean edit(ItemStack item, String choice) {
    if (!supports(item)) return false;
    if ("on".equals(choice)) item.m_41784_().m_128379_(KEY, true);
    else if ("off".equals(choice)) item.m_41749_(KEY);
    else return false;
    return true;
  }

  // Stacked drinks may issue a separate bottle before Finish, even dropping it if the bag is full.
  private record ReturnSlot(ItemStack used, int before, ItemStack empty, int[] counts, int tick) {}

  private static final Map<Player, ReturnSlot> pending =
      java.util.Collections.synchronizedMap(new WeakHashMap<>());

  static void beforeFinish(LivingEntityUseItemEvent.Tick event) {
    if (event.getDuration() > 1 || !(event.getEntity() instanceof Player p)) return;
    pending.remove(p);
    ItemStack used = event.getItem();
    if (used.m_41613_() < 2 || !enabled(used)) return;
    ItemStack empty;
    if (used.m_41720_() instanceof HoneyBottleItem || used.m_41720_() instanceof PotionItem)
      empty = new ItemStack(Items.f_42590_);
    else {
      try {
        empty = used.getCraftingRemainingItem();
      } catch (RuntimeException | LinkageError unsupported) {
        return;
      }
    }
    if (empty.m_41619_() || empty.m_41720_() == used.m_41720_()) return;
    int[] counts = new int[p.m_150109_().m_6643_()];
    for (int i = 0; i < counts.length; i++) {
      ItemStack at = p.m_150109_().m_8020_(i);
      counts[i] = at.m_41619_() ? 0 : ItemStack.m_150942_(at, empty) ? at.m_41613_() : -1;
    }
    pending.put(p, new ReturnSlot(used, used.m_41613_(), empty, counts, p.f_19797_));
  }

  static boolean returningContainer(Player p, ItemStack item) {
    ReturnSlot prev = pending.get(p);
    return prev != null
        && p.f_19797_ == prev.tick
        && p.m_21211_() == prev.used
        && p.m_21212_() <= 0
        && prev.used.m_41613_() == prev.before - 1
        && ItemStack.m_41728_(item, prev.empty);
  }

  static void onDrop(ItemTossEvent event) {
    Player p = event.getPlayer();
    if (returningContainer(p, event.getEntity().m_32055_())) {
      pending.remove(p);
      event.setCanceled(true);
    }
  }

  static void finish(LivingEntityUseItemEvent.Finish event) {
    if (!(event.getEntity() instanceof Player p)) return;
    ReturnSlot prev = pending.remove(p);
    ItemStack original = event.getItem();
    if (!enabled(original)) return;
    ItemStack result = event.getResultStack();
    if (!result.m_41619_() && result.m_41720_() == original.m_41720_()) {
      if (result.m_41613_() >= original.m_41613_()) return;
      if (prev != null
          && p.f_19797_ == prev.tick
          && prev.before == original.m_41613_()
          && result.m_41613_() == prev.before - 1
          && ItemStack.m_150942_(prev.used, original)) {
        for (int i = 0; i < prev.counts.length; i++) {
          ItemStack at = p.m_150109_().m_8020_(i);
          if (prev.counts[i] >= 0
              && at.m_41613_() == prev.counts[i] + 1
              && ItemStack.m_150942_(at, prev.empty)) {
            at.m_41774_(1);
            p.m_150109_().m_6596_();
            break;
          }
        }
      }
      // Keep any metadata changes applied to the remainder by the item itself.
      event.setResultStack(result.m_255036_(original.m_41613_()));
    } else {
      // The final serving would otherwise be replaced by a bowl, bottle, bucket or empty hand.
      event.setResultStack(original.m_41777_());
    }
  }
}
