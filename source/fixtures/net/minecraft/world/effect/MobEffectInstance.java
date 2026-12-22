package net.minecraft.world.effect;

import net.minecraft.nbt.CompoundTag;

public record MobEffectInstance(MobEffect type, int ticks, int amp) {
  public String m_19576_() {
    return "effect.minecraft.speed";
  }

  public int m_19564_() {
    return amp;
  }

  public CompoundTag m_19555_(CompoundTag tag) {
    tag.m_128405_("Duration", ticks);
    tag.m_128344_("Amplifier", (byte) amp);
    return tag;
  }
}
