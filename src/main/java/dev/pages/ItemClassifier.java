package dev.pages;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;
import java.util.Set;

/**
 * 10-category item classifier with cross-mod Tag and heuristic detection.
 */
public final class ItemClassifier {
    public static final String[] GROUPS = {
        "通用", "方块", "材料", "食药", "武器", "护甲", "工具", "附魔书", "饰品护符", "卷轴法术", "杂项"
    };

    public static final int ALL_MASK = (1 << (GROUPS.length - 1)) - 1;

    private static final TagKey<Item> FORGE_ORES = ItemTags.create(new ResourceLocation("forge", "ores"));
    private static final TagKey<Item> FORGE_INGOTS = ItemTags.create(new ResourceLocation("forge", "ingots"));
    private static final TagKey<Item> FORGE_GEMS = ItemTags.create(new ResourceLocation("forge", "gems"));
    private static final TagKey<Item> FORGE_DUSTS = ItemTags.create(new ResourceLocation("forge", "dusts"));
    private static final TagKey<Item> FORGE_NUGGETS = ItemTags.create(new ResourceLocation("forge", "nuggets"));
    private static final TagKey<Item> FORGE_RAW = ItemTags.create(new ResourceLocation("forge", "raw_materials"));

    private static final Set<String> ACCESSORY_KEYWORDS = Set.of(
        "charm", "amulet", "talisman", "ring", "necklace", "bracelet",
        "trinket", "relic", "bauble", "curio", "belt", "pendant", "brooch", "artifact"
    );

    private static final Set<String> SCROLL_KEYWORDS = Set.of(
        "scroll", "spell", "grimoire", "tome", "rune", "glyph", "parchment", "codex", "wand", "staff"
    );

    public static int bit(int groupIndex) {
        return (groupIndex >= 1 && groupIndex < GROUPS.length) ? (1 << (groupIndex - 1)) : 0;
    }

    public static boolean matches(int mask, int groupIndex) {
        return (mask & bit(groupIndex)) != 0;
    }

    public static int classify(ItemStack stack) {
        if (stack.isEmpty()) return 10;
        Item item = stack.getItem();
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
        String path = (key != null) ? key.getPath().toLowerCase(Locale.ROOT) : "";
        String className = item.getClass().getName().toLowerCase(Locale.ROOT);

        // 7: Enchanted books
        if (item instanceof EnchantedBookItem) return 7;

        // 9: Scrolls / Spells / Magic tomes
        if (hasKeyword(path, SCROLL_KEYWORDS)
                || hasKeyword(className, SCROLL_KEYWORDS)
                || hasTagNamespace(stack, "irons_spellbooks", "ars_nouveau", "mahoutsukai", "electroblobs_wizardry")) {
            return 9;
        }

        // 8: Curios / Trinkets / Charms / Amulets
        if (isCurioOrAccessory(stack, path, className)) {
            return 8;
        }

        // 3: Food & Potions
        if (stack.isEdible() || item instanceof PotionItem || item instanceof MilkBucketItem) {
            return 3;
        }

        // 4: Weapons
        if (item instanceof SwordItem || item instanceof ProjectileWeaponItem || item instanceof TridentItem) {
            return 4;
        }

        // 5: Armor & Equipables
        if (item instanceof ArmorItem || item instanceof ShieldItem || item instanceof ElytraItem || item instanceof Equipable) {
            return 5;
        }

        // 6: Tools & Damageable gear
        if (item instanceof DiggerItem || item instanceof ShearsItem || item instanceof FishingRodItem
                || item instanceof FlintAndSteelItem || stack.isDamageableItem()) {
            return 6;
        }

        // 1: Blocks
        if (item instanceof BlockItem) {
            return 1;
        }

        // 2: Ores, ingots, gems, dusts
        if (stack.is(FORGE_ORES) || stack.is(FORGE_INGOTS) || stack.is(FORGE_GEMS)
                || stack.is(FORGE_DUSTS) || stack.is(FORGE_NUGGETS) || stack.is(FORGE_RAW)) {
            return 2;
        }

        // 10: Miscellaneous
        return 10;
    }

    private static boolean isCurioOrAccessory(ItemStack stack, String path, String className) {
        boolean hasTag = stack.getTags().anyMatch(tag -> {
            String ns = tag.location().getNamespace();
            return ns.equals("curios") || ns.equals("trinkets") || ns.equals("baubles") || ns.equals("accessories");
        });
        if (hasTag) return true;
        return hasKeyword(path, ACCESSORY_KEYWORDS) || hasKeyword(className, ACCESSORY_KEYWORDS);
    }

    private static boolean hasTagNamespace(ItemStack stack, String... namespaces) {
        return stack.getTags().anyMatch(tag -> {
            String ns = tag.location().getNamespace();
            for (String target : namespaces) {
                if (ns.equals(target)) return true;
            }
            return false;
        });
    }

    private static boolean hasKeyword(String text, Set<String> keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }
}
