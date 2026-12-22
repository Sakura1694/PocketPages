package net.minecraftforge.registries;

import net.minecraft.world.effect.MobEffect;

public class ForgeRegistries {
  public static final IForgeRegistry<net.minecraft.world.item.Item> ITEMS = id -> null;
  public static final IForgeRegistry<MobEffect> MOB_EFFECTS =
      id ->
          switch (id.toString()) {
            case "minecraft:speed" -> new MobEffect(false);
            case "mod:instant" -> new MobEffect(true);
            default -> null;
          };
}
