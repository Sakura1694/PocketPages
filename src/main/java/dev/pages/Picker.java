package dev.pages;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Comparator;
import java.util.Set;
import java.util.UUID;

final class Picker {
    static final int WIDTH = 156;
    static final int ROW = 19;
    static final int HEIGHT = 152;

    final int x;
    final int y;
    final boolean enchant;
    final Choices list;
    boolean dragging;

    Picker(int x, int y, boolean enchant) {
        this.x = x;
        this.y = y;
        this.enchant = enchant;
        Set<ResourceLocation> keys = enchant
            ? ForgeRegistries.ENCHANTMENTS.getKeys()
            : ForgeRegistries.ATTRIBUTES.getKeys();
        this.list = new Choices(
            keys.stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .map(id -> {
                    String key;
                    if (enchant) {
                        Enchantment e = ForgeRegistries.ENCHANTMENTS.getValue(id);
                        key = (e != null) ? e.getDescriptionId() : id.toString();
                    } else {
                        Attribute a = ForgeRegistries.ATTRIBUTES.getValue(id);
                        key = (a != null) ? a.getDescriptionId() : id.toString();
                    }
                    String label = Component.translatable(key).getString();
                    return new Choices.Entry(id.toString(), label.equals(key) ? id.getPath() : label);
                })
                .toList()
        );
    }

    String current(ItemStack stack, int part) {
        ResourceLocation id = new ResourceLocation(this.list.selected.id());
        if (this.enchant) {
            Enchantment e = ForgeRegistries.ENCHANTMENTS.getValue(id);
            return Integer.toString(EnchantmentHelper.getEnchantments(stack).getOrDefault(e, 1));
        }
        EquipmentSlot slot = EquipmentSlot.values()[part];
        UUID uuid = ItemOps.modifierId(id, slot);
        Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(id);
        if (attr != null) {
            for (AttributeModifier m : stack.getAttributeModifiers(slot).get(attr)) {
                if (m.getId().equals(uuid)) return Double.toString(m.getAmount());
            }
        }
        return "1";
    }

    boolean contains(double mx, double my) {
        return mx >= this.x && mx < this.x + WIDTH && my >= this.y && my < this.y + HEIGHT;
    }

    Choices.Entry at(double mx, double my) {
        return (contains(mx, my) && mx < this.x + WIDTH - 7)
            ? this.list.row((int) ((my - this.y) / ROW))
            : null;
    }

    int thumb() {
        return Math.max(12, 1216 / Math.max(8, this.list.matches.size()));
    }

    void drag(double my) {
        int track = HEIGHT - thumb();
        if (track > 0) {
            this.list.scrollTo((int) Math.round((my - this.y - thumb() / 2.0D) * this.list.maxOffset() / track));
        }
    }

    void draw(GuiGraphics g, Font font, int mx, int my) {
        g.fill(this.x - 1, this.y - 1, this.x + WIDTH + 1, this.y + HEIGHT + 1, 0xFF373737);
        g.fill(this.x, this.y, this.x + WIDTH, this.y + HEIGHT, 0xFF555555);
        Choices.Entry hovered = at(mx, my);
        for (int i = 0; i < Choices.ROWS; i++) {
            Choices.Entry item = this.list.row(i);
            if (item == null) break;
            int top = this.y + i * ROW;
            boolean chosen = (item == this.list.selected);
            g.fill(this.x, top, this.x + WIDTH - 7, top + ROW - 1,
                chosen ? 0xFF39507A : ((item == hovered) ? 0xFF939393 : 0xFF707070));
            if (chosen) g.renderOutline(this.x, top, 149, 18, 0xFFFFFFFF);
            String mod = item.id().split(":", 2)[0];
            String suffix = mod.equals("minecraft") ? "" : font.plainSubstrByWidth(mod, 47);
            int right = this.x + WIDTH - 12 - font.width(suffix);
            g.drawString(font, font.plainSubstrByWidth(item.name(), right - this.x - 8), this.x + 4, top + 5, 0xFFFFFF);
            g.drawString(font, suffix, right, top + 5, 0xD0DFEF);
        }
        if (this.list.matches.isEmpty()) {
            g.drawCenteredString(font, "无匹配项", this.x + 78, this.y + 67, 0xFFFFFF);
        }
        if (this.list.maxOffset() > 0) {
            int bar = this.y + (HEIGHT - thumb()) * this.list.first / this.list.maxOffset();
            g.fill(this.x + WIDTH - 6, this.y, this.x + WIDTH, this.y + HEIGHT, 0xFF222222);
            g.fill(this.x + WIDTH - 6, bar, this.x + WIDTH, bar + thumb(), 0xFFCECECE);
        }
    }
}
