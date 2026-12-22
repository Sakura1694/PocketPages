package dev.pages;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.ForgeRegistries;

final class Picker {
  static final int WIDTH = 156;
  static final int ROW = 19;
  static final int HEIGHT = 152;
  final int x;
  final int y;
  final boolean enchant;
  boolean consumable;
  Map<String, ConsumableEffects.Value> extra = Map.of();
  private String bookId = "";
  private int bookLevel;
  private ItemStack book;
  final Choices list;
  boolean dragging;
  EffectPins pins;
  final Map<String, Integer> present = new HashMap<>();
  String emptyMessage = "无匹配项";

  private final Map<String, Integer> natural = new HashMap<>();
  private final Map<String, Integer> ranks = new HashMap<>();

  void prioritize(int part) {
    if (consumable) return;
    if (!enchant) {
      var player = Minecraft.m_91087_().f_91074_;
      for (Choices.Entry entry : list.entries) {
        String key = entry.id();
        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation(key));
        boolean supported =
            attribute != null && player != null && player.m_21204_().m_22171_(attribute);
        ranks.put(
            key,
            ChoiceOrder.attribute(
                supported, present.getOrDefault(key, 0), natural.getOrDefault(key, 0), part));
      }
    }
    list.prioritize(Comparator.comparingInt(e -> ranks.getOrDefault(e.id(), 9)));
  }

  void inspect(ItemStack stack) {
    this.present.clear();
    if (consumable) {
      extra = ConsumableEffects.read(stack);
      extra.keySet().forEach(id -> present.put(id, 1));
      return;
    }
    if (this.enchant) {
      Set<Enchantment> applied = EnchantmentHelper.m_44831_(stack).keySet();
      for (Enchantment e : applied) {
        this.present.put(String.valueOf(ForgeRegistries.ENCHANTMENTS.getKey(e)), 1);
      }
      for (Choices.Entry entry : list.entries) {
        Enchantment e = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation(entry.id()));
        if (e == null) continue;
        try {
          boolean usable = e.m_6081_(stack);
          boolean compatible = usable && applied.stream().allMatch(a -> a == e || e.m_44695_(a));
          ranks.put(entry.id(), ChoiceOrder.enchant(usable, compatible, applied.contains(e)));
        } catch (RuntimeException unsupported) {
          // A third-party enchantment may only handle its own item types.
          ranks.put(entry.id(), 3);
        }
      }
    } else {
      natural.clear();
      ItemStack base = stack.m_41777_();
      base.m_41749_("AttributeModifiers");
      for (EquipmentSlot slot : EquipmentSlot.values()) {
        for (Attribute a : base.m_41638_(slot).keySet())
          natural.merge(
              String.valueOf(ForgeRegistries.ATTRIBUTES.getKey(a)),
              1 << slot.ordinal(),
              (a1, b) -> a1 | b);

        for (Attribute a : stack.m_41638_(slot).keySet()) {
          this.present.merge(
              String.valueOf(ForgeRegistries.ATTRIBUTES.getKey(a)),
              1 << slot.ordinal(),
              (a1, b) -> a1 | b);
        }
      }

      CompoundTag wear = stack.m_41737_("PocketWear");
      if (wear != null) {
        for (String key : wear.m_128431_()) {
          this.present.merge(key, 64, (ax, b) -> ax | b);
        }
      }
    }
  }

  static Picker food(int x, int y) {
    var pins = new EffectPins(Pages.PINNED_EFFECTS.get());
    var entries = new java.util.ArrayList<Choices.Entry>();
    var beneficial = new java.util.HashSet<String>();
    for (ResourceLocation key : ForgeRegistries.MOB_EFFECTS.getKeys()) {
      var effect = ForgeRegistries.MOB_EFFECTS.getValue(key);
      String id = key.toString();
      if (effect == null || id.length() > 256) continue;
      if (effect.m_19486_()) beneficial.add(id);
      String name = Component.m_237115_(effect.m_19481_()).getString();
      entries.add(new Choices.Entry(id, name.equals(effect.m_19481_()) ? key.m_135815_() : name));
    }
    entries.sort(ChoiceOrder.effects(beneficial, pins));
    Picker result = new Picker(x, y, new Choices(entries));
    result.consumable = true;
    result.pins = pins;
    return result;
  }

  boolean instant() {
    if (!consumable || list.selected == null) return false;
    var effect = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(list.selected.id()));
    return effect != null && effect.m_8093_();
  }

  ConsumableEffects.Value effectValue() {
    return extra.getOrDefault(list.selected.id(), new ConsumableEffects.Value(1, 300));
  }

  // Pass a real single-enchantment book through vanilla and Forge's item tooltip pipeline.
  boolean bookTooltip(
      GuiGraphics g,
      Font font,
      Choices.Entry entry,
      ItemStack stack,
      String input,
      int mx,
      int my) {
    if (!enchant) return false;
    try {
      var e = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation(entry.id()));
      if (e == null) return false;
      int level = EnchantmentHelper.m_44831_(stack).getOrDefault(e, 1);
      if (list.selected == entry)
        try {
          int typed = Integer.parseInt(input);
          if (typed > 0 && typed <= 255) level = typed;
        } catch (NumberFormatException ignored) {
        }
      if (!entry.id().equals(bookId) || bookLevel != level) {
        book =
            net.minecraft.world.item.EnchantedBookItem.m_41161_(
                new net.minecraft.world.item.enchantment.EnchantmentInstance(e, level));
        bookId = entry.id();
        bookLevel = level;
      }
    } catch (RuntimeException | LinkageError unsupported) {
      return false;
    }
    g.m_280153_(font, book, mx, my);
    return true;
  }

  Picker(int x, int y, Choices choices) {
    this.x = x;
    this.y = y;
    this.list = choices;
    this.enchant = false;
  }

  Picker(int x, int y, boolean enchant) {
    this.x = x;
    this.y = y;
    this.enchant = enchant;
    Set<ResourceLocation> keys =
        enchant ? ForgeRegistries.ENCHANTMENTS.getKeys() : ForgeRegistries.ATTRIBUTES.getKeys();
    this.list =
        new Choices(
            keys.stream()
                .sorted(
                    Comparator.<ResourceLocation, Boolean>comparing(
                            id -> !id.m_135827_().equals("minecraft"))
                        .thenComparing(ResourceLocation::toString))
                .map(
                    id -> {
                      String key =
                          enchant
                              ? ((Enchantment) ForgeRegistries.ENCHANTMENTS.getValue(id)).m_44704_()
                              : ((Attribute) ForgeRegistries.ATTRIBUTES.getValue(id)).m_22087_();
                      String label = Component.m_237115_(key).getString();
                      return new Choices.Entry(
                          id.toString(), label.equals(key) ? id.m_135815_() : label);
                    })
                .toList());
  }

  String current(ItemStack stack, int part) {
    if (consumable) return Integer.toString(effectValue().level());
    ResourceLocation id = new ResourceLocation(this.list.selected.id());
    if (this.enchant) {
      Enchantment e = (Enchantment) ForgeRegistries.ENCHANTMENTS.getValue(id);
      return Integer.toString(EnchantmentHelper.m_44831_(stack).getOrDefault(e, 1));
    } else if (part != 6) {
      EquipmentSlot slot = EquipmentSlot.values()[part];
      UUID uuid = ServerItemEditor.modifierId(id, slot);

      for (AttributeModifier m :
          stack.m_41638_(slot).get((Attribute) ForgeRegistries.ATTRIBUTES.getValue(id))) {
        if (m.m_22209_().equals(uuid)) {
          return Double.toString(m.m_22218_());
        }
      }

      return (this.present.getOrDefault(id.toString(), 0) & 1 << part) != 0 ? "0" : "1";
    } else {
      CompoundTag worn = stack.m_41737_("PocketWear");
      return worn != null && worn.m_128441_(id.toString())
          ? Double.toString(worn.m_128459_(id.toString()))
          : "1";
    }
  }

  boolean contains(double mx, double my) {
    return mx >= this.x && mx < this.x + 156 && my >= this.y && my < this.y + 152;
  }

  Choices.Entry at(double mx, double my) {
    return this.contains(mx, my) && mx < this.x + 156 - 7
        ? this.list.row((int) ((my - this.y) / 19.0))
        : null;
  }

  int thumb() {
    return Math.max(12, 1216 / Math.max(8, this.list.matches.size()));
  }

  void drag(double my) {
    int track = 152 - this.thumb();
    if (track > 0) {
      this.list.scrollTo(
          (int) Math.round((my - this.y - this.thumb() / 2.0) * this.list.maxOffset() / track));
    }
  }

  void draw(GuiGraphics g, Font font, int mx, int my) {
    g.m_280509_(this.x - 1, this.y - 1, this.x + 156 + 1, this.y + 152 + 1, -13158601);
    g.m_280509_(this.x, this.y, this.x + 156, this.y + 152, -11184811);
    Choices.Entry hovered = this.at(mx, my);

    for (int i = 0; i < 8; i++) {
      Choices.Entry item = this.list.row(i);
      if (item == null) {
        break;
      }

      int top = this.y + i * 19;
      boolean chosen = item == this.list.selected;
      g.m_280509_(
          this.x,
          top,
          this.x + 156 - 7,
          top + 19 - 1,
          chosen ? -13020294 : (item == hovered ? -7105645 : -9408400));
      if (chosen) {
        g.m_280637_(this.x, top, 149, 18, -1);
      }

      String mod = item.id().split(":", 2)[0];
      String suffix = mod.equals("minecraft") ? "" : font.m_92834_(mod, 47);
      int right = this.x + 156 - 12 - font.m_92895_(suffix);
      int start = this.x + 4;
      if (this.present.containsKey(item.id())) {
        g.m_280509_(this.x + 1, top + 2, this.x + 3, top + 19 - 3, -7798864);
      }

      if (this.pins != null && this.pins.has(item.id())) {
        g.m_280488_(font, "★", start, top + 5, -8351);
        start += font.m_92895_("★") + 2;
      }

      g.m_280488_(font, font.m_92834_(item.name(), right - start - 4), start, top + 5, 16777215);
      g.m_280488_(font, suffix, right, top + 5, 13688048);
    }

    if (this.list.matches.isEmpty()) {
      g.m_280137_(font, this.emptyMessage, this.x + 78, this.y + 67, 16777215);
    }

    if (this.list.maxOffset() > 0) {
      int bar = this.y + (152 - this.thumb()) * this.list.first / this.list.maxOffset();
      g.m_280509_(this.x + 156 - 6, this.y, this.x + 156, this.y + 152, -14540254);
      g.m_280509_(this.x + 156 - 6, bar, this.x + 156, bar + this.thumb(), -3223858);
    }
  }
}
