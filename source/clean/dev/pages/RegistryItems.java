package dev.pages;

import java.util.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

final class RegistryItems {
  record Icon(String id, String label, ItemStack stack) {}

  static List<Icon> entries() {
    var entries = new ArrayList<Icon>();
    for (var key : ForgeRegistries.ITEMS.getKeys()) {
      String id = key.toString(), label = id;
      ItemStack stack = ItemStack.f_41583_;
      try {
        Item item = ForgeRegistries.ITEMS.getValue(key);
        if (item == null || item == Items.f_41852_) continue;
        stack = new ItemStack(item);
        label = stack.m_41786_().getString();
      } catch (RuntimeException | LinkageError ignored) {
        // A few mod items require initialized capabilities or nonempty NBT.
        stack = ItemStack.f_41583_;
      }
      entries.add(new Icon(id, label, stack));
    }
    entries.sort(Comparator.comparing(Icon::id));
    return entries;
  }

  static String modName(String ns) {
    if (ns.equals("minecraft")) return "Minecraft 原版";
    return ModList.get()
        .getModContainerById(ns)
        .map(mod -> mod.getModInfo().getDisplayName())
        .orElse(ns);
  }
}
