package dev.pages;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * Identify the exact stack for the vanilla inventory call. Never take it from the Forge event:
 * vanilla checks pickup ownership and other mods' decisions after that event fires.
 */
final class GroundPickup {
  static final String KEY = "PocketPagesAutoPickup";

  private record Candidate(int tick, WeakReference<ItemStack> item) {}

  private static final WeakHashMap<ServerPlayer, Candidate> pending = new WeakHashMap<>();

  static void observe(EntityItemPickupEvent event) {
    if (event.getEntity() instanceof ServerPlayer player
        && event.getResult() == Event.Result.DEFAULT) {
      remember(player, event.getItem().m_32055_());
    }
  }

  static void remember(ServerPlayer player, ItemStack item) {
    pending.put(player, new Candidate(player.f_19797_, new WeakReference<>(item)));
  }

  static boolean claim(ServerPlayer player, ItemStack item) {
    var entry = pending.get(player);
    if (entry == null || entry.tick != player.f_19797_ || entry.item.get() != item) return false;
    pending.remove(player);
    return true;
  }

  static void configure(ServerPlayer p, boolean enabled) {
    // The player's preference is independent of page reordering and inventory undo.
    var root = p.getPersistentData();
    var keep = root.m_128469_("PlayerPersisted");
    keep.m_128379_(KEY, enabled);
    root.m_128365_("PlayerPersisted", keep);
  }

  static boolean auto(ServerPlayer p) {
    return p.getPersistentData().m_128469_("PlayerPersisted").m_128471_(KEY);
  }
}
