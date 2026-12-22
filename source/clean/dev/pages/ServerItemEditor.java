package dev.pages;

import static dev.pages.Pages.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.ForgeRegistries;

final class ServerItemEditor {
  static ItemStack editStack(ServerPlayer p, int id) {
    if (id >= 0 && id <= 40) {
      return p.m_150109_().m_8020_(id);
    } else if (id >= 73 && id < 256) {
      CompoundTag d = PageInventory.state(p);
      int page = d.m_128451_("active");
      int cell = id - 64;
      if (cell >= Rows.end(Storage.rows(d, page))) {
        return ItemStack.f_41583_;
      } else {
        ItemStack stack = Storage.read(p, d, page, cell);
        return stack == null ? ItemStack.f_41583_ : stack;
      }
    } else {
      BoxGrid grid = BoxGrid.of(p.f_36096_, p);
      Slot slot = grid == null ? null : grid.slot(id);
      return slot == null ? ItemStack.f_41583_ : slot.m_7993_();
    }
  }

  static String applyEdit(ServerPlayer p, Pages.Action a) {
    if (!Access.single(editing(p), a.op())
        || !canNavigate(p, a.menuId())
        || !p.f_36096_.m_142621_().m_41619_()
        || !Double.isFinite(a.value())) return "界面或物品已变化，请重新打开";
    CompoundTag d = PageInventory.state(p);
    int page = d.m_128451_("active");
    int id = a.slot();
    if (a.source() != page || id < 0 || (id > 40 && id < 73)) return "界面或物品已变化，请重新打开";
    if (id < 9 && !PlayerSlots.canTouch(p, id)) return "界面或物品已变化，请重新打开";

    ItemStack original = editStack(p, id);
    if (original.m_41619_() || fingerprint(original) != a.check()) return "界面或物品已变化，请重新打开";
    if (a.op().equals("count")) {
      BoxGrid grid = id >= BoxGrid.BASE ? BoxGrid.of(p.f_36096_, p) : null;
      String error = QuantityEdit.apply(p, d, id, original, StackSize.parse(a.key()), grid);
      if (!error.isEmpty()) return error;
    } else if (!editSingle(p, d, page, id, original, a)) return "未保存，请检查物品和数值";
    p.m_150109_().m_6596_();
    p.f_36096_.m_182423_();
    Organize.sync(p, d);
    return "";
  }

  private static boolean editSingle(
      ServerPlayer p, CompoundTag d, int page, int id, ItemStack original, Pages.Action a) {
    ItemStack updated = original.m_41777_();
    if (!edit(updated, a)) return false;
    if (updated.m_41613_() > Storage.base(updated)) return false;
    if (updated.m_41619_()) updated = ItemStack.f_41583_;
    if (id >= BoxGrid.BASE) {
      BoxGrid grid = BoxGrid.of(p.f_36096_, p);
      Slot slot = grid == null ? null : grid.slot(id);
      if (!BoxGrid.writable(slot, p) || !BoxGrid.accepts(slot, updated)) return false;
      if (!BoxGrid.commit(java.util.List.of(slot), java.util.List.of(updated))) return false;
    } else if (id >= 36 && id <= 40) {
      Slot gear = p.f_36095_.m_38853_(id == 40 ? 45 : 44 - id);
      if (gear.getSlotIndex() != id || !gear.m_8010_(p)) return false;
      if (!updated.m_41619_()
          && (!gear.m_5857_(updated) || updated.m_41613_() > gear.m_5866_(updated))) return false;
      gear.m_5852_(updated);
    } else {
      int cell = id >= 64 ? id - 64 : id < 9 ? id : Rows.logical(id, Storage.first(d, page));
      Storage.write(p, d, page, cell, updated);
    }
    return true;
  }

  static UUID modifierId(ResourceLocation id, EquipmentSlot slot) {
    return UUID.nameUUIDFromBytes(
        ("pocketpages:" + id + ":" + slot).getBytes(StandardCharsets.UTF_8));
  }

  static ListTag defaults(ItemStack s) {
    ListTag defaults = new ListTag();

    for (EquipmentSlot part : EquipmentSlot.values()) {
      for (Entry<Attribute, AttributeModifier> entry : s.m_41638_(part).entries()) {
        CompoundTag tag = entry.getValue().m_22219_();
        tag.m_128359_(
            "AttributeName", ForgeRegistries.ATTRIBUTES.getKey(entry.getKey()).toString());
        tag.m_128359_("Slot", part.m_20751_());
        defaults.add(tag);
      }
    }

    return defaults;
  }

  static void restoreDefaults(ItemStack s) {
    CompoundTag tag = s.m_41783_();
    if (tag != null && tag.m_128471_("PocketDefaults")) {
      ListTag remaining = tag.m_128437_("AttributeModifiers", 10);
      if (!remaining.stream()
          .anyMatch(t -> "PocketPages".equals(((CompoundTag) t).m_128461_("Name")))) {
        ItemStack vanilla = s.m_41777_();
        vanilla.m_41749_("PocketDefaults");
        vanilla.m_41749_("AttributeModifiers");
        ListTag base = defaults(vanilla);
        s.m_41749_("PocketDefaults");
        if (base.size() == remaining.size()
            && base.containsAll(remaining)
            && remaining.containsAll(base)) {
          s.m_41749_("AttributeModifiers");
        }
      }
    }
  }

  static boolean edit(ItemStack s, Pages.Action a) {
    int n = (int) a.value();
    ResourceLocation id = ResourceLocation.m_135820_(a.key());
    switch (a.op()) {
      case "delete":
        s.m_41764_(0);
        break;
      case "describe":
        return ItemEdits.describe(s, a.key(), a.equipment());
      case "consume":
      case "resetConsume":
        return ConsumableEffects.edit(
            s, id, a.value(), a.equipment(), a.op().equals("resetConsume"));
      case "resetEnchant":
        s.m_41749_("Enchantments");
        s.m_41749_("StoredEnchantments");
        break;
      case "resetAttr":
        s.m_41749_("PocketWear");
        CompoundTag data = s.m_41783_();
        if (data == null) {
          return true;
        }

        ListTag attrs = data.m_128437_("AttributeModifiers", 10);
        attrs.removeIf(
            t -> {
              CompoundTag c = (CompoundTag) t;
              ResourceLocation key = ResourceLocation.m_135820_(c.m_128461_("AttributeName"));
              if (key != null && c.m_128403_("UUID") && "PocketPages".equals(c.m_128461_("Name"))) {
                for (EquipmentSlot part : EquipmentSlot.values()) {
                  if (modifierId(key, part).equals(c.m_128342_("UUID"))) {
                    return true;
                  }
                }

                return false;
              } else {
                return false;
              }
            });
        restoreDefaults(s);
        break;
      case "endless":
        return EndlessFood.edit(s, a.key());
      case "durability":
        if (!PlayerRules.durability(s.m_41776_(), a.value(), a.key())) {
          return false;
        }

        s.m_41721_(s.m_41776_() - n);
        if (a.key().equals("on")) {
          s.m_41784_().m_128379_("Unbreakable", true);
        } else {
          s.m_41749_("Unbreakable");
        }
        break;
      case "enchant":
        if (id == null
            || !ForgeRegistries.ENCHANTMENTS.containsKey(id)
            || n != a.value()
            || n < 0
            || n > 255) {
          return false;
        }

        Enchantment e = (Enchantment) ForgeRegistries.ENCHANTMENTS.getValue(id);
        Map<Enchantment, Integer> map = EnchantmentHelper.m_44831_(s);
        if (n == 0) {
          map.remove(e);
        } else {
          map.put(e, n);
        }

        if (s.m_150930_(Items.f_42690_)) {
          s.m_41749_("StoredEnchantments");
        }

        EnchantmentHelper.m_44865_(map, s);
        break;
      case "attribute":
        if (id == null
            || !ForgeRegistries.ATTRIBUTES.containsKey(id)
            || Math.abs(a.value()) > 1024.0
            || a.equipment() < 0
            || a.equipment() > 6) {
          return false;
        }

        if (a.equipment() == 6) {
          CompoundTag tag = s.m_41698_("PocketWear");
          if (a.value() == 0.0) {
            tag.m_128473_(id.toString());
          } else {
            tag.m_128347_(id.toString(), a.value());
          }

          if (tag.m_128456_()) {
            s.m_41749_("PocketWear");
          }

          return true;
        }

        EquipmentSlot slot = EquipmentSlot.values()[a.equipment()];
        UUID uuid = modifierId(id, slot);
        if (!s.m_41784_().m_128441_("AttributeModifiers")) {
          ListTag defaults = defaults(s);
          s.m_41784_().m_128365_("AttributeModifiers", defaults);
          s.m_41784_().m_128379_("PocketDefaults", true);
        }

        ListTag list = s.m_41784_().m_128437_("AttributeModifiers", 10);
        list.removeIf(
            t ->
                t instanceof CompoundTag c
                    && c.m_128403_("UUID")
                    && uuid.equals(c.m_128342_("UUID")));
        if (a.value() != 0.0) {
          s.m_41643_(
              (Attribute) ForgeRegistries.ATTRIBUTES.getValue(id),
              new AttributeModifier(uuid, "PocketPages", a.value(), Operation.ADDITION),
              slot);
        } else {
          restoreDefaults(s);
        }
        break;
      default:
        return false;
    }

    return true;
  }
}
