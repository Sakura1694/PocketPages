package net.minecraft.world.entity;

import net.minecraft.world.effect.*;

public class LivingEntity extends Entity {
  public int f_19797_;
  public int instant, timed;
  public final java.util.Map<MobEffect, MobEffectInstance> active = new java.util.HashMap<>();

  public boolean m_6084_() {
    return true;
  }

  public boolean m_5833_() {
    return false;
  }

  public boolean m_21023_(MobEffect effect) {
    return active.containsKey(effect);
  }

  public MobEffectInstance m_21124_(MobEffect effect) {
    return active.get(effect);
  }

  public boolean m_21195_(MobEffect effect) {
    return active.remove(effect) != null;
  }

  public void m_147215_(MobEffectInstance effect, Entity source) {
    active.put(effect.type(), effect);
  }

  public boolean m_7301_(MobEffectInstance effect) {
    return true;
  }

  public boolean m_147207_(MobEffectInstance effect, Entity source) {
    active.put(effect.type(), effect);
    timed++;
    return true;
  }
}
