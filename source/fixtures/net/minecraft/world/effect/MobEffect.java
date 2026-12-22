package net.minecraft.world.effect;

import net.minecraft.world.entity.*;

public record MobEffect(boolean instant) {
  public boolean m_8093_() {
    return instant;
  }

  public void m_19461_(Entity owner, Entity source, LivingEntity target, int amp, double factor) {
    target.instant++;
  }
}
