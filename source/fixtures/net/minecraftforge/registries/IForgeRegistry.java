package net.minecraftforge.registries;

import net.minecraft.resources.ResourceLocation;

public interface IForgeRegistry<T> {
  default ResourceLocation getKey(T item) {
    return new ResourceLocation("test:sample");
  }

  T getValue(ResourceLocation id);
}
