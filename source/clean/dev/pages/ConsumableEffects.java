package dev.pages;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Vanilla potions consume their own effect list. Other foods and drinks use Forge's finish event.
 */
final class ConsumableEffects {
  static final String FOOD = "PocketFoodEffects",
      POTION = "CustomPotionEffects",
      OWNER = "PocketPagesEffect";

  record Value(int level, int seconds) {}

  static boolean supports(ItemStack stack) {
    if (stack.m_41619_()) return false;
    try {
      if (stack.m_41720_() instanceof PotionItem) return true;
      UseAnim anim = stack.m_41780_();
      return anim == UseAnim.EAT || anim == UseAnim.DRINK || stack.m_41614_();
    } catch (RuntimeException | LinkageError unsupported) {
      return false;
    }
  }

  private static String key(ItemStack stack) {
    return stack.m_41720_() instanceof PotionItem ? POTION : FOOD;
  }

  static boolean valid(double level, int seconds, boolean instant) {
    return level == 0
        || PlayerRules.level(level, instant) && (instant || PlayerRules.duration(seconds));
  }

  static Map<String, Value> read(ItemStack stack) {
    if (!stack.m_41782_()) return Map.of();
    return read(stack.m_41783_(), key(stack));
  }

  static Map<String, Value> read(CompoundTag data, String key) {
    if (!data.m_128425_(key, 9)) return Map.of();
    Map<String, Value> result = new LinkedHashMap<>();
    ListTag list = data.m_128437_(key, 10);
    for (int i = 0; i < list.size(); i++) {
      CompoundTag tag = list.m_128728_(i);
      String name = tag.m_128461_(OWNER);
      if (name.isEmpty() || ResourceLocation.m_135820_(name) == null) continue;
      int level = tag.m_128451_("Amplifier") + 1;
      int ticks = tag.m_128451_("Duration");
      if (level >= 1 && level <= 128 && (ticks == -1 || ticks > 0))
        result.put(name, new Value(level, PlayerRules.seconds(ticks)));
    }
    return result;
  }

  // Leave base potions and foreign custom entries byte-for-byte intact.
  static boolean replace(CompoundTag data, String key, String id, CompoundTag incoming) {
    if (data.m_128441_(key) && !data.m_128425_(key, 9)) return false;
    ListTag list = data.m_128437_(key, 10);
    if (data.m_128441_(key) && list.isEmpty() && !data.m_128423_(key).equals(list)) return false;
    list.removeIf(
        entry -> {
          String owned = ((CompoundTag) entry).m_128461_(OWNER);
          return !owned.isEmpty() && (id == null || owned.equals(id));
        });
    if (incoming != null) {
      incoming.m_128359_(OWNER, id);
      list.add(incoming);
    }
    if (list.isEmpty()) data.m_128473_(key);
    else data.m_128365_(key, list);
    return true;
  }

  static boolean edit(
      ItemStack stack, ResourceLocation id, double level, int seconds, boolean reset) {
    if (!supports(stack)) return false;
    CompoundTag incoming = null;
    if (!reset) {
      if (id == null || id.toString().length() > 256) return false;
      MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(id);
      if (effect == null || !valid(level, seconds, effect.m_8093_())) return false;
      if (level != 0) {
        int ticks = effect.m_8093_() ? 1 : PlayerRules.ticks(seconds);
        incoming =
            new MobEffectInstance(effect, ticks, (int) level - 1).m_19555_(new CompoundTag());
      }
    }
    if (incoming == null && !stack.m_41782_()) return true;
    String key = key(stack);
    if (!replace(stack.m_41784_(), key, reset ? null : id.toString(), incoming)) return false;
    if (stack.m_41783_().m_128456_()) stack.m_41749_(key);
    return true;
  }

  static void finish(LivingEntityUseItemEvent.Finish event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    ItemStack original = event.getItem();
    if (!original.m_41782_()
        || !original.m_41783_().m_128425_(FOOD, 9)
        || original.m_41720_() instanceof PotionItem
        || !supports(original)) return;
    read(original)
        .forEach(
            (id, v) -> {
              MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(id));
              if (effect == null || !valid(v.level, v.seconds, effect.m_8093_())) return;
              int amp = v.level - 1;
              if (effect.m_8093_()) {
                if (player.m_7301_(new MobEffectInstance(effect, 1, amp)))
                  effect.m_19461_(player, player, player, amp, 1.0);
              } else
                player.m_147207_(
                    new MobEffectInstance(effect, PlayerRules.ticks(v.seconds), amp), player);
            });
  }
}
