package dev.pages;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;

/** Use the same localized levels, duration, colors and attribute summary as a drinkable potion. */
final class FoodTooltip {
  static void append(ItemStack food, List<Component> tooltip) {
    if (!food.m_41782_()
        || !food.m_41783_().m_128425_(ConsumableEffects.FOOD, 9)
        || food.m_41720_() instanceof PotionItem
        || !ConsumableEffects.supports(food)) return;
    var effects = new ArrayList<MobEffectInstance>();
    ConsumableEffects.read(food)
        .forEach(
            (id, v) -> {
              var effect = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(id));
              if (effect == null
                  || !ConsumableEffects.valid(v.level(), v.seconds(), effect.m_8093_())) return;
              int ticks = effect.m_8093_() ? 1 : PlayerRules.ticks(v.seconds());
              effects.add(new MobEffectInstance(effect, ticks, v.level() - 1));
            });
    if (effects.isEmpty()) return;
    var lines = new ArrayList<Component>();
    PotionUtils.m_257410_(effects, lines, 1.0F);
    var translations = new HashSet<String>();
    for (var line : lines)
      if (line.m_214077_() instanceof TranslatableContents translated)
        translations.add(translated.m_237508_());
    // Iterate backwards so an inserted description never offsets the next effect row.
    for (int i = Math.min(effects.size(), lines.size()) - 1; i >= 0; i--) {
      var effect = effects.get(i);
      String kind = effect.m_19576_();
      var line = lines.get(i);
      String potency = "potion.potency." + effect.m_19564_();
      if (effect.m_19564_() > 0 && !I18n.m_118936_(potency) && line.getString().contains(potency)) {
        lines.set(
            i,
            Component.m_237113_(
                    line.getString().replace(potency, Integer.toString(effect.m_19564_() + 1)))
                .m_6270_(line.m_7383_()));
      }
      for (String key : List.of(kind + ".description", kind + ".desc", "pocketpages." + kind)) {
        if (!I18n.m_118936_(key)) continue;
        var description = Component.m_237115_(key).m_130940_(ChatFormatting.DARK_GRAY);
        if (translations.add(key)) lines.add(i + 1, description);
        break;
      }
    }
    tooltip.addAll(Math.min(1, tooltip.size()), lines);
  }
}
