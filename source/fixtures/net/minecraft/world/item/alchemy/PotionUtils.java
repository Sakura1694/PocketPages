package net.minecraft.world.item.alchemy;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;

public class PotionUtils {
  public static int calls;

  public static void m_257410_(
      List<MobEffectInstance> effects, List<Component> lines, float factor) {
    if (factor != 1F
        || effects.size() != 1
        || effects.get(0).ticks() != 6000
        || effects.get(0).amp() != 4) throw new AssertionError();
    calls++;
    lines.add(Component.m_237113_("native"));
  }
}
