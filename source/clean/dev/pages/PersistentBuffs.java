package dev.pages;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;

/** Keep explicit player choices separate from inventory undo and vanilla ActiveEffects. */
final class PersistentBuffs {
  private static final String KEY = "PocketPagesPermanentEffects";

  static boolean set(ServerPlayer player, String id, int amplifier) {
    var root = player.getPersistentData();
    var keep = root.m_128469_("PlayerPersisted");
    var selected = keep.m_128469_(KEY);
    if (amplifier < 0) {
      if (!selected.m_128441_(id)) return false;
      selected.m_128473_(id);
      if (selected.m_128456_()) keep.m_128473_(KEY);
    } else {
      selected.m_128405_(id, amplifier);
      keep.m_128365_(KEY, selected);
      root.m_128365_("PlayerPersisted", keep);
    }
    return true;
  }

  static void restore(ServerPlayer player) {
    if (!player.m_6084_() || player.m_5833_()) return;
    var keep = player.getPersistentData().m_128469_("PlayerPersisted");
    if (!keep.m_128425_(KEY, 10)) return;
    var selected = keep.m_128469_(KEY);
    for (String key : java.util.List.copyOf(selected.m_128431_())) {
      if (!selected.m_128425_(key, 3)) continue;
      int amp = selected.m_128451_(key);
      if (!PlayerRules.level(amp + 1, false)) continue;
      var id = ResourceLocation.m_135820_(key);
      var effect = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
      if (effect == null || effect.m_8093_() || player.m_21023_(effect)) continue;
      var next = new MobEffectInstance(effect, -1, amp);
      if (player.m_7301_(next)) player.m_147207_(next, player);
    }
  }

  static void respawn(PlayerEvent.PlayerRespawnEvent event) {
    if (event.getEntity() instanceof ServerPlayer p) restore(p);
  }

  static void changed(PlayerEvent.PlayerChangedDimensionEvent event) {
    if (event.getEntity() instanceof ServerPlayer p) restore(p);
  }

  static void login(PlayerEvent.PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer p) restore(p);
  }

  static void tick(TickEvent.PlayerTickEvent event) {
    if (event.phase == TickEvent.Phase.END
        && event.player instanceof ServerPlayer p
        && p.f_19797_ % 20 == 0) restore(p);
  }
}
