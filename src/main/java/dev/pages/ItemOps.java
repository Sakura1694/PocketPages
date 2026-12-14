package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side item editing operations.
 */
public final class ItemOps {

    public static UUID modifierId(ResourceLocation id, EquipmentSlot slot) {
        return UUID.nameUUIDFromBytes(("pocketpages:" + id + ":" + slot).getBytes(StandardCharsets.UTF_8));
    }

    public static boolean repair(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) return false;
        stack.setDamageValue(0);
        return true;
    }

    public static boolean setDurability(ItemStack stack, int remaining, boolean unbreakable) {
        if (stack.isEmpty() || !stack.isDamageableItem()) return false;
        int max = stack.getMaxDamage();
        int clamped = Math.max(1, Math.min(max, remaining));
        stack.setDamageValue(max - clamped);
        if (unbreakable) {
            stack.getOrCreateTag().putBoolean("Unbreakable", true);
        } else if (stack.hasTag()) {
            stack.getTag().remove("Unbreakable");
        }
        return true;
    }

    public static boolean setNameAndLore(ItemStack stack, String rawName, String rawLore) {
        if (stack.isEmpty()) return false;
        if (rawName == null || rawName.isBlank()) {
            stack.resetHoverName();
        } else {
            stack.setHoverName(Component.literal(rawName.replace('&', '§')));
        }

        if (rawLore == null || rawLore.isBlank()) {
            if (stack.hasTag() && stack.getTag().contains("display", 10)) {
                CompoundTag display = stack.getTag().getCompound("display");
                display.remove("Lore");
                if (display.isEmpty()) {
                    stack.removeTagKey("display");
                }
            }
        } else {
            CompoundTag display = stack.getOrCreateTagElement("display");
            ListTag loreList = new ListTag();
            String[] lines = rawLore.split("\\r?\\n");
            int limit = Math.min(lines.length, 32);
            for (int i = 0; i < limit; i++) {
                String formatted = lines[i].replace('&', '§');
                loreList.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(formatted))));
            }
            display.put("Lore", loreList);
        }
        return true;
    }

    public static boolean edit(ItemStack s, Pages.Action a) {
        int n = (int) a.value();
        ResourceLocation id = ResourceLocation.tryParse(a.key());

        switch (a.op()) {
            case "delete":
                s.setCount(0);
                return true;

            case "repair":
                return repair(s);

            case "durability":
                return setDurability(s, n, a.equipment() != 0);

            case "count":
                if (n != a.value() || n < 1 || n > s.getMaxStackSize()) return false;
                s.setCount(n);
                return true;

            case "enchant": {
                if (id == null || !ForgeRegistries.ENCHANTMENTS.containsKey(id)
                        || n != a.value() || n < 0 || n > 255) return false;
                Enchantment e = ForgeRegistries.ENCHANTMENTS.getValue(id);
                if (e == null) return false;
                Map<Enchantment, Integer> map = EnchantmentHelper.getEnchantments(s);
                if (n == 0) {
                    map.remove(e);
                } else {
                    map.put(e, n);
                }
                if (s.is(Items.ENCHANTED_BOOK)) {
                    s.removeTagKey("StoredEnchantments");
                }
                EnchantmentHelper.setEnchantments(map, s);
                return true;
            }

            case "attribute": {
                if (id == null || !ForgeRegistries.ATTRIBUTES.containsKey(id)
                        || Math.abs(a.value()) > 1024.0D
                        || a.equipment() < 0 || a.equipment() >= EquipmentSlot.values().length) return false;
                Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(id);
                if (attr == null) return false;
                EquipmentSlot slot = EquipmentSlot.values()[a.equipment()];
                UUID uuid = modifierId(id, slot);

                if (!s.getOrCreateTag().contains("AttributeModifiers")) {
                    ListTag defaults = new ListTag();
                    for (EquipmentSlot part : EquipmentSlot.values()) {
                        for (Map.Entry<Attribute, AttributeModifier> entry : s.getAttributeModifiers(part).entries()) {
                            ResourceLocation attrKey = ForgeRegistries.ATTRIBUTES.getKey(entry.getKey());
                            if (attrKey == null) continue;
                            CompoundTag tag = entry.getValue().save();
                            tag.putString("AttributeName", attrKey.toString());
                            tag.putString("Slot", part.getName());
                            defaults.add(tag);
                        }
                    }
                    s.getOrCreateTag().put("AttributeModifiers", defaults);
                    s.getOrCreateTag().putBoolean("PocketDefaults", true);
                }

                ListTag list = s.getOrCreateTag().getList("AttributeModifiers", 10);
                list.removeIf(t -> t instanceof CompoundTag c && c.hasUUID("UUID") && uuid.equals(c.getUUID("UUID")));

                if (a.value() != 0.0D) {
                    s.addAttributeModifier(
                        attr,
                        new AttributeModifier(uuid, "PocketPages", a.value(), AttributeModifier.Operation.ADDITION),
                        slot
                    );
                } else if (s.getOrCreateTag().getBoolean("PocketDefaults")
                        && list.stream().noneMatch(t -> t instanceof CompoundTag c && "PocketPages".equals(c.getString("Name")))) {
                    s.removeTagKey("PocketDefaults");
                    s.removeTagKey("AttributeModifiers");
                }
                return true;
            }

            default:
                return false;
        }
    }
}
